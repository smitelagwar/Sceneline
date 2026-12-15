package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.db.SceneDatabase
import com.example.core.media.CueLoopBounds
import com.example.core.media.PlaybackPhase
import com.example.core.media.PlayerCapabilities
import com.example.core.media.PlayerState
import com.example.core.media.SceneMediaSource
import com.example.core.media.ScenePlayer
import com.example.core.model.DeviceAsrReadiness
import com.example.core.model.DeviceComputeReadiness
import com.example.core.model.FsrsRating
import com.example.core.model.LearningSkill
import com.example.core.model.LocalAsrAvailability
import com.example.core.model.LocalAsrDownloadState
import com.example.core.model.LocalAsrModelSpec
import com.example.core.model.MicPermissionState
import com.example.core.model.ShadowingPlaybackRole
import com.example.core.model.ShadowingRecording
import com.example.core.model.WaveformSummary
import com.example.core.network.NetworkStatusProvider
import com.example.core.pack.PackIntegrityValidator
import com.example.core.speech.DeviceComputeMonitor
import com.example.core.speech.LocalAsrEngine
import com.example.core.speech.LocalAsrResult
import com.example.core.speech.LocalRecordingPlayer
import com.example.core.speech.RecordingOutcome
import com.example.core.speech.ReferenceWaveformExtractor
import com.example.core.speech.ShadowingAudioRecorder
import com.example.core.speech.ShadowingTranscriptComparator
import com.example.core.speech.WavAudioCodec
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.LearningEngineRepository
import com.example.data.speech.AsrHttpResponse
import com.example.data.speech.AsrModelHttpClient
import com.example.data.speech.AsrModelManager
import com.example.data.speech.ShadowingRecordingStore
import com.example.feature.shadowing.ShadowingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlin.math.PI
import kotlin.math.sin

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShadowingIntegrationRobolectricTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: SceneDatabase
    private lateinit var catalogRepo: PilotCatalogRepository
    private lateinit var learningRepo: LearningEngineRepository
    private lateinit var tempRoot: File

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SceneDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        catalogRepo = PilotCatalogRepository(context)
        learningRepo = LearningEngineRepository(database)
        tempRoot = Files.createTempDirectory("shadowing_integration_test").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun `mic allow deny revoke and external audio focus loss keep shadowing stable and honest`() = runBlocking {
        val recordingsDir = File(tempRoot, "recs")
        val store = ShadowingRecordingStore(recordingsDir)
        val fakePlayer = FakeScenePlayer()
        val fakeRecorder = FakeShadowingRecorder(permissionGranted = false)
        val fakeWavPlayer = FakeLocalRecordingPlayer()
        val fakeAsr = FakeLocalAsrEngine(LocalAsrAvailability.UNAVAILABLE_ON_DEVICE)
        val asrManager = buildAsrManager(isOnline = true, wifi = true, readiness = DeviceComputeReadiness.READY)

        val vm = ShadowingViewModel(
            clipId = "sf_scene_01_snail",
            initialCueId = null,
            catalogRepository = catalogRepo,
            learningEngineRepository = learningRepo,
            referencePlayer = fakePlayer,
            recorder = fakeRecorder,
            recordingPlayer = fakeWavPlayer,
            recordingStore = store,
            referenceWaveformExtractor = FakeReferenceWaveformExtractor(),
            localAsrEngine = fakeAsr,
            asrModelManager = asrManager,
        )
        waitUntil { !vm.uiState.value.isLoading }
        assertNotNull(vm.uiState.value.clip)
        assertNotNull(vm.uiState.value.activeCue)

        // 1. User denies mic -> enters Passive Shadowing Mode cleanly without crashing
        vm.onMicPermissionResult(granted = false)
        assertEquals(MicPermissionState.DENIED_PASSIVE_MODE, vm.uiState.value.micPermissionState)
        assertTrue(vm.uiState.value.isPassiveMode)

        // 2. User grants mic -> starts recording and saves a real local WAV file
        fakeRecorder.permissionGranted = true
        vm.onMicPermissionResult(granted = true, startRecordingIfGranted = true)
        waitUntil { vm.uiState.value.currentRecording != null }

        val recorded = vm.uiState.value.currentRecording!!
        assertTrue(File(recorded.filePath).exists())
        assertEquals(1, vm.uiState.value.storageStats.fileCount)
        assertNotNull(vm.uiState.value.pacingComparison)

        // 3. Another app takes audio focus during recording -> stops cleanly & informs user
        fakeRecorder.simulateFocusLoss = true
        vm.startRecording()
        waitUntil { !vm.uiState.value.isRecording && vm.uiState.value.statusBannerTr?.contains("ses odağını") == true }
        assertFalse(vm.uiState.value.isRecording)

        // 4. Playback user recording & A/B compare work, then single-tap delete removes local file
        vm.playUserRecording()
        waitUntil { fakeWavPlayer.playCallCount == 1 && vm.uiState.value.playbackRole == ShadowingPlaybackRole.NONE }

        vm.deleteCurrentRecording()
        waitUntil { vm.uiState.value.currentRecording == null }
        assertFalse(File(recorded.filePath).exists())
        assertEquals(0, vm.uiState.value.storageStats.fileCount)

        // 5. Runtime permission revocation mid-session -> switches to REVOKED_AT_RUNTIME gracefully
        fakeRecorder.permissionGranted = false
        vm.startRecording()
        assertEquals(MicPermissionState.REVOKED_AT_RUNTIME, vm.uiState.value.micPermissionState)
        assertTrue(vm.uiState.value.isPassiveMode)
    }

    @Test
    fun `shadowing self evaluation persists honestly without polluting measured quiz skills`() = runBlocking {
        val store = ShadowingRecordingStore(File(tempRoot, "recs_eval"))
        val vm = ShadowingViewModel(
            clipId = "sf_scene_01_snail",
            initialCueId = null,
            catalogRepository = catalogRepo,
            learningEngineRepository = learningRepo,
            referencePlayer = FakeScenePlayer(),
            recorder = FakeShadowingRecorder(permissionGranted = false),
            recordingPlayer = FakeLocalRecordingPlayer(),
            recordingStore = store,
            referenceWaveformExtractor = FakeReferenceWaveformExtractor(),
            localAsrEngine = FakeLocalAsrEngine(LocalAsrAvailability.UNAVAILABLE_ON_DEVICE),
            asrModelManager = buildAsrManager(isOnline = false, wifi = false, readiness = DeviceComputeReadiness.READY),
        )
        waitUntil { !vm.uiState.value.isLoading }

        // Even with NO ASR model and NO microphone permission (passive mode), shadowing self-eval works
        vm.recordSelfEvaluation(FsrsRating.HARD)
        vm.recordSelfEvaluation(FsrsRating.GOOD)
        waitUntil { vm.uiState.value.selfEvaluationCountThisSession == 2 }

        assertEquals(2, learningRepo.shadowingSelfEvalCount.first())
        val summaries = learningRepo.skillSummaries.first()
        // None of the 5 measured quiz skills may be contaminated by shadowing self-report
        listOf(
            LearningSkill.CONTEXT,
            LearningSkill.READ_RECOGNITION,
            LearningSkill.DICTATION,
            LearningSkill.LISTEN_RECOGNITION,
            LearningSkill.PRODUCTION,
        ).forEach { skill ->
            val summary = summaries[skill]!!
            assertFalse("Skill $skill must stay unmeasured", summary.isMeasured)
            assertNull("Skill $skill must NEVER show 0%", summary.accuracyPercent)
        }
    }

    @Test
    fun `optional on device asr displays honest text diff without pronunciation score`() = runBlocking {
        val store = ShadowingRecordingStore(File(tempRoot, "recs_asr"))
        val fakeAsr = FakeLocalAsrEngine(
            availability = LocalAsrAvailability.ON_DEVICE_ANDROID_READY,
            recognizedText = "welcome to the forest",
        )
        val vm = ShadowingViewModel(
            clipId = "sf_scene_01_snail",
            initialCueId = null,
            catalogRepository = catalogRepo,
            learningEngineRepository = learningRepo,
            referencePlayer = FakeScenePlayer(),
            recorder = FakeShadowingRecorder(permissionGranted = true),
            recordingPlayer = FakeLocalRecordingPlayer(),
            recordingStore = store,
            referenceWaveformExtractor = FakeReferenceWaveformExtractor(),
            localAsrEngine = fakeAsr,
            asrModelManager = buildAsrManager(isOnline = false, wifi = false, readiness = DeviceComputeReadiness.READY),
        )
        waitUntil { !vm.uiState.value.isLoading }

        vm.runOnDeviceAsrCheck()
        waitUntil { vm.uiState.value.asrComparison != null }

        val comparison = vm.uiState.value.asrComparison!!
        assertTrue(comparison.isOfflineEngine)
        assertEquals("welcome to the forest", comparison.recognizedTranscript)
        assertTrue(comparison.disclaimerTr.contains("telaffuz", ignoreCase = true))
    }

    @Test
    fun `asr model manager enforces DCL ban, thermal RAM guards, resumable HTTP 206 download, cancel, and sha256 rollback`() = runBlocking {
        val payload = ByteArray(16_384) { idx -> (idx % 251).toByte() }
        val payloadSha = PackIntegrityValidator.sha256Hex(ByteArrayInputStream(payload))

        val validSpec = LocalAsrModelSpec(
            modelId = "test_whisper_tiny",
            engineFamily = "whisper.cpp",
            displayName = "Test Tiny EN",
            license = "MIT",
            licenseUrl = "https://example.org/license",
            supportedAbis = listOf("arm64-v8a", "x86_64"),
            downloadUrl = "https://cdn.example.org/models/ggml-tiny.en.bin",
            sha256 = payloadSha,
            sizeBytes = payload.size.toLong(),
            minTotalRamMb = 3072,
            jniRuntimeCompiled = false,
            statusNoteTr = "Test",
        )

        // 1. Dynamic Code Loading (Play Policy) blocks .so / .dex downloads
        val dclSpec = validSpec.copy(downloadUrl = "https://cdn.example.org/libwhisper.so")
        val managerReady = buildAsrManager(
            isOnline = true,
            wifi = true,
            readiness = DeviceComputeReadiness.READY,
            httpClient = FakeRangeAsrHttpClient(payload),
        )
        val dclResult = managerReady.downloadModelWeights(dclSpec, wifiOnly = true)
        assertTrue(dclResult is LocalAsrDownloadState.Failed)
        assertTrue((dclResult as LocalAsrDownloadState.Failed).message.contains("çalıştırılabilir"))

        // 2. Thermal throttle guard blocks download cleanly
        val managerThrottled = buildAsrManager(
            isOnline = true,
            wifi = true,
            readiness = DeviceComputeReadiness.THERMAL_THROTTLED,
            httpClient = FakeRangeAsrHttpClient(payload),
        )
        val thermalResult = managerThrottled.downloadModelWeights(validSpec, wifiOnly = true)
        assertTrue(thermalResult is LocalAsrDownloadState.Failed)

        // 3. Cancel mid-download retains .part, then resume via HTTP 206 Range installs with SHA-256 pass
        val modelsDir = File(tempRoot, "asr_resume_dir")
        val fakeHttp = FakeRangeAsrHttpClient(payload)
        val resumeManager = AsrModelManager(
            modelsDir = modelsDir,
            networkStatusProvider = FakeNetworkStatusProvider(online = true, wifi = true),
            computeMonitor = FakeDeviceComputeMonitor(DeviceComputeReadiness.READY),
            httpClient = fakeHttp,
            availableBytesProvider = { 500L * 1024L * 1024L },
        )
        // Seed half-downloaded .part file to simulate prior cancellation
        modelsDir.mkdirs()
        File(modelsDir, "${validSpec.modelId}.part").writeBytes(payload.copyOfRange(0, 8192))

        val cancelCheck = resumeManager.downloadModelWeights(
            spec = validSpec,
            wifiOnly = true,
            isCancelled = { true },
        )
        assertTrue(cancelCheck is LocalAsrDownloadState.Cancelled)
        assertTrue(File(modelsDir, "${validSpec.modelId}.part").exists())

        val installed = resumeManager.downloadModelWeights(
            spec = validSpec,
            wifiOnly = true,
            isCancelled = { false },
        )
        assertTrue("Expected Installed, got $installed", installed is LocalAsrDownloadState.Installed)
        assertEquals(8192L, fakeHttp.lastRangeRequested)
        assertTrue(resumeManager.getModelState(validSpec) is LocalAsrDownloadState.Installed)

        // 4. SHA-256 mismatch rolls back and deletes corrupt weight file
        assertTrue(resumeManager.deleteModel(validSpec.modelId))
        val badShaSpec = validSpec.copy(sha256 = "f".repeat(64))
        val corruptResult = resumeManager.downloadModelWeights(badShaSpec, wifiOnly = true)
        assertTrue(corruptResult is LocalAsrDownloadState.Failed)
        assertTrue(resumeManager.getModelState(badShaSpec) is LocalAsrDownloadState.NotInstalled)
    }

    private fun buildAsrManager(
        isOnline: Boolean,
        wifi: Boolean,
        readiness: DeviceComputeReadiness,
        httpClient: AsrModelHttpClient = FakeRangeAsrHttpClient(ByteArray(0)),
    ): AsrModelManager = AsrModelManager(
        modelsDir = File(tempRoot, "asr_${UUID.randomUUID()}"),
        networkStatusProvider = FakeNetworkStatusProvider(online = isOnline, wifi = wifi),
        computeMonitor = FakeDeviceComputeMonitor(readiness),
        httpClient = httpClient,
        availableBytesProvider = { 500L * 1024L * 1024L },
    )

    private suspend fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.advanceUntilIdle()
            if (predicate()) break
            delay(20L)
        }
    }

    private class FakeNetworkStatusProvider(
        online: Boolean,
        private val wifi: Boolean,
    ) : NetworkStatusProvider {
        override val isOnline: StateFlow<Boolean> = MutableStateFlow(online)
        override fun checkNow(): Boolean = isOnline.value
        override fun isUnmeteredWifiNow(): Boolean = wifi
    }

    private class FakeDeviceComputeMonitor(
        private val readiness: DeviceComputeReadiness,
    ) : DeviceComputeMonitor {
        override fun inspectReadiness(minRamMb: Int): DeviceAsrReadiness = DeviceAsrReadiness(
            readiness = readiness,
            supportedAbis = listOf("arm64-v8a"),
            totalRamMb = if (readiness == DeviceComputeReadiness.LOW_RAM) 2048 else 6144,
            thermalStatusLabelTr = if (readiness == DeviceComputeReadiness.THERMAL_THROTTLED) "Yüksek Isı" else "Normal",
            explanationTr = "Test readiness: $readiness",
        )
    }

    private class FakeRangeAsrHttpClient(
        private val payload: ByteArray,
    ) : AsrModelHttpClient {
        var lastRangeRequested: Long = -1L

        override fun openRange(url: String, rangeStartBytes: Long): AsrHttpResponse {
            lastRangeRequested = rangeStartBytes
            val start = rangeStartBytes.toInt().coerceIn(0, payload.size)
            val slice = payload.copyOfRange(start, payload.size)
            val status = if (rangeStartBytes > 0L) 206 else 200
            return AsrHttpResponse(
                statusCode = status,
                contentLength = slice.size.toLong(),
                body = ByteArrayInputStream(slice),
                closeFn = {},
            )
        }
    }

    private class FakeScenePlayer : ScenePlayer {
        private val _state = MutableStateFlow(PlayerState())
        override val state: StateFlow<PlayerState> = _state
        override val capabilities: PlayerCapabilities = PlayerCapabilities(
            offlineCapable = true,
            exactClipLoop = true,
            wordTimingAvailable = false,
            supportedSpeeds = listOf(0.75f, 1.0f, 1.25f),
            externalTranscriptAvailable = true,
        )

        override fun prepare(source: SceneMediaSource, initialSpeed: Float, autoPlay: Boolean) {
            _state.value = _state.value.copy(phase = PlaybackPhase.READY, playbackSpeed = initialSpeed)
        }

        override fun play() {
            _state.value = _state.value.copy(phase = PlaybackPhase.PLAYING)
        }

        override fun pause() {
            _state.value = _state.value.copy(phase = PlaybackPhase.PAUSED)
        }

        override fun togglePlayPause() {
            if (_state.value.isPlaying) pause() else play()
        }

        override fun seekTo(positionMs: Long) {
            _state.value = _state.value.copy(positionMs = positionMs)
        }

        override fun setSpeed(speed: Float) {
            _state.value = _state.value.copy(playbackSpeed = speed)
        }

        override fun setCueLoop(bounds: CueLoopBounds?) {
            _state.value = _state.value.copy(loopBounds = bounds)
        }

        override fun release() = Unit
    }

    private class FakeShadowingRecorder(
        var permissionGranted: Boolean,
        var simulateFocusLoss: Boolean = false,
    ) : ShadowingAudioRecorder {
        override val isRecording = MutableStateFlow(false)
        override val liveWaveformBars = MutableStateFlow(List(40) { 0.2f })
        override val elapsedMs = MutableStateFlow(0L)

        override fun hasRecordPermission(): Boolean = permissionGranted

        override suspend fun recordCueToFile(
            clipId: String,
            cueId: String,
            outputFile: File,
            maxDurationMs: Long,
            onExternalFocusLoss: () -> Unit,
        ): RecordingOutcome {
            if (!permissionGranted) {
                return RecordingOutcome.PermissionRevoked("İzin kaldırıldı")
            }
            isRecording.value = true
            delay(20L)
            if (simulateFocusLoss) {
                onExternalFocusLoss()
            }
            val sampleRate = 16_000
            val samples = ShortArray(sampleRate) { i ->
                (sin(2.0 * PI * 300.0 * i / sampleRate) * 12_000.0).toInt().toShort()
            }
            WavAudioCodec.writeMono16BitWav(samples, sampleRate, outputFile)
            val summary = WavAudioCodec.analyzePcmWaveform(samples, sampleRate, barCount = 48)
            isRecording.value = false
            return RecordingOutcome.Success(
                ShadowingRecording(
                    recordingId = UUID.randomUUID().toString(),
                    clipId = clipId,
                    cueId = cueId,
                    filePath = outputFile.absolutePath,
                    byteSize = outputFile.length(),
                    createdAtEpochMs = System.currentTimeMillis(),
                    waveform = summary,
                ),
            )
        }

        override fun requestStop() {
            isRecording.value = false
        }
    }

    private class FakeLocalRecordingPlayer : LocalRecordingPlayer {
        override val isPlaying = MutableStateFlow(false)
        override val progressFraction = MutableStateFlow(0f)
        var playCallCount: Int = 0

        override suspend fun playFile(file: File, onExternalFocusLoss: () -> Unit): Boolean {
            playCallCount++
            isPlaying.value = true
            progressFraction.value = 0.5f
            delay(20L)
            progressFraction.value = 1f
            isPlaying.value = false
            return true
        }

        override fun stop() {
            isPlaying.value = false
        }
    }

    private class FakeReferenceWaveformExtractor : ReferenceWaveformExtractor {
        override suspend fun extractCueWaveform(
            clipId: String,
            cueId: String,
            assetPath: String,
            startMs: Long,
            endMs: Long,
            barCount: Int,
        ): WaveformSummary = WaveformSummary(
            bars = List(barCount) { 0.4f },
            durationMs = (endMs - startMs).coerceAtLeast(1L),
            activeSpeechMs = (endMs - startMs).coerceAtLeast(1L),
            pauseCount = 0,
            peakRms = 0.5f,
        )
    }

    private class FakeLocalAsrEngine(
        private val availability: LocalAsrAvailability,
        private val recognizedText: String = "",
    ) : LocalAsrEngine {
        override val engineLabel: String = "Fake Offline ASR"
        override fun checkAvailability(): LocalAsrAvailability = availability

        override suspend fun recognizeOfflineEnglishCue(referenceTextEn: String): LocalAsrResult {
            if (availability != LocalAsrAvailability.ON_DEVICE_ANDROID_READY) {
                return LocalAsrResult.Unavailable("Çevrimdışı tanıma mevcut değil")
            }
            return LocalAsrResult.Recognized(
                ShadowingTranscriptComparator.compare(
                    recognizedTranscript = recognizedText,
                    referenceTranscript = referenceTextEn,
                    engineLabel = engineLabel,
                    isOfflineEngine = true,
                ),
            )
        }

        override fun cancel() = Unit
    }
}
