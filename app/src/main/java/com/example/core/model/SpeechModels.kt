package com.example.core.model

/**
 * Immutable domain models for Stage A6: Shadowing Studio, PCM Waveform Analysis,
 * Audio Focus / Permission states, and Optional On-Device ASR.
 *
 * Honesty Contract (04, 06, 07):
 * - ASR text matching is NEVER presented as a pronunciation or fluency percentage.
 * - Unmeasured speaking skills are NEVER shown as 0%.
 * - YouTube audio is NEVER captured or separated.
 */
enum class MicPermissionState {
    UNKNOWN,
    GRANTED,
    DENIED_PASSIVE_MODE,
    REVOKED_AT_RUNTIME,
}

enum class ShadowingCapturePhase {
    IDLE,
    RECORDING,
    PROCESSING,
    ERROR,
}

enum class ShadowingPlaybackRole {
    NONE,
    REFERENCE_CUE,
    USER_RECORDING,
    AB_SEQUENCE_REFERENCE,
    AB_SEQUENCE_PAUSE,
    AB_SEQUENCE_USER,
}

/**
 * Real measured audio waveform envelope & speech-rhythm metrics extracted from 16kHz PCM audio.
 * Contains objective duration, RMS energy bars, and detected pauses — NEVER a fake pronunciation score.
 */
data class WaveformSummary(
    val bars: List<Float>,
    val durationMs: Long,
    val activeSpeechMs: Long,
    val pauseCount: Int,
    val peakRms: Float,
    val sampleRateHz: Int = 16_000,
) {
    val hasAudibleSignal: Boolean
        get() = peakRms >= 0.015f && activeSpeechMs >= 150L
}

data class ShadowingRecording(
    val recordingId: String,
    val clipId: String,
    val cueId: String,
    val filePath: String,
    val byteSize: Long,
    val createdAtEpochMs: Long,
    val waveform: WaveformSummary,
)

/**
 * Objective pacing comparison between the licensed reference cue duration and the user's recording.
 */
data class ShadowingPacingComparison(
    val referenceDurationMs: Long,
    val userDurationMs: Long,
    val durationRatio: Float,
    val userPauseCount: Int,
    val pacingLabelTr: String,
)

enum class LocalAsrAvailability {
    ON_DEVICE_ANDROID_READY,
    UNAVAILABLE_ON_DEVICE,
    DISABLED_THERMAL_OR_RAM_GUARD,
    MODEL_NOT_INSTALLED,
}

/**
 * Honest ASR transcript comparison result.
 * Explicitly labeled as TEXT recognition alignment, NOT pronunciation scoring.
 */
data class ShadowingAsrComparison(
    val recognizedTranscript: String,
    val referenceTranscript: String,
    val evaluation: DictationEvaluation,
    val engineLabel: String,
    val isOfflineEngine: Boolean,
    val disclaimerTr: String = "Yalnızca yerel konuşma-metin eşleşmesidir; telaffuz veya aksan puanı değildir.",
)

/**
 * Open-licensed local ASR model pack metadata (whisper.cpp / sherpa-onnx spike spec).
 * Runtime JNI execution stays cleanly gated until physical-device thermal/RAM/WER benchmark passes.
 */
data class LocalAsrModelSpec(
    val modelId: String,
    val engineFamily: String,
    val displayName: String,
    val license: String,
    val licenseUrl: String,
    val supportedAbis: List<String>,
    val downloadUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val minTotalRamMb: Int,
    val jniRuntimeCompiled: Boolean,
    val statusNoteTr: String,
)

enum class DeviceComputeReadiness {
    READY,
    LOW_RAM,
    THERMAL_THROTTLED,
    UNSUPPORTED_ABI,
}

data class DeviceAsrReadiness(
    val readiness: DeviceComputeReadiness,
    val supportedAbis: List<String>,
    val totalRamMb: Int,
    val thermalStatusLabelTr: String,
    val explanationTr: String,
)

sealed interface LocalAsrDownloadState {
    data object NotInstalled : LocalAsrDownloadState
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : LocalAsrDownloadState
    data object Cancelled : LocalAsrDownloadState
    data class Installed(val modelId: String, val filePath: String, val sha256: String) : LocalAsrDownloadState
    data class Failed(val message: String) : LocalAsrDownloadState
}
