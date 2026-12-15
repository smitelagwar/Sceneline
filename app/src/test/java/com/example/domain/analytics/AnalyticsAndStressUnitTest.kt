package com.example.domain.analytics

import com.example.core.model.EvidenceSource
import com.example.core.model.ExerciseTaskType
import com.example.core.model.FsrsCardState
import com.example.core.model.FsrsRating
import com.example.core.model.FsrsReviewState
import com.example.core.model.LearningSkill
import com.example.core.model.MediaProvider
import com.example.core.model.PlaybackProgress
import com.example.core.model.ReviewEvent
import com.example.core.model.RightsRecord
import com.example.core.model.SavedLexiconItem
import com.example.core.model.SceneClip
import com.example.core.model.SceneCue
import com.example.core.model.TimingSource
import com.example.data.learning.LocalProgressExportPayload
import com.example.data.learning.ProgressExportService
import com.example.domain.learning.FsrsScheduler
import com.example.domain.timing.CueTimelineIndex
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AnalyticsAndStressUnitTest {

    private fun testClip(id: String, cues: List<SceneCue>): SceneClip {
        val rights = RightsRecord(
            sourceId = "src",
            sourceTitle = "Open",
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
        return SceneClip(
            clipId = id,
            sourceId = "src",
            provider = MediaProvider.LICENSED_MEDIA,
            title = "Clip $id",
            subtitleTr = "Alt başlık",
            topic = "Test",
            accent = "EN-GB",
            cefrEstimate = "B1",
            durationMs = 10_000L,
            originalStartMs = 0L,
            originalEndMs = 10_000L,
            mediaAssetPath = "seed/media/$id.mp4",
            mediaSha256 = "abc",
            mediaBytes = 1024L,
            thumbAssetPath = "seed/thumbs/$id.jpg",
            qualityState = "READY",
            hasWordTiming = false,
            focusExpression = "hold up",
            focusNoteTr = "geciktirmek",
            cues = cues,
            rights = rights,
        )
    }

    @Test
    fun `word to scene search matches exact and inflected lemmas without false positives`() {
        val clip1 = testClip(
            id = "c1",
            cues = listOf(
                SceneCue("q1", "c1", 1, 0L, 3000L, "Sorry, they held up the bus.", "Üzgünüm, otobüsü geciktirdiler.", null, TimingSource.SRT, null),
            ),
        )
        val clip2 = testClip(
            id = "c2",
            cues = listOf(
                SceneCue("q2", "c2", 1, 0L, 3000L, "She took the wooden key yesterday.", "Dün tahta anahtarı aldı.", null, TimingSource.SRT, null),
            ),
        )
        val clips = listOf(clip1, clip2)

        val phrasalMatches = PersonalCoverageAnalyzer.searchScenesByWordOrLemma(clips, "hold up")
        assertEquals(1, phrasalMatches.size)
        assertEquals("c1", phrasalMatches.first().clip.clipId)
        assertTrue(phrasalMatches.first().matchedViaLemma)

        val verbMatches = PersonalCoverageAnalyzer.searchScenesByWordOrLemma(clips, "take")
        assertEquals(1, verbMatches.size)
        assertEquals("c2", verbMatches.first().clip.clipId)
        assertTrue(verbMatches.first().matchedViaLemma)
        assertEquals("took", verbMatches.first().matchedSurface)

        val noMatches = PersonalCoverageAnalyzer.searchScenesByWordOrLemma(clips, "afford")
        assertTrue(noMatches.isEmpty())
    }

    @Test
    fun `weekly activity excludes self report and fsrs distribution separates mature cards`() {
        val now = 1_765_450_000_000L
        val dayMs = 24L * 60L * 60L * 1000L
        val events = listOf(
            ReviewEvent("e1", "t1", LearningSkill.DICTATION, ExerciseTaskType.DICTATION, EvidenceSource.CLIP_LESSON, true, 0, FsrsRating.GOOD, 1200L, now - 1000L, "c1", "v1"),
            ReviewEvent("e2", "t2", LearningSkill.CONTEXT, ExerciseTaskType.MEANING_CHOICE, EvidenceSource.FSRS_REVIEW, false, 1, FsrsRating.AGAIN, 1800L, now - dayMs, "c1", "v1"),
            // Self-report shadowing MUST NOT appear in measured activity bars
            ReviewEvent("e3", "t3", LearningSkill.SHADOWING_SELF, ExerciseTaskType.SHADOWING_PRACTICE, EvidenceSource.SELF_REPORT, true, 0, FsrsRating.EASY, 900L, now - 500L, "c1", "v1"),
        )
        val weekly = PersonalCoverageAnalyzer.computeWeeklyMeasuredActivity(events, nowEpochMs = now)
        assertEquals(7, weekly.size)
        assertEquals(2, weekly.sumOf { it.measuredAttempts })
        assertEquals(1, weekly.sumOf { it.correctAttempts })
        assertEquals("Bugün", weekly.last().dayLabelTr)
        assertEquals(1, weekly.last().measuredAttempts)

        val states = listOf(
            FsrsReviewState("k1", LearningSkill.DICTATION, "a", "b", null, null, "c1", 25.0, 4.5, 5, 0, FsrsCardState.REVIEW, now - dayMs, now + 10 * dayMs, "fsrs-6.0-default-v1", "e1"),
            FsrsReviewState("k2", LearningSkill.CONTEXT, "c", "d", null, null, "c1", 5.0, 5.5, 2, 0, FsrsCardState.REVIEW, now - dayMs, now - 1000L, "fsrs-6.0-default-v1", "e2"),
            FsrsReviewState("k3", LearningSkill.PRODUCTION, "e", "f", null, null, "c1", 0.5, 6.0, 1, 1, FsrsCardState.RELEARNING, now - dayMs, now - 500L, "fsrs-6.0-default-v1", "e3"),
        )
        val dist = PersonalCoverageAnalyzer.computeFsrsDistribution(states, nowEpochMs = now)
        assertEquals(3, dist.totalCards)
        assertEquals(2, dist.dueNowCount)
        assertEquals(1, dist.learningCount)
        assertEquals(1, dist.reviewCount)
        assertEquals(1, dist.matureCount)
    }

    @Test
    fun `progress export serializes only user learning ids and excludes media or recordings`() = runBlocking {
        val service = ProgressExportService()
        val jsonText = service.buildExportJson(
            playbackHistory = listOf(
                PlaybackProgress(
                    clipId = "sf_scene_01_snail",
                    lastPositionMs = 4200L,
                    durationMs = 9000L,
                    replayCount = 3,
                    watchCount = 2,
                    completed = false,
                    lastWatchedAtEpochMs = 1000L,
                ),
            ),
            savedLexiconItems = listOf(
                SavedLexiconItem(
                    targetKey = "en_0001",
                    lexiconId = "en_0001",
                    surface = "snail",
                    lemma = "snail",
                    tr = "salyangoz",
                    pos = "isim",
                    track = "A2",
                    isPhrase = false,
                    sourceClipId = "sf_scene_01_snail",
                    sourceClipTitle = "It's a Snail!",
                    sourceCueId = "q1",
                    sourceCueStartMs = 1200L,
                    sourceSentenceEn = "It's a snail!",
                    sourceSentenceTr = "Bu bir salyangoz!",
                    userNote = null,
                    savedAtEpochMs = 1000L,
                ),
            ),
            fsrsStates = emptyList(),
            reviewEvents = emptyList(),
            nowEpochMs = 1_765_450_000_000L,
        )
        val decoded = Json.decodeFromString(LocalProgressExportPayload.serializer(), jsonText)
        assertEquals(1, decoded.schemaVersion)
        assertEquals("com.aistudio.sceneline.kxmrqv", decoded.appId)
        assertEquals(1, decoded.playbackHistory.size)
        assertEquals("en_0001", decoded.savedLexiconIds.first().lexiconId)
        // Must NEVER include full cue transcripts or recording paths
        assertFalse(jsonText.contains("It's a snail!"))
        assertFalse(jsonText.contains("shadowing_recordings"))
        assertTrue(decoded.privacyNotice.contains("Excludes media files", ignoreCase = true))
    }

    @Test
    fun `50k cue timeline binary search and 20 minute simulated FSRS session meet latency and stability targets`() {
        // 05_ANDROID_MIMARI_VE_VERI.md: 10k/50k cue stress test
        val cueCount = 50_000
        val cues = List(cueCount) { idx ->
            val start = idx * 2_000L
            SceneCue(
                cueId = "stress_$idx",
                clipId = "stress_clip",
                ordinal = idx + 1,
                startMs = start,
                endMs = start + 1_800L,
                textEn = "Synthetic line $idx",
                textTr = "Sentetik satır $idx",
                speaker = null,
                timingSource = TimingSource.SRT,
                noteTr = null,
            )
        }
        val timeline = CueTimelineIndex(cues)
        val rng = Random(42)
        val latenciesNs = LongArray(2_000)
        for (i in latenciesNs.indices) {
            val expectedIdx = rng.nextInt(cueCount)
            val probeMs = expectedIdx * 2_000L + 500L
            val t0 = System.nanoTime()
            val found = timeline.primaryActiveCue(probeMs)
            latenciesNs[i] = System.nanoTime() - t0
            assertEquals("stress_$expectedIdx", found?.cueId)
        }
        latenciesNs.sort()
        val p50Ms = latenciesNs[latenciesNs.size / 2] / 1_000_000.0
        val p95Ms = latenciesNs[(latenciesNs.size * 95) / 100] / 1_000_000.0
        println("A7_STRESS_50K_CUES: p50=${"%.4f".format(p50Ms)}ms p95=${"%.4f".format(p95Ms)}ms")
        assertTrue("50k cue binary search p95 ($p95Ms ms) exceeded 1.0 ms budget", p95Ms < 1.0)

        // Simulated 20-minute FSRS-6 review session (240 reviews across 40 targets)
        val scheduler = FsrsScheduler()
        var now = 1_765_450_000_000L
        val stateMap = HashMap<String, FsrsReviewState>()
        for (step in 0 until 240) {
            val targetKey = "stress_target_${step % 40}"
            val rating = when (step % 5) {
                0 -> FsrsRating.AGAIN
                1 -> FsrsRating.HARD
                2, 3 -> FsrsRating.GOOD
                else -> FsrsRating.EASY
            }
            now += 5_000L // 5s per review -> 20 min total
            val next = scheduler.schedule(
                previous = stateMap[targetKey],
                targetKey = targetKey,
                skill = LearningSkill.DICTATION,
                targetLabel = "word_$step",
                targetMeaningTr = "anlam_$step",
                sampleSentenceEn = null,
                sampleSentenceTr = null,
                clipId = "stress_clip",
                rating = rating,
                nowEpochMs = now,
                eventId = "ev_$step",
            )
            assertFalse(next.stabilityDays.isNaN() || next.stabilityDays.isInfinite())
            assertFalse(next.difficulty.isNaN() || next.difficulty.isInfinite())
            assertTrue(next.nextDueAtEpochMs > now)
            stateMap[targetKey] = next
        }
        assertEquals(40, stateMap.size)
    }
}
