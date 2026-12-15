package com.example.feature.patterns

import android.webkit.WebView
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.media.PlaybackPhase
import com.example.core.media.PlayerCapabilities
import com.example.core.media.PlayerState
import com.example.core.media.SceneMediaSource
import com.example.core.media.YouTubeMediaTelemetry
import com.example.core.media.YouTubePreloadSpec
import com.example.core.media.YouTubeScenePlayer
import com.example.core.model.AnalyzedSentence
import com.example.core.model.SceneCue
import com.example.core.model.SubtitleMode
import com.example.core.network.NetworkStatusProvider
import com.example.core.network.YouTubePosterCache
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.domain.lexicon.WordLookupService
import com.example.domain.timing.CueTimelineIndex
import com.example.domain.youtube.YouTubePlayerError
import com.example.feature.player.ActiveWordLookupState
import com.example.feature.youtube.SubtitleBackdropStyle
import com.example.feature.youtube.SubtitleTextScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

@Immutable
data class PatternPickerUiState(
    val options: List<PatternPickerOption> = emptyList(),
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchHit: PatternPickerOption? = null,
    val searchHasNoMatch: Boolean = false,
)

@Immutable
data class ContextChainReelsUiState(
    val isLoadingStream: Boolean = true,
    val streamError: String? = null,
    val patternDecks: List<PatternStoryDeck> = emptyList(),
    val activePatternIndex: Int = 0,
    val activeClipIndex: Int = 0,
    val clipIndexByDeckKey: Map<String, Int> = emptyMap(),
    val orderMode: ReelOrderMode = ReelOrderMode.SEQUENTIAL,
    val isCustomFocusStream: Boolean = false,
    val customFocusPhrase: String? = null,
    val streamRevision: Int = 0,
    val verticalScrollNonce: Int = 0,
    val verticalScrollTarget: Int = 0,
    val horizontalScrollNonce: Int = 0,
    val horizontalScrollTargetPattern: Int = 0,
    val horizontalScrollTargetClip: Int = 0,
    val isOnline: Boolean = true,
    val playerState: PlayerState = PlayerState(),
    val playerError: YouTubePlayerError? = null,
    val capabilities: PlayerCapabilities = YouTubeScenePlayer.defaultCapabilities(true),
    val subtitleMode: SubtitleMode = SubtitleMode.EN_TR,
    val subtitleTextScale: SubtitleTextScale = SubtitleTextScale.MEDIUM,
    val subtitleBackdropStyle: SubtitleBackdropStyle = SubtitleBackdropStyle.CINEMA_DARK,
    val isMuted: Boolean = false,
    val activeQuality: String = "auto",
    val preferredQuality: String = "auto",
    val availableQualities: List<String> = emptyList(),
    val loopSegment: Boolean = false,
    val autoAdvance: Boolean = true,
    val activeCues: List<SceneCue> = emptyList(),
    val analyzedByCueId: Map<String, AnalyzedSentence> = emptyMap(),
    val activeLookup: ActiveWordLookupState? = null,
    val savedLexiconKeys: Set<String> = emptySet(),
) {
    val currentDeck: PatternStoryDeck?
        get() = patternDecks.getOrNull(activePatternIndex)

    val currentItem: ContextChainClipItem?
        get() = currentDeck?.clips?.getOrNull(activeClipIndex)

    val primaryDisplayCue: SceneCue?
        get() = activeCues.firstOrNull() ?: currentItem?.matchedCue ?: currentItem?.clip?.licensedCues?.firstOrNull()

    val segmentStartMs: Long
        get() = (currentItem?.targetStartSeconds ?: 0) * 1_000L

    val segmentEndMs: Long
        get() = ((currentItem?.clip?.endSeconds ?: 0) * 1_000L).coerceAtLeast(segmentStartMs + 1_000L)

    val hasMultiplePatterns: Boolean
        get() = patternDecks.size > 1

    fun savedClipIndexFor(patternIndex: Int): Int {
        val deck = patternDecks.getOrNull(patternIndex) ?: return 0
        val saved = clipIndexByDeckKey[deck.deckKey] ?: 0
        return saved.coerceIn(0, (deck.clips.size - 1).coerceAtLeast(0))
    }
}

private data class StoryReelsDeckState(
    val isLoadingStream: Boolean = true,
    val streamError: String? = null,
    val patternDecks: List<PatternStoryDeck> = emptyList(),
    val activePatternIndex: Int = 0,
    val activeClipIndex: Int = 0,
    val clipIndexByDeckKey: Map<String, Int> = emptyMap(),
    val orderMode: ReelOrderMode = ReelOrderMode.SEQUENTIAL,
    val isCustomFocusStream: Boolean = false,
    val customFocusPhrase: String? = null,
    val streamRevision: Int = 0,
    val verticalScrollNonce: Int = 0,
    val verticalScrollTarget: Int = 0,
    val horizontalScrollNonce: Int = 0,
    val horizontalScrollTargetPattern: Int = 0,
    val horizontalScrollTargetClip: Int = 0,
    val subtitleMode: SubtitleMode = SubtitleMode.EN_TR,
    val subtitleTextScale: SubtitleTextScale = SubtitleTextScale.MEDIUM,
    val subtitleBackdropStyle: SubtitleBackdropStyle = SubtitleBackdropStyle.CINEMA_DARK,
    val loopSegment: Boolean = false,
    val autoAdvance: Boolean = true,
)

/**
 * Activity-scoped ViewModel powering SceneLine's 2D Instagram Story × Reels "Kalıplar" experience:
 *
 * - **Horizontal axis (Instagram Stories):** Swipe left/right or tap left/right screen edges to
 *   cycle across the 5 completely distinct videos (`movie`, `animation`, `YouTuber`, `game`, `talk/doc`)
 *   for the SAME expression.
 * - **Vertical axis (Instagram Reels):** Swipe up/down to move seamlessly from one expression
 *   (`actually`) to the next (`of course` → `you know` → ...), in Sequential or Shuffled order.
 * - **2D Smart Preloading:** Simultaneously preloads horizontal Story neighbors (`clip + 1`, `clip + 2`,
 *   `clip - 1`) AND vertical Pattern neighbors (`pattern + 1`, `pattern - 1`, `pattern + 2`) into
 *   the single warm `#player-deck` + HD poster cache + NLP cache so EVERY swipe/tap feels instant!
 * - **Zero-recomposition 10 Hz ticks:** `playbackPositionMs` stays strictly isolated from `chromeUiState`.
 */
class ContextChainViewModel(
    private val youtubeCatalogRepository: YouTubeCatalogRepository,
    private val networkStatusProvider: NetworkStatusProvider,
    private val preferencesRepository: UserPreferencesRepository,
    private val wordLookupService: WordLookupService,
    private val savedLexiconRepository: SavedLexiconRepository,
    private val youTubePlayer: YouTubeScenePlayer = YouTubeScenePlayer(),
    private val shuffleRandom: Random = Random.Default,
) : ViewModel() {

    private val _pickerUiState = MutableStateFlow(PatternPickerUiState())
    val pickerUiState: StateFlow<PatternPickerUiState> = _pickerUiState.asStateFlow()

    private val deckFlow = MutableStateFlow(StoryReelsDeckState())
    private val analyzedByCueIdFlow = MutableStateFlow<Map<String, AnalyzedSentence>>(emptyMap())
    private val activeLookupFlow = MutableStateFlow<ActiveWordLookupState?>(null)

    private val analyzedSceneCache = ConcurrentHashMap<String, Map<String, AnalyzedSentence>>()
    private val resolvedBurstByKey = LinkedHashMap<String, ResolvedContextChain>()
    private var mainPatternDecks: List<PatternStoryDeck> = emptyList()
    private var lastMainPatternIndex: Int = 0
    private var lastMainClipIndex: Int = 0

    private var timelineIndex = CueTimelineIndex(emptyList())
    private var timelineClipId: String? = null
    private var lastActiveCues: List<SceneCue> = emptyList()
    private var currentSpeed: Float = 1.0f
    private var speedBeforeBoost: Float? = null
    private var wasPlayingBeforeLookup = false
    private var lastObservedPhase: PlaybackPhase = PlaybackPhase.IDLE
    private var streamLoaded = false
    private var loadStreamJob: Job? = null
    private var searchJob: Job? = null
    private var openChainJob: Job? = null
    private var analysisJob: Job? = null
    private var prewarmJob: Job? = null

    val webViewEpoch: StateFlow<Int> = youTubePlayer.webViewEpoch

    val playbackPositionMs: StateFlow<Long> = youTubePlayer.state
        .map { it.positionMs }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0L)

    private data class PlaybackChromeBucket(
        val phase: PlaybackPhase,
        val durationMs: Long,
        val playbackSpeed: Float,
        val isMuted: Boolean,
        val errorMessage: String?,
        val activeCues: List<SceneCue>,
    )

    private val playbackChromeFlow = combine(
        deckFlow,
        youTubePlayer.state,
    ) { deck, playerState ->
        val clip = deck.patternDecks
            .getOrNull(deck.activePatternIndex)
            ?.clips
            ?.getOrNull(deck.activeClipIndex)
            ?.clip
        val activeCues = if (clip != null && clip.licensedCues.isNotEmpty()) {
            if (timelineClipId != clip.referenceId) {
                timelineIndex = CueTimelineIndex(clip.licensedCues)
                timelineClipId = clip.referenceId
            }
            val found = timelineIndex.activeCuesAt(playerState.positionMs)
            if (found.size == lastActiveCues.size &&
                found.indices.all { idx -> found[idx].cueId == lastActiveCues[idx].cueId }
            ) {
                lastActiveCues
            } else {
                lastActiveCues = found
                found
            }
        } else {
            emptyList()
        }
        PlaybackChromeBucket(
            phase = playerState.phase,
            durationMs = playerState.durationMs,
            playbackSpeed = playerState.playbackSpeed,
            isMuted = playerState.isMuted,
            errorMessage = playerState.errorMessage,
            activeCues = activeCues,
        )
    }.distinctUntilChanged()

    private data class PlayerAuxBucket(
        val isOnline: Boolean,
        val playerError: YouTubePlayerError?,
        val telemetry: YouTubeMediaTelemetry,
    )

    private val playerAuxFlow = combine(
        networkStatusProvider.isOnline,
        youTubePlayer.lastError,
        youTubePlayer.telemetry,
    ) { isOnline, playerError, telemetry ->
        PlayerAuxBucket(isOnline, playerError, telemetry)
    }.distinctUntilChanged()

    private data class LexiconBucket(
        val analyzedByCueId: Map<String, AnalyzedSentence>,
        val activeLookup: ActiveWordLookupState?,
        val savedLexiconKeys: Set<String>,
    )

    private val lexiconBucketFlow = combine(
        analyzedByCueIdFlow,
        activeLookupFlow,
        savedLexiconRepository.savedKeys,
    ) { analyzed, lookup, savedKeys ->
        LexiconBucket(analyzed, lookup, savedKeys)
    }.distinctUntilChanged()

    val chromeUiState: StateFlow<ContextChainReelsUiState> = combine(
        deckFlow,
        playbackChromeFlow,
        playerAuxFlow,
        lexiconBucketFlow,
    ) { deck, playback, aux, lex ->
        ContextChainReelsUiState(
            isLoadingStream = deck.isLoadingStream,
            streamError = deck.streamError,
            patternDecks = deck.patternDecks,
            activePatternIndex = deck.activePatternIndex,
            activeClipIndex = deck.activeClipIndex,
            clipIndexByDeckKey = deck.clipIndexByDeckKey,
            orderMode = deck.orderMode,
            isCustomFocusStream = deck.isCustomFocusStream,
            customFocusPhrase = deck.customFocusPhrase,
            streamRevision = deck.streamRevision,
            verticalScrollNonce = deck.verticalScrollNonce,
            verticalScrollTarget = deck.verticalScrollTarget,
            horizontalScrollNonce = deck.horizontalScrollNonce,
            horizontalScrollTargetPattern = deck.horizontalScrollTargetPattern,
            horizontalScrollTargetClip = deck.horizontalScrollTargetClip,
            isOnline = aux.isOnline,
            playerState = PlayerState(
                phase = playback.phase,
                positionMs = 0L, // Strictly isolated via playbackPositionMs
                durationMs = playback.durationMs,
                playbackSpeed = playback.playbackSpeed,
                loopBounds = null,
                isMuted = playback.isMuted,
                errorMessage = playback.errorMessage,
            ),
            playerError = aux.playerError,
            capabilities = youTubePlayer.capabilities,
            subtitleMode = deck.subtitleMode,
            subtitleTextScale = deck.subtitleTextScale,
            subtitleBackdropStyle = deck.subtitleBackdropStyle,
            isMuted = aux.telemetry.isMuted,
            activeQuality = aux.telemetry.activeQuality,
            preferredQuality = aux.telemetry.preferredQuality,
            availableQualities = aux.telemetry.availableQualities,
            loopSegment = deck.loopSegment,
            autoAdvance = deck.autoAdvance,
            activeCues = playback.activeCues,
            analyzedByCueId = lex.analyzedByCueId,
            activeLookup = lex.activeLookup,
            savedLexiconKeys = lex.savedLexiconKeys,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ContextChainReelsUiState(),
    )

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            currentSpeed = prefs.defaultSpeed.coerceIn(0.5f, 2.0f)
            deckFlow.value = deckFlow.value.copy(subtitleMode = prefs.defaultSubtitleMode)
        }
        observePlaybackCompletion()
        observeConnectivityLoss()
    }

    /**
     * Resolves all 13 curated diverse pattern decks from Room SQLite in parallel and starts
     * the 2D Story × Reels stream. Safe to call repeatedly across tab switches.
     */
    fun ensureReelsLoaded(autoPlay: Boolean = true) {
        if (streamLoaded && deckFlow.value.patternDecks.isNotEmpty()) {
            val deck = deckFlow.value
            if (autoPlay && youTubePlayer.state.value.phase != PlaybackPhase.PLAYING) {
                prepareActivePosition(
                    decks = deck.patternDecks,
                    patternIndex = deck.activePatternIndex,
                    clipIndex = deck.activeClipIndex,
                    autoPlay = true,
                )
            }
            return
        }
        if (loadStreamJob?.isActive == true) return
        loadStreamJob = viewModelScope.launch {
            loadCuratedDecksInternal(autoPlay = autoPlay)
        }
    }

    private suspend fun loadCuratedDecksInternal(autoPlay: Boolean) {
        deckFlow.value = deckFlow.value.copy(isLoadingStream = true, streamError = null)
        val resolvedPairs = withContext(Dispatchers.IO) {
            coroutineScope {
                ContextChainCatalog.featuredPatterns.map { spec ->
                    async {
                        val chain = youtubeCatalogRepository.resolveContextChain(
                            rawPhrase = spec.phraseEn,
                            meaningTr = spec.meaningTr,
                            maxItems = ContextChainCatalog.BURST_SIZE,
                            strictSinglePerSource = true,
                        )
                        if (chain != null && chain.items.isNotEmpty()) spec to chain else null
                    }
                }.awaitAll().filterNotNull()
            }
        }

        if (resolvedPairs.isEmpty()) {
            deckFlow.value = deckFlow.value.copy(
                isLoadingStream = false,
                streamError = "Kalıp akışı yüklenemedi.",
            )
            return
        }

        resolvedBurstByKey.clear()
        val pickerOptions = ArrayList<PatternPickerOption>(resolvedPairs.size)
        for ((spec, chain) in resolvedPairs) {
            resolvedBurstByKey[chain.normalizedKey] = chain
            pickerOptions.add(
                PatternPickerOption(
                    id = spec.id,
                    normalizedKey = chain.normalizedKey,
                    phraseEn = spec.phraseEn,
                    meaningTr = spec.meaningTr,
                    clipCount = chain.items.size,
                ),
            )
        }
        _pickerUiState.value = _pickerUiState.value.copy(options = pickerOptions)

        val decks = buildPatternDecks(
            chains = resolvedPairs.map { it.second },
            orderMode = deckFlow.value.orderMode,
        )
        mainPatternDecks = decks
        streamLoaded = true

        if (deckFlow.value.isCustomFocusStream && deckFlow.value.patternDecks.isNotEmpty()) {
            deckFlow.value = deckFlow.value.copy(isLoadingStream = false)
            return
        }

        val startPattern = lastMainPatternIndex.coerceIn(0, decks.lastIndex)
        val startClip = lastMainClipIndex.coerceIn(0, (decks[startPattern].clips.size - 1).coerceAtLeast(0))
        val updatedClipMap = deckFlow.value.clipIndexByDeckKey + (decks[startPattern].deckKey to startClip)
        deckFlow.value = deckFlow.value.copy(
            isLoadingStream = false,
            streamError = null,
            patternDecks = decks,
            activePatternIndex = startPattern,
            activeClipIndex = startClip,
            clipIndexByDeckKey = updatedClipMap,
            isCustomFocusStream = false,
            customFocusPhrase = null,
            streamRevision = deckFlow.value.streamRevision + 1,
            verticalScrollTarget = startPattern,
            horizontalScrollTargetPattern = startPattern,
            horizontalScrollTargetClip = startClip,
        )
        prepareActivePosition(decks, startPattern, startClip, autoPlay = autoPlay)
    }

    /**
     * Called when the user vertically swipes the outer Reels [VerticalPager] to [patternIndex].
     * Automatically resumes the remembered horizontal Story clip for that pattern without triggering
     * any feedback scroll loop.
     */
    fun onUserSettledPattern(patternIndex: Int, autoPlay: Boolean = true) {
        val deck = deckFlow.value
        val decks = deck.patternDecks
        if (decks.isEmpty()) return
        val safePattern = patternIndex.coerceIn(0, decks.lastIndex)
        val targetDeck = decks[safePattern]
        val rememberedClip = (deck.clipIndexByDeckKey[targetDeck.deckKey] ?: 0)
            .coerceIn(0, (targetDeck.clips.size - 1).coerceAtLeast(0))

        if (safePattern == deck.activePatternIndex &&
            rememberedClip == deck.activeClipIndex &&
            youTubePlayer.state.value.phase == PlaybackPhase.PLAYING
        ) {
            return
        }
        commitPosition(
            patternIndex = safePattern,
            clipIndex = rememberedClip,
            triggerVerticalScroll = false,
            triggerHorizontalScroll = false,
            autoPlay = autoPlay,
        )
    }

    /**
     * Called when the user horizontally swipes the inner Story [HorizontalPager] inside the active pattern.
     */
    fun onUserSettledClip(patternIndex: Int, clipIndex: Int, autoPlay: Boolean = true) {
        val deck = deckFlow.value
        val decks = deck.patternDecks
        if (decks.isEmpty()) return
        val safePattern = patternIndex.coerceIn(0, decks.lastIndex)
        val targetDeck = decks[safePattern]
        val safeClip = clipIndex.coerceIn(0, (targetDeck.clips.size - 1).coerceAtLeast(0))

        // Always remember per-pattern Story position even if settled slightly during transition
        if (safePattern != deck.activePatternIndex) {
            val updatedMap = deck.clipIndexByDeckKey + (targetDeck.deckKey to safeClip)
            deckFlow.value = deck.copy(clipIndexByDeckKey = updatedMap)
            return
        }
        if (safeClip == deck.activeClipIndex &&
            youTubePlayer.state.value.phase == PlaybackPhase.PLAYING
        ) {
            return
        }
        commitPosition(
            patternIndex = safePattern,
            clipIndex = safeClip,
            triggerVerticalScroll = false,
            triggerHorizontalScroll = false,
            autoPlay = autoPlay,
        )
    }

    /**
     * Instagram Story right-edge tap (or auto-advance): moves to the next video of the SAME pattern.
     * If already on the last video (`5/5`), seamlessly transitions vertically to the NEXT pattern (`1/5`)!
     */
    fun stepNextStoryClip(autoPlay: Boolean = true) {
        val deck = deckFlow.value
        val decks = deck.patternDecks
        if (decks.isEmpty()) return
        val currentDeck = decks.getOrNull(deck.activePatternIndex) ?: return

        if (deck.activeClipIndex + 1 < currentDeck.clips.size) {
            commitPosition(
                patternIndex = deck.activePatternIndex,
                clipIndex = deck.activeClipIndex + 1,
                triggerVerticalScroll = false,
                triggerHorizontalScroll = true,
                autoPlay = autoPlay,
            )
        } else if (decks.size > 1) {
            val nextPattern = (deck.activePatternIndex + 1) % decks.size
            commitPosition(
                patternIndex = nextPattern,
                clipIndex = 0,
                triggerVerticalScroll = true,
                triggerHorizontalScroll = true,
                autoPlay = autoPlay,
            )
        } else {
            // Single-pattern custom focus: wrap to first video cleanly
            commitPosition(
                patternIndex = deck.activePatternIndex,
                clipIndex = 0,
                triggerVerticalScroll = false,
                triggerHorizontalScroll = true,
                autoPlay = autoPlay,
            )
        }
    }

    /**
     * Instagram Story left-edge tap: moves to the previous video of the SAME pattern.
     * If on clip `1/5` and > 1.8s into playback, replays `1/5`; if near start of `1/5` and
     * there is a previous pattern, steps up cleanly to the previous pattern!
     */
    fun stepPreviousStoryClip(autoPlay: Boolean = true) {
        val deck = deckFlow.value
        val decks = deck.patternDecks
        if (decks.isEmpty()) return
        val currentItem = decks.getOrNull(deck.activePatternIndex)?.clips?.getOrNull(deck.activeClipIndex)

        if (deck.activeClipIndex > 0) {
            commitPosition(
                patternIndex = deck.activePatternIndex,
                clipIndex = deck.activeClipIndex - 1,
                triggerVerticalScroll = false,
                triggerHorizontalScroll = true,
                autoPlay = autoPlay,
            )
            return
        }

        val elapsedMs = currentItem?.let {
            (youTubePlayer.state.value.positionMs - (it.targetStartSeconds * 1_000L)).coerceAtLeast(0L)
        } ?: 0L
        if (elapsedMs > 1_800L || deck.activePatternIndex == 0) {
            replayCurrentClip()
        } else {
            val prevPattern = (deck.activePatternIndex - 1).coerceAtLeast(0)
            val prevDeck = decks[prevPattern]
            val targetClip = (deck.clipIndexByDeckKey[prevDeck.deckKey] ?: 0)
                .coerceIn(0, (prevDeck.clips.size - 1).coerceAtLeast(0))
            commitPosition(
                patternIndex = prevPattern,
                clipIndex = targetClip,
                triggerVerticalScroll = true,
                triggerHorizontalScroll = true,
                autoPlay = autoPlay,
            )
        }
    }

    /**
     * Jumps directly to a specific segment (0..4) tapped on the top Story progress bar.
     */
    fun jumpToStorySegment(clipIndex: Int, autoPlay: Boolean = true) {
        val deck = deckFlow.value
        val currentDeck = deck.patternDecks.getOrNull(deck.activePatternIndex) ?: return
        val safeClip = clipIndex.coerceIn(0, (currentDeck.clips.size - 1).coerceAtLeast(0))
        if (safeClip == deck.activeClipIndex) {
            replayCurrentClip()
            return
        }
        commitPosition(
            patternIndex = deck.activePatternIndex,
            clipIndex = safeClip,
            triggerVerticalScroll = false,
            triggerHorizontalScroll = true,
            autoPlay = autoPlay,
        )
    }

    /**
     * Jumps vertically to the NEXT pattern (Reels action button or programmatic advance).
     */
    fun skipToNextPattern(autoPlay: Boolean = true) {
        val deck = deckFlow.value
        if (deck.isCustomFocusStream && mainPatternDecks.isNotEmpty()) {
            exitCustomFocusStream(autoPlay = autoPlay)
            return
        }
        val decks = deck.patternDecks
        if (decks.size <= 1) return
        val nextPattern = (deck.activePatternIndex + 1) % decks.size
        commitPosition(
            patternIndex = nextPattern,
            clipIndex = 0,
            triggerVerticalScroll = true,
            triggerHorizontalScroll = true,
            autoPlay = autoPlay,
        )
    }

    /**
     * Toggles between Sequential and Shuffled ordering (shuffling both pattern deck order
     * and the 5 diverse videos inside each deck while maintaining 100% unique sources/deck).
     */
    fun toggleOrderMode(autoPlay: Boolean = true) {
        val deck = deckFlow.value
        val nextMode = if (deck.orderMode == ReelOrderMode.SEQUENTIAL) {
            ReelOrderMode.SHUFFLED
        } else {
            ReelOrderMode.SEQUENTIAL
        }
        val chains = ContextChainCatalog.featuredPatterns.mapNotNull { spec ->
            resolvedBurstByKey[ContextChainCatalog.normalizePhrase(spec.phraseEn)]
        }
        if (chains.isEmpty()) {
            deckFlow.value = deck.copy(orderMode = nextMode)
            return
        }
        val rebuilt = buildPatternDecks(chains = chains, orderMode = nextMode)
        mainPatternDecks = rebuilt
        lastMainPatternIndex = 0
        lastMainClipIndex = 0
        setTemporarySpeedBoost(false)
        activeLookupFlow.value = null

        deckFlow.value = deck.copy(
            orderMode = nextMode,
            isCustomFocusStream = false,
            customFocusPhrase = null,
            patternDecks = rebuilt,
            activePatternIndex = 0,
            activeClipIndex = 0,
            clipIndexByDeckKey = mapOf(rebuilt.first().deckKey to 0),
            streamRevision = deck.streamRevision + 1,
            verticalScrollTarget = 0,
            horizontalScrollTargetPattern = 0,
            horizontalScrollTargetClip = 0,
        )
        prepareActivePosition(rebuilt, 0, 0, autoPlay = autoPlay)
    }

    /**
     * Jumps directly to a curated pattern OR resolves any custom searched / dictionary word
     * into a focused horizontal Story deck.
     */
    fun openPhraseChain(
        rawPhrase: String,
        meaningTr: String? = null,
        preferExcludeReferenceId: String? = null,
        autoPlay: Boolean = true,
    ) {
        val normalized = ContextChainCatalog.normalizePhrase(rawPhrase)
        if (normalized.length < 2) return

        openChainJob?.cancel()
        setTemporarySpeedBoost(false)
        activeLookupFlow.value = null

        val matchInMain = findPositionInMainDecks(normalized, preferExcludeReferenceId)
        if (matchInMain != null) {
            val (targetPattern, targetClip) = matchInMain
            val deck = deckFlow.value
            val needsRestore = deck.isCustomFocusStream
            lastMainPatternIndex = targetPattern
            lastMainClipIndex = targetClip
            val targetDeckKey = mainPatternDecks[targetPattern].deckKey
            deckFlow.value = deck.copy(
                isLoadingStream = false,
                streamError = null,
                isCustomFocusStream = false,
                customFocusPhrase = null,
                patternDecks = mainPatternDecks,
                activePatternIndex = targetPattern,
                activeClipIndex = targetClip,
                clipIndexByDeckKey = deck.clipIndexByDeckKey + (targetDeckKey to targetClip),
                streamRevision = if (needsRestore) deck.streamRevision + 1 else deck.streamRevision,
                verticalScrollNonce = if (!needsRestore) deck.verticalScrollNonce + 1 else deck.verticalScrollNonce,
                verticalScrollTarget = targetPattern,
                horizontalScrollNonce = if (!needsRestore) deck.horizontalScrollNonce + 1 else deck.horizontalScrollNonce,
                horizontalScrollTargetPattern = targetPattern,
                horizontalScrollTargetClip = targetClip,
            )
            prepareActivePosition(mainPatternDecks, targetPattern, targetClip, autoPlay = autoPlay)
            return
        }

        deckFlow.value = deckFlow.value.copy(isLoadingStream = true, streamError = null)
        openChainJob = viewModelScope.launch {
            if (!streamLoaded) {
                loadCuratedDecksInternal(autoPlay = false)
                val loadedMatch = findPositionInMainDecks(normalized, preferExcludeReferenceId)
                if (loadedMatch != null) {
                    val (targetPattern, targetClip) = loadedMatch
                    val deck = deckFlow.value
                    lastMainPatternIndex = targetPattern
                    lastMainClipIndex = targetClip
                    val targetDeckKey = mainPatternDecks[targetPattern].deckKey
                    deckFlow.value = deck.copy(
                        isLoadingStream = false,
                        streamError = null,
                        isCustomFocusStream = false,
                        customFocusPhrase = null,
                        patternDecks = mainPatternDecks,
                        activePatternIndex = targetPattern,
                        activeClipIndex = targetClip,
                        clipIndexByDeckKey = deck.clipIndexByDeckKey + (targetDeckKey to targetClip),
                        streamRevision = deck.streamRevision + 1,
                        verticalScrollTarget = targetPattern,
                        horizontalScrollTargetPattern = targetPattern,
                        horizontalScrollTargetClip = targetClip,
                    )
                    prepareActivePosition(mainPatternDecks, targetPattern, targetClip, autoPlay = autoPlay)
                    return@launch
                }
            }

            val resolved = youtubeCatalogRepository.resolveContextChain(
                rawPhrase = rawPhrase,
                meaningTr = meaningTr,
                maxItems = 8,
                strictSinglePerSource = false,
            )
            if (resolved == null || resolved.items.isEmpty()) {
                deckFlow.value = deckFlow.value.copy(
                    isLoadingStream = false,
                    streamError = if (mainPatternDecks.isEmpty()) "\"$rawPhrase\" için sahne bulunamadı." else null,
                )
                return@launch
            }

            val orderedItems = if (preferExcludeReferenceId != null) {
                val others = resolved.items.filter { it.clip.referenceId != preferExcludeReferenceId }
                val same = resolved.items.filter { it.clip.referenceId == preferExcludeReferenceId }
                others + same
            } else {
                resolved.items
            }
            val customDeck = PatternStoryDeck(
                deckKey = "custom_${resolved.normalizedKey}",
                patternKey = resolved.normalizedKey,
                displayPhrase = resolved.displayPhrase,
                meaningTr = resolved.meaningTr,
                clips = orderedItems,
                isCustomFocus = true,
            )
            val customDecks = listOf(customDeck)
            val deck = deckFlow.value
            deckFlow.value = deck.copy(
                isLoadingStream = false,
                streamError = null,
                patternDecks = customDecks,
                activePatternIndex = 0,
                activeClipIndex = 0,
                clipIndexByDeckKey = mapOf(customDeck.deckKey to 0),
                isCustomFocusStream = true,
                customFocusPhrase = resolved.displayPhrase,
                streamRevision = deck.streamRevision + 1,
                verticalScrollTarget = 0,
                horizontalScrollTargetPattern = 0,
                horizontalScrollTargetClip = 0,
            )
            prepareActivePosition(customDecks, 0, 0, autoPlay = autoPlay)
        }
    }

    /**
     * Returns from a custom search/dictionary Story deck back to the 13-pattern main Reels stream.
     */
    fun exitCustomFocusStream(autoPlay: Boolean = true) {
        if (!deckFlow.value.isCustomFocusStream) return
        if (mainPatternDecks.isEmpty()) {
            ensureReelsLoaded(autoPlay = autoPlay)
            return
        }
        val targetPattern = lastMainPatternIndex.coerceIn(0, mainPatternDecks.lastIndex)
        val targetDeck = mainPatternDecks[targetPattern]
        val targetClip = lastMainClipIndex.coerceIn(0, (targetDeck.clips.size - 1).coerceAtLeast(0))
        val deck = deckFlow.value
        setTemporarySpeedBoost(false)
        activeLookupFlow.value = null
        deckFlow.value = deck.copy(
            isLoadingStream = false,
            streamError = null,
            patternDecks = mainPatternDecks,
            activePatternIndex = targetPattern,
            activeClipIndex = targetClip,
            clipIndexByDeckKey = deck.clipIndexByDeckKey + (targetDeck.deckKey to targetClip),
            isCustomFocusStream = false,
            customFocusPhrase = null,
            streamRevision = deck.streamRevision + 1,
            verticalScrollTarget = targetPattern,
            horizontalScrollTargetPattern = targetPattern,
            horizontalScrollTargetClip = targetClip,
        )
        prepareActivePosition(mainPatternDecks, targetPattern, targetClip, autoPlay = autoPlay)
    }

    fun onSearchQueryChanged(rawQuery: String) {
        _pickerUiState.value = _pickerUiState.value.copy(searchQuery = rawQuery)
        searchJob?.cancel()
        val trimmed = rawQuery.trim()
        if (trimmed.length < 2) {
            _pickerUiState.value = _pickerUiState.value.copy(
                isSearching = false,
                searchHit = null,
                searchHasNoMatch = false,
            )
            return
        }
        searchJob = viewModelScope.launch {
            _pickerUiState.value = _pickerUiState.value.copy(isSearching = true, searchHasNoMatch = false)
            delay(140L)
            val resolved = youtubeCatalogRepository.resolveContextChain(
                rawPhrase = trimmed,
                maxItems = 8,
                strictSinglePerSource = false,
            )
            if (resolved != null && resolved.items.isNotEmpty()) {
                _pickerUiState.value = _pickerUiState.value.copy(
                    isSearching = false,
                    searchHit = PatternPickerOption(
                        id = "search_${resolved.normalizedKey}",
                        normalizedKey = resolved.normalizedKey,
                        phraseEn = resolved.displayPhrase,
                        meaningTr = resolved.meaningTr ?: "${resolved.items.size} sahne",
                        clipCount = resolved.items.size,
                    ),
                    searchHasNoMatch = false,
                )
            } else {
                _pickerUiState.value = _pickerUiState.value.copy(
                    isSearching = false,
                    searchHit = null,
                    searchHasNoMatch = true,
                )
            }
        }
    }

    fun clearSearchQuery() {
        onSearchQueryChanged("")
    }

    fun replayCurrentClip() {
        if (!networkStatusProvider.checkNow()) {
            youTubePlayer.reportOfflineBeforeLoad()
            return
        }
        youTubePlayer.replaySegmentStart()
    }

    fun retryActiveClip() {
        val deck = deckFlow.value
        if (deck.patternDecks.isEmpty()) {
            ensureReelsLoaded(autoPlay = true)
            return
        }
        prepareActivePosition(deck.patternDecks, deck.activePatternIndex, deck.activeClipIndex, autoPlay = true)
    }

    fun acquireWebView(context: android.content.Context): WebView =
        youTubePlayer.acquireRetainedWebView(context)

    fun parkWebView(webView: WebView) {
        youTubePlayer.parkRetainedWebView(webView)
    }

    fun attachWebView(webView: WebView) {
        youTubePlayer.attachWebView(webView)
    }

    fun detachWebView(webView: WebView) {
        youTubePlayer.detachWebView(webView)
    }

    fun togglePlayPause() {
        if (youTubePlayer.state.value.phase == PlaybackPhase.ENDED) {
            replayCurrentClip()
        } else {
            youTubePlayer.togglePlayPause()
        }
    }

    fun seekToCue(cue: SceneCue) {
        youTubePlayer.seekTo(cue.startMs)
        if (!youTubePlayer.state.value.isPlaying) {
            youTubePlayer.play()
        }
    }

    fun setSpeed(speed: Float) {
        speedBeforeBoost = null
        currentSpeed = speed.coerceIn(0.5f, 2.0f)
        youTubePlayer.setSpeed(currentSpeed)
    }

    fun setTemporarySpeedBoost(active: Boolean) {
        if (active) {
            if (speedBeforeBoost != null) return
            speedBeforeBoost = currentSpeed
            youTubePlayer.setSpeed(2.0f)
        } else {
            val previous = speedBeforeBoost ?: return
            speedBeforeBoost = null
            currentSpeed = previous
            youTubePlayer.setSpeed(previous)
        }
    }

    fun toggleMute() {
        youTubePlayer.toggleMute()
    }

    fun setSubtitleMode(mode: SubtitleMode) {
        deckFlow.value = deckFlow.value.copy(subtitleMode = mode)
    }

    fun toggleLoopSegment() {
        val current = deckFlow.value
        val nextLoop = !current.loopSegment
        deckFlow.value = current.copy(
            loopSegment = nextLoop,
            autoAdvance = if (nextLoop) false else current.autoAdvance,
        )
    }

    fun toggleAutoAdvance() {
        val current = deckFlow.value
        val nextAuto = !current.autoAdvance
        deckFlow.value = current.copy(
            autoAdvance = nextAuto,
            loopSegment = if (nextAuto) false else current.loopSegment,
        )
    }

    fun onWordTappedInCue(cue: SceneCue, wordIndex: Int, preferSingleWord: Boolean = false) {
        if (activeLookupFlow.value == null) {
            wasPlayingBeforeLookup = youTubePlayer.state.value.isPlaying
        }
        if (youTubePlayer.state.value.isPlaying) {
            youTubePlayer.pause()
        }
        viewModelScope.launch {
            val result = wordLookupService.lookupWordInCue(
                sentenceEn = cue.textEn,
                sentenceTr = cue.textTr,
                wordIndex = wordIndex,
                preferSingleWord = preferSingleWord,
            )
            activeLookupFlow.value = ActiveWordLookupState(
                cue = cue,
                tappedWordIndex = wordIndex,
                result = result,
            )
        }
    }

    fun inspectSingleWordInActiveLookup() {
        val current = activeLookupFlow.value ?: return
        onWordTappedInCue(current.cue, current.tappedWordIndex, preferSingleWord = true)
    }

    fun dismissWordLookup(resumeIfWasPlaying: Boolean = true) {
        val shouldResume = resumeIfWasPlaying && wasPlayingBeforeLookup && networkStatusProvider.checkNow()
        wasPlayingBeforeLookup = false
        activeLookupFlow.value = null
        if (shouldResume) {
            youTubePlayer.play()
        }
    }

    fun toggleSaveActiveLookup() {
        val current = activeLookupFlow.value ?: return
        val item = currentItemOrNull() ?: return
        viewModelScope.launch {
            val currentlySaved = savedLexiconRepository.savedKeys.first().contains(current.result.targetKey)
            savedLexiconRepository.toggleSaveLookupResult(
                result = current.result,
                sourceClipId = item.clip.linkedOfflineClipId,
                sourceClipTitle = item.clip.title,
                cue = current.cue,
                currentlySaved = currentlySaved,
            )
        }
    }

    fun onHostPaused() {
        setTemporarySpeedBoost(false)
        youTubePlayer.onHostPaused()
    }

    fun onHostResumed() {
        youTubePlayer.onHostResumed()
    }

    internal fun lastPreloadWindowForTest(): List<YouTubePreloadSpec> =
        youTubePlayer.lastPreloadWindowForTest()

    internal fun simulatePlayerReadyForTest() = youTubePlayer.onBridgeReady()
    internal fun simulatePlayerStateForTest(stateCode: Int) = youTubePlayer.onBridgeStateChanged(stateCode)

    private fun commitPosition(
        patternIndex: Int,
        clipIndex: Int,
        triggerVerticalScroll: Boolean,
        triggerHorizontalScroll: Boolean,
        autoPlay: Boolean,
    ) {
        val deck = deckFlow.value
        val decks = deck.patternDecks
        if (decks.isEmpty()) return
        val safePattern = patternIndex.coerceIn(0, decks.lastIndex)
        val targetDeck = decks[safePattern]
        val safeClip = clipIndex.coerceIn(0, (targetDeck.clips.size - 1).coerceAtLeast(0))

        setTemporarySpeedBoost(false)
        activeLookupFlow.value = null
        if (!deck.isCustomFocusStream) {
            lastMainPatternIndex = safePattern
            lastMainClipIndex = safeClip
        }

        val updatedMap = deck.clipIndexByDeckKey + (targetDeck.deckKey to safeClip)
        deckFlow.value = deck.copy(
            activePatternIndex = safePattern,
            activeClipIndex = safeClip,
            clipIndexByDeckKey = updatedMap,
            verticalScrollNonce = if (triggerVerticalScroll) deck.verticalScrollNonce + 1 else deck.verticalScrollNonce,
            verticalScrollTarget = if (triggerVerticalScroll) safePattern else deck.verticalScrollTarget,
            horizontalScrollNonce = if (triggerHorizontalScroll) deck.horizontalScrollNonce + 1 else deck.horizontalScrollNonce,
            horizontalScrollTargetPattern = if (triggerHorizontalScroll) safePattern else deck.horizontalScrollTargetPattern,
            horizontalScrollTargetClip = if (triggerHorizontalScroll) safeClip else deck.horizontalScrollTargetClip,
        )
        prepareActivePosition(decks, safePattern, safeClip, autoPlay = autoPlay)
    }

    private fun buildPatternDecks(
        chains: List<ResolvedContextChain>,
        orderMode: ReelOrderMode,
    ): List<PatternStoryDeck> {
        val orderedChains = if (orderMode == ReelOrderMode.SHUFFLED) {
            chains.shuffled(shuffleRandom)
        } else {
            chains
        }
        return orderedChains.map { chain ->
            val clips = if (orderMode == ReelOrderMode.SHUFFLED) {
                chain.items.shuffled(shuffleRandom)
            } else {
                chain.items
            }
            PatternStoryDeck(
                deckKey = "deck_${chain.normalizedKey}",
                patternKey = chain.normalizedKey,
                displayPhrase = chain.displayPhrase,
                meaningTr = chain.meaningTr,
                clips = clips,
                isCustomFocus = false,
            )
        }
    }

    private fun findPositionInMainDecks(
        normalizedPhrase: String,
        preferExcludeReferenceId: String?,
    ): Pair<Int, Int>? {
        val patternIdx = mainPatternDecks.indexOfFirst { it.patternKey == normalizedPhrase }
        if (patternIdx < 0) return null
        val deck = mainPatternDecks[patternIdx]
        val clipIdx = if (preferExcludeReferenceId != null) {
            deck.clips.indexOfFirst { it.clip.referenceId != preferExcludeReferenceId }.takeIf { it >= 0 } ?: 0
        } else {
            (deckFlow.value.clipIndexByDeckKey[deck.deckKey] ?: 0)
                .coerceIn(0, (deck.clips.size - 1).coerceAtLeast(0))
        }
        return patternIdx to clipIdx
    }

    private fun prepareActivePosition(
        decks: List<PatternStoryDeck>,
        patternIndex: Int,
        clipIndex: Int,
        autoPlay: Boolean,
    ) {
        val targetDeck = decks.getOrNull(patternIndex) ?: return
        val item = targetDeck.clips.getOrNull(clipIndex) ?: return
        val clip = item.clip
        timelineIndex = CueTimelineIndex(clip.licensedCues)
        timelineClipId = clip.referenceId
        lastActiveCues = emptyList()
        lastObservedPhase = PlaybackPhase.IDLE

        analyzeClipCues(clip)
        prewarm2DNeighbors(decks, patternIndex, clipIndex)
        push2DPreloadWindow(decks, patternIndex, clipIndex)

        if (!networkStatusProvider.checkNow()) {
            youTubePlayer.reportOfflineBeforeLoad()
            return
        }
        youTubePlayer.prepare(
            source = SceneMediaSource.YouTubeReference(
                clipId = targetDeck.clipKeyAt(clipIndex),
                videoId = clip.videoId,
                startSeconds = item.targetStartSeconds,
                endSeconds = clip.endSeconds,
                hasLicensedTranscript = clip.hasLicensedTranscript,
            ),
            initialSpeed = currentSpeed,
            autoPlay = autoPlay,
        )
    }

    /**
     * 2D Priority Preload Window:
     * Preloads BOTH horizontal Story neighbors (same pattern: `clip + 1`, `clip + 2`, `clip - 1`)
     * AND vertical Reels neighbors (next pattern `pattern + 1` clip 0, previous pattern `pattern - 1`
     * remembered clip, `pattern + 2` clip 0) so BOTH tapping right AND swiping down feel instant!
     */
    private fun push2DPreloadWindow(
        decks: List<PatternStoryDeck>,
        patternIndex: Int,
        clipIndex: Int,
    ) {
        val candidates = collect2DNeighborTargets(decks, patternIndex, clipIndex)
        val specs = ArrayList<YouTubePreloadSpec>(candidates.size)
        val seenKeys = HashSet<String>(candidates.size * 2)
        for ((pIdx, cIdx) in candidates) {
            val d = decks.getOrNull(pIdx) ?: continue
            val item = d.clips.getOrNull(cIdx) ?: continue
            val key = d.clipKeyAt(cIdx)
            if (seenKeys.add(key)) {
                specs.add(
                    YouTubePreloadSpec(
                        sceneKey = key,
                        videoId = item.clip.videoId,
                        startSeconds = item.targetStartSeconds,
                        endSeconds = item.clip.endSeconds,
                    ),
                )
            }
        }
        youTubePlayer.updatePreloadWindow(specs)
    }

    private fun collect2DNeighborTargets(
        decks: List<PatternStoryDeck>,
        patternIndex: Int,
        clipIndex: Int,
    ): List<Pair<Int, Int>> {
        val currentDeck = decks.getOrNull(patternIndex) ?: return emptyList()
        val result = ArrayList<Pair<Int, Int>>(10)
        val clipMap = deckFlow.value.clipIndexByDeckKey

        // 1) Immediate horizontal Story next (same pattern, clip + 1)
        if (clipIndex + 1 in currentDeck.clips.indices) {
            result.add(patternIndex to (clipIndex + 1))
        }
        // 2) Immediate vertical Reels next (next pattern, remembered/first clip)
        if (patternIndex + 1 in decks.indices) {
            val nextDeck = decks[patternIndex + 1]
            val nextClip = (clipMap[nextDeck.deckKey] ?: 0).coerceIn(0, (nextDeck.clips.size - 1).coerceAtLeast(0))
            result.add((patternIndex + 1) to nextClip)
        }
        // 3) Horizontal Story +2
        if (clipIndex + 2 in currentDeck.clips.indices) {
            result.add(patternIndex to (clipIndex + 2))
        }
        // 4) Horizontal Story -1
        if (clipIndex - 1 in currentDeck.clips.indices) {
            result.add(patternIndex to (clipIndex - 1))
        }
        // 5) Vertical Reels -1 (previous pattern)
        if (patternIndex - 1 in decks.indices) {
            val prevDeck = decks[patternIndex - 1]
            val prevClip = (clipMap[prevDeck.deckKey] ?: 0).coerceIn(0, (prevDeck.clips.size - 1).coerceAtLeast(0))
            result.add((patternIndex - 1) to prevClip)
        }
        // 6) Remaining Story clips in current pattern + Vertical Reels +2
        if (clipIndex + 3 in currentDeck.clips.indices) {
            result.add(patternIndex to (clipIndex + 3))
        }
        if (patternIndex + 2 in decks.indices) {
            result.add((patternIndex + 2) to 0)
        }
        if (clipIndex + 4 in currentDeck.clips.indices) {
            result.add(patternIndex to (clipIndex + 4))
        }
        if (clipIndex - 2 in currentDeck.clips.indices) {
            result.add(patternIndex to (clipIndex - 2))
        }
        return result
    }

    private fun prewarm2DNeighbors(
        decks: List<PatternStoryDeck>,
        patternIndex: Int,
        clipIndex: Int,
    ) {
        prewarmJob?.cancel()
        val neighbors = collect2DNeighborTargets(decks, patternIndex, clipIndex)
        prewarmJob = viewModelScope.launch(Dispatchers.IO) {
            val videoIds = ArrayList<String>(10)
            decks.getOrNull(patternIndex)?.clips?.getOrNull(clipIndex)?.clip?.videoId?.let { videoIds.add(it) }
            for ((pIdx, cIdx) in neighbors) {
                val vid = decks.getOrNull(pIdx)?.clips?.getOrNull(cIdx)?.clip?.videoId ?: continue
                if (vid !in videoIds) videoIds.add(vid)
            }
            if (videoIds.isNotEmpty()) {
                YouTubePosterCache.prefetch(videoIds, maxCount = 9)
            }
            withContext(Dispatchers.Default) {
                for ((pIdx, cIdx) in neighbors.take(5)) {
                    val clip = decks.getOrNull(pIdx)?.clips?.getOrNull(cIdx)?.clip ?: continue
                    if (analyzedSceneCache.containsKey(clip.referenceId)) continue
                    val analyzed = HashMap<String, AnalyzedSentence>(clip.licensedCues.size)
                    for (cue in clip.licensedCues) {
                        analyzed[cue.cueId] = wordLookupService.analyzeSentence(cue.textEn)
                    }
                    if (analyzedSceneCache.size >= 48) {
                        analyzedSceneCache.keys.firstOrNull()?.let { analyzedSceneCache.remove(it) }
                    }
                    analyzedSceneCache[clip.referenceId] = analyzed
                }
            }
        }
    }

    private fun analyzeClipCues(clip: com.example.core.model.YouTubeReferenceClip) {
        analysisJob?.cancel()
        val cached = analyzedSceneCache[clip.referenceId]
        if (cached != null) {
            analyzedByCueIdFlow.value = cached
            return
        }
        analyzedByCueIdFlow.value = emptyMap()
        analysisJob = viewModelScope.launch(Dispatchers.Default) {
            val analyzed = HashMap<String, AnalyzedSentence>(clip.licensedCues.size)
            for (cue in clip.licensedCues) {
                analyzed[cue.cueId] = wordLookupService.analyzeSentence(cue.textEn)
            }
            analyzedSceneCache[clip.referenceId] = analyzed
            if (currentItemOrNull()?.clip?.referenceId == clip.referenceId) {
                analyzedByCueIdFlow.value = analyzed
            }
        }
    }

    private fun observePlaybackCompletion() {
        viewModelScope.launch {
            youTubePlayer.state
                .map { it.phase }
                .distinctUntilChanged()
                .collect { phase ->
                    val prev = lastObservedPhase
                    lastObservedPhase = phase
                    if (phase == PlaybackPhase.ENDED && prev != PlaybackPhase.ENDED) {
                        handleClipEnded()
                    }
                }
        }
    }

    private fun handleClipEnded() {
        val deck = deckFlow.value
        if (deck.patternDecks.isEmpty()) return
        when {
            deck.loopSegment -> replayCurrentClip()
            deck.autoAdvance && activeLookupFlow.value == null -> stepNextStoryClip(autoPlay = true)
            else -> Unit
        }
    }

    private fun observeConnectivityLoss() {
        viewModelScope.launch {
            networkStatusProvider.isOnline.collect { online ->
                if (!online && deckFlow.value.patternDecks.isNotEmpty()) {
                    val phase = youTubePlayer.state.value.phase
                    if (phase == PlaybackPhase.PLAYING || phase == PlaybackPhase.BUFFERING || phase == PlaybackPhase.LOADING) {
                        youTubePlayer.reportConnectivityLost()
                    }
                }
            }
        }
    }

    private fun currentItemOrNull(): ContextChainClipItem? {
        val deck = deckFlow.value
        return deck.patternDecks
            .getOrNull(deck.activePatternIndex)
            ?.clips
            ?.getOrNull(deck.activeClipIndex)
    }

    override fun onCleared() {
        loadStreamJob?.cancel()
        openChainJob?.cancel()
        searchJob?.cancel()
        analysisJob?.cancel()
        prewarmJob?.cancel()
        youTubePlayer.release()
        super.onCleared()
    }

    companion object {
        fun factory(
            youtubeCatalogRepository: YouTubeCatalogRepository,
            networkStatusProvider: NetworkStatusProvider,
            preferencesRepository: UserPreferencesRepository,
            wordLookupService: WordLookupService,
            savedLexiconRepository: SavedLexiconRepository,
            onOpenExternalUrl: (String) -> Unit = {},
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ContextChainViewModel(
                    youtubeCatalogRepository = youtubeCatalogRepository,
                    networkStatusProvider = networkStatusProvider,
                    preferencesRepository = preferencesRepository,
                    wordLookupService = wordLookupService,
                    savedLexiconRepository = savedLexiconRepository,
                    youTubePlayer = YouTubeScenePlayer(onOpenExternalUrl = onOpenExternalUrl),
                ) as T
            }
        }
    }
}
