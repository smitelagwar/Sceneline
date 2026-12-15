package com.example.core.speech

import com.example.core.model.MediaProvider
import com.example.core.model.RightsRecord
import com.example.core.model.SceneClip
import com.example.core.model.SceneCue
import com.example.core.model.TimingSource
import com.example.core.model.TokenDiffKind
import com.example.core.model.WordTiming
import com.example.data.speech.ShadowingMediaPolicy
import com.example.data.speech.ShadowingRecordingStore
import com.example.domain.timing.CueTimelineIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.sin

class SpeechAndTimingUnitTest {

    @Test
    fun `wav codec roundtrip writes valid 16khz mono pcm and detects internal pause`() {
        val dir = Files.createTempDirectory("wav_codec_test").toFile()
        try {
            val sampleRate = 16_000
            // 0.6s voiced burst + 0.4s silence + 0.6s voiced burst = 1.6s total
            val totalSamples = (sampleRate * 1.6).toInt()
            val samples = ShortArray(totalSamples) { i ->
                val tSec = i.toDouble() / sampleRate.toDouble()
                val voiced = tSec < 0.6 || tSec >= 1.0
                if (voiced) {
                    (sin(2.0 * PI * 320.0 * tSec) * 14_000.0).toInt().toShort()
                } else {
                    0
                }
            }

            val wavFile = File(dir, "sample.wav")
            WavAudioCodec.writeMono16BitWav(samples, sampleRate, wavFile)
            assertTrue(wavFile.exists())
            assertEquals(44L + samples.size * 2L, wavFile.length())

            val decoded = WavAudioCodec.readMono16BitWav(wavFile)
            assertNotNull(decoded)
            assertEquals(sampleRate, decoded!!.second)
            assertEquals(samples.size, decoded.first.size)
            assertEquals(samples[100], decoded.first[100])

            val summary = WavAudioCodec.analyzePcmWaveform(decoded.first, sampleRate, barCount = 32)
            assertEquals(32, summary.bars.size)
            assertEquals(1600L, summary.durationMs)
            assertTrue(summary.hasAudibleSignal)
            assertTrue("Expected at least 1 detected internal pause, got ${summary.pauseCount}", summary.pauseCount >= 1)

            val pacing = WavAudioCodec.comparePacing(referenceDurationMs = 1500L, userWaveform = summary)
            assertTrue(pacing.pacingLabelTr.contains("referansa yakın", ignoreCase = true))
            assertFalse(pacing.pacingLabelTr.contains("%"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `wav codec marks pure silence as non audible and rejects corrupted header`() {
        val dir = Files.createTempDirectory("wav_silence_test").toFile()
        try {
            val silent = ShortArray(8000) { 0 }
            val summary = WavAudioCodec.analyzePcmWaveform(silent, 16_000, barCount = 24)
            assertFalse(summary.hasAudibleSignal)
            assertEquals(0, summary.pauseCount)

            val badFile = File(dir, "corrupt.wav").apply { writeText("NOT_A_WAV_FILE") }
            assertNull(WavAudioCodec.readMono16BitWav(badFile))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `word level tracking requires verified forced alignment or manual timestamps and never fakes karaoke`() {
        val srtCueWithoutWordTimes = SceneCue(
            cueId = "cue_srt",
            clipId = "clip_1",
            ordinal = 1,
            startMs = 1000L,
            endMs = 3000L,
            textEn = "Come on guys",
            textTr = "Hadi çocuklar",
            speaker = null,
            timingSource = TimingSource.SRT,
            noteTr = null,
            wordTimings = listOf(
                WordTiming("cue_srt", 0, "Come", 1000L, 1500L, 0.9f),
            ),
        )
        // Even if word timings appear on an unverified SRT cue, activeWordOrdinalAt must stay null
        assertFalse(srtCueWithoutWordTimes.hasVerifiedWordTimings)
        assertNull(CueTimelineIndex.activeWordOrdinalAt(srtCueWithoutWordTimes, 1200L))

        val alignedCue = srtCueWithoutWordTimes.copy(
            cueId = "cue_aligned",
            timingSource = TimingSource.FORCED_ALIGNMENT,
            wordTimings = listOf(
                WordTiming("cue_aligned", 0, "Come", 1000L, 1450L, 0.94f),
                WordTiming("cue_aligned", 1, "on", 1450L, 1800L, 0.91f),
                WordTiming("cue_aligned", 2, "guys", null, null, null),
            ),
        )
        assertTrue(alignedCue.hasVerifiedWordTimings)
        assertEquals(0, CueTimelineIndex.activeWordOrdinalAt(alignedCue, 1200L))
        assertEquals(1, CueTimelineIndex.activeWordOrdinalAt(alignedCue, 1600L))
        // Unaligned 3rd word has null range -> returns null (never extrapolated)
        assertNull(CueTimelineIndex.activeWordOrdinalAt(alignedCue, 2200L))
    }

    @Test
    fun `shadowing media policy blocks ONLINE_YOUTUBE and unapproved clips`() {
        val baseRights = RightsRecord(
            sourceId = "src",
            sourceTitle = "Test",
            provider = MediaProvider.LICENSED_MEDIA,
            license = "CC BY 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by/4.0/",
            attribution = "Test",
            sourceUrl = "https://example.org",
            sourceSha1 = "",
            subtitleSourceUrl = "",
            subtitleRevision = "",
            subtitleSha256 = "",
            checkedAt = "2026-12-11",
            state = "APPROVED",
            canDownload = true,
            canAdapt = true,
            canDistribute = true,
            canTranslate = true,
        )
        val sampleCue = SceneCue("c1", "clip1", 1, 0L, 2000L, "Hello there.", "Merhaba.", null, TimingSource.SRT, null)
        val licensedClip = SceneClip(
            clipId = "clip1",
            sourceId = "src",
            provider = MediaProvider.LICENSED_MEDIA,
            title = "Licensed",
            subtitleTr = "Test",
            topic = "Test",
            accent = "EN-GB",
            cefrEstimate = "A2",
            durationMs = 2000L,
            originalStartMs = 0L,
            originalEndMs = 2000L,
            mediaAssetPath = "seed/media/x.mp4",
            mediaSha256 = "abc",
            mediaBytes = 100L,
            thumbAssetPath = "seed/thumbs/x.jpg",
            qualityState = "READY",
            hasWordTiming = false,
            focusExpression = "hello",
            focusNoteTr = "selam",
            cues = listOf(sampleCue),
            rights = baseRights,
        )
        assertTrue(ShadowingMediaPolicy.isClipAllowedForShadowing(licensedClip))
        assertFalse(ShadowingMediaPolicy.isClipAllowedForShadowing(licensedClip.copy(provider = MediaProvider.ONLINE_YOUTUBE)))
        assertFalse(ShadowingMediaPolicy.isClipAllowedForShadowing(licensedClip.copy(rights = baseRights.copy(state = "REVOKED"))))
        assertFalse(ShadowingMediaPolicy.isProviderAllowed(MediaProvider.ONLINE_YOUTUBE))
    }

    @Test
    fun `asr transcript comparator aligns tokens and preserves honest non pronunciation disclaimer`() {
        val result = ShadowingTranscriptComparator.compare(
            recognizedTranscript = "come on guy",
            referenceTranscript = "Come on, guys!",
            engineLabel = "Test Offline ASR",
            isOfflineEngine = true,
        )
        assertTrue(result.isOfflineEngine)
        assertTrue(result.disclaimerTr.contains("telaffuz", ignoreCase = true))
        assertTrue(result.evaluation.diffs.any { it.kind == TokenDiffKind.MATCH && it.expected == "come" })
        assertTrue(result.evaluation.diffs.any { it.kind == TokenDiffKind.SUBSTITUTION && it.expected == "guys" })
    }

    @Test
    fun `recording store enforces private sandbox, single delete, purge all, and short retention pruning`() = runBlocking {
        val root = Files.createTempDirectory("shadow_store_test").toFile()
        val outsideFile = Files.createTempFile("outside_sandbox", ".wav").toFile()
        try {
            val store = ShadowingRecordingStore(root)
            val f1 = store.allocateRecordingFile("clip_1", "cue_1").apply { writeBytes(ByteArray(128)) }
            val f2 = store.allocateRecordingFile("clip_1", "cue_2").apply { writeBytes(ByteArray(256)) }
            val f3 = store.allocateRecordingFile("clip_1", "cue_3").apply { writeBytes(ByteArray(256)) }
            // Stale temp file
            File(root, "stale.tmp").writeBytes(ByteArray(16))

            assertEquals(3, store.getStorageStats().fileCount)
            // Must refuse deleting a file outside the private sandbox
            assertFalse(store.deleteRecording(outsideFile.absolutePath))
            assertTrue(outsideFile.exists())

            // Retention prune keeping max 2 files + cleaning .tmp
            val pruned = store.pruneExpiredRecordings(maxFiles = 2, maxAgeMs = 60_000L)
            assertTrue(pruned >= 2)
            assertEquals(2, store.getStorageStats().fileCount)

            // Delete remaining via purgeAll
            val deletedAll = store.deleteAllRecordings()
            assertEquals(2, deletedAll)
            assertEquals(0, store.getStorageStats().fileCount)
            assertFalse(f1.exists() && f2.exists() && f3.exists())
        } finally {
            root.deleteRecursively()
            outsideFile.delete()
        }
    }
}
