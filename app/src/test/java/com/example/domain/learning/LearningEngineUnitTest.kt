package com.example.domain.learning

import com.example.core.model.FsrsCardState
import com.example.core.model.FsrsRating
import com.example.core.model.LearningSkill
import com.example.core.model.LessonChoiceOption
import com.example.core.model.TokenDiffKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningEngineUnitTest {

    private val scheduler = FsrsScheduler()
    private val baseTimeMs = 1_735_689_600_000L // 2025-01-01T00:00:00Z

    @Test
    fun `AnswerEvaluator normalizes contractions, punctuation, smart quotes, and case fairly`() {
        assertEquals(
            "come on guys must not keep mister snail waiting",
            AnswerEvaluator.normalizeEnglishAnswer("C\u2019mon, guys! Mustn't keep Mr. Snail waiting!"),
        )
        assertTrue(
            AnswerEvaluator.isClozeAnswerCorrect(
                userInput = "  MUST NOT  ",
                expected = "mustn't",
                acceptedVariants = listOf("must not"),
            ),
        )
        assertTrue(
            AnswerEvaluator.isClozeAnswerCorrect(
                userInput = "Come on!",
                expected = "C'mon",
            ),
        )
        assertFalse(
            AnswerEvaluator.isClozeAnswerCorrect(
                userInput = "should not",
                expected = "mustn't",
            ),
        )
    }

    @Test
    fun `AnswerEvaluator dictation produces exact token-level Levenshtein diff for MATCH, SUBSTITUTION, INSERTION, DELETION`() {
        val exact = AnswerEvaluator.evaluateDictation(
            userInput = "Come on guys, we are all in this together!",
            expected = "C'mon guys, we're all in this together!",
        )
        assertTrue(exact.isAccepted)
        assertEquals(1.0f, exact.wordAccuracy, 0.0001f)
        assertEquals(0, exact.substitutions)
        assertEquals(0, exact.insertions)
        assertEquals(0, exact.deletions)

        val mismatched = AnswerEvaluator.evaluateDictation(
            userInput = "hello super mister bug",
            expected = "Hello, Mr. Snail!",
        )
        assertFalse(mismatched.isAccepted)
        // expected normalized: [hello, mister, snail]
        // actual normalized:   [hello, super, mister, bug]
        // diff: MATCH(hello), INSERTION(super), MATCH(mister), SUBSTITUTION(snail -> bug)
        assertEquals(1, mismatched.insertions)
        assertEquals(1, mismatched.substitutions)
        assertEquals(0, mismatched.deletions)
        assertTrue(mismatched.diffs.any { it.kind == TokenDiffKind.MATCH && it.expected == "hello" })
        assertTrue(mismatched.diffs.any { it.kind == TokenDiffKind.INSERTION && it.actual == "super" })
        assertTrue(mismatched.diffs.any { it.kind == TokenDiffKind.SUBSTITUTION && it.expected == "snail" && it.actual == "bug" })

        val deleted = AnswerEvaluator.evaluateDictation(
            userInput = "hello snail",
            expected = "Hello, Mr. Snail!",
        )
        assertFalse(deleted.isAccepted)
        assertEquals(1, deleted.deletions)
        assertTrue(deleted.diffs.any { it.kind == TokenDiffKind.DELETION && it.expected == "mister" })
    }

    @Test
    fun `AnswerEvaluator rejects ambiguous or malformed multiple-choice questions`() {
        val valid = listOf(
            LessonChoiceOption("a", "Birlikte hareket etmek"),
            LessonChoiceOption("b", "Ayrı yollara gitmek"),
            LessonChoiceOption("c", "Sessiz kalmak"),
        )
        assertTrue(AnswerEvaluator.validateMultipleChoiceOptions(valid, "a"))

        // Duplicate normalized meaning -> rejected
        val duplicateTexts = listOf(
            LessonChoiceOption("a", "Birlikte  hareket etmek"),
            LessonChoiceOption("b", "birlikte hareket etmek"),
            LessonChoiceOption("c", "Sessiz kalmak"),
        )
        assertFalse(AnswerEvaluator.validateMultipleChoiceOptions(duplicateTexts, "a"))

        // Missing correct id -> rejected
        assertFalse(AnswerEvaluator.validateMultipleChoiceOptions(valid, "z"))

        // Fewer than 2 options -> rejected
        assertFalse(AnswerEvaluator.validateMultipleChoiceOptions(listOf(valid.first()), "a"))
    }

    @Test
    fun `FsrsScheduler honors R(S, S) = 0_90 invariant and rating ordering`() {
        val stability = 7.5
        val rAtS = scheduler.retrievability(elapsedDays = stability, stabilityDays = stability)
        assertEquals(0.90, rAtS, 1e-6)

        val again = scheduler.schedule(null, "k1", LearningSkill.CONTEXT, "c'mon", "hadi", null, null, null, FsrsRating.AGAIN, baseTimeMs, "e1")
        val hard = scheduler.schedule(null, "k1", LearningSkill.CONTEXT, "c'mon", "hadi", null, null, null, FsrsRating.HARD, baseTimeMs, "e2")
        val good = scheduler.schedule(null, "k1", LearningSkill.CONTEXT, "c'mon", "hadi", null, null, null, FsrsRating.GOOD, baseTimeMs, "e3")
        val easy = scheduler.schedule(null, "k1", LearningSkill.CONTEXT, "c'mon", "hadi", null, null, null, FsrsRating.EASY, baseTimeMs, "e4")

        assertTrue(again.stabilityDays < hard.stabilityDays)
        assertTrue(hard.stabilityDays < good.stabilityDays)
        assertTrue(good.stabilityDays < easy.stabilityDays)
        assertEquals(FsrsCardState.LEARNING, again.cardState)
        assertEquals(1, again.lapses)
        assertEquals(FsrsCardState.REVIEW, good.cardState)
        assertEquals(0, good.lapses)
        assertEquals(FsrsScheduler.ALGORITHM_VERSION, good.algorithmVersion)
    }

    @Test
    fun `FsrsScheduler handles multi-day recall, lapse, same-day review, missed days, and negative clock rollback safely`() {
        val s1 = scheduler.schedule(null, "k1", LearningSkill.DICTATION, "mustn't", "yapmamalı", null, null, null, FsrsRating.GOOD, baseTimeMs, "e1")
        val after3Days = baseTimeMs + 3L * FsrsScheduler.MILLIS_PER_DAY
        val s2 = scheduler.schedule(s1, "k1", LearningSkill.DICTATION, "mustn't", "yapmamalı", null, null, null, FsrsRating.GOOD, after3Days, "e2")
        assertTrue("Recall after 3 days must grow stability", s2.stabilityDays > s1.stabilityDays)
        assertEquals(2, s2.reps)

        // Same-day review (2 hours later) stays finite and monotonic
        val sameDay = after3Days + 2L * 3_600_000L
        val sSameDay = scheduler.schedule(s2, "k1", LearningSkill.DICTATION, "mustn't", "yapmamalı", null, null, null, FsrsRating.GOOD, sameDay, "e3")
        assertTrue(sSameDay.stabilityDays.isFinite() && sSameDay.stabilityDays >= s2.stabilityDays)

        // Clock rollback / DST backward shift (now < lastReviewedAtEpochMs) must NEVER crash or produce negative interval
        val rolledBackMs = sameDay - 5L * 3_600_000L
        val sRollback = scheduler.schedule(sSameDay, "k1", LearningSkill.DICTATION, "mustn't", "yapmamalı", null, null, null, FsrsRating.GOOD, rolledBackMs, "e4")
        assertTrue(sRollback.stabilityDays.isFinite() && sRollback.stabilityDays > 0.0)
        assertTrue(sRollback.nextDueAtEpochMs > rolledBackMs)

        // Missed 30 days + AGAIN -> lapse decays stability and enters RELEARNING
        val missed30Days = sameDay + 30L * FsrsScheduler.MILLIS_PER_DAY
        val sLapse = scheduler.schedule(s2, "k1", LearningSkill.DICTATION, "mustn't", "yapmamalı", null, null, null, FsrsRating.AGAIN, missed30Days, "e5")
        assertEquals(FsrsCardState.RELEARNING, sLapse.cardState)
        assertEquals(1, sLapse.lapses)
        assertTrue(sLapse.stabilityDays < s2.stabilityDays)
    }

    @Test
    fun `FsrsScheduler hint cap prevents hinted answers from reaching GOOD or EASY`() {
        assertEquals(FsrsRating.EASY, FsrsScheduler.deriveMeasuredRating(isCorrect = true, hintLevel = 0, latencyMs = 2_000L))
        assertEquals(FsrsRating.GOOD, FsrsScheduler.deriveMeasuredRating(isCorrect = true, hintLevel = 0, latencyMs = 9_000L))
        assertEquals(FsrsRating.HARD, FsrsScheduler.deriveMeasuredRating(isCorrect = true, hintLevel = 1, latencyMs = 1_000L))
        assertEquals(FsrsRating.HARD, FsrsScheduler.deriveMeasuredRating(isCorrect = true, hintLevel = 2, latencyMs = 500L))
        assertEquals(FsrsRating.AGAIN, FsrsScheduler.deriveMeasuredRating(isCorrect = false, hintLevel = 0, latencyMs = 1_000L))
    }

    @Test
    fun `FsrsScheduler prioritizes overdue lowest-retrievability cards before upcoming cards`() {
        val now = baseTimeMs + 10L * FsrsScheduler.MILLIS_PER_DAY
        val heavilyOverdue = scheduler.schedule(null, "overdue_heavy", LearningSkill.CONTEXT, "a", "a", null, null, null, FsrsRating.HARD, baseTimeMs, "e1")
        val lightlyOverdue = scheduler.schedule(null, "overdue_light", LearningSkill.CONTEXT, "b", "b", null, null, null, FsrsRating.GOOD, baseTimeMs + 7L * FsrsScheduler.MILLIS_PER_DAY, "e2")
        val notDueYet = scheduler.schedule(null, "upcoming", LearningSkill.CONTEXT, "c", "c", null, null, null, FsrsRating.EASY, now - FsrsScheduler.MILLIS_PER_DAY, "e3")

        val dueQueue = scheduler.prioritizeDueQueue(
            states = listOf(notDueYet, lightlyOverdue, heavilyOverdue),
            nowEpochMs = now,
            includeUpcomingFallback = false,
        )
        assertEquals(listOf("overdue_heavy", "overdue_light"), dueQueue.map { it.targetKey })
    }
}
