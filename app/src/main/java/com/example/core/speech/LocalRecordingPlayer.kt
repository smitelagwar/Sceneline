package com.example.core.speech

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Plays back a user's app-private local shadowing WAV recording with real progress tracking
 * and exclusive audio focus handling. Strictly isolated from licensed Media3 reference playback.
 */
interface LocalRecordingPlayer {
    val isPlaying: StateFlow<Boolean>
    val progressFraction: StateFlow<Float>

    suspend fun playFile(
        file: File,
        onExternalFocusLoss: () -> Unit = {},
    ): Boolean

    fun stop()
}

class AndroidWavAudioTrackPlayer(
    private val audioFocusController: AudioFocusController,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LocalRecordingPlayer {

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _progressFraction = MutableStateFlow(0f)
    override val progressFraction: StateFlow<Float> = _progressFraction.asStateFlow()

    private val stopRequested = AtomicBoolean(false)
    @Volatile
    private var activeTrack: AudioTrack? = null

    override suspend fun playFile(
        file: File,
        onExternalFocusLoss: () -> Unit,
    ): Boolean = withContext(ioDispatcher) {
        val decoded = WavAudioCodec.readMono16BitWav(file) ?: return@withContext false
        val (samples, sampleRateHz) = decoded
        if (samples.isEmpty()) return@withContext false

        stopRequested.set(false)
        val granted = audioFocusController.requestExclusiveFocus {
            stopRequested.set(true)
            runCatching { activeTrack?.pause() }
            runCatching { activeTrack?.flush() }
            onExternalFocusLoss()
        }
        if (!granted) return@withContext false

        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) {
            audioFocusController.abandonFocus()
            return@withContext false
        }

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBuffer * 2, 4096))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeTrack = track
        return@withContext try {
            _progressFraction.value = 0f
            _isPlaying.value = true
            track.play()

            val chunkSize = 1024
            var offset = 0
            while (offset < samples.size && !stopRequested.get() && isActive) {
                val count = minOf(chunkSize, samples.size - offset)
                val written = track.write(samples, offset, count)
                if (written < 0) break
                offset += written
                _progressFraction.value = (offset.toFloat() / samples.size.toFloat()).coerceIn(0f, 1f)
            }
            if (!stopRequested.get()) {
                _progressFraction.value = 1f
            }
            !stopRequested.get()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        } finally {
            _isPlaying.value = false
            _progressFraction.value = 0f
            activeTrack = null
            runCatching { track.stop() }
            runCatching { track.release() }
            audioFocusController.abandonFocus()
        }
    }

    override fun stop() {
        stopRequested.set(true)
        runCatching { activeTrack?.pause() }
        runCatching { activeTrack?.flush() }
    }
}
