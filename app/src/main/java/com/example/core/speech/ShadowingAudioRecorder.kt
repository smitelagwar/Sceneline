package com.example.core.speech

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.core.model.ShadowingRecording
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

sealed interface RecordingOutcome {
    data class Success(val recording: ShadowingRecording) : RecordingOutcome
    data class PermissionRevoked(val reasonTr: String) : RecordingOutcome
    data class AudioFocusDenied(val reasonTr: String) : RecordingOutcome
    data class Error(val reasonTr: String) : RecordingOutcome
}

/**
 * Abstraction for foreground-only, user-initiated microphone recording during shadowing.
 * Allows deterministic JVM/Robolectric testing via fake implementations.
 */
interface ShadowingAudioRecorder {
    val isRecording: StateFlow<Boolean>
    val liveWaveformBars: StateFlow<List<Float>>
    val elapsedMs: StateFlow<Long>

    fun hasRecordPermission(): Boolean

    suspend fun recordCueToFile(
        clipId: String,
        cueId: String,
        outputFile: File,
        maxDurationMs: Long = DEFAULT_MAX_RECORDING_MS,
        onExternalFocusLoss: () -> Unit = {},
    ): RecordingOutcome

    fun requestStop()

    companion object {
        const val DEFAULT_MAX_RECORDING_MS = 20_000L
        const val LIVE_BAR_COUNT = 40
    }
}

/**
 * Native Android [AudioRecord] 16kHz 16-bit mono PCM recorder.
 * - Re-checks RECORD_AUDIO permission right before every capture (handles runtime revoke).
 * - Requests exclusive transient audio focus and stops cleanly if another app takes focus.
 * - Streams live RMS energy bars for real-time Canvas feedback.
 * - Always releases native AudioRecord and abandons audio focus in `finally`.
 */
class AndroidPcmShadowingRecorder(
    private val context: Context,
    private val audioFocusController: AudioFocusController,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ShadowingAudioRecorder {

    private val _isRecording = MutableStateFlow(false)
    override val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _liveWaveformBars = MutableStateFlow(List(ShadowingAudioRecorder.LIVE_BAR_COUNT) { 0.06f })
    override val liveWaveformBars: StateFlow<List<Float>> = _liveWaveformBars.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    override val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val stopRequested = AtomicBoolean(false)

    override fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    override fun requestStop() {
        stopRequested.set(true)
    }

    @SuppressLint("MissingPermission")
    override suspend fun recordCueToFile(
        clipId: String,
        cueId: String,
        outputFile: File,
        maxDurationMs: Long,
        onExternalFocusLoss: () -> Unit,
    ): RecordingOutcome {
        if (!hasRecordPermission()) {
            return RecordingOutcome.PermissionRevoked(
                "Mikrofon izni verilmedi veya çalışma zamanında kaldırıldı. Pasif gölgeleme modu kullanılabilir.",
            )
        }

        stopRequested.set(false)
        val focusGranted = audioFocusController.requestExclusiveFocus {
            stopRequested.set(true)
            onExternalFocusLoss()
        }
        if (!focusGranted) {
            return RecordingOutcome.AudioFocusDenied(
                "Başka bir uygulama ses odağını kullanıyor. Kayıt başlatılamadı.",
            )
        }

        val sampleRate = WavAudioCodec.DEFAULT_SAMPLE_RATE_HZ
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufBytes = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBufBytes <= 0) {
            audioFocusController.abandonFocus()
            return RecordingOutcome.Error("Bu cihazda 16 kHz mono mikrofon tamponu başlatılamadı.")
        }

        val bufferBytes = maxOf(minBufBytes * 2, 4096)
        var audioRecord: AudioRecord? = null

        return withContext(ioDispatcher) {
            try {
                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    bufferBytes,
                )
                audioRecord = recorder
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    return@withContext RecordingOutcome.Error(
                        "Mikrofon donanımı başlatılamadı. Başka bir uygulama mikrofonu kullanıyor olabilir.",
                    )
                }

                val readBuffer = ShortArray(1024)
                val accumulator = WavAudioCodec.PcmShortAccumulator()
                val rollingBars = ArrayDeque<Float>(ShadowingAudioRecorder.LIVE_BAR_COUNT).apply {
                    repeat(ShadowingAudioRecorder.LIVE_BAR_COUNT) { addLast(0.06f) }
                }

                _elapsedMs.value = 0L
                _liveWaveformBars.value = rollingBars.toList()
                _isRecording.value = true

                val startedAtMs = System.currentTimeMillis()
                recorder.startRecording()

                val job = currentCoroutineContext()[Job]
                while (!stopRequested.get() && isActive && (job?.isActive != false)) {
                    val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
                    _elapsedMs.value = elapsed
                    if (elapsed >= maxDurationMs) {
                        break
                    }

                    val read = recorder.read(readBuffer, 0, readBuffer.size)
                    if (read > 0) {
                        accumulator.append(readBuffer, read)
                        val amp = WavAudioCodec.computeChunkAmplitude(readBuffer, read)
                        if (rollingBars.size >= ShadowingAudioRecorder.LIVE_BAR_COUNT) {
                            rollingBars.removeFirst()
                        }
                        rollingBars.addLast(amp)
                        _liveWaveformBars.value = rollingBars.toList()
                    } else if (read < 0) {
                        return@withContext RecordingOutcome.Error(
                            "Mikrofon okuma hatası (kod: $read). Kayıt sonlandırıldı.",
                        )
                    }
                }

                runCatching { recorder.stop() }
                val samples = accumulator.toShortArray()
                if (samples.isEmpty()) {
                    return@withContext RecordingOutcome.Error("Ses kaydı boş görünüyor. Tekrar deneyin.")
                }

                WavAudioCodec.writeMono16BitWav(
                    samples = samples,
                    sampleRateHz = sampleRate,
                    targetFile = outputFile,
                )
                val summary = WavAudioCodec.analyzePcmWaveform(
                    samples = samples,
                    sampleRateHz = sampleRate,
                    barCount = 48,
                )

                RecordingOutcome.Success(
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
            } catch (ce: CancellationException) {
                throw ce
            } catch (se: SecurityException) {
                RecordingOutcome.PermissionRevoked(
                    "Mikrofon izni sistem tarafından iptal edildi.",
                )
            } catch (t: Throwable) {
                RecordingOutcome.Error(
                    t.localizedMessage ?: "Mikrofon kaydı sırasında beklenmeyen bir hata oluştu.",
                )
            } finally {
                _isRecording.value = false
                runCatching { audioRecord?.stop() }
                runCatching { audioRecord?.release() }
                audioFocusController.abandonFocus()
            }
        }
    }
}
