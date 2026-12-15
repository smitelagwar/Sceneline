package com.example.feature.shadowing

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.media.Media3ScenePlayer
import com.example.core.media.SceneMediaSource
import com.example.core.media.ScenePlayer
import com.example.core.model.DeviceAsrReadiness
import com.example.core.model.EvidenceSource
import com.example.core.model.ExerciseTaskType
import com.example.core.model.FsrsRating
import com.example.core.model.LearningSkill
import com.example.core.model.LocalAsrAvailability
import com.example.core.model.LocalAsrModelSpec
import com.example.core.model.MicPermissionState
import com.example.core.model.SceneClip
import com.example.core.model.SceneCue
import com.example.core.model.ShadowingAsrComparison
import com.example.core.model.ShadowingCapturePhase
import com.example.core.model.ShadowingPacingComparison
import com.example.core.model.ShadowingPlaybackRole
import com.example.core.model.ShadowingRecording
import com.example.core.model.WaveformSummary
import com.example.core.speech.AndroidAudioFocusController
import com.example.core.speech.AndroidDeviceComputeMonitor
import com.example.core.speech.AndroidOnDeviceAsrEngine
import com.example.core.speech.AndroidPcmShadowingRecorder
import com.example.core.speech.AndroidReferenceWaveformExtractor
import com.example.core.speech.AndroidWavAudioTrackPlayer
import com.example.core.speech.LocalAsrEngine
import com.example.core.speech.LocalAsrResult
import com.example.core.speech.LocalRecordingPlayer
import com.example.core.speech.RecordingOutcome
import com.example.core.speech.ReferenceWaveformExtractor
import com.example.core.speech.ShadowingAudioRecorder
import com.example.core.speech.WavAudioCodec
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.LearningEngineRepository
import com.example.data.speech.AsrModelManager
import com.example.data.speech.RecordingStorageStats
import com.example.data.speech.ShadowingMediaPolicy
import com.example.data.speech.ShadowingRecordingStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class ShadowingUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val clip: SceneClip? = null,
    val selectedCueIndex: Int = 0,
    val showTranslation: Boolean = true,
    val micPermissionState: MicPermissionState = MicPermissionState.UNKNOWN,
    val capturePhase: ShadowingCapturePhase = ShadowingCapturePhase.IDLE,
    val playbackRole: ShadowingPlaybackRole = ShadowingPlaybackRole.NONE,
    val referencePlaybackSpeed: Float = 1.0f,
    val referenceProgressFraction: Float = 0f,
    val userProgressFraction: Float = 0f,
    val referenceWaveform: WaveformSummary? = null,
    val liveRecordingBars: List<Float> = List(ShadowingAudioRecorder.LIVE_BAR_COUNT) { 0.06f },
    val recordingElapsedMs: Long = 0L,
    val currentRecording: ShadowingRecording? = null,
    val pacingComparison: ShadowingPacingComparison? = null,
    val storageStats: RecordingStorageStats = RecordingStorageStats(0, 0L),
    val statusBannerTr: String? = null,
    val lastSelfEvaluationRating: FsrsRating? = null,
    val selfEvaluationCountThisSession: Int = 0,
    // Optional local ASR state (strictly opt-in; shadowing works 100% without ASR)
    val asrAvailability: LocalAsrAvailability = LocalAsrAvailability.UNAVAILABLE_ON_DEVICE,
    val deviceAsrReadiness: DeviceAsrReadiness? = null,
    val primaryModelSpec: LocalAsrModelSpec? = null,
    val isAsrListening: Boolean = false,
    val asrComparison: ShadowingAsrComparison? = null,
    val asrStatusMessageTr: String? = null,
) {
    val activeCue: SceneCue?
        get() = clip?.cues?.getOrNull(selectedCueIndex)

    val isRecording: Boolean
        get() = capturePhase == ShadowingCapturePhase.RECORDING

    val isPassiveMode: Boolean
        get() = micPermissionState == MicPermissionState.DENIED_PASSIVE_MODE ||
            micPermissionState == MicPermissionState.REVOKED_AT_RUNTIME
}

class ShadowingViewModel(
    private val clipId: String,
    private val initialCueId: String?,
    private val catalogRepository: PilotCatalogRepository,
    private val learningEngineRepository: LearningEngineRepository,
    private val referencePlayer: ScenePlayer,
    private val recorder: ShadowingAudioRecorder,
    private val recordingPlayer: LocalRecordingPlayer,
    private val recordingStore: ShadowingRecordingStore,
    private val referenceWaveformExtractor: ReferenceWaveformExtractor,
    private val localAsrEngine: LocalAsrEngine,
    private val asrModelManager: AsrModelManager,
    private val ownedPlayerScope: CoroutineScope? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShadowingUiState())
    val uiState: StateFlow<ShadowingUiState> = _uiState.asStateFlow()

    private val recordingsByCueId = mutableMapOf<String, ShadowingRecording>()
    private var referencePlaybackJob: Job? = null
    private var recordingJob: Job? = null
    private var userPlaybackJob: Job? = null
    private var abCompareJob: Job? = null
    private var asrJob: Job? = null
    private var waveformLoadJob: Job? = null

    init {
        observeRecorderTelemetry()
        observeUserPlaybackProgress()
        loadStudio()
    }

    private fun observeRecorderTelemetry() {
        viewModelScope.launch {
            recorder.liveWaveformBars.collect { bars ->
                if (_uiState.value.isRecording) {
                    _uiState.update { it.copy(liveRecordingBars = bars) }
                }
            }
        }
        viewModelScope.launch {
            recorder.elapsedMs.collect { elapsed ->
                if (_uiState.value.isRecording) {
                    _uiState.update { it.copy(recordingElapsedMs = elapsed) }
                }
            }
        }
    }

    private fun observeUserPlaybackProgress() {
        viewModelScope.launch {
            recordingPlayer.progressFraction.collect { frac ->
                val role = _uiState.value.playbackRole
                if (role == ShadowingPlaybackRole.USER_RECORDING ||
                    role == ShadowingPlaybackRole.AB_SEQUENCE_USER
                ) {
                    _uiState.update { it.copy(userProgressFraction = frac) }
                }
            }
        }
    }

    fun loadStudio() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            recordingStore.pruneExpiredRecordings()
            val stats = recordingStore.getStorageStats()

            val clip = runCatching { catalogRepository.getClipById(clipId) }.getOrNull()
            if (clip == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = "İstenen sahne gölgeleme stüdyosu için bulunamadı ($clipId).",
                    )
                }
                return@launch
            }
            if (!ShadowingMediaPolicy.isClipAllowedForShadowing(clip)) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = "Gölgeleme stüdyosu yalnızca doğrulanmış çevrimdışı açık lisanslı sahnelerde çalışır. YouTube sesi yakalanmaz.",
                    )
                }
                return@launch
            }

            val initialIdx = initialCueId?.let { targetId ->
                clip.cues.indexOfFirst { it.cueId == targetId }.takeIf { it >= 0 }
            } ?: 0

            referencePlayer.prepare(
                source = SceneMediaSource.BundledAsset(
                    clipId = clip.clipId,
                    assetPath = clip.mediaAssetPath,
                    durationMs = clip.durationMs,
                    startPositionMs = clip.cues[initialIdx].startMs,
                ),
                initialSpeed = 1.0f,
                autoPlay = false,
            )

            val initialPermState = if (recorder.hasRecordPermission()) {
                MicPermissionState.GRANTED
            } else {
                MicPermissionState.UNKNOWN
            }

            val primarySpec = asrModelManager.catalog.firstOrNull()
            val readiness = asrModelManager.inspectDeviceReadiness()
            val asrAvailability = localAsrEngine.checkAvailability()

            _uiState.update {
                it.copy(
                    isLoading = false,
                    clip = clip,
                    selectedCueIndex = initialIdx,
                    micPermissionState = initialPermState,
                    storageStats = stats,
                    asrAvailability = asrAvailability,
                    deviceAsrReadiness = readiness,
                    primaryModelSpec = primarySpec,
                )
            }
            loadReferenceWaveformForCurrentCue()
        }
    }

    fun onMicPermissionResult(granted: Boolean, startRecordingIfGranted: Boolean = true) {
        if (granted) {
            _uiState.update {
                it.copy(
                    micPermissionState = MicPermissionState.GRANTED,
                    statusBannerTr = null,
                )
            }
            if (startRecordingIfGranted) {
                startRecording()
            }
        } else {
            _uiState.update {
                it.copy(
                    micPermissionState = MicPermissionState.DENIED_PASSIVE_MODE,
                    statusBannerTr = "Mikrofon izni verilmedi. Pasif gölgeleme modunda referansı dinleyip sesli tekrar yapabilirsiniz.",
                )
            }
        }
    }

    fun toggleTranslationVisibility() {
        _uiState.update { it.copy(showTranslation = !it.showTranslation) }
    }

    fun selectPreviousCue() {
        val clip = _uiState.value.clip ?: return
        val currentIdx = _uiState.value.selectedCueIndex
        if (currentIdx > 0) {
            switchCue(currentIdx - 1)
        }
    }

    fun selectNextCue() {
        val clip = _uiState.value.clip ?: return
        val currentIdx = _uiState.value.selectedCueIndex
        if (currentIdx < clip.cues.lastIndex) {
            switchCue(currentIdx + 1)
        }
    }

    private fun switchCue(newIndex: Int) {
        stopAllAudioActivity()
        val clip = _uiState.value.clip ?: return
        val cue = clip.cues.getOrNull(newIndex) ?: return
        val existingRecording = recordingsByCueId[cue.cueId]?.takeIf { File(it.filePath).exists() }
        val pacing = existingRecording?.let {
            WavAudioCodec.comparePacing(
                referenceDurationMs = (cue.endMs - cue.startMs).coerceAtLeast(1L),
                userWaveform = it.waveform,
            )
        }

        _uiState.update {
            it.copy(
                selectedCueIndex = newIndex,
                referenceWaveform = null,
                referenceProgressFraction = 0f,
                userProgressFraction = 0f,
                currentRecording = existingRecording,
                pacingComparison = pacing,
                asrComparison = null,
                asrStatusMessageTr = null,
                lastSelfEvaluationRating = null,
                statusBannerTr = null,
            )
        }
        loadReferenceWaveformForCurrentCue()
    }

    private fun loadReferenceWaveformForCurrentCue() {
        waveformLoadJob?.cancel()
        val clip = _uiState.value.clip ?: return
        val cue = _uiState.value.activeCue ?: return
        waveformLoadJob = viewModelScope.launch {
            val extracted = referenceWaveformExtractor.extractCueWaveform(
                clipId = clip.clipId,
                cueId = cue.cueId,
                assetPath = clip.mediaAssetPath,
                startMs = cue.startMs,
                endMs = cue.endMs,
                barCount = 48,
            )
            if (_uiState.value.activeCue?.cueId == cue.cueId) {
                _uiState.update { it.copy(referenceWaveform = extracted) }
            }
        }
    }

    fun playReferenceCue(speed: Float = 1.0f) {
        val cue = _uiState.value.activeCue ?: return
        if (_uiState.value.playbackRole == ShadowingPlaybackRole.REFERENCE_CUE &&
            kotlin.math.abs(_uiState.value.referencePlaybackSpeed - speed) < 0.05f
        ) {
            stopAllAudioActivity()
            return
        }
        stopAllAudioActivity()
        referencePlaybackJob = viewModelScope.launch {
            playReferenceWindowInternal(
                cue = cue,
                speed = speed,
                role = ShadowingPlaybackRole.REFERENCE_CUE,
            )
            _uiState.update {
                it.copy(
                    playbackRole = ShadowingPlaybackRole.NONE,
                    referenceProgressFraction = 0f,
                )
            }
        }
    }

    private suspend fun playReferenceWindowInternal(
        cue: SceneCue,
        speed: Float,
        role: ShadowingPlaybackRole,
    ) {
        val cueDuration = (cue.endMs - cue.startMs).coerceAtLeast(1L)
        _uiState.update {
            it.copy(
                playbackRole = role,
                referencePlaybackSpeed = speed,
                referenceProgressFraction = 0f,
            )
        }
        referencePlayer.setCueLoop(null)
        referencePlayer.setSpeed(speed)
        referencePlayer.seekTo(cue.startMs)
        referencePlayer.play()

        // Guard loop with wall-clock ceiling so playback cannot hang if player stalls in tests
        val maxWaitMs = ((cueDuration / speed).toLong() + 1800L).coerceIn(1500L, 30_000L)
        val startedWall = System.currentTimeMillis()
        while (currentCoroutineContext().isActive) {
            val state = referencePlayer.state.value
            val pos = state.positionMs
            val frac = ((pos - cue.startMs).toFloat() / cueDuration.toFloat()).coerceIn(0f, 1f)
            _uiState.update { it.copy(referenceProgressFraction = frac) }

            val elapsedWall = System.currentTimeMillis() - startedWall
            if (pos >= cue.endMs || elapsedWall >= maxWaitMs ||
                (!state.isPlaying && elapsedWall > 400L)
            ) {
                break
            }
            delay(35L)
        }
        referencePlayer.pause()
        _uiState.update { it.copy(referenceProgressFraction = 0f) }
    }

    fun toggleRecording() {
        if (_uiState.value.isRecording) {
            stopRecording()
        } else {
            startRecording()
        }
    }

    fun startRecording() {
        val clip = _uiState.value.clip ?: return
        val cue = _uiState.value.activeCue ?: return

        // Strictly check permission right before capture (catches runtime revocation)
        if (!recorder.hasRecordPermission()) {
            val wasGranted = _uiState.value.micPermissionState == MicPermissionState.GRANTED
            _uiState.update {
                it.copy(
                    micPermissionState = if (wasGranted) {
                        MicPermissionState.REVOKED_AT_RUNTIME
                    } else {
                        MicPermissionState.DENIED_PASSIVE_MODE
                    },
                    statusBannerTr = if (wasGranted) {
                        "Mikrofon izni sistem ayarlarından kaldırılmış. Pasif gölgeleme moduna geçildi."
                    } else {
                        "Mikrofon kaydı için izin gerekli. İzin vermeden pasif gölgeleme yapabilirsiniz."
                    },
                )
            }
            return
        }

        // Never record while reference audio or previous recording is playing (prevents bleed)
        stopAllAudioActivity()

        val outputFile = recordingStore.allocateRecordingFile(clip.clipId, cue.cueId)
        val maxRecordMs = ((cue.endMs - cue.startMs) * 2L + 4000L).coerceIn(6_000L, 20_000L)

        _uiState.update {
            it.copy(
                micPermissionState = MicPermissionState.GRANTED,
                capturePhase = ShadowingCapturePhase.RECORDING,
                liveRecordingBars = List(ShadowingAudioRecorder.LIVE_BAR_COUNT) { 0.06f },
                recordingElapsedMs = 0L,
                statusBannerTr = null,
            )
        }

        recordingJob = viewModelScope.launch {
            var focusLostExternally = false
            val outcome = try {
                recorder.recordCueToFile(
                    clipId = clip.clipId,
                    cueId = cue.cueId,
                    outputFile = outputFile,
                    maxDurationMs = maxRecordMs,
                    onExternalFocusLoss = { focusLostExternally = true },
                )
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(capturePhase = ShadowingCapturePhase.IDLE) }
                throw ce
            }

            when (outcome) {
                is RecordingOutcome.Success -> {
                    // Replace previous recording for this cue to keep private storage tidy
                    recordingsByCueId[cue.cueId]?.let { previous ->
                        if (previous.filePath != outcome.recording.filePath) {
                            recordingStore.deleteRecording(previous.filePath)
                        }
                    }
                    recordingsByCueId[cue.cueId] = outcome.recording
                    val pacing = WavAudioCodec.comparePacing(
                        referenceDurationMs = (cue.endMs - cue.startMs).coerceAtLeast(1L),
                        userWaveform = outcome.recording.waveform,
                    )
                    val stats = recordingStore.getStorageStats()
                    _uiState.update {
                        it.copy(
                            capturePhase = ShadowingCapturePhase.IDLE,
                            currentRecording = outcome.recording,
                            pacingComparison = pacing,
                            storageStats = stats,
                            statusBannerTr = if (focusLostExternally) {
                                "Başka bir uygulama ses odağını aldığı için kayıt güvenle durduruldu."
                            } else {
                                null
                            },
                        )
                    }
                }

                is RecordingOutcome.PermissionRevoked -> {
                    _uiState.update {
                        it.copy(
                            micPermissionState = MicPermissionState.REVOKED_AT_RUNTIME,
                            capturePhase = ShadowingCapturePhase.IDLE,
                            statusBannerTr = outcome.reasonTr,
                        )
                    }
                }

                is RecordingOutcome.AudioFocusDenied -> {
                    _uiState.update {
                        it.copy(
                            capturePhase = ShadowingCapturePhase.IDLE,
                            statusBannerTr = outcome.reasonTr,
                        )
                    }
                }

                is RecordingOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            capturePhase = ShadowingCapturePhase.ERROR,
                            statusBannerTr = outcome.reasonTr,
                        )
                    }
                }
            }
        }
    }

    fun stopRecording() {
        recorder.requestStop()
    }

    fun playUserRecording() {
        val rec = _uiState.value.currentRecording ?: return
        if (_uiState.value.playbackRole == ShadowingPlaybackRole.USER_RECORDING) {
            stopAllAudioActivity()
            return
        }
        stopAllAudioActivity()

        val file = File(rec.filePath)
        if (!file.exists()) {
            _uiState.update {
                it.copy(
                    currentRecording = null,
                    pacingComparison = null,
                    statusBannerTr = "Kayıt dosyası bulunamadı. Yeni kayıt alabilirsiniz.",
                )
            }
            return
        }

        userPlaybackJob = viewModelScope.launch {
            var focusLost = false
            _uiState.update {
                it.copy(
                    playbackRole = ShadowingPlaybackRole.USER_RECORDING,
                    userProgressFraction = 0f,
                )
            }
            recordingPlayer.playFile(
                file = file,
                onExternalFocusLoss = { focusLost = true },
            )
            _uiState.update {
                it.copy(
                    playbackRole = ShadowingPlaybackRole.NONE,
                    userProgressFraction = 0f,
                    statusBannerTr = if (focusLost) {
                        "Başka bir uygulama ses odağını aldığı için oynatma duraklatıldı."
                    } else {
                        it.statusBannerTr
                    },
                )
            }
        }
    }

    /**
     * Automated A -> B comparison: plays reference cue (1.0x), pauses 450ms,
     * then immediately plays the user's own local WAV recording.
     */
    fun playAbComparison() {
        val cue = _uiState.value.activeCue ?: return
        val rec = _uiState.value.currentRecording ?: return
        if (_uiState.value.playbackRole == ShadowingPlaybackRole.AB_SEQUENCE_REFERENCE ||
            _uiState.value.playbackRole == ShadowingPlaybackRole.AB_SEQUENCE_PAUSE ||
            _uiState.value.playbackRole == ShadowingPlaybackRole.AB_SEQUENCE_USER
        ) {
            stopAllAudioActivity()
            return
        }

        stopAllAudioActivity()
        abCompareJob = viewModelScope.launch {
            playReferenceWindowInternal(
                cue = cue,
                speed = 1.0f,
                role = ShadowingPlaybackRole.AB_SEQUENCE_REFERENCE,
            )
            _uiState.update { it.copy(playbackRole = ShadowingPlaybackRole.AB_SEQUENCE_PAUSE) }
            delay(450L)

            val file = File(rec.filePath)
            if (file.exists()) {
                _uiState.update {
                    it.copy(
                        playbackRole = ShadowingPlaybackRole.AB_SEQUENCE_USER,
                        userProgressFraction = 0f,
                    )
                }
                recordingPlayer.playFile(file)
            }
            _uiState.update {
                it.copy(
                    playbackRole = ShadowingPlaybackRole.NONE,
                    referenceProgressFraction = 0f,
                    userProgressFraction = 0f,
                )
            }
        }
    }

    fun deleteCurrentRecording() {
        val cue = _uiState.value.activeCue ?: return
        val rec = _uiState.value.currentRecording ?: return
        stopAllAudioActivity()
        viewModelScope.launch {
            recordingStore.deleteRecording(rec.filePath)
            recordingsByCueId.remove(cue.cueId)
            val stats = recordingStore.getStorageStats()
            _uiState.update {
                it.copy(
                    currentRecording = null,
                    pacingComparison = null,
                    storageStats = stats,
                    statusBannerTr = "Yerel ses kaydı cihazdan silindi.",
                )
            }
        }
    }

    fun deleteAllRecordings() {
        stopAllAudioActivity()
        viewModelScope.launch {
            val count = recordingStore.deleteAllRecordings()
            recordingsByCueId.clear()
            val stats = recordingStore.getStorageStats()
            _uiState.update {
                it.copy(
                    currentRecording = null,
                    pacingComparison = null,
                    storageStats = stats,
                    statusBannerTr = if (count > 0) {
                        "$count yerel gölgeleme kaydı kalıcı olarak silindi."
                    } else {
                        "Silinecek yerel kayıt bulunamadı."
                    },
                )
            }
        }
    }

    fun runOnDeviceAsrCheck() {
        val cue = _uiState.value.activeCue ?: return
        if (_uiState.value.isAsrListening) {
            cancelOnDeviceAsr()
            return
        }
        stopAllAudioActivity()
        asrJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAsrListening = true,
                    asrComparison = null,
                    asrStatusMessageTr = "Yerel konuşma tanıma dinliyor (yalnız cihaz içi)…",
                )
            }
            val result = localAsrEngine.recognizeOfflineEnglishCue(cue.textEn)
            when (result) {
                is LocalAsrResult.Recognized -> {
                    _uiState.update {
                        it.copy(
                            isAsrListening = false,
                            asrComparison = result.comparison,
                            asrStatusMessageTr = null,
                        )
                    }
                }
                is LocalAsrResult.Unavailable -> {
                    _uiState.update {
                        it.copy(
                            isAsrListening = false,
                            asrStatusMessageTr = result.reasonTr,
                        )
                    }
                }
                is LocalAsrResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isAsrListening = false,
                            asrStatusMessageTr = result.reasonTr,
                        )
                    }
                }
                LocalAsrResult.Cancelled -> {
                    _uiState.update {
                        it.copy(
                            isAsrListening = false,
                            asrStatusMessageTr = null,
                        )
                    }
                }
            }
        }
    }

    fun cancelOnDeviceAsr() {
        localAsrEngine.cancel()
        asrJob?.cancel()
        asrJob = null
        _uiState.update {
            it.copy(
                isAsrListening = false,
                asrStatusMessageTr = null,
            )
        }
    }

    /**
     * Records an honest shadowing self-evaluation strictly under [LearningSkill.SHADOWING_SELF]
     * with [EvidenceSource.SELF_REPORT] so it NEVER pollutes measured quiz skills or fakes
     * a pronunciation percentage.
     */
    fun recordSelfEvaluation(rating: FsrsRating) {
        val clip = _uiState.value.clip ?: return
        val cue = _uiState.value.activeCue ?: return
        val isPositive = rating == FsrsRating.GOOD || rating == FsrsRating.EASY
        val latencyMs = _uiState.value.currentRecording?.waveform?.durationMs
            ?: (cue.endMs - cue.startMs).coerceAtLeast(500L)

        viewModelScope.launch {
            learningEngineRepository.recordMeasuredAttempt(
                eventId = UUID.randomUUID().toString(),
                targetKey = "shadowing:${clip.clipId}:${cue.cueId}",
                skill = LearningSkill.SHADOWING_SELF,
                taskType = ExerciseTaskType.SHADOWING_PRACTICE,
                evidenceSource = EvidenceSource.SELF_REPORT,
                targetLabel = cue.textEn.take(48),
                targetMeaningTr = cue.textTr.take(72),
                sampleSentenceEn = cue.textEn,
                sampleSentenceTr = cue.textTr,
                isCorrect = isPositive,
                hintLevel = 0,
                latencyMs = latencyMs,
                clipId = clip.clipId,
                contentVersion = "shadowing-a6-v1",
                overrideRating = rating,
            )
            _uiState.update {
                it.copy(
                    lastSelfEvaluationRating = rating,
                    selfEvaluationCountThisSession = it.selfEvaluationCountThisSession + 1,
                    statusBannerTr = "Öz değerlendirme kaydedildi (sınav beceri yüzdelerinden ayrı tutulur).",
                )
            }
        }
    }

    fun stopAllAudioActivity() {
        referencePlaybackJob?.cancel()
        referencePlaybackJob = null
        abCompareJob?.cancel()
        abCompareJob = null
        userPlaybackJob?.cancel()
        userPlaybackJob = null
        if (_uiState.value.isRecording) {
            recorder.requestStop()
        }
        recordingPlayer.stop()
        referencePlayer.pause()
        cancelOnDeviceAsr()
        _uiState.update {
            it.copy(
                playbackRole = ShadowingPlaybackRole.NONE,
                referenceProgressFraction = 0f,
                userProgressFraction = 0f,
            )
        }
    }

    fun onBackgrounded() {
        stopAllAudioActivity()
    }

    override fun onCleared() {
        stopAllAudioActivity()
        recordingJob?.cancel()
        waveformLoadJob?.cancel()
        referencePlayer.release()
        ownedPlayerScope?.coroutineContext?.let { ctx ->
            ctx[Job]?.cancel()
        }
        super.onCleared()
    }

    companion object {
        fun factory(
            context: Context,
            clipId: String,
            initialCueId: String?,
            catalogRepository: PilotCatalogRepository,
            learningEngineRepository: LearningEngineRepository,
            recordingStore: ShadowingRecordingStore,
            asrModelManager: AsrModelManager,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appCtx = context.applicationContext
                val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                val player = Media3ScenePlayer(
                    context = appCtx,
                    scope = playerScope,
                )
                val focusController = AndroidAudioFocusController(appCtx)
                val computeMonitor = AndroidDeviceComputeMonitor(appCtx)
                return ShadowingViewModel(
                    clipId = clipId,
                    initialCueId = initialCueId,
                    catalogRepository = catalogRepository,
                    learningEngineRepository = learningEngineRepository,
                    referencePlayer = player,
                    recorder = AndroidPcmShadowingRecorder(appCtx, focusController),
                    recordingPlayer = AndroidWavAudioTrackPlayer(focusController),
                    recordingStore = recordingStore,
                    referenceWaveformExtractor = AndroidReferenceWaveformExtractor(appCtx),
                    localAsrEngine = AndroidOnDeviceAsrEngine(appCtx, computeMonitor),
                    asrModelManager = asrModelManager,
                    ownedPlayerScope = playerScope,
                ) as T
            }
        }
    }
}
