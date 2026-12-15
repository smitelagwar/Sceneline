package com.example.feature.player

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import com.example.core.media.CueLoopBounds
import com.example.core.media.Media3ScenePlayer
import com.example.core.media.PlaybackPhase
import com.example.core.media.PlayerCapabilities
import com.example.core.media.PlayerState
import com.example.core.media.SceneMediaSource
import com.example.core.media.ScenePlayer
import com.example.core.model.AnalyzedSentence
import com.example.core.model.SceneClip
import com.example.core.model.SceneCue
import com.example.core.model.SubtitleMode
import com.example.core.model.WordLookupResult
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.SavedLexiconRepository
import com.example.data.learning.StudyProgressRepository
import com.example.domain.lexicon.WordLookupService
import com.example.domain.timing.CueTimelineIndex
import com.example.feature.youtube.CueNavigationPolicy
import com.example.feature.youtube.SubtitleBackdropStyle
import com.example.feature.youtube.SubtitleTextScale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class ActiveWordLookupState(
    val cue: SceneCue,
    val tappedWordIndex: Int,
    val result: WordLookupResult,
)

@Immutable
data class PlayerScreenUiState(
    val isLoading: Boolean = true,
    val clip: SceneClip? = null,
    val playerState: PlayerState = PlayerState(),
    val activeCues: List<SceneCue> = emptyList(),
    val analyzedByCueId: Map<String, AnalyzedSentence> = emptyMap(),
    val activeLookup: ActiveWordLookupState? = null,
    val subtitleMode: SubtitleMode = SubtitleMode.EN_TR,
    val subtitleTextScale: SubtitleTextScale = SubtitleTextScale.MEDIUM,
    val subtitleBackdropStyle: SubtitleBackdropStyle = SubtitleBackdropStyle.CINEMA_DARK,
    val loopClip: Boolean = false,
    val savedCueIds: Set<String> = emptySet(),
    val savedLexiconKeys: Set<String> = emptySet(),
    val replayCount: Int = 0,
    val completed: Boolean = false,
    val loadError: String? = null,
    val capabilities: PlayerCapabilities = PlayerCapabilities(
        offlineCapable = true,
        exactClipLoop = true,
        wordTimingAvailable = false,
        supportedSpeeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f),
        externalTranscriptAvailable = true,
    ),
    val activeCueOrdinalOverride: Int? = null,
    val hasNextCueOverride: Boolean? = null,
) {
    val primaryActiveCue: SceneCue? get() = activeCues.lastOrNull()
    val primaryDisplayCue: SceneCue? get() = activeCues.lastOrNull() ?: clip?.cues?.firstOrNull()
    val activeWordOrdinal: Int?
        get() = primaryActiveCue?.let { CueTimelineIndex.activeWordOrdinalAt(it, playerState.positionMs) }
    val isCueLoopActive: Boolean get() = playerState.loopBounds != null
    val isAnyLoopActive: Boolean get() = loopClip || isCueLoopActive
    val isMuted: Boolean get() = playerState.isMuted
    val durationMs: Long
        get() = (playerState.durationMs.takeIf { it > 0L } ?: clip?.durationMs ?: 1_000L).coerceAtLeast(1_000L)
    val totalCueCount: Int get() = clip?.cues?.size ?: 0
    val activeCueOrdinal: Int
        get() = activeCueOrdinalOverride ?: clip?.let {
            CueNavigationPolicy.activeCueOrdinalOneBased(
                cues = it.cues,
                activeCues = activeCues,
                currentPositionMs = playerState.positionMs,
            )
        } ?: 0
    val hasPreviousCue: Boolean get() = clip?.cues?.isNotEmpty() == true
    val hasNextCue: Boolean
        get() = hasNextCueOverride ?: (clip?.let {
            CueNavigationPolicy.nextCueTargetMs(it.cues, playerState.positionMs) != null
        } == true)
}

private data class OfflineSubtitleStyleState(
    val mode: SubtitleMode = SubtitleMode.EN_TR,
    val textScale: SubtitleTextScale = SubtitleTextScale.MEDIUM,
    val backdropStyle: SubtitleBackdropStyle = SubtitleBackdropStyle.CINEMA_DARK,
    val loopClip: Boolean = false,
)

class PlayerViewModel(
    private val clipId: String,
    private val explicitStartMs: Long?,
    private val catalogRepository: PilotCatalogRepository,
    private val progressRepository: StudyProgressRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val scenePlayer: ScenePlayer,
    private val wordLookupService: WordLookupService? = null,
    private val savedLexiconRepository: SavedLexiconRepository? = null,
    private val ownedPlayerScope: kotlinx.coroutines.CoroutineScope? = null,
    private val autoPlayOnStart: Boolean = false,
) : ViewModel() {

    private val clipFlow = MutableStateFlow<SceneClip?>(null)
    private val loadErrorFlow = MutableStateFlow<String?>(null)
    private val isLoadingFlow = MutableStateFlow(true)
    private val styleFlow = MutableStateFlow(OfflineSubtitleStyleState())
    private val analyzedByCueIdFlow = MutableStateFlow<Map<String, AnalyzedSentence>>(emptyMap())
    private val activeLookupFlow = MutableStateFlow<ActiveWordLookupState?>(null)

    private var timelineIndex: CueTimelineIndex = CueTimelineIndex(emptyList())
    private var preparedOnce = false
    private var wasPlayingBeforeLookup = false
    private var speedBeforeBoost: Float? = null

    val exoPlayerOrNull: ExoPlayer?
        get() = (scenePlayer as? Media3ScenePlayer)?.exoPlayer

    private val savedLexiconKeysFlow = savedLexiconRepository?.savedKeys
        ?: MutableStateFlow(emptySet())

    val uiState: StateFlow<PlayerScreenUiState> = combine(
        isLoadingFlow,
        clipFlow,
        loadErrorFlow,
        scenePlayer.state,
        styleFlow,
        progressRepository.observeSavedCueIdsForClip(clipId),
        progressRepository.observeClipProgress(clipId),
        analyzedByCueIdFlow,
        activeLookupFlow,
        savedLexiconKeysFlow,
    ) { values ->
        val loading = values[0] as Boolean
        val clip = values[1] as SceneClip?
        val loadError = values[2] as String?
        val playerState = values[3] as PlayerState
        val style = values[4] as OfflineSubtitleStyleState
        @Suppress("UNCHECKED_CAST")
        val savedIds = values[5] as Set<String>
        val progress = values[6] as com.example.core.model.PlaybackProgress?
        @Suppress("UNCHECKED_CAST")
        val analyzedMap = values[7] as Map<String, AnalyzedSentence>
        val activeLookup = values[8] as ActiveWordLookupState?
        @Suppress("UNCHECKED_CAST")
        val savedLexKeys = values[9] as Set<String>

        val activeCues = timelineIndex.activeCuesAt(playerState.positionMs)
        PlayerScreenUiState(
            isLoading = loading,
            clip = clip,
            playerState = playerState,
            activeCues = activeCues,
            analyzedByCueId = analyzedMap,
            activeLookup = activeLookup,
            subtitleMode = style.mode,
            subtitleTextScale = style.textScale,
            subtitleBackdropStyle = style.backdropStyle,
            loopClip = style.loopClip,
            savedCueIds = savedIds,
            savedLexiconKeys = savedLexKeys,
            replayCount = progress?.replayCount ?: 0,
            completed = progress?.completed ?: false,
            loadError = loadError,
            capabilities = scenePlayer.capabilities,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PlayerScreenUiState(),
    )

    val chromeUiState: StateFlow<PlayerScreenUiState> = uiState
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
            initialValue = PlayerScreenUiState(),
        )

    val playbackPositionMs: StateFlow<Long> = scenePlayer.state
        .map { it.positionMs }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0L,
        )

    init {
        loadAndPrepare()
        observeCompletionTransitions()
    }

    fun loadAndPrepare() {
        viewModelScope.launch {
            isLoadingFlow.value = true
            loadErrorFlow.value = null
            val prefs = preferencesRepository.preferences.first()
            styleFlow.value = styleFlow.value.copy(mode = prefs.defaultSubtitleMode)

            val clip = runCatching { catalogRepository.getClipById(clipId) }.getOrNull()
            if (clip == null) {
                isLoadingFlow.value = false
                loadErrorFlow.value = "İstenen sahne katalogda bulunamadı ($clipId)."
                return@launch
            }

            clipFlow.value = clip
            timelineIndex = CueTimelineIndex(clip.cues)

            // Pre-analyze clip cues off the main thread for instant phrase highlights without video jank
            if (wordLookupService != null) {
                launch {
                    val map = buildMap {
                        for (cue in clip.cues) {
                            put(cue.cueId, wordLookupService.analyzeSentence(cue.textEn))
                        }
                    }
                    analyzedByCueIdFlow.value = map
                }
            }

            val savedProgress = progressRepository.getClipProgress(clip.clipId)
            val resumePos = when {
                explicitStartMs != null -> explicitStartMs.coerceIn(0L, clip.durationMs)
                savedProgress != null && !savedProgress.completed && savedProgress.lastPositionMs > 0L ->
                    savedProgress.lastPositionMs.coerceIn(0L, clip.durationMs)
                else -> 0L
            }

            scenePlayer.prepare(
                source = SceneMediaSource.BundledAsset(
                    clipId = clip.clipId,
                    assetPath = clip.mediaAssetPath,
                    durationMs = clip.durationMs,
                    startPositionMs = resumePos,
                ),
                initialSpeed = prefs.defaultSpeed,
                autoPlay = explicitStartMs != null || autoPlayOnStart,
            )
            isLoadingFlow.value = false

            if (!preparedOnce) {
                preparedOnce = true
                progressRepository.recordPlaybackSnapshot(
                    clipId = clip.clipId,
                    positionMs = resumePos,
                    durationMs = clip.durationMs,
                    incrementWatchCount = true,
                )
            }
        }
    }

    private fun observeCompletionTransitions() {
        viewModelScope.launch {
            var lastPhase = PlaybackPhase.IDLE
            scenePlayer.state.collect { state ->
                val clip = clipFlow.value
                if (clip != null && state.phase == PlaybackPhase.ENDED && lastPhase != PlaybackPhase.ENDED) {
                    progressRepository.recordPlaybackSnapshot(
                        clipId = clip.clipId,
                        positionMs = clip.durationMs,
                        durationMs = clip.durationMs,
                        markCompleted = true,
                    )
                    if (styleFlow.value.loopClip) {
                        scenePlayer.seekTo(0L)
                        scenePlayer.play()
                    }
                }
                lastPhase = state.phase
            }
        }
    }

    fun onWordTapped(
        cue: SceneCue,
        wordIndex: Int,
        preferSingleWord: Boolean = false,
    ) {
        val lookupSvc = wordLookupService ?: return
        // Pause smoothly only on initial sheet open, preserving user's previous play intent
        if (activeLookupFlow.value == null) {
            wasPlayingBeforeLookup = scenePlayer.state.value.isPlaying
            if (wasPlayingBeforeLookup) {
                scenePlayer.pause()
            }
        }
        viewModelScope.launch {
            val result = lookupSvc.lookupWordInCue(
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

    fun inspectSingleWordFromActiveLookup() {
        val current = activeLookupFlow.value ?: return
        onWordTapped(
            cue = current.cue,
            wordIndex = current.tappedWordIndex,
            preferSingleWord = true,
        )
    }

    fun dismissWordLookup(resumeIfWasPlaying: Boolean = true) {
        val shouldResume = resumeIfWasPlaying && wasPlayingBeforeLookup
        wasPlayingBeforeLookup = false
        activeLookupFlow.value = null
        if (shouldResume) {
            scenePlayer.play()
        }
    }

    fun replayCueFromLookup() {
        val cue = activeLookupFlow.value?.cue ?: return
        wasPlayingBeforeLookup = false
        activeLookupFlow.value = null
        seekToCue(cue, playImmediately = true)
    }

    fun toggleSaveActiveLookup() {
        val repo = savedLexiconRepository ?: return
        val current = activeLookupFlow.value ?: return
        val clip = clipFlow.value
        val currentlySaved = uiState.value.savedLexiconKeys.contains(current.result.targetKey)
        viewModelScope.launch {
            repo.toggleSaveLookupResult(
                result = current.result,
                clip = clip,
                cue = current.cue,
                currentlySaved = currentlySaved,
            )
        }
    }

    fun togglePlayPause() {
        val wasPlaying = scenePlayer.state.value.isPlaying
        scenePlayer.togglePlayPause()
        if (wasPlaying) {
            persistCurrentPosition()
        }
    }

    fun seekTo(positionMs: Long) {
        scenePlayer.setCueLoop(null)
        scenePlayer.seekTo(positionMs)
    }

    fun seekToCue(cue: SceneCue, playImmediately: Boolean = true) {
        wasPlayingBeforeLookup = false
        activeLookupFlow.value = null
        val currentLoop = scenePlayer.state.value.loopBounds
        if (currentLoop != null && currentLoop.cueId != cue.cueId) {
            scenePlayer.setCueLoop(null)
        }
        scenePlayer.seekTo(cue.startMs)
        if (playImmediately) {
            scenePlayer.play()
        }
    }

    fun jumpPreviousCue() {
        val clip = clipFlow.value ?: return
        val targetMs = CueNavigationPolicy.previousCueTargetMs(
            cues = clip.cues,
            currentPositionMs = scenePlayer.state.value.positionMs,
            segmentStartMs = 0L,
        )
        scenePlayer.setCueLoop(null)
        scenePlayer.seekTo(targetMs)
        scenePlayer.play()
    }

    fun jumpNextCue(): Boolean {
        val clip = clipFlow.value ?: return false
        val targetMs = CueNavigationPolicy.nextCueTargetMs(
            cues = clip.cues,
            currentPositionMs = scenePlayer.state.value.positionMs,
        ) ?: return false
        scenePlayer.setCueLoop(null)
        scenePlayer.seekTo(targetMs)
        scenePlayer.play()
        return true
    }

    fun replayClip() {
        scenePlayer.setCueLoop(null)
        scenePlayer.seekTo(0L)
        scenePlayer.play()
    }

    fun replayCurrentCue() {
        val clip = clipFlow.value ?: return
        val currentPos = scenePlayer.state.value.positionMs
        val targetCue = timelineIndex.primaryActiveCue(currentPos)
            ?: timelineIndex.previousCue(currentPos)
            ?: clip.cues.firstOrNull()
        val targetMs = targetCue?.startMs ?: 0L
        scenePlayer.seekTo(targetMs)
        scenePlayer.play()
        viewModelScope.launch {
            progressRepository.recordCueReplay(
                clipId = clip.clipId,
                positionMs = targetMs,
                durationMs = clip.durationMs,
            )
        }
    }

    fun toggleCueLoop() {
        val clip = clipFlow.value ?: return
        if (scenePlayer.state.value.loopBounds != null) {
            scenePlayer.setCueLoop(null)
            return
        }
        val currentPos = scenePlayer.state.value.positionMs
        val targetCue = timelineIndex.primaryActiveCue(currentPos)
            ?: timelineIndex.previousCue(currentPos)
            ?: clip.cues.firstOrNull()
            ?: return
        scenePlayer.setCueLoop(
            CueLoopBounds(
                cueId = targetCue.cueId,
                startMs = targetCue.startMs,
                endMs = targetCue.endMs,
            ),
        )
        scenePlayer.play()
    }

    fun toggleClipLoop() {
        if (scenePlayer.state.value.loopBounds != null) {
            scenePlayer.setCueLoop(null)
        }
        styleFlow.value = styleFlow.value.copy(loopClip = !styleFlow.value.loopClip)
    }

    fun setSpeed(speed: Float) {
        speedBeforeBoost = null
        scenePlayer.setSpeed(speed.coerceIn(0.5f, 1.5f))
    }

    fun setTemporarySpeedBoost(active: Boolean) {
        if (active) {
            if (speedBeforeBoost == null) {
                speedBeforeBoost = scenePlayer.state.value.playbackSpeed
            }
            scenePlayer.setSpeed(1.5f)
        } else {
            val restore = speedBeforeBoost ?: return
            speedBeforeBoost = null
            scenePlayer.setSpeed(restore.coerceIn(0.5f, 1.5f))
        }
    }

    fun toggleMute() {
        scenePlayer.setMuted(!scenePlayer.state.value.isMuted)
    }

    fun cyclePlaybackSpeed() {
        val speeds = scenePlayer.capabilities.supportedSpeeds
        if (speeds.isEmpty()) return
        val current = scenePlayer.state.value.playbackSpeed
        val currentIdx = speeds.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        val nextSpeed = speeds[(currentIdx + 1) % speeds.size]
        scenePlayer.setSpeed(nextSpeed)
    }

    fun setSubtitleMode(mode: SubtitleMode) {
        styleFlow.value = styleFlow.value.copy(mode = mode)
    }

    fun setSubtitleTextScale(scale: SubtitleTextScale) {
        styleFlow.value = styleFlow.value.copy(textScale = scale)
    }

    fun setSubtitleBackdropStyle(style: SubtitleBackdropStyle) {
        styleFlow.value = styleFlow.value.copy(backdropStyle = style)
    }

    fun toggleSaveCue(cue: SceneCue) {
        val clip = clipFlow.value ?: return
        val currentlySaved = uiState.value.savedCueIds.contains(cue.cueId)
        viewModelScope.launch {
            progressRepository.toggleSaveCue(clip, cue, currentlySaved)
        }
    }

    fun onBackgrounded() {
        scenePlayer.pause()
        persistCurrentPosition()
    }

    private fun persistCurrentPosition() {
        val clip = clipFlow.value ?: return
        val state = scenePlayer.state.value
        val duration = state.durationMs.takeIf { it > 0L } ?: clip.durationMs
        viewModelScope.launch {
            progressRepository.recordPlaybackSnapshot(
                clipId = clip.clipId,
                positionMs = state.positionMs,
                durationMs = duration,
            )
        }
    }

    override fun onCleared() {
        val clip = clipFlow.value
        val state = scenePlayer.state.value
        scenePlayer.release()
        ownedPlayerScope?.coroutineContext?.let { ctx ->
            ctx[kotlinx.coroutines.Job]?.cancel()
        }
        if (clip != null) {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                progressRepository.recordPlaybackSnapshot(
                    clipId = clip.clipId,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs.takeIf { it > 0L } ?: clip.durationMs,
                )
            }
        }
        super.onCleared()
    }

    companion object {
        fun factory(
            context: Context,
            clipId: String,
            explicitStartMs: Long?,
            catalogRepository: PilotCatalogRepository,
            progressRepository: StudyProgressRepository,
            preferencesRepository: UserPreferencesRepository,
            wordLookupService: WordLookupService,
            savedLexiconRepository: SavedLexiconRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val playerScope = kotlinx.coroutines.CoroutineScope(
                    kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate,
                )
                val player = Media3ScenePlayer(
                    context = context.applicationContext,
                    scope = playerScope,
                )
                return PlayerViewModel(
                    clipId = clipId,
                    explicitStartMs = explicitStartMs,
                    catalogRepository = catalogRepository,
                    progressRepository = progressRepository,
                    preferencesRepository = preferencesRepository,
                    scenePlayer = player,
                    wordLookupService = wordLookupService,
                    savedLexiconRepository = savedLexiconRepository,
                    ownedPlayerScope = playerScope,
                    autoPlayOnStart = true,
                ) as T
            }
        }
    }
}
