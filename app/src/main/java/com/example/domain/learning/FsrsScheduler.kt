package com.example.domain.learning

import com.example.core.model.FsrsCardState
import com.example.core.model.FsrsRating
import com.example.core.model.FsrsReviewState
import com.example.core.model.LearningSkill
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Pure Kotlin FSRS-6 spaced-repetition scheduler (reference: open-spaced-repetition FSRS-6 DSR model, MIT).
 *
 * Design guarantees (06_ENGLISH_REPO_VE_OGRENME.md):
 * - Uses 21 FSRS-6 default parameters (`w[0..20]`) with target retention `0.90` until personal data exists.
 * - Immune to timezone changes, DST transitions, and negative clock skew (all elapsed math uses UTC millis
 *   with `elapsedDays >= 0.0`).
 * - Hint-aware rating calibration caps measured ratings when hints are used.
 * - Algorithm version is persisted on every state row (`fsrs-6.0-default-v1`).
 */
class FsrsScheduler(
    private val weights: DoubleArray = DEFAULT_FSRS6_WEIGHTS,
    private val targetRetention: Double = DEFAULT_TARGET_RETENTION,
    private val maxIntervalDays: Int = MAX_INTERVAL_DAYS,
) {
    init {
        require(weights.size == 21) { "FSRS-6 requires exactly 21 weights." }
        require(targetRetention in 0.70..0.99) { "Target retention must be in [0.70, 0.99]." }
    }

    private val decay: Double = -weights[20]
    private val factor: Double = 0.9.pow(1.0 / decay) - 1.0

    /**
     * Computes power-law retrievability R(t, S) in [0, 1].
     * Invariant: when elapsedDays == stabilityDays, R == 0.9.
     */
    fun retrievability(elapsedDays: Double, stabilityDays: Double): Double {
        if (stabilityDays <= 0.0) return 0.0
        val safeElapsed = elapsedDays.coerceAtLeast(0.0)
        return (1.0 + factor * safeElapsed / stabilityDays).pow(decay).coerceIn(0.0, 1.0)
    }

    /**
     * Computes next interval in days for target retention R_target.
     */
    fun nextIntervalDays(stabilityDays: Double): Int {
        val raw = (stabilityDays / factor) * (targetRetention.pow(1.0 / decay) - 1.0)
        return raw.roundToLong().toInt().coerceIn(1, maxIntervalDays)
    }

    /**
     * Schedules the next [FsrsReviewState] given the previous state (or null for a brand-new card),
     * rating, and current UTC epoch millis.
     */
    fun schedule(
        previous: FsrsReviewState?,
        targetKey: String,
        skill: LearningSkill,
        targetLabel: String,
        targetMeaningTr: String,
        sampleSentenceEn: String?,
        sampleSentenceTr: String?,
        clipId: String?,
        rating: FsrsRating,
        nowEpochMs: Long,
        eventId: String?,
    ): FsrsReviewState {
        val g = rating.value
        val isFirstReview = previous == null || previous.reps == 0 || previous.cardState == FsrsCardState.NEW

        if (isFirstReview) {
            val initS = initialStability(g)
            val initD = initialDifficulty(g)
            val nextState = when (rating) {
                FsrsRating.AGAIN -> FsrsCardState.LEARNING
                FsrsRating.HARD, FsrsRating.GOOD, FsrsRating.EASY -> FsrsCardState.REVIEW
            }
            val dueMs = if (rating == FsrsRating.AGAIN) {
                nowEpochMs + SAME_DAY_RELEARN_MINUTES * MILLIS_PER_MINUTE
            } else {
                val intervalDays = nextIntervalDays(initS)
                nowEpochMs + intervalDays * MILLIS_PER_DAY
            }
            return FsrsReviewState(
                targetKey = targetKey,
                skill = skill,
                targetLabel = targetLabel,
                targetMeaningTr = targetMeaningTr,
                sampleSentenceEn = sampleSentenceEn,
                sampleSentenceTr = sampleSentenceTr,
                clipId = clipId,
                stabilityDays = initS,
                difficulty = initD,
                reps = 1,
                lapses = if (rating == FsrsRating.AGAIN) 1 else 0,
                cardState = nextState,
                lastReviewedAtEpochMs = nowEpochMs,
                nextDueAtEpochMs = dueMs,
                algorithmVersion = ALGORITHM_VERSION,
                lastEventId = eventId,
            )
        }

        val prev = previous
        val lastMs = prev.lastReviewedAtEpochMs ?: nowEpochMs
        // Clock rollback / DST protection: never allow negative elapsed days
        val elapsedDays = max(0.0, (nowEpochMs - lastMs).toDouble() / MILLIS_PER_DAY.toDouble())
        val prevS = prev.stabilityDays.coerceAtLeast(MIN_STABILITY_DAYS)
        val prevD = prev.difficulty.coerceIn(1.0, 10.0)
        val r = retrievability(elapsedDays, prevS)

        val nextD = nextDifficulty(prevD, g)
        val isSameDay = elapsedDays < 1.0
        val nextS = when {
            isSameDay -> shortTermStability(prevS, g)
            rating == FsrsRating.AGAIN -> forgetStability(prevD, prevS, r)
            else -> recallStability(prevD, prevS, r, g)
        }.coerceIn(MIN_STABILITY_DAYS, MAX_STABILITY_DAYS)

        val nextCardState = when (rating) {
            FsrsRating.AGAIN -> FsrsCardState.RELEARNING
            FsrsRating.HARD, FsrsRating.GOOD, FsrsRating.EASY -> FsrsCardState.REVIEW
        }

        val nextDueMs = if (rating == FsrsRating.AGAIN) {
            nowEpochMs + SAME_DAY_RELEARN_MINUTES * MILLIS_PER_MINUTE
        } else {
            val intervalDays = nextIntervalDays(nextS)
            nowEpochMs + intervalDays * MILLIS_PER_DAY
        }

        return prev.copy(
            targetLabel = targetLabel.ifBlank { prev.targetLabel },
            targetMeaningTr = targetMeaningTr.ifBlank { prev.targetMeaningTr },
            sampleSentenceEn = sampleSentenceEn ?: prev.sampleSentenceEn,
            sampleSentenceTr = sampleSentenceTr ?: prev.sampleSentenceTr,
            clipId = clipId ?: prev.clipId,
            stabilityDays = nextS,
            difficulty = nextD,
            reps = prev.reps + 1,
            lapses = prev.lapses + if (rating == FsrsRating.AGAIN) 1 else 0,
            cardState = nextCardState,
            lastReviewedAtEpochMs = nowEpochMs,
            nextDueAtEpochMs = nextDueMs,
            algorithmVersion = ALGORITHM_VERSION,
            lastEventId = eventId,
        )
    }

    /**
     * Previews next interval in days for all four ratings so the review UI can show honest scheduling labels.
     */
    fun previewIntervalLabelsTr(
        previous: FsrsReviewState?,
        nowEpochMs: Long,
    ): Map<FsrsRating, String> = FsrsRating.entries.associateWith { rating ->
        if (rating == FsrsRating.AGAIN) {
            "${SAME_DAY_RELEARN_MINUTES} dk"
        } else {
            val projected = schedule(
                previous = previous,
                targetKey = previous?.targetKey ?: "preview",
                skill = previous?.skill ?: LearningSkill.CONTEXT,
                targetLabel = previous?.targetLabel.orEmpty(),
                targetMeaningTr = previous?.targetMeaningTr.orEmpty(),
                sampleSentenceEn = null,
                sampleSentenceTr = null,
                clipId = null,
                rating = rating,
                nowEpochMs = nowEpochMs,
                eventId = null,
            )
            val days = ((projected.nextDueAtEpochMs - nowEpochMs) / MILLIS_PER_DAY).coerceAtLeast(1L)
            "${days} gün"
        }
    }

    /**
     * Prioritizes review queue per 06_ENGLISH_REPO_VE_OGRENME.md:
     * 1) Overdue items (lowest retrievability / most overdue first)
     * 2) Weak / high-difficulty items due soon
     * 3) New / remaining items
     */
    fun prioritizeDueQueue(
        states: List<FsrsReviewState>,
        nowEpochMs: Long,
        includeUpcomingFallback: Boolean = false,
    ): List<FsrsReviewState> {
        val due = states.filter { it.nextDueAtEpochMs <= nowEpochMs }
        val pool = if (due.isNotEmpty() || !includeUpcomingFallback) due else states
        return pool.sortedWith(
            compareBy<FsrsReviewState>(
                { it.nextDueAtEpochMs > nowEpochMs },
                { state ->
                    val last = state.lastReviewedAtEpochMs ?: nowEpochMs
                    val elapsed = max(0.0, (nowEpochMs - last).toDouble() / MILLIS_PER_DAY.toDouble())
                    retrievability(elapsed, state.stabilityDays)
                },
                { -it.difficulty },
                { it.nextDueAtEpochMs },
            ),
        )
    }

    private fun initialStability(g: Int): Double =
        weights[(g - 1).coerceIn(0, 3)].coerceAtLeast(MIN_STABILITY_DAYS)

    private fun initialDifficulty(g: Int): Double =
        (weights[4] - exp(weights[5] * (g - 1)) + 1.0).coerceIn(1.0, 10.0)

    private fun nextDifficulty(d: Double, g: Int): Double {
        val deltaD = -weights[6] * (g - 3)
        val damped = d + deltaD * ((10.0 - d) / 9.0)
        // Mean reversion toward D0(Easy=4)
        val d0Easy = initialDifficulty(4)
        val reverted = weights[7] * d0Easy + (1.0 - weights[7]) * damped
        return reverted.coerceIn(1.0, 10.0)
    }

    private fun shortTermStability(s: Double, g: Int): Double {
        val growth = exp(weights[17] * (g - 3 + weights[18])) * s.pow(-weights[19])
        val multiplier = if (g >= 3) max(1.0, growth) else growth
        return (s * multiplier).coerceAtLeast(MIN_STABILITY_DAYS)
    }

    private fun recallStability(d: Double, s: Double, r: Double, g: Int): Double {
        val hardPenalty = if (g == 2) weights[15] else 1.0
        val easyBonus = if (g == 4) weights[16] else 1.0
        val factorInc = exp(weights[8]) *
            (11.0 - d) *
            s.pow(-weights[9]) *
            (exp((1.0 - r) * weights[10]) - 1.0) *
            hardPenalty *
            easyBonus
        return (s * (1.0 + factorInc)).coerceAtLeast(MIN_STABILITY_DAYS)
    }

    private fun forgetStability(d: Double, s: Double, r: Double): Double {
        val sPost = weights[11] *
            d.pow(-weights[12]) *
            ((s + 1.0).pow(weights[13]) - 1.0) *
            exp((1.0 - r) * weights[14])
        return min(s, sPost).coerceAtLeast(MIN_STABILITY_DAYS)
    }

    companion object {
        const val ALGORITHM_VERSION = "fsrs-6.0-default-v1"
        const val DEFAULT_TARGET_RETENTION = 0.90
        const val MAX_INTERVAL_DAYS = 36_500
        const val MIN_STABILITY_DAYS = 0.1
        const val MAX_STABILITY_DAYS = 36_500.0
        const val SAME_DAY_RELEARN_MINUTES = 10L
        const val MILLIS_PER_MINUTE = 60_000L
        const val MILLIS_PER_DAY = 86_400_000L

        /**
         * Official FSRS-6 21 default parameters (`w[0]..w[20]`).
         */
        val DEFAULT_FSRS6_WEIGHTS = doubleArrayOf(
            0.212, 1.2931, 2.3065, 8.2956, 6.4133,
            0.8334, 3.0194, 0.001, 1.8722, 0.1666,
            0.796, 1.4835, 0.0614, 0.2629, 1.6483,
            0.6014, 1.8729, 0.5425, 0.0912, 0.0658,
            0.1542,
        )

        /**
         * Calibrated mapping from objective attempt correctness + hint level + latency to FSRS rating.
         * Hints strictly cap the maximum rating at HARD so hinted answers never inflate stability.
         */
        fun deriveMeasuredRating(
            isCorrect: Boolean,
            hintLevel: Int,
            latencyMs: Long,
        ): FsrsRating = when {
            !isCorrect -> FsrsRating.AGAIN
            hintLevel >= 1 -> FsrsRating.HARD
            latencyMs in 1L..4_500L -> FsrsRating.EASY
            else -> FsrsRating.GOOD
        }
    }
}
