package com.example.core.speech

import com.example.core.model.ShadowingPacingComparison
import com.example.core.model.WaveformSummary
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure Kotlin 16 kHz / 16-bit signed mono PCM WAV codec & real RMS waveform analyzer.
 * Computes objective energy bars, active speech duration, pause count, and pacing ratio —
 * never fabricates pronunciation or fluency percentages.
 */
object WavAudioCodec {

    const val DEFAULT_SAMPLE_RATE_HZ = 16_000
    const val CHANNELS_MONO = 1
    const val BITS_PER_SAMPLE = 16
    private const val WAV_HEADER_BYTES = 44

    /**
     * Atomically writes 16-bit signed PCM [samples] as a standard RIFF WAV file to [targetFile].
     */
    fun writeMono16BitWav(
        samples: ShortArray,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        targetFile: File,
    ) {
        targetFile.parentFile?.mkdirs()
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        val dataBytes = samples.size * 2
        val byteRate = sampleRateHz * CHANNELS_MONO * (BITS_PER_SAMPLE / 8)
        val blockAlign = CHANNELS_MONO * (BITS_PER_SAMPLE / 8)

        val header = ByteBuffer.allocate(WAV_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1.toShort()) // AudioFormat = 1 (PCM)
            putShort(CHANNELS_MONO.toShort())
            putInt(sampleRateHz)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(BITS_PER_SAMPLE.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }.array()

        val pcmBuffer = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            pcmBuffer.putShort(s)
        }

        FileOutputStream(tmpFile).use { out ->
            out.write(header)
            out.write(pcmBuffer.array())
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }

    /**
     * Reads a standard 16-bit mono PCM WAV file into [ShortArray] + sample rate.
     * Returns null if header or format is invalid/corrupted.
     */
    fun readMono16BitWav(file: File): Pair<ShortArray, Int>? {
        if (!file.exists() || file.length() < WAV_HEADER_BYTES) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (bytes.size < WAV_HEADER_BYTES) return null

        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return null

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val audioFormat = buf.getShort(20).toInt()
        val channels = buf.getShort(22).toInt()
        val sampleRate = buf.getInt(24)
        val bitsPerSample = buf.getShort(34).toInt()
        if (audioFormat != 1 || channels != 1 || bitsPerSample != 16 || sampleRate <= 0) {
            return null
        }

        // Locate "data" chunk defensively (handles optional metadata chunks)
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(offset + 4).coerceAtLeast(0)
            val dataStart = offset + 8
            if (chunkId == "data") {
                val safeBytes = chunkSize.coerceAtMost((bytes.size - dataStart).coerceAtLeast(0))
                val sampleCount = safeBytes / 2
                val samples = ShortArray(sampleCount)
                for (i in 0 until sampleCount) {
                    samples[i] = buf.getShort(dataStart + i * 2)
                }
                return samples to sampleRate
            }
            offset = dataStart + chunkSize + (chunkSize % 2)
        }
        return null
    }

    /**
     * Computes a normalized RMS amplitude bar waveform plus objective active speech duration
     * and internal pause count from raw 16-bit PCM samples.
     */
    fun analyzePcmWaveform(
        samples: ShortArray,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
        barCount: Int = 48,
    ): WaveformSummary {
        val safeBarCount = barCount.coerceIn(12, 96)
        if (samples.isEmpty() || sampleRateHz <= 0) {
            return WaveformSummary(
                bars = List(safeBarCount) { 0f },
                durationMs = 0L,
                activeSpeechMs = 0L,
                pauseCount = 0,
                peakRms = 0f,
                sampleRateHz = sampleRateHz.coerceAtLeast(1),
            )
        }

        val durationMs = (samples.size.toLong() * 1000L) / sampleRateHz.toLong()
        val rawBars = FloatArray(safeBarCount)
        var peakRms = 0f

        for (b in 0 until safeBarCount) {
            val startIdx = (b.toLong() * samples.size / safeBarCount).toInt()
            val endIdx = (((b + 1).toLong() * samples.size) / safeBarCount).toInt()
                .coerceAtLeast(startIdx + 1)
                .coerceAtMost(samples.size)
            val rms = computeRms(samples, startIdx, endIdx)
            rawBars[b] = rms
            if (rms > peakRms) peakRms = rms
        }

        // Normalize gently against peak so quiet voices remain visible while preserving true silence
        val normScale = if (peakRms > 0.02f) peakRms else 1f
        val normalizedBars = rawBars.map { rms ->
            if (peakRms < 0.008f) {
                0.04f
            } else {
                (rms / normScale).coerceIn(0.05f, 1f)
            }
        }

        // Frame-based energy analysis (50 ms frames) for objective active speech & internal pauses
        val frameSize = max(1, sampleRateHz / 20) // 50 ms
        val frameCount = max(1, (samples.size + frameSize - 1) / frameSize)
        val speechThreshold = max(0.015f, peakRms * 0.14f)

        val frameActive = BooleanArray(frameCount)
        var activeFrames = 0
        for (f in 0 until frameCount) {
            val start = f * frameSize
            val end = (start + frameSize).coerceAtMost(samples.size)
            val rms = computeRms(samples, start, end)
            val active = rms >= speechThreshold
            frameActive[f] = active
            if (active) activeFrames++
        }

        // Count internal silent gaps >= 200 ms (4 frames) strictly between speech segments
        val firstActive = frameActive.indexOfFirst { it }
        val lastActive = frameActive.indexOfLast { it }
        var pauseCount = 0
        if (firstActive >= 0 && lastActive > firstActive) {
            var consecutiveSilent = 0
            for (f in firstActive..lastActive) {
                if (!frameActive[f]) {
                    consecutiveSilent++
                } else {
                    if (consecutiveSilent >= 4) {
                        pauseCount++
                    }
                    consecutiveSilent = 0
                }
            }
        }

        val activeSpeechMs = (activeFrames.toLong() * 50L).coerceAtMost(durationMs)
        return WaveformSummary(
            bars = normalizedBars,
            durationMs = durationMs,
            activeSpeechMs = activeSpeechMs,
            pauseCount = pauseCount,
            peakRms = peakRms,
            sampleRateHz = sampleRateHz,
        )
    }

    /**
     * Computes instantaneous RMS amplitude (0f..1f) of a short live PCM buffer chunk.
     */
    fun computeChunkAmplitude(buffer: ShortArray, count: Int): Float {
        val safeCount = count.coerceIn(0, buffer.size)
        if (safeCount == 0) return 0f
        val rms = computeRms(buffer, 0, safeCount)
        // Mild log-like boost for natural visual meter response
        return sqrt(rms.coerceIn(0f, 1f)).coerceIn(0.04f, 1f)
    }

    /**
     * Objective duration & pause pacing comparison against the reference cue.
     * Strictly avoids fake pronunciation percentages.
     */
    fun comparePacing(
        referenceDurationMs: Long,
        userWaveform: WaveformSummary,
    ): ShadowingPacingComparison {
        val safeRef = referenceDurationMs.coerceAtLeast(1L)
        val userMs = userWaveform.durationMs.coerceAtLeast(0L)
        val ratio = userMs.toFloat() / safeRef.toFloat()
        val labelTr = when {
            !userWaveform.hasAudibleSignal -> "Çok düşük ses algılandı — mikrofona biraz daha yakın konuşun"
            ratio < 0.70f -> "Referanstan belirgin hızlı (${formatSec(userMs)} / ${formatSec(safeRef)})"
            ratio > 1.35f -> "Referanstan yavaş veya uzun duraklamalı (${formatSec(userMs)} / ${formatSec(safeRef)})"
            else -> "Ritim süresi referansa yakın (${formatSec(userMs)} / ${formatSec(safeRef)})"
        }
        return ShadowingPacingComparison(
            referenceDurationMs = safeRef,
            userDurationMs = userMs,
            durationRatio = ratio,
            userPauseCount = userWaveform.pauseCount,
            pacingLabelTr = labelTr,
        )
    }

    private fun formatSec(ms: Long): String {
        val sec = ms / 1000.0
        return String.format(java.util.Locale.US, "%.1f sn", sec)
    }

    private fun computeRms(samples: ShortArray, start: Int, end: Int): Float {
        if (end <= start) return 0f
        var sumSq = 0.0
        for (i in start until end) {
            val normalized = samples[i].toDouble() / 32768.0
            sumSq += normalized * normalized
        }
        return sqrt(sumSq / (end - start)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Helper to concatenate recorded PCM buffers cleanly without intermediate GC churn.
     */
    class PcmShortAccumulator(initialCapacitySamples: Int = DEFAULT_SAMPLE_RATE_HZ * 4) {
        private val stream = ByteArrayOutputStream(initialCapacitySamples * 2)
        var totalSamples: Int = 0
            private set

        fun append(samples: ShortArray, count: Int) {
            val safeCount = count.coerceIn(0, samples.size)
            if (safeCount == 0) return
            val bytes = ByteArray(safeCount * 2)
            for (i in 0 until safeCount) {
                val v = samples[i].toInt()
                bytes[i * 2] = (v and 0xFF).toByte()
                bytes[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
            }
            stream.write(bytes)
            totalSamples += safeCount
        }

        fun toShortArray(): ShortArray {
            val raw = stream.toByteArray()
            val count = raw.size / 2
            val out = ShortArray(count)
            val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) {
                out[i] = buf.getShort(i * 2)
            }
            return out
        }

        fun maxAbsSample(): Int {
            val arr = toShortArray()
            var peak = 0
            for (s in arr) {
                val a = abs(s.toInt())
                if (a > peak) peak = a
            }
            return peak
        }
    }
}
