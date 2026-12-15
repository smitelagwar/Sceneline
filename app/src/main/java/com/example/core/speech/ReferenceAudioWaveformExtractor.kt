package com.example.core.speech

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.core.model.WaveformSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * Decodes real PCM amplitude bars from the licensed bundled MP4 clip's audio track
 * strictly within [startMs, endMs] using Android's MediaExtractor + MediaCodec.
 *
 * Honesty contract:
 * - Only operates on LICENSED_MEDIA assets (never YouTube).
 * - If hardware/software AAC decode is unavailable (e.g., JVM test runner), returns null —
 *   NEVER synthesizes random/fake waveform bars.
 */
interface ReferenceWaveformExtractor {
    suspend fun extractCueWaveform(
        clipId: String,
        cueId: String,
        assetPath: String,
        startMs: Long,
        endMs: Long,
        barCount: Int = 48,
    ): WaveformSummary?
}

class AndroidReferenceWaveformExtractor(
    private val context: Context,
) : ReferenceWaveformExtractor {

    private val cache = ConcurrentHashMap<String, WaveformSummary>()

    override suspend fun extractCueWaveform(
        clipId: String,
        cueId: String,
        assetPath: String,
        startMs: Long,
        endMs: Long,
        barCount: Int,
    ): WaveformSummary? {
        if (endMs <= startMs) return null
        val cacheKey = "$clipId|$cueId|$startMs|$endMs|$barCount"
        cache[cacheKey]?.let { return it }

        return withContext(Dispatchers.IO) {
            val extracted = runCatching {
                decodeAssetAudioWindow(assetPath, startMs, endMs, barCount)
            }.getOrNull()
            if (extracted != null) {
                cache[cacheKey] = extracted
            }
            extracted
        }
    }

    private fun decodeAssetAudioWindow(
        assetPath: String,
        startMs: Long,
        endMs: Long,
        barCount: Int,
    ): WaveformSummary? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val afd = context.assets.openFd(assetPath)
        return try {
            extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return null

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                44_100
            }
            val channelCount = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            extractor.selectTrack(audioTrackIndex)
            val startUs = (startMs * 1000L).coerceAtLeast(0L)
            val endUs = endMs * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            val accumulator = WavAudioCodec.PcmShortAccumulator()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var guardIterations = 0
            val maxIterations = 2500

            while (!outputDone && guardIterations < maxIterations) {
                guardIterations++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            val sampleTimeUs = extractor.sampleTime
                            if (sampleSize < 0 || sampleTimeUs > endUs + 120_000L) {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTimeUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 &&
                        bufferInfo.presentationTimeUs in (startUs - 80_000L)..(endUs + 80_000L)
                    ) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frameShorts = ShortArray(shortBuf.remaining())
                        shortBuf.get(frameShorts)

                        // Downmix to mono & decimate lightly if >16kHz to keep RAM small
                        val step = maxOf(1, sampleRate / 16_000) * channelCount
                        val monoCount = (frameShorts.size + step - 1) / step
                        val mono = ShortArray(monoCount)
                        var outPos = 0
                        var idx = 0
                        while (idx < frameShorts.size && outPos < monoCount) {
                            mono[outPos++] = frameShorts[idx]
                            idx += step
                        }
                        accumulator.append(mono, outPos)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            val samples = accumulator.toShortArray()
            if (samples.isEmpty()) return null
            val effectiveRate = (sampleRate / maxOf(1, sampleRate / 16_000)).coerceAtLeast(8_000)
            WavAudioCodec.analyzePcmWaveform(
                samples = samples,
                sampleRateHz = effectiveRate,
                barCount = barCount,
            ).copy(durationMs = endMs - startMs)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { afd.close() }
        }
    }
}
