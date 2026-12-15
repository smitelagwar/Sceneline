package com.example.feature.youtube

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
import com.example.core.media.YouTubeScenePlayer
import com.example.core.model.AnalyzedSentence
import com.example.core.model.SceneCue
import com.example.core.model.SubtitleMode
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class YouTubeStudyUiState(
    val isLoading: Boolean = true,
    val reference: YouTubeReferenceClip? = null,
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
    val activeCues: List<SceneCue> = emptyList(),
    val analyzedByCueId: Map<String, AnalyzedSentence> = emptyMap(),
    val activeLookup: ActiveWordLookupState? = null,
    val savedLexiconKeys: Set<String> = emptySet(),
    val loadError: String? = null,
    val activeCueOrdinalOverride: Int? = null,
    val hasNextCueOverride: Boolean? = null,
) {
    val primaryDisplayCue: SceneCue?
        get() = activeCues.firstOrNull() ?: reference?.licensedCues?.firstOrNull()
    val segmentStartMs: Long
        get() = (reference?.startSeconds ?: 0) * 1_000L
    val segmentEndMs: Long
        get() = ((reference?.endSeconds ?: 0) * 1_000L).coerceAtLeast(segmentStartMs + 1_000L)
    val totalCueCount: Int
        get() = reference?.licensedCues?.size ?: 0
    val activeCueOrdinal: Int
        get() = activeCueOrdinalOverride ?: reference?.let {
            CueNavigationPolicy.activeCueOrdinalOneBased(
                cues = it.licensedCues,
                activeCues = activeCues,
                currentPositionMs = playerState.positionMs,
            )
        } ?: 0
    val hasPreviousCue: Boolean
        get() = reference != null
    val hasNextCue: Boolean
        get() = hasNextCueOverride ?: (reference?.let { ref ->
            if (ref.licensedCues.isNotEmpty()) {
                CueNavigationPolicy.nextCueTargetMs(ref.licensedCues, playerState.positionMs) != null
            } else {
                playerState.positionMs < (segmentEndMs - 1_500L)
            }
        } == true)
}

private data class StudyDisplayPrefs(
    val subtitleMode: SubtitleMode = SubtitleMode.EN_TR,
    val subtitleTextScale: SubtitleTextScale = SubtitleTextScale.MEDIUM,
    val subtitleBackdropStyle: SubtitleBackdropStyle = SubtitleBackdropStyle.CINEMA_DARK,
    val loopSegment: Boolean = false,
)

class YouTubeStudyViewModel(
    private val referenceId: String,
    private val youtubeCatalogRepository: YouTubeCatalogRepository,
    private val networkStatusProvider: NetworkStatusProvider,
    private val preferencesRepository: UserPreferencesRepository,
    private val wordLookupService: WordLookupService,
    private val savedLexiconRepository: SavedLexiconRepository,
    private val youTubePlayer: YouTubeScenePlayer = YouTubeScenePlayer(),
) : ViewModel() {

    private val isLoadingFlow = MutableStateFlow(true)
    private val referenceFlow = MutableStateFlow<YouTubeReferenceClip?>(null)
    private val loadErrorFlow = MutableStateFlow<String?>(null)
    private val displayPrefsFlow = MutableStateFlow(StudyDisplayPrefs())
    private val analyzedByCueIdFlow = MutableStateFlow<Map<String, AnalyzedSentence>>(emptyMap())
    private val activeLookupFlow = MutableStateFlow<ActiveWordLookupState?>(null)

    private var timelineIndex = CueTimelineIndex(emptyList())
    private var preparedReference: YouTubeReferenceClip? = null
    private var wasPlayingBeforeLookup = false
    private var speedBeforeBoost: Float? = null

    val uiState: StateFlow<YouTubeStudyUiState> = combine(
        isLoadingFlow,
        referenceFlow,
        networkStatusProvider.isOnline,
        youTubePlayer.state,
        youTubePlayer.telemetry,
        youTubePlayer.lastError,
        displayPrefsFlow,
        analyzedByCueIdFlow,
        activeLookupFlow,
        savedLexiconRepository.savedKeys,
        loadErrorFlow,
    ) { values ->
        val loading = values[0] as Boolean
        val ref = values[1] as YouTubeReferenceClip?
        val online = values[2] as Boolean
        val playerState = values[3] as PlayerState
        val telemetry = values[4] as YouTubeMediaTelemetry
        val ytError = values[5] as YouTubePlayerError?
        val displayPrefs = values[6] as StudyDisplayPrefs
        @Suppress("UNCHECKED_CAST")
        val analyzedMap = values[7] as Map<String, AnalyzedSentence>
        val lookup = values[8] as ActiveWordLookupState?
        @Suppress("UNCHECKED_CAST")
        val savedKeys = values[9] as Set<String>
        val loadErr = values[10] as String?

        val activeCues = if (ref?.hasLicensedTranscript == true) {
            timelineIndex.activeCuesAt(playerState.positionMs)
        } else {
            emptyList()
        }

        YouTubeStudyUiState(
            isLoading = loading,
            reference = ref,
            isOnline = online,
            playerState = playerState,
            playerError = ytError,
            capabilities = youTubePlayer.capabilities,
            subtitleMode = displayPrefs.subtitleMode,
            subtitleTextScale = displayPrefs.subtitleTextScale,
            subtitleBackdropStyle = displayPrefs.subtitleBackdropStyle,
            isMuted = telemetry.isMuted,
            activeQuality = telemetry.activeQuality,
            preferredQuality = telemetry.preferredQuality,
            availableQualities = telemetry.availableQualities,
            loopSegment = displayPrefs.loopSegment,
            activeCues = activeCues,
            analyzedByCueId = analyzedMap,
            activeLookup = lookup,
            savedLexiconKeys = savedKeys,
            loadError = loadErr,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = YouTubeStudyUiState(),
    )

    val chromeUiState: StateFlow<YouTubeStudyUiState> = uiState
        .map { full ->
            full.copy(
                playerState = full.playerState.copy(positionMs = 0L),
                activeCueOrdinalOverride = full.activeCueOrdinal,
                hasNextCueOverride = full.hasNextCue,
            )
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = YouTubeStudyUiState(),
        )

    val playbackPositionMs: StateFlow<Long> = youTubePlayer.state
        .map { it.positionMs }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0L,
        )

    init {
        loadAndPrepare()
        observeNetworkDrops()
        observeSegmentLoop()
    }

    val webViewEpoch: StateFlow<Int> get() = youTubePlayer.webViewEpoch

    fun attachWebView(webView: WebView) {
        youTubePlayer.attachWebView(webView)
    }

    fun detachWebView(webView: WebView) {
        youTubePlayer.detachWebView(webView)
    }

    fun loadAndPrepare() {
        viewModelScope.launch {
            isLoadingFlow.value = true
            loadErrorFlow.value = null
            val ref = runCatching { youtubeCatalogRepository.getReferenceById(referenceId) }.getOrNull()
            if (ref == null) {
                isLoadingFlow.value = false
                loadErrorFlow.value = "İstenen YouTube referansı katalogda bulunamadı ($referenceId)."
                return@launch
            }

            referenceFlow.value = ref
            preparedReference = ref
            timelineIndex = CueTimelineIndex(ref.licensedCues)
            YouTubePosterCache.prefetch(listOf(ref.videoId), maxCount = 1)

            if (ref.hasLicensedTranscript) {
                launch {
                    val map = buildMap {
                        for (cue in ref.licensedCues) {
                            put(cue.cueId, wordLookupService.analyzeSentence(cue.textEn))
                        }
                    }
                    analyzedByCueIdFlow.value = map
                }
            }

            val prefs = preferencesRepository.preferences.first()
            displayPrefsFlow.value = displayPrefsFlow.value.copy(subtitleMode = prefs.defaultSubtitleMode)
            val online = networkStatusProvider.checkNow()
            if (!online) {
                youTubePlayer.reportOfflineBeforeLoad()
            } else {
                prepareSource(ref, prefs.defaultSpeed)
            }
            isLoadingFlow.value = false
        }
    }

    fun retryLoad(forceAttempt: Boolean = true) {
        viewModelScope.launch {
            val ref = preparedReference ?: run {
                loadAndPrepare()
                return@launch
            }
            val online = networkStatusProvider.checkNow()
            if (!online && !forceAttempt) {
                youTubePlayer.reportOfflineBeforeLoad()
                return@launch
            }
            val prefs = preferencesRepository.preferences.first()
            prepareSource(ref, prefs.defaultSpeed)
        }
    }

    private fun prepareSource(ref: YouTubeReferenceClip, speed: Float) {
        youTubePlayer.prepare(
            source = SceneMediaSource.YouTubeReference(
                clipId = ref.referenceId,
                videoId = ref.videoId,
                startSeconds = ref.startSeconds,
                endSeconds = ref.endSeconds,
                hasLicensedTranscript = ref.hasLicensedTranscript,
            ),
            initialSpeed = speed,
            autoPlay = true,
        )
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

    private fun observeSegmentLoop() {
        viewModelScope.launch {
            var lastPhase = PlaybackPhase.IDLE
            youTubePlayer.state.collect { state ->
                if (lastPhase != PlaybackPhase.ENDED && state.phase == PlaybackPhase.ENDED) {
                    if (displayPrefsFlow.value.loopSegment) {
                        youTubePlayer.replaySegmentStart()
                    }
                }
                lastPhase = state.phase
            }
        }
    }

    fun togglePlayPause() {
        if (!networkStatusProvider.checkNow()) {
            youTubePlayer.reportOfflineBeforeLoad()
            return
        }
        if (youTubePlayer.state.value.phase == PlaybackPhase.ENDED) {
            youTubePlayer.replaySegmentStart()
        } else {
            youTubePlayer.togglePlayPause()
        }
    }

    fun seekToPositionMs(positionMs: Long) {
        val ref = referenceFlow.value ?: return
        val startMs = ref.startSeconds * 1_000L
        val endMs = (ref.endSeconds * 1_000L).coerceAtLeast(startMs + 1_000L)
        youTubePlayer.seekTo(positionMs.coerceIn(startMs, endMs))
    }

    fun jumpToPreviousCue() {
        val ref = referenceFlow.value ?: return
        val startMs = ref.startSeconds * 1_000L
        val targetMs = if (ref.licensedCues.isNotEmpty()) {
            CueNavigationPolicy.previousCueTargetMs(
                cues = ref.licensedCues,
                currentPositionMs = youTubePlayer.state.value.positionMs,
                segmentStartMs = startMs,
            )
        } else {
            (youTubePlayer.state.value.positionMs - 5_000L).coerceAtLeast(startMs)
        }
        youTubePlayer.seekTo(targetMs)
        youTubePlayer.play()
    }

    fun jumpToNextCue(): Boolean {
        val ref = referenceFlow.value ?: return false
        val targetMs = if (ref.licensedCues.isNotEmpty()) {
            CueNavigationPolicy.nextCueTargetMs(
                cues = ref.licensedCues,
                currentPositionMs = youTubePlayer.state.value.positionMs,
            ) ?: return false
        } else {
            val startMs = ref.startSeconds * 1_000L
            val endMs = (ref.endSeconds * 1_000L).coerceAtLeast(startMs + 1_000L)
            val currentMs = youTubePlayer.state.value.positionMs.coerceIn(startMs, endMs)
            if (currentMs >= endMs - 1_500L) return false
            (currentMs + 5_000L).coerceAtMost(endMs - 500L)
        }
        youTubePlayer.seekTo(targetMs)
        youTubePlayer.play()
        return true
    }

    fun replaySegmentStart() {
        if (!networkStatusProvider.checkNow()) {
            youTubePlayer.reportOfflineBeforeLoad()
            return
        }
        youTubePlayer.replaySegmentStart()
    }

    fun seekToCue(cue: SceneCue) {
        wasPlayingBeforeLookup = false
        activeLookupFlow.value = null
        if (!networkStatusProvider.checkNow()) {
            youTubePlayer.reportOfflineBeforeLoad()
            return
        }
        val targetMs = referenceFlow.value?.let { ref ->
            val startMs = ref.startSeconds * 1_000L
            val endMs = (ref.endSeconds * 1_000L).coerceAtLeast(startMs + 1_000L)
            cue.startMs.coerceIn(startMs, endMs)
        } ?: cue.startMs.coerceAtLeast(0L)
        youTubePlayer.seekTo(targetMs)
        youTubePlayer.play()
    }

    fun setSpeed(speed: Float) {
        speedBeforeBoost = null
        youTubePlayer.setSpeed(speed.coerceIn(0.5f, 1.5f))
    }

    fun setTemporarySpeedBoost(active: Boolean) {
        if (active) {
            if (speedBeforeBoost == null) {
                speedBeforeBoost = youTubePlayer.state.value.playbackSpeed
            }
            youTubePlayer.setSpeed(1.5f)
        } else {
            val restore = speedBeforeBoost ?: return
            speedBeforeBoost = null
            youTubePlayer.setSpeed(restore.coerceIn(0.5f, 1.5f))
        }
    }

    fun toggleMute() {
        youTubePlayer.toggleMute()
    }

    fun setPreferredQuality(qualityToken: String) {
        youTubePlayer.setPreferredQuality(qualityToken)
    }

    fun setSubtitleMode(mode: SubtitleMode) {
        displayPrefsFlow.value = displayPrefsFlow.value.copy(subtitleMode = mode)
    }

    fun setSubtitleTextScale(scale: SubtitleTextScale) {
        displayPrefsFlow.value = displayPrefsFlow.value.copy(subtitleTextScale = scale)
    }

    fun setSubtitleBackdropStyle(style: SubtitleBackdropStyle) {
        displayPrefsFlow.value = displayPrefsFlow.value.copy(subtitleBackdropStyle = style)
    }

    fun toggleLoopSegment() {
        displayPrefsFlow.value = displayPrefsFlow.value.copy(loopSegment = !displayPrefsFlow.value.loopSegment)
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

    fun onFocusVocabTapped(vocab: YouTubeFocusVocab) {
        if (activeLookupFlow.value == null) {
            wasPlayingBeforeLookup = youTubePlayer.state.value.isPlaying
        }
        if (youTubePlayer.state.value.isPlaying) {
            youTubePlayer.pause()
        }
        val ref = referenceFlow.value ?: return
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
                timingSource = com.example.core.model.TimingSource.MANUAL,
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
        val ref = referenceFlow.value ?: return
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
     * Mandatory lifecycle hook: guarantees ZERO hidden background YouTube playback when leaving screen.
     */
    fun onHostPaused() {
        youTubePlayer.onHostPaused()
    }

    /**
     * Restores WebView rendering & JS timer scheduling when returning to foreground (no auto-play).
     */
    fun onHostResumed() {
        youTubePlayer.onHostResumed()
    }

    /**
     * Exposes player bridge hooks for Robolectric unit tests verifying error/state handling.
     */
    internal fun simulatePlayerErrorForTest(errorCode: Int) {
        youTubePlayer.onBridgeError(errorCode)
    }

    internal fun simulatePlayerReadyForTest() {
        youTubePlayer.onBridgeReady()
    }

    internal fun simulatePlayerStateForTest(stateCode: Int) {
        youTubePlayer.onBridgeStateChanged(stateCode)
    }

    override fun onCleared() {
        youTubePlayer.release()
        super.onCleared()
    }

    companion object {
        fun factory(
            referenceId: String,
            youtubeCatalogRepository: YouTubeCatalogRepository,
            networkStatusProvider: NetworkStatusProvider,
            preferencesRepository: UserPreferencesRepository,
            wordLookupService: WordLookupService,
            savedLexiconRepository: SavedLexiconRepository,
            onOpenExternalUrl: (String) -> Unit,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return YouTubeStudyViewModel(
                    referenceId = referenceId,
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
