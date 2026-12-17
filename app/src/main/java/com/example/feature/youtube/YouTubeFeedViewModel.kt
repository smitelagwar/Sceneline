package com.example.feature.youtube

import android.webkit.WebView
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.db.CatalogQueueRow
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
import com.example.core.model.TimingSource
import com.example.core.model.YouTubeFocusVocab
import com.example.core.model.YouTubeReferenceClip
import com.example.core.network.NetworkStatusProvider
import com.example.core.network.YouTubePosterCache
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.YouTubeCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.domain.lexicon.WordLookupService
import com.example.domain.timing.CueTimelineIndex
import com.example.domain.youtube.YouTubePlayerError
import com.example.feature.player.ActiveWordLookupState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Active 3-second cancelable "Up Next" countdown triggered automatically after a scene ends.
 */
@Immutable
data class UpNextCountdownState(
    val forSceneId: String,
    val nextSceneId: String,
    val nextSceneTitle: String,
    val nextSceneMetadata: String,
    val totalMs: Long = YouTubeFeedViewModel.DEFAULT_UP_NEXT_COUNTDOWN_MS,
    val remainingMs: Long = YouTubeFeedViewModel.DEFAULT_UP_NEXT_COUNTDOWN_MS,
) {
    val remainingSecondsCeil: Int
        get() = ((remainingMs + 999L) / 1_000L).toInt().coerceAtLeast(1)

    val progressFraction: Float
        get() = if (totalMs <= 0L) 0f else (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * Separate paginated state for the Queue bottom sheet so typing or scrolling pages
 * never forces recomposition of the YouTube cinema viewport or subtitle pane.
 */
@Immutable
data class QueuePageUiState(
    val items: List<CatalogQueueRow> = emptyList(),
    val totalMatchingCount: Int = 0,
    val searchQuery: String = "",
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
)

@Immutable
data class YouTubeFeedUiState(
    val isLoading: Boolean = true,
    val totalSceneCount: Int = 0,
    val filteredSceneCount: Int = 0,
    val cefrCounts: Map<String, Int> = emptyMap(),
    val selectedCefr: String? = null,
    val availableCefrLevels: List<String> = emptyList(),
    val activeIndex: Int = 0,
    val currentScene: YouTubeReferenceClip? = null,
    val isOnline: Boolean = true,
    val playerState: PlayerState = PlayerState(),
    val playerError: YouTubePlayerError? = null,
    val capabilities: PlayerCapabilities = YouTubeScenePlayer.defaultCapabilities(false),
    val subtitleMode: SubtitleMode = SubtitleMode.EN_TR,
    val subtitleTextScale: SubtitleTextScale = SubtitleTextScale.MEDIUM,
    val subtitleBackdropStyle: SubtitleBackdropStyle = SubtitleBackdropStyle.CINEMA_DARK,
    val isMuted: Boolean = false,
    val activeQuality: String = "auto",
    val preferredQuality: String = "auto",
    val availableQualities: List<String> = emptyList(),
    val loopSegment: Boolean = false,
    val autoAdvance: Boolean = true,
    val upNextCountdown: UpNextCountdownState? = null,
    val activeCues: List<SceneCue> = emptyList(),
    val analyzedByCueId: Map<String, AnalyzedSentence> = emptyMap(),
    val activeLookup: ActiveWordLookupState? = null,
    val savedLexiconKeys: Set<String> = emptySet(),
    val loadError: String? = null,
    val sceneTransitionNonce: Int = 0,
    val sceneTransitionDirection: Int = 0,
    val activeCueOrdinalOverride: Int? = null,
    val hasNextCueOverride: Boolean? = null,
    val hasUpNextCountdownOverride: Boolean? = null,
) {
    val hasPrevious: Boolean get() = activeIndex > 0
    val hasNext: Boolean get() = activeIndex < (filteredSceneCount - 1)
    val canRandom: Boolean get() = filteredSceneCount > 1

    val hasActiveUpNextCountdown: Boolean
        get() = hasUpNextCountdownOverride ?: (upNextCountdown != null)

    val primaryDisplayCue: SceneCue?
        get() = activeCues.firstOrNull() ?: currentScene?.licensedCues?.firstOrNull()
    val isShowingLiveActiveCue: Boolean get() = activeCues.isNotEmpty()

    val segmentStartMs: Long
        get() = (currentScene?.startSeconds ?: 0) * 1_000L

    val segmentEndMs: Long
        get() = ((currentScene?.endSeconds ?: 0) * 1_000L).coerceAtLeast(segmentStartMs + 1_000L)

    val segmentDurationMs: Long
        get() = (segmentEndMs - segmentStartMs).coerceAtLeast(1_000L)

    val relativePositionMs: Long
        get() = CueNavigationPolicy.relativeClipPositionMs(
            absolutePositionMs = playerState.positionMs,
            segmentStartMs = segmentStartMs,
            segmentEndMs = segmentEndMs,
        )

    val totalCueCount: Int
        get() = currentScene?.licensedCues?.size ?: 0

    val activeCueOrdinal: Int
        get() = activeCueOrdinalOverride ?: currentScene?.let {
            CueNavigationPolicy.activeCueOrdinalOneBased(
                cues = it.licensedCues,
                activeCues = activeCues,
                currentPositionMs = playerState.positionMs,
            )
        } ?: 0

    val hasPreviousCue: Boolean
        get() = currentScene != null

    val hasNextCue: Boolean
        get() = hasNextCueOverride ?: (currentScene?.let { scene ->
            if (scene.licensedCues.isNotEmpty()) {
                CueNavigationPolicy.nextCueTargetMs(scene.licensedCues, playerState.positionMs) != null
            } else {
                playerState.positionMs < (segmentEndMs - 1_500L)
            }
        } == true)
}

/**
 * Constant-RAM deck state holding ONLY UI-visible deck metadata + the active scene.
 * The `±5` hydrated neighbor map is kept outside [deckFlow] so background window slides
 * NEVER trigger a redundant second screen recomposition after Next/Prev/Random taps.
 */
private data class FeedDeckState(
    val totalSceneCount: Int = 0,
    val filteredSceneCount: Int = 0,
    val cefrCounts: Map<String, Int> = emptyMap(),
    val availableCefrLevels: List<String> = emptyList(),
    val selectedCefr: String? = null,
    val activeIndex: Int = 0,
    val currentScene: YouTubeReferenceClip? = null,
    val subtitleMode: SubtitleMode = SubtitleMode.EN_TR,
    val subtitleTextScale: SubtitleTextScale = SubtitleTextScale.MEDIUM,
    val subtitleBackdropStyle: SubtitleBackdropStyle = SubtitleBackdropStyle.CINEMA_DARK,
    val loopSegment: Boolean = false,
    val autoAdvance: Boolean = true,
    val sceneTransitionNonce: Int = 0,
    val sceneTransitionDirection: Int = 0,
)

/**
 * ViewModel for the opening sequential Online YouTube Scene Feed ("Sahne Akışı").
 *
 * Backed by the indexed local Room SQLite catalog ([YouTubeCatalogRepository]) so RAM stays
 * strictly bounded (`±5` hydrated scenes + bounded 64-item random ring + 40-row paginated queue)
 * even when scaling to 10,000–100,000+ scenes.
 */
class YouTubeFeedViewModel(
    private val youtubeCatalogRepository: YouTubeCatalogRepository,
    private val networkStatusProvider: NetworkStatusProvider,
    private val preferencesRepository: UserPreferencesRepository,
    private val wordLookupService: WordLookupService,
    private val savedLexiconRepository: SavedLexiconRepository,
    private val youTubePlayer: YouTubeScenePlayer = YouTubeScenePlayer(),
    initialAutoPlayAllowed: Boolean = true,
    private val upNextCountdownMs: Long = DEFAULT_UP_NEXT_COUNTDOWN_MS,
    private val upNextTickMs: Long = DEFAULT_UP_NEXT_TICK_MS,
) : ViewModel() {

    private val isLoadingFlow = MutableStateFlow(true)
    private val loadErrorFlow = MutableStateFlow<String?>(null)
    private val deckFlow = MutableStateFlow(FeedDeckState())
    private val analyzedByCueIdFlow = MutableStateFlow<Map<String, AnalyzedSentence>>(emptyMap())
    private val activeLookupFlow = MutableStateFlow<ActiveWordLookupState?>(null)
    private val upNextCountdownFlow = MutableStateFlow<UpNextCountdownState?>(null)
    private val _queueUiState = MutableStateFlow(QueuePageUiState())
    val queueUiState: StateFlow<QueuePageUiState> = _queueUiState.asStateFlow()

    private var timelineIndex = CueTimelineIndex(emptyList())
    private var timelineClipId: String? = null
    private var currentSpeed: Float = 1.0f
    private var speedBeforeBoost: Float? = null
    private var analysisJob: Job? = null
    private var prewarmJob: Job? = null
    private var navigationJob: Job? = null
    private var windowRefreshJob: Job? = null
    private var queueQueryJob: Job? = null
    private var queueLoadMoreJob: Job? = null
    private var upNextCountdownJob: Job? = null
    private val analyzedSceneCache = java.util.concurrent.ConcurrentHashMap<String, Map<String, AnalyzedSentence>>()
    private var wasPlayingBeforeLookup = false
    private var lastObservedPhase: PlaybackPhase = PlaybackPhase.IDLE
    private var autoPlayGateOpen: Boolean = initialAutoPlayAllowed
    private var pendingDeferredAutoPlay: Boolean = false
    private var initialAdjacentPrewarmed: Boolean = false

    // Bounded ±5 neighbor window kept out of deckFlow so background SQLite slides never recompose UI
    @Volatile
    private var windowScenesByOffset: Map<Int, YouTubeReferenceClip> = emptyMap()

    // Bounded random ring buffer (max 64 IDs) — constant memory even at 100,000+ scenes
    private val recentRandomIds = ArrayDeque<String>(MAX_RECENT_RANDOM_HISTORY + 1)
    private var upcomingRandomTarget: Pair<Int, YouTubeReferenceClip>? = null
    private var randomFilterKey: String? = null
    private val rng = kotlin.random.Random(System.nanoTime())

    private var lastActiveCues: List<SceneCue> = emptyList()

    val uiState: StateFlow<YouTubeFeedUiState> = combine(
        isLoadingFlow,
        deckFlow,
        networkStatusProvider.isOnline,
        youTubePlayer.state,
        youTubePlayer.telemetry,
        youTubePlayer.lastError,
        analyzedByCueIdFlow,
        activeLookupFlow,
        savedLexiconRepository.savedKeys,
        loadErrorFlow,
        upNextCountdownFlow,
    ) { values ->
        val loading = values[0] as Boolean
        val deck = values[1] as FeedDeckState
        val online = values[2] as Boolean
        val playerState = values[3] as PlayerState
        val telemetry = values[4] as YouTubeMediaTelemetry
        val ytError = values[5] as YouTubePlayerError?
        @Suppress("UNCHECKED_CAST")
        val analyzedMap = values[6] as Map<String, AnalyzedSentence>
        val lookup = values[7] as ActiveWordLookupState?
        @Suppress("UNCHECKED_CAST")
        val savedKeys = values[8] as Set<String>
        val loadErr = values[9] as String?
        val upNext = values[10] as UpNextCountdownState?

        val safeIndex = if (deck.filteredSceneCount <= 0) 0 else deck.activeIndex.coerceIn(0, deck.filteredSceneCount - 1)
        val current = deck.currentScene
        val rawActiveCues = if (current != null && current.hasLicensedTranscript && timelineClipId == current.referenceId) {
            timelineIndex.activeCuesAt(playerState.positionMs)
        } else {
            emptyList()
        }
        val activeCues = if (sameCueIds(lastActiveCues, rawActiveCues)) {
            lastActiveCues
        } else {
            lastActiveCues = rawActiveCues
            rawActiveCues
        }

        YouTubeFeedUiState(
            isLoading = loading,
            totalSceneCount = deck.totalSceneCount,
            filteredSceneCount = deck.filteredSceneCount,
            cefrCounts = deck.cefrCounts,
            selectedCefr = deck.selectedCefr,
            availableCefrLevels = deck.availableCefrLevels,
            activeIndex = safeIndex,
            currentScene = current,
            isOnline = online,
            playerState = playerState,
            playerError = ytError,
            capabilities = youTubePlayer.capabilities,
            subtitleMode = deck.subtitleMode,
            subtitleTextScale = deck.subtitleTextScale,
            subtitleBackdropStyle = deck.subtitleBackdropStyle,
            isMuted = telemetry.isMuted,
            activeQuality = telemetry.activeQuality,
            preferredQuality = telemetry.preferredQuality,
            availableQualities = telemetry.availableQualities,
            loopSegment = deck.loopSegment,
            autoAdvance = deck.autoAdvance,
            upNextCountdown = upNext?.takeIf { it.forSceneId == current?.referenceId },
            activeCues = activeCues,
            analyzedByCueId = analyzedMap,
            activeLookup = lookup,
            savedLexiconKeys = savedKeys,
            loadError = loadErr,
            sceneTransitionNonce = deck.sceneTransitionNonce,
            sceneTransitionDirection = deck.sceneTransitionDirection,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = YouTubeFeedUiState(),
    )

    /**
     * Recomposition-isolated screen state for Jetpack Compose: strips 10 Hz [PlayerState.positionMs]
     * and 20 Hz [UpNextCountdownState] churn while preserving exact cue boundary & countdown flags.
     * Eliminates 95%+ of Main-Thread recompositions during active video playback.
     */
    val chromeUiState: StateFlow<YouTubeFeedUiState> = uiState
        .map { full ->
            full.copy(
                playerState = full.playerState.copy(positionMs = 0L),
                upNextCountdown = null,
                activeCueOrdinalOverride = full.activeCueOrdinal,
                hasNextCueOverride = full.hasNextCue,
                hasUpNextCountdownOverride = full.upNextCountdown != null,
            )
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = YouTubeFeedUiState(),
        )

    /**
     * High-frequency playback clock consumed ONLY inside GPU Canvas scrubber & 1 Hz HUD timecode.
     */
    val playbackPositionMs: StateFlow<Long> = youTubePlayer.state
        .map { it.positionMs }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0L,
        )

    /**
     * Isolated 3-second "Up Next" countdown stream consumed ONLY inside the compact countdown card.
     */
    val upNextCountdownState: StateFlow<UpNextCountdownState?> = combine(
        upNextCountdownFlow,
        deckFlow.map { it.currentScene?.referenceId }.distinctUntilChanged(),
    ) { countdown, activeId ->
        countdown?.takeIf { it.forSceneId == activeId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
    )

    init {
        loadFeed()
        observeNetworkQuality()
        observeNetworkDrops()
        observeSegmentCompletion()
    }

    val webViewEpoch: StateFlow<Int> get() = youTubePlayer.webViewEpoch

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

    fun loadFeed() {
        navigationJob?.cancel()
        windowRefreshJob?.cancel()
        navigationJob = viewModelScope.launch {
            isLoadingFlow.value = true
            loadErrorFlow.value = null

            val summary = runCatching { youtubeCatalogRepository.getDeckSummary() }.getOrNull()
            if (summary == null || summary.totalCount <= 0) {
                isLoadingFlow.value = false
                loadErrorFlow.value = "Çevrimiçi YouTube sahne kataloğu yüklenemedi."
                return@launch
            }

            val window = runCatching {
                youtubeCatalogRepository.getSceneWindow(
                    cefr = null,
                    centerOffset = 0,
                    radius = PRELOAD_WINDOW_RADIUS,
                )
            }.getOrNull()
            val firstScene = window?.activeScene
            if (window == null || firstScene == null) {
                isLoadingFlow.value = false
                loadErrorFlow.value = "Çevrimiçi YouTube sahne kataloğu yüklenemedi."
                return@launch
            }

            val prefs = preferencesRepository.preferences.first()
            currentSpeed = prefs.defaultSpeed

            resetRandomHistory(filterKey = null, currentId = firstScene.referenceId)
            upcomingRandomTarget = youtubeCatalogRepository.pickRandomScene(
                cefr = null,
                excludeIds = recentRandomIds.toSet(),
                currentId = firstScene.referenceId,
                rng = rng,
            )

            windowScenesByOffset = window.scenesByOffset
            deckFlow.value = deckFlow.value.copy(
                totalSceneCount = summary.totalCount,
                filteredSceneCount = window.totalCount,
                cefrCounts = summary.cefrCounts,
                availableCefrLevels = summary.orderedCefrLevels,
                selectedCefr = null,
                activeIndex = window.centerOffset,
                currentScene = firstScene,
                subtitleMode = prefs.defaultSubtitleMode,
            )

            // Prefetch active scene + neighbor HD posters immediately so frame 0 has zero black box
            prefetchPostersForWindow(firstScene, window.scenesByOffset, window.centerOffset)

            val shouldAutoPlayNow = autoPlayGateOpen
            pendingDeferredAutoPlay = !shouldAutoPlayNow
            initialAdjacentPrewarmed = false
            activateScene(firstScene, autoPlay = shouldAutoPlayNow)
            pushVideoPreloadWindow(
                windowScenesByOffset = window.scenesByOffset,
                activeIndex = window.centerOffset,
            )
            isLoadingFlow.value = false
        }
    }

    /**
     * Unlocks initial feed playback once the one-shot cinematic launch veil starts dissolving,
     * preventing audio bleed during the brand intro while ensuring immediate autoplay on reveal.
     */
    fun releaseAutoPlayGate() {
        if (autoPlayGateOpen) return
        autoPlayGateOpen = true
        if (pendingDeferredAutoPlay) {
            youTubePlayer.enablePendingAutoPlay()
            val phase = youTubePlayer.state.value.phase
            if (phase == PlaybackPhase.READY) {
                pendingDeferredAutoPlay = false
                youTubePlayer.play()
            } else if (phase == PlaybackPhase.PLAYING || phase == PlaybackPhase.BUFFERING) {
                pendingDeferredAutoPlay = false
            }
        }
    }

    /**
     * Enters the Scene Feed explicitly from Home ("Anasayfa"), releasing the cold-start auto-play
     * block and opening either a specific scene, a CEFR level filter, a random scene, or resuming
     * the active feed scene immediately.
     */
    fun openFromHome(
        referenceId: String? = null,
        cefrFilter: String? = null,
        startRandom: Boolean = false,
    ) {
        autoPlayGateOpen = true
        pendingDeferredAutoPlay = false
        youTubePlayer.enablePendingAutoPlay()

        when {
            !referenceId.isNullOrBlank() -> {
                selectSceneById(referenceId = referenceId, autoPlay = true)
            }

            !cefrFilter.isNullOrBlank() -> {
                val normalized = cefrFilter.trim().uppercase()
                val current = deckFlow.value
                if (current.selectedCefr == normalized && current.currentScene != null) {
                    activateScene(current.currentScene, autoPlay = true)
                } else {
                    selectCefrFilter(normalized)
                }
            }

            startRandom -> {
                val current = deckFlow.value
                if (current.filteredSceneCount > 1) {
                    randomScene(autoPlay = true)
                } else {
                    navigationJob?.cancel()
                    navigationJob = viewModelScope.launch {
                        val picked = youtubeCatalogRepository.pickRandomScene(
                            cefr = null,
                            excludeIds = emptySet(),
                            currentId = null,
                            rng = rng,
                        )
                        if (picked != null) {
                            selectSceneById(picked.second.referenceId, autoPlay = true)
                        } else {
                            loadFeed()
                        }
                    }
                }
            }

            else -> {
                val current = deckFlow.value.currentScene
                if (current != null) {
                    val phase = youTubePlayer.state.value.phase
                    if (phase == PlaybackPhase.READY) {
                        youTubePlayer.play()
                    } else if (phase != PlaybackPhase.PLAYING && phase != PlaybackPhase.BUFFERING) {
                        activateScene(current, autoPlay = true)
                    }
                } else if (!isLoadingFlow.value) {
                    loadFeed()
                }
            }
        }
    }

    fun selectCefrFilter(cefr: String?) {
        val normalizedCefr = cefr?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val currentDeck = deckFlow.value
        val previousSceneId = currentDeck.currentScene?.referenceId

        navigationJob?.cancel()
        windowRefreshJob?.cancel()
        navigationJob = viewModelScope.launch {
            val targetOffset = if (previousSceneId != null) {
                youtubeCatalogRepository.getOffsetForReference(previousSceneId, normalizedCefr) ?: 0
            } else {
                0
            }
            val window = youtubeCatalogRepository.getSceneWindow(
                cefr = normalizedCefr,
                centerOffset = targetOffset,
                radius = PRELOAD_WINDOW_RADIUS,
            )
            val targetScene = window.activeScene ?: return@launch
            val changedScene = targetScene.referenceId != previousSceneId

            resetRandomHistory(filterKey = normalizedCefr, currentId = targetScene.referenceId)
            upcomingRandomTarget = youtubeCatalogRepository.pickRandomScene(
                cefr = normalizedCefr,
                excludeIds = recentRandomIds.toSet(),
                currentId = targetScene.referenceId,
                rng = rng,
            )

            windowScenesByOffset = window.scenesByOffset
            val latest = deckFlow.value
            deckFlow.value = latest.copy(
                filteredSceneCount = window.totalCount,
                selectedCefr = normalizedCefr,
                activeIndex = window.centerOffset,
                currentScene = targetScene,
                sceneTransitionNonce = if (changedScene) latest.sceneTransitionNonce + 1 else latest.sceneTransitionNonce,
                sceneTransitionDirection = if (changedScene) 0 else latest.sceneTransitionDirection,
            )
            if (changedScene) {
                activeLookupFlow.value = null
                activateScene(targetScene, autoPlay = true)
            } else if (autoPlayGateOpen &&
                youTubePlayer.state.value.phase != PlaybackPhase.PLAYING &&
                youTubePlayer.state.value.phase != PlaybackPhase.BUFFERING
            ) {
                activateScene(targetScene, autoPlay = true)
            }
            prefetchPostersForWindow(targetScene, window.scenesByOffset, window.centerOffset)
            prewarmAdjacentScenes(
                windowScenesByOffset = window.scenesByOffset,
                activeIndex = window.centerOffset,
            )
        }
    }

    /**
     * Jumps to a non-repeating random scene within the active filter, using the pre-fetched
     * [upcomingRandomTarget] so the jump is instantaneous and the YouTube deck already has it pre-buffered.
     */
    fun randomScene(autoPlay: Boolean = true) {
        val currentDeck = deckFlow.value
        if (currentDeck.filteredSceneCount <= 1) return

        val cefr = currentDeck.selectedCefr
        val currentId = currentDeck.currentScene?.referenceId
        val prewarmed = upcomingRandomTarget?.takeIf { (_, clip) ->
            randomFilterKey == cefr && clip.referenceId != currentId
        }

        if (prewarmed != null) {
            val (targetOffset, targetClip) = prewarmed
            val direction = if (targetOffset >= currentDeck.activeIndex) 1 else -1
            upcomingRandomTarget = null
            recordRandomVisit(targetClip.referenceId)

            activeLookupFlow.value = null
            wasPlayingBeforeLookup = false
            windowScenesByOffset = LinkedHashMap(windowScenesByOffset).apply {
                put(targetOffset, targetClip)
            }
            deckFlow.value = currentDeck.copy(
                activeIndex = targetOffset,
                currentScene = targetClip,
                sceneTransitionNonce = currentDeck.sceneTransitionNonce + 1,
                sceneTransitionDirection = direction,
            )
            activateScene(targetClip, autoPlay = autoPlay)
            slideWindowAndRefreshRandom(cefr = cefr, centerOffset = targetOffset, activeId = targetClip.referenceId)
            return
        }

        navigationJob?.cancel()
        navigationJob = viewModelScope.launch {
            val picked = youtubeCatalogRepository.pickRandomScene(
                cefr = cefr,
                excludeIds = recentRandomIds.toSet(),
                currentId = currentId,
                rng = rng,
            ) ?: return@launch
            val (targetOffset, targetClip) = picked
            recordRandomVisit(targetClip.referenceId)

            val window = youtubeCatalogRepository.getSceneWindow(
                cefr = cefr,
                centerOffset = targetOffset,
                radius = PRELOAD_WINDOW_RADIUS,
            )
            upcomingRandomTarget = youtubeCatalogRepository.pickRandomScene(
                cefr = cefr,
                excludeIds = recentRandomIds.toSet(),
                currentId = targetClip.referenceId,
                rng = rng,
            )
            val latest = deckFlow.value
            val direction = if (targetOffset >= latest.activeIndex) 1 else -1
            activeLookupFlow.value = null
            wasPlayingBeforeLookup = false
            windowScenesByOffset = window.scenesByOffset
            deckFlow.value = latest.copy(
                filteredSceneCount = window.totalCount,
                activeIndex = window.centerOffset,
                currentScene = targetClip,
                sceneTransitionNonce = latest.sceneTransitionNonce + 1,
                sceneTransitionDirection = direction,
            )
            activateScene(targetClip, autoPlay = autoPlay)
            prefetchPostersForWindow(targetClip, window.scenesByOffset, window.centerOffset)
            prewarmAdjacentScenes(
                windowScenesByOffset = window.scenesByOffset,
                activeIndex = window.centerOffset,
            )
        }
    }

    internal fun peekUpcomingRandomSceneIdForTest(): String? = upcomingRandomTarget?.second?.referenceId

    internal fun windowSizeForTest(): Int = windowScenesByOffset.size

    fun nextScene(autoPlay: Boolean = true) {
        val currentDeck = deckFlow.value
        val nextIndex = currentDeck.activeIndex + 1
        if (nextIndex >= currentDeck.filteredSceneCount) return

        val cachedNext = windowScenesByOffset[nextIndex]
        if (cachedNext != null) {
            activeLookupFlow.value = null
            wasPlayingBeforeLookup = false
            deckFlow.value = currentDeck.copy(
                activeIndex = nextIndex,
                currentScene = cachedNext,
                sceneTransitionNonce = currentDeck.sceneTransitionNonce + 1,
                sceneTransitionDirection = 1,
            )
            activateScene(cachedNext, autoPlay = autoPlay)
            slideWindowAround(cefr = currentDeck.selectedCefr, centerOffset = nextIndex, activeId = cachedNext.referenceId)
        } else {
            jumpToOffsetAsync(
                cefr = currentDeck.selectedCefr,
                targetOffset = nextIndex,
                direction = 1,
                autoPlay = autoPlay,
            )
        }
    }

    fun previousScene(autoPlay: Boolean = true) {
        val currentDeck = deckFlow.value
        val prevIndex = currentDeck.activeIndex - 1
        if (prevIndex < 0) return

        val cachedPrev = windowScenesByOffset[prevIndex]
        if (cachedPrev != null) {
            activeLookupFlow.value = null
            wasPlayingBeforeLookup = false
            deckFlow.value = currentDeck.copy(
                activeIndex = prevIndex,
                currentScene = cachedPrev,
                sceneTransitionNonce = currentDeck.sceneTransitionNonce + 1,
                sceneTransitionDirection = -1,
            )
            activateScene(cachedPrev, autoPlay = autoPlay)
            slideWindowAround(cefr = currentDeck.selectedCefr, centerOffset = prevIndex, activeId = cachedPrev.referenceId)
        } else {
            jumpToOffsetAsync(
                cefr = currentDeck.selectedCefr,
                targetOffset = prevIndex,
                direction = -1,
                autoPlay = autoPlay,
            )
        }
    }

    fun selectSceneById(referenceId: String, autoPlay: Boolean = true) {
        val currentDeck = deckFlow.value
        navigationJob?.cancel()
        windowRefreshJob?.cancel()
        navigationJob = viewModelScope.launch {
            val activeCefr = currentDeck.selectedCefr
            val offsetInCurrentFilter = youtubeCatalogRepository.getOffsetForReference(referenceId, activeCefr)
            val resolvedCefr: String?
            val resolvedOffset: Int
            if (offsetInCurrentFilter != null) {
                resolvedCefr = activeCefr
                resolvedOffset = offsetInCurrentFilter
            } else {
                val offsetInAll = youtubeCatalogRepository.getOffsetForReference(referenceId, null) ?: return@launch
                resolvedCefr = null
                resolvedOffset = offsetInAll
            }

            val window = youtubeCatalogRepository.getSceneWindow(
                cefr = resolvedCefr,
                centerOffset = resolvedOffset,
                radius = PRELOAD_WINDOW_RADIUS,
            )
            val targetClip = window.activeScene ?: return@launch
            val filterChanged = resolvedCefr != activeCefr
            if (filterChanged) {
                resetRandomHistory(filterKey = resolvedCefr, currentId = targetClip.referenceId)
            }
            if (filterChanged || upcomingRandomTarget?.second?.referenceId == targetClip.referenceId || upcomingRandomTarget == null) {
                upcomingRandomTarget = youtubeCatalogRepository.pickRandomScene(
                    cefr = resolvedCefr,
                    excludeIds = recentRandomIds.toSet(),
                    currentId = targetClip.referenceId,
                    rng = rng,
                )
            }

            val latest = deckFlow.value
            val dir = when {
                filterChanged -> 0
                resolvedOffset > latest.activeIndex -> 1
                resolvedOffset < latest.activeIndex -> -1
                else -> 0
            }
            activeLookupFlow.value = null
            wasPlayingBeforeLookup = false
            windowScenesByOffset = window.scenesByOffset
            deckFlow.value = latest.copy(
                filteredSceneCount = window.totalCount,
                selectedCefr = resolvedCefr,
                activeIndex = window.centerOffset,
                currentScene = targetClip,
                sceneTransitionNonce = latest.sceneTransitionNonce + 1,
                sceneTransitionDirection = dir,
            )
            activateScene(targetClip, autoPlay = autoPlay)
            prefetchPostersForWindow(targetClip, window.scenesByOffset, window.centerOffset)
            prewarmAdjacentScenes(
                windowScenesByOffset = window.scenesByOffset,
                activeIndex = window.centerOffset,
            )
        }
    }

    // --- Paginated Room Queue Sheet API (40 rows per page + SQLite FTS4 Search) ---

    fun openQueueSheet() {
        loadQueuePageZero(query = _queueUiState.value.searchQuery, debounceMs = 0L)
    }

    fun onQueueSearchQueryChanged(query: String) {
        _queueUiState.value = _queueUiState.value.copy(
            searchQuery = query,
            isLoadingInitial = true,
            isLoadingMore = false,
        )
        val debounce = if (query.isBlank()) 0L else QUEUE_SEARCH_DEBOUNCE_MS
        loadQueuePageZero(query = query, debounceMs = debounce)
    }

    fun loadNextQueuePage() {
        val current = _queueUiState.value
        if (current.isLoadingInitial || current.isLoadingMore || !current.hasMore) return
        val cefr = deckFlow.value.selectedCefr
        val query = current.searchQuery
        val nextOffset = current.items.size

        queueLoadMoreJob?.cancel()
        queueLoadMoreJob = viewModelScope.launch {
            _queueUiState.value = _queueUiState.value.copy(isLoadingMore = true)
            val page = runCatching {
                youtubeCatalogRepository.getQueuePage(
                    cefr = cefr,
                    query = query,
                    limit = QUEUE_PAGE_SIZE,
                    offset = nextOffset,
                )
            }.getOrNull()

            if (page == null) {
                _queueUiState.value = _queueUiState.value.copy(isLoadingMore = false)
                return@launch
            }
            // Ignore stale page if query changed while loading
            val latest = _queueUiState.value
            if (latest.searchQuery != query) return@launch

            val existingIds = latest.items.mapTo(HashSet(latest.items.size)) { it.referenceId }
            val merged = ArrayList<CatalogQueueRow>(latest.items.size + page.items.size).apply {
                addAll(latest.items)
                for (row in page.items) {
                    if (existingIds.add(row.referenceId)) add(row)
                }
            }
            _queueUiState.value = latest.copy(
                items = merged,
                totalMatchingCount = page.totalMatchingCount,
                isLoadingMore = false,
                hasMore = page.hasMore,
            )
        }
    }

    fun closeQueueSheet() {
        queueQueryJob?.cancel()
        queueLoadMoreJob?.cancel()
        _queueUiState.value = QueuePageUiState()
    }

    private fun loadQueuePageZero(query: String, debounceMs: Long) {
        queueQueryJob?.cancel()
        queueLoadMoreJob?.cancel()
        val cefr = deckFlow.value.selectedCefr
        queueQueryJob = viewModelScope.launch(Dispatchers.Default) {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            _queueUiState.value = _queueUiState.value.copy(
                isLoadingInitial = true,
                isLoadingMore = false,
            )
            val page = runCatching {
                youtubeCatalogRepository.getQueuePage(
                    cefr = cefr,
                    query = query,
                    limit = QUEUE_PAGE_SIZE,
                    offset = 0,
                )
            }.getOrNull()

            if (page == null) {
                _queueUiState.value = _queueUiState.value.copy(
                    items = emptyList(),
                    totalMatchingCount = 0,
                    isLoadingInitial = false,
                    hasMore = false,
                )
                return@launch
            }
            if (_queueUiState.value.searchQuery != query) return@launch
            _queueUiState.value = QueuePageUiState(
                items = page.items,
                totalMatchingCount = page.totalMatchingCount,
                searchQuery = query,
                isLoadingInitial = false,
                isLoadingMore = false,
                hasMore = page.hasMore,
            )
        }
    }

    fun retryLoad(forceAttempt: Boolean = true) {
        val current = deckFlow.value.currentScene ?: run {
            loadFeed()
            return
        }
        val online = networkStatusProvider.checkNow()
        if (!online && !forceAttempt) {
            youTubePlayer.reportOfflineBeforeLoad()
            return
        }
        activateScene(current, autoPlay = true, forceAttempt = forceAttempt)
    }

    fun togglePlayPause() {
        cancelUpNextCountdown()
        pendingDeferredAutoPlay = false
        val phase = youTubePlayer.state.value.phase
        if (phase == PlaybackPhase.ENDED) {
            youTubePlayer.replaySegmentStart()
        } else {
            youTubePlayer.togglePlayPause()
        }
    }

    fun seekToPositionMs(positionMs: Long) {
        cancelUpNextCountdown()
        val scene = activeSceneOrNull() ?: return
        val startMs = scene.startSeconds * 1000L
        val endMs = (scene.endSeconds * 1000L).coerceAtLeast(startMs + 1000L)
        youTubePlayer.seekTo(positionMs.coerceIn(startMs, endMs))
    }

    fun seekByDeltaMs(deltaMs: Long) {
        cancelUpNextCountdown()
        val scene = activeSceneOrNull() ?: return
        val startMs = scene.startSeconds * 1000L
        val endMs = (scene.endSeconds * 1000L).coerceAtLeast(startMs + 1000L)
        val currentMs = youTubePlayer.state.value.positionMs.coerceIn(startMs, endMs)
        youTubePlayer.seekTo((currentMs + deltaMs).coerceIn(startMs, endMs))
    }

    fun replayCurrentScene() {
        cancelUpNextCountdown()
        youTubePlayer.replaySegmentStart()
    }

    fun seekToCue(cue: SceneCue) {
        cancelUpNextCountdown()
        pendingDeferredAutoPlay = false
        wasPlayingBeforeLookup = false
        activeLookupFlow.value = null
        val targetMs = activeSceneOrNull()?.let { scene ->
            val startMs = scene.startSeconds * 1_000L
            val endMs = (scene.endSeconds * 1_000L).coerceAtLeast(startMs + 1_000L)
            cue.startMs.coerceIn(startMs, endMs)
        } ?: cue.startMs.coerceAtLeast(0L)
        youTubePlayer.seekTo(targetMs)
        youTubePlayer.play()
    }

    /**
     * Jumps cleanly to the previous spoken sentence (or restarts the current sentence if >1.2s in).
     * For Hollywood reference scenes without open-license cues, steps back 5s within the clip.
     */
    fun jumpToPreviousCue() {
        cancelUpNextCountdown()
        val scene = activeSceneOrNull() ?: return
        val startMs = scene.startSeconds * 1_000L
        val targetMs = if (scene.licensedCues.isNotEmpty()) {
            CueNavigationPolicy.previousCueTargetMs(
                cues = scene.licensedCues,
                currentPositionMs = youTubePlayer.state.value.positionMs,
                segmentStartMs = startMs,
            )
        } else {
            (youTubePlayer.state.value.positionMs - 5_000L).coerceAtLeast(startMs)
        }
        youTubePlayer.seekTo(targetMs)
        youTubePlayer.play()
    }

    /**
     * Jumps cleanly to the next spoken sentence inside the active clip.
     * For Hollywood reference scenes without open-license cues, steps forward 5s within the clip.
     */
    fun jumpToNextCue(): Boolean {
        cancelUpNextCountdown()
        val scene = activeSceneOrNull() ?: return false
        val targetMs = if (scene.licensedCues.isNotEmpty()) {
            CueNavigationPolicy.nextCueTargetMs(
                cues = scene.licensedCues,
                currentPositionMs = youTubePlayer.state.value.positionMs,
            ) ?: return false
        } else {
            val startMs = scene.startSeconds * 1_000L
            val endMs = (scene.endSeconds * 1_000L).coerceAtLeast(startMs + 1_000L)
            val currentMs = youTubePlayer.state.value.positionMs.coerceIn(startMs, endMs)
            if (currentMs >= endMs - 1_500L) return false
            (currentMs + 5_000L).coerceAtMost(endMs - 500L)
        }
        youTubePlayer.seekTo(targetMs)
        youTubePlayer.play()
        return true
    }

    fun setSpeed(speed: Float) {
        speedBeforeBoost = null
        currentSpeed = speed.coerceIn(0.5f, 1.5f)
        youTubePlayer.setSpeed(currentSpeed)
    }

    /**
     * Temporarily boosts playback speed to 1.5x while the user holds the cinema viewport,
     * restoring the exact prior speed cleanly on release.
     */
    fun setTemporarySpeedBoost(active: Boolean) {
        if (active) {
            if (speedBeforeBoost == null) {
                speedBeforeBoost = currentSpeed
            }
            youTubePlayer.setSpeed(1.5f)
        } else {
            val restore = speedBeforeBoost ?: return
            speedBeforeBoost = null
            currentSpeed = restore
            youTubePlayer.setSpeed(restore)
        }
    }

    fun toggleMute() {
        youTubePlayer.toggleMute()
    }

    fun setPreferredQuality(qualityToken: String) {
        youTubePlayer.setPreferredQuality(qualityToken)
    }

    fun setSubtitleMode(mode: SubtitleMode) {
        deckFlow.value = deckFlow.value.copy(subtitleMode = mode)
    }

    fun setSubtitleTextScale(scale: SubtitleTextScale) {
        deckFlow.value = deckFlow.value.copy(subtitleTextScale = scale)
    }

    fun setSubtitleBackdropStyle(style: SubtitleBackdropStyle) {
        deckFlow.value = deckFlow.value.copy(subtitleBackdropStyle = style)
    }

    fun cycleSubtitleMode() {
        val current = deckFlow.value.subtitleMode
        val next = when (current) {
            SubtitleMode.EN_TR -> SubtitleMode.EN_ONLY
            SubtitleMode.EN_ONLY -> SubtitleMode.OFF
            SubtitleMode.OFF -> SubtitleMode.EN_TR
        }
        deckFlow.value = deckFlow.value.copy(subtitleMode = next)
    }

    fun toggleLoopSegment() {
        val current = deckFlow.value
        val nextLoop = !current.loopSegment
        if (nextLoop) {
            cancelUpNextCountdown()
        }
        deckFlow.value = current.copy(
            loopSegment = nextLoop,
            autoAdvance = if (nextLoop) false else current.autoAdvance,
        )
    }

    fun toggleAutoAdvance() {
        val current = deckFlow.value
        val nextAuto = !current.autoAdvance
        if (!nextAuto) {
            cancelUpNextCountdown()
        }
        deckFlow.value = current.copy(
            autoAdvance = nextAuto,
            loopSegment = if (nextAuto) false else current.loopSegment,
        )
    }

    /**
     * Cancels the active 3-second Up Next countdown so the user can stay on the finished scene,
     * inspect subtitles, look up words, or replay at their own pace.
     */
    fun cancelUpNextCountdown() {
        upNextCountdownJob?.cancel()
        upNextCountdownJob = null
        if (upNextCountdownFlow.value != null) {
            upNextCountdownFlow.value = null
        }
    }

    /**
     * Skips the remaining Up Next countdown and advances immediately to the next scene.
     */
    fun playUpNextNow() {
        cancelUpNextCountdown()
        nextScene(autoPlay = true)
    }

    fun onWordTappedInCue(cue: SceneCue, wordIndex: Int, preferSingleWord: Boolean = false) {
        cancelUpNextCountdown()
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

    fun onFocusVocabTapped(vocab: YouTubeFocusVocab) {
        cancelUpNextCountdown()
        if (activeLookupFlow.value == null) {
            wasPlayingBeforeLookup = youTubePlayer.state.value.isPlaying
        }
        if (youTubePlayer.state.value.isPlaying) {
            youTubePlayer.pause()
        }
        val ref = activeSceneOrNull() ?: return
        viewModelScope.launch {
            val syntheticCue = SceneCue(
                cueId = "${ref.referenceId}_vocab_${vocab.term}",
                clipId = ref.referenceId,
                ordinal = 0,
                startMs = ref.startSeconds * 1000L,
                endMs = ref.endSeconds * 1000L,
                textEn = vocab.contextSentenceEn,
                textTr = vocab.contextSentenceTr,
                speaker = null,
                timingSource = TimingSource.MANUAL,
                noteTr = vocab.noteTr,
            )
            val analyzed = wordLookupService.analyzeSentence(vocab.contextSentenceEn)
            val firstTermWord = vocab.term.trim().lowercase().split(" ").firstOrNull().orEmpty()
            val wordIndex = analyzed.tokens.indexOfFirst { token ->
                token.isWord && (
                    token.normalized == firstTermWord ||
                        token.normalized.startsWith(firstTermWord.take(4))
                    )
            }.takeIf { it >= 0 } ?: analyzed.tokens.firstOrNull { it.isWord }?.wordIndex ?: 0

            val result = wordLookupService.lookupWordInCue(
                sentenceEn = vocab.contextSentenceEn,
                sentenceTr = vocab.contextSentenceTr,
                wordIndex = wordIndex,
                preferSingleWord = false,
            )
            activeLookupFlow.value = ActiveWordLookupState(
                cue = syntheticCue,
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
        val ref = activeSceneOrNull() ?: return
        viewModelScope.launch {
            val currentlySaved = savedLexiconRepository.savedKeys.first().contains(current.result.targetKey)
            savedLexiconRepository.toggleSaveLookupResult(
                result = current.result,
                sourceClipId = ref.linkedOfflineClipId,
                sourceClipTitle = ref.title,
                cue = current.cue,
                currentlySaved = currentlySaved,
            )
        }
    }

    /**
     * Mandatory lifecycle hook: guarantees ZERO hidden background YouTube playback when leaving tab/app.
     */
    fun onHostPaused() {
        cancelUpNextCountdown()
        setTemporarySpeedBoost(false)
        youTubePlayer.onHostPaused()
    }

    /**
     * Restores WebView rendering & JS timer scheduling when returning to foreground (no auto-play).
     */
    fun onHostResumed() {
        youTubePlayer.onHostResumed()
    }

    internal fun simulatePlayerReadyForTest() {
        youTubePlayer.onBridgeReady()
    }

    internal fun simulatePlayerStateForTest(stateCode: Int) {
        youTubePlayer.onBridgeStateChanged(stateCode)
    }

    internal fun simulatePlayerTimeForTest(currentSeconds: Double, durationSeconds: Double) {
        youTubePlayer.onBridgeTimeUpdate(currentSeconds, durationSeconds)
    }

    internal fun simulatePlayerErrorForTest(errorCode: Int) {
        youTubePlayer.onBridgeError(errorCode)
    }

    internal fun simulatePlayerQualityForTest(activeQuality: String, availableCsv: String) {
        youTubePlayer.onBridgeQualityChanged(activeQuality, availableCsv)
    }

    internal fun simulatePlayerMuteForTest(muted: Boolean) {
        youTubePlayer.onBridgeMuteChanged(muted)
    }

    private fun jumpToOffsetAsync(
        cefr: String?,
        targetOffset: Int,
        direction: Int,
        autoPlay: Boolean,
    ) {
        navigationJob?.cancel()
        windowRefreshJob?.cancel()
        navigationJob = viewModelScope.launch {
            val window = youtubeCatalogRepository.getSceneWindow(
                cefr = cefr,
                centerOffset = targetOffset,
                radius = PRELOAD_WINDOW_RADIUS,
            )
            val targetClip = window.activeScene ?: return@launch
            if (upcomingRandomTarget?.second?.referenceId == targetClip.referenceId || upcomingRandomTarget == null) {
                upcomingRandomTarget = youtubeCatalogRepository.pickRandomScene(
                    cefr = cefr,
                    excludeIds = recentRandomIds.toSet(),
                    currentId = targetClip.referenceId,
                    rng = rng,
                )
            }
            activeLookupFlow.value = null
            wasPlayingBeforeLookup = false
            windowScenesByOffset = window.scenesByOffset
            val latest = deckFlow.value
            deckFlow.value = latest.copy(
                filteredSceneCount = window.totalCount,
                activeIndex = window.centerOffset,
                currentScene = targetClip,
                sceneTransitionNonce = latest.sceneTransitionNonce + 1,
                sceneTransitionDirection = direction,
            )
            activateScene(targetClip, autoPlay = autoPlay)
            prefetchPostersForWindow(targetClip, window.scenesByOffset, window.centerOffset)
            prewarmAdjacentScenes(
                windowScenesByOffset = window.scenesByOffset,
                activeIndex = window.centerOffset,
            )
        }
    }

    private fun slideWindowAround(cefr: String?, centerOffset: Int, activeId: String) {
        windowRefreshJob?.cancel()
        windowRefreshJob = viewModelScope.launch {
            val window = youtubeCatalogRepository.getSceneWindow(
                cefr = cefr,
                centerOffset = centerOffset,
                radius = PRELOAD_WINDOW_RADIUS,
            )
            if (upcomingRandomTarget?.second?.referenceId == activeId || upcomingRandomTarget == null) {
                upcomingRandomTarget = youtubeCatalogRepository.pickRandomScene(
                    cefr = cefr,
                    excludeIds = recentRandomIds.toSet(),
                    currentId = activeId,
                    rng = rng,
                )
            }
            val latest = deckFlow.value
            if (latest.selectedCefr == cefr && latest.activeIndex == centerOffset) {
                windowScenesByOffset = window.scenesByOffset
                if (latest.filteredSceneCount != window.totalCount) {
                    deckFlow.value = latest.copy(filteredSceneCount = window.totalCount)
                }
                prefetchPostersForWindow(latest.currentScene, window.scenesByOffset, centerOffset)
                prewarmAdjacentScenes(
                    windowScenesByOffset = window.scenesByOffset,
                    activeIndex = centerOffset,
                )
            }
        }
    }

    private fun slideWindowAndRefreshRandom(cefr: String?, centerOffset: Int, activeId: String) {
        windowRefreshJob?.cancel()
        windowRefreshJob = viewModelScope.launch {
            val window = youtubeCatalogRepository.getSceneWindow(
                cefr = cefr,
                centerOffset = centerOffset,
                radius = PRELOAD_WINDOW_RADIUS,
            )
            upcomingRandomTarget = youtubeCatalogRepository.pickRandomScene(
                cefr = cefr,
                excludeIds = recentRandomIds.toSet(),
                currentId = activeId,
                rng = rng,
            )
            val latest = deckFlow.value
            if (latest.selectedCefr == cefr && latest.activeIndex == centerOffset) {
                windowScenesByOffset = window.scenesByOffset
                if (latest.filteredSceneCount != window.totalCount) {
                    deckFlow.value = latest.copy(filteredSceneCount = window.totalCount)
                }
                prefetchPostersForWindow(latest.currentScene, window.scenesByOffset, centerOffset)
                prewarmAdjacentScenes(
                    windowScenesByOffset = window.scenesByOffset,
                    activeIndex = centerOffset,
                )
            }
        }
    }

    private fun resetRandomHistory(filterKey: String?, currentId: String?) {
        randomFilterKey = filterKey
        recentRandomIds.clear()
        upcomingRandomTarget = null
        if (currentId != null) {
            recordRandomVisit(currentId)
        }
    }

    private fun recordRandomVisit(referenceId: String) {
        recentRandomIds.addLast(referenceId)
        while (recentRandomIds.size > MAX_RECENT_RANDOM_HISTORY) {
            recentRandomIds.removeFirst()
        }
    }

    private fun activateScene(
        scene: YouTubeReferenceClip,
        autoPlay: Boolean,
        forceAttempt: Boolean = false,
    ) {
        cancelUpNextCountdown()
        speedBeforeBoost?.let { restore ->
            speedBeforeBoost = null
            currentSpeed = restore
        }
        if (autoPlay) {
            pendingDeferredAutoPlay = false
        }
        timelineClipId = scene.referenceId
        timelineIndex = CueTimelineIndex(scene.licensedCues)

        analysisJob?.cancel()
        if (scene.hasLicensedTranscript) {
            val cached = analyzedSceneCache[scene.referenceId]
            if (cached != null) {
                analyzedByCueIdFlow.value = cached
            } else {
                analyzedByCueIdFlow.value = emptyMap()
                analysisJob = viewModelScope.launch {
                    val map = analyzeSceneCues(scene)
                    cacheAnalyzedScene(scene.referenceId, map)
                    if (timelineClipId == scene.referenceId) {
                        analyzedByCueIdFlow.value = map
                    }
                }
            }
        } else {
            analyzedByCueIdFlow.value = emptyMap()
        }

        if (!forceAttempt && !networkStatusProvider.checkNow()) {
            youTubePlayer.reportOfflineBeforeLoad()
            return
        }

        youTubePlayer.prepare(
            source = SceneMediaSource.YouTubeReference(
                clipId = scene.referenceId,
                videoId = scene.videoId,
                startSeconds = scene.startSeconds,
                endSeconds = scene.endSeconds,
                hasLicensedTranscript = scene.hasLicensedTranscript,
            ),
            initialSpeed = currentSpeed,
            autoPlay = autoPlay,
        )
    }

    private fun collectPreloadWindow(
        windowScenesByOffset: Map<Int, YouTubeReferenceClip>,
        activeIndex: Int,
        radius: Int = PRELOAD_WINDOW_RADIUS,
    ): List<YouTubeReferenceClip> {
        if (windowScenesByOffset.isEmpty()) return emptyList()
        val activeId = windowScenesByOffset[activeIndex]?.referenceId
        val ordered = ArrayList<YouTubeReferenceClip>(radius * 2 + 1)
        val seenIds = HashSet<String>(radius * 2 + 2)
        if (activeId != null) seenIds.add(activeId)

        // Prioritize +1, -1, and upcomingRandomTarget in top slots so Next, Previous, AND Random are instant
        windowScenesByOffset[activeIndex + 1]?.let { if (seenIds.add(it.referenceId)) ordered.add(it) }
        windowScenesByOffset[activeIndex - 1]?.let { if (seenIds.add(it.referenceId)) ordered.add(it) }
        upcomingRandomTarget?.second?.let { clip ->
            if (seenIds.add(clip.referenceId)) ordered.add(clip)
        }
        for (distance in 2..radius) {
            windowScenesByOffset[activeIndex + distance]?.let { if (seenIds.add(it.referenceId)) ordered.add(it) }
            windowScenesByOffset[activeIndex - distance]?.let { if (seenIds.add(it.referenceId)) ordered.add(it) }
        }
        return ordered
    }

    private fun pushVideoPreloadWindow(
        windowScenesByOffset: Map<Int, YouTubeReferenceClip>,
        activeIndex: Int,
    ) {
        val specs = collectPreloadWindow(windowScenesByOffset, activeIndex).map { clip ->
            YouTubePreloadSpec(
                sceneKey = clip.referenceId,
                videoId = clip.videoId,
                startSeconds = clip.startSeconds,
                endSeconds = clip.endSeconds,
            )
        }
        youTubePlayer.updatePreloadWindow(specs)
    }

    private fun prefetchPostersForWindow(
        activeScene: YouTubeReferenceClip?,
        windowScenesByOffset: Map<Int, YouTubeReferenceClip>,
        activeIndex: Int,
    ) {
        val ids = LinkedHashSet<String>(8)
        activeScene?.videoId?.let(ids::add)
        for (clip in collectPreloadWindow(windowScenesByOffset, activeIndex, radius = 3)) {
            ids.add(clip.videoId)
            if (ids.size >= 6) break
        }
        YouTubePosterCache.prefetch(ids, maxCount = 6)
    }

    private fun prewarmAdjacentScenes(
        windowScenesByOffset: Map<Int, YouTubeReferenceClip>,
        activeIndex: Int,
    ) {
        pushVideoPreloadWindow(windowScenesByOffset = windowScenesByOffset, activeIndex = activeIndex)

        val targets = collectPreloadWindow(windowScenesByOffset, activeIndex)
            .filter { it.hasLicensedTranscript && !analyzedSceneCache.containsKey(it.referenceId) }
        if (targets.isEmpty()) return

        prewarmJob?.cancel()
        prewarmJob = viewModelScope.launch(Dispatchers.Default) {
            for (candidate in targets) {
                if (!analyzedSceneCache.containsKey(candidate.referenceId)) {
                    val analyzed = analyzeSceneCues(candidate)
                    cacheAnalyzedScene(candidate.referenceId, analyzed)
                }
            }
        }
    }

    private suspend fun analyzeSceneCues(
        scene: YouTubeReferenceClip,
    ): Map<String, AnalyzedSentence> = withContext(Dispatchers.Default) {
        buildMap {
            for (cue in scene.licensedCues) {
                put(cue.cueId, wordLookupService.analyzeSentence(cue.textEn))
            }
        }
    }

    private fun cacheAnalyzedScene(
        referenceId: String,
        analyzed: Map<String, AnalyzedSentence>,
    ) {
        if (analyzedSceneCache.size >= MAX_CACHED_ANALYZED_SCENES && !analyzedSceneCache.containsKey(referenceId)) {
            analyzedSceneCache.keys.firstOrNull()?.let { analyzedSceneCache.remove(it) }
        }
        analyzedSceneCache[referenceId] = analyzed
    }

    internal fun isSceneAnalysisCachedForTest(referenceId: String): Boolean =
        analyzedSceneCache.containsKey(referenceId)

    private fun observeNetworkQuality() {
        youTubePlayer.updateNetworkQuality(networkStatusProvider.currentNetworkQualityNow())
        viewModelScope.launch {
            networkStatusProvider.networkQuality
                .collect { tier ->
                    youTubePlayer.updateNetworkQuality(tier)
                }
        }
    }

    private fun observeNetworkDrops() {
        viewModelScope.launch {
            networkStatusProvider.isOnline
                .drop(1)
                .collect { online ->
                    if (!online) {
                        youTubePlayer.reportConnectivityLost()
                    } else {
                        val errKind = youTubePlayer.lastError.value?.kind
                        if (errKind == com.example.domain.youtube.YouTubeErrorKind.OFFLINE ||
                            errKind == com.example.domain.youtube.YouTubeErrorKind.CONNECTION_LOST
                        ) {
                            retryLoad(forceAttempt = false)
                        }
                    }
                }
        }
    }

    private fun observeSegmentCompletion() {
        viewModelScope.launch {
            youTubePlayer.state.collect { playerState ->
                val prev = lastObservedPhase
                lastObservedPhase = playerState.phase
                if (autoPlayGateOpen && pendingDeferredAutoPlay && playerState.phase == PlaybackPhase.READY) {
                    pendingDeferredAutoPlay = false
                    youTubePlayer.play()
                }
                if (!initialAdjacentPrewarmed &&
                    (playerState.phase == PlaybackPhase.READY || playerState.phase == PlaybackPhase.PLAYING)
                ) {
                    initialAdjacentPrewarmed = true
                    val deck = deckFlow.value
                    val snapshotWindow = windowScenesByOffset
                    if (snapshotWindow.isNotEmpty()) {
                        prewarmAdjacentScenes(
                            windowScenesByOffset = snapshotWindow,
                            activeIndex = deck.activeIndex,
                        )
                    }
                }
                if (prev != PlaybackPhase.ENDED && playerState.phase == PlaybackPhase.ENDED) {
                    val deck = deckFlow.value
                    when {
                        deck.loopSegment -> replayCurrentScene()
                        deck.autoAdvance -> {
                            val current = deck.currentScene
                            val next = windowScenesByOffset[deck.activeIndex + 1]
                            if (current != null && next != null && activeLookupFlow.value == null) {
                                startUpNextCountdown(current = current, next = next)
                            }
                        }
                    }
                } else if (playerState.phase == PlaybackPhase.PLAYING || playerState.phase == PlaybackPhase.BUFFERING) {
                    if (upNextCountdownFlow.value != null) {
                        cancelUpNextCountdown()
                    }
                }
            }
        }
    }

    private fun startUpNextCountdown(
        current: YouTubeReferenceClip,
        next: YouTubeReferenceClip,
    ) {
        cancelUpNextCountdown()
        val totalMs = upNextCountdownMs.coerceAtLeast(0L)
        if (totalMs == 0L) {
            nextScene(autoPlay = true)
            return
        }
        val nextMetadata = "${next.cefrEstimate} · ${next.segmentDurationSeconds} sn"
        upNextCountdownFlow.value = UpNextCountdownState(
            forSceneId = current.referenceId,
            nextSceneId = next.referenceId,
            nextSceneTitle = next.title,
            nextSceneMetadata = nextMetadata,
            totalMs = totalMs,
            remainingMs = totalMs,
        )
        val startedAtNs = System.nanoTime()
        upNextCountdownJob = viewModelScope.launch(Dispatchers.Default) {
            val tickMs = upNextTickMs.coerceIn(16L, 250L)
            while (isActive) {
                delay(tickMs)
                val elapsedMs = (System.nanoTime() - startedAtNs) / 1_000_000L
                val remaining = (totalMs - elapsedMs).coerceAtLeast(0L)
                if (activeSceneOrNull()?.referenceId != current.referenceId || !deckFlow.value.autoAdvance || deckFlow.value.loopSegment) {
                    upNextCountdownFlow.value = null
                    return@launch
                }
                if (remaining <= 0L) {
                    upNextCountdownFlow.value = null
                    nextScene(autoPlay = true)
                    return@launch
                }
                upNextCountdownFlow.value = UpNextCountdownState(
                    forSceneId = current.referenceId,
                    nextSceneId = next.referenceId,
                    nextSceneTitle = next.title,
                    nextSceneMetadata = nextMetadata,
                    totalMs = totalMs,
                    remainingMs = remaining,
                )
            }
        }
    }

    private fun activeSceneOrNull(): YouTubeReferenceClip? = deckFlow.value.currentScene

    private fun sameCueIds(first: List<SceneCue>, second: List<SceneCue>): Boolean {
        if (first === second) return true
        if (first.size != second.size) return false
        for (i in first.indices) {
            if (first[i].cueId != second[i].cueId) return false
        }
        return true
    }

    override fun onCleared() {
        cancelUpNextCountdown()
        analysisJob?.cancel()
        prewarmJob?.cancel()
        navigationJob?.cancel()
        windowRefreshJob?.cancel()
        queueQueryJob?.cancel()
        queueLoadMoreJob?.cancel()
        youTubePlayer.release()
        super.onCleared()
    }

    companion object {
        const val DEFAULT_UP_NEXT_COUNTDOWN_MS = 3_000L
        private const val DEFAULT_UP_NEXT_TICK_MS = 50L
        private const val PRELOAD_WINDOW_RADIUS = 5
        private const val MAX_CACHED_ANALYZED_SCENES = 48
        private const val MAX_RECENT_RANDOM_HISTORY = 64
        const val QUEUE_PAGE_SIZE = YouTubeCatalogRepository.DEFAULT_QUEUE_PAGE_SIZE
        private const val QUEUE_SEARCH_DEBOUNCE_MS = 120L

        fun factory(
            youtubeCatalogRepository: YouTubeCatalogRepository,
            networkStatusProvider: NetworkStatusProvider,
            preferencesRepository: UserPreferencesRepository,
            wordLookupService: WordLookupService,
            savedLexiconRepository: SavedLexiconRepository,
            onOpenExternalUrl: (String) -> Unit,
            initialAutoPlayAllowed: Boolean = true,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return YouTubeFeedViewModel(
                    youtubeCatalogRepository = youtubeCatalogRepository,
                    networkStatusProvider = networkStatusProvider,
                    preferencesRepository = preferencesRepository,
                    wordLookupService = wordLookupService,
                    savedLexiconRepository = savedLexiconRepository,
                    youTubePlayer = YouTubeScenePlayer(onOpenExternalUrl = onOpenExternalUrl),
                    initialAutoPlayAllowed = initialAutoPlayAllowed,
                ) as T
            }
        }
    }
}
