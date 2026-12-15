package com.example.data.learning

import androidx.room.withTransaction
import com.example.core.db.FsrsReviewStateEntity
import com.example.core.db.ReviewEventEntity
import com.example.core.db.SceneDatabase
import com.example.core.model.EvidenceSource
import com.example.core.model.ExerciseTaskType
import com.example.core.model.FsrsCardState
import com.example.core.model.FsrsRating
import com.example.core.model.FsrsReviewState
import com.example.core.model.LearningSkill
import com.example.core.model.ReviewEvent
import com.example.core.model.SkillEvidenceSummary
import com.example.domain.learning.FsrsScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Transactional, idempotent repository for append-only [ReviewEvent] evidence and
 * skill-scoped FSRS-6 [FsrsReviewState] scheduling (06_ENGLISH_REPO_VE_OGRENME.md).
 *
 * Strictly separates measured learning evidence from video watch counts and A2 self-report.
 */
class LearningEngineRepository(
    private val database: SceneDatabase,
    private val scheduler: FsrsScheduler = FsrsScheduler(),
) {
    private val dao = database.sceneDao()

    val allEvents: Flow<List<ReviewEvent>> = dao.observeAllReviewEvents().map { list ->
        list.map { it.toDomain() }
    }

    val allFsrsStates: Flow<List<FsrsReviewState>> = dao.observeAllFsrsStates().map { list ->
        list.map { it.toDomain() }
    }

    val skillSummaries: Flow<Map<LearningSkill, SkillEvidenceSummary>> = combine(
        allEvents,
        allFsrsStates,
    ) { events, states ->
        // Filter strictly to measured evidence (exclude SELF_REPORT)
        val measuredEvents = events.filter { it.evidenceSource != EvidenceSource.SELF_REPORT }
        val eventsBySkill = measuredEvents.groupBy { it.skill }
        val statesBySkill = states.groupBy { it.skill }

        LearningSkill.entries.associateWith { skill ->
            val skillEvents = eventsBySkill[skill].orEmpty()
            SkillEvidenceSummary(
                skill = skill,
                attemptCount = skillEvents.size,
                correctCount = skillEvents.count { it.isCorrect },
                noHintCorrectCount = skillEvents.count { it.isCorrect && it.hintLevel == 0 },
                trackedTargets = statesBySkill[skill].orEmpty().size,
            )
        }
    }

    /**
     * Separate count of shadowing self-evaluations (strictly isolated from measured exam accuracy).
     */
    val shadowingSelfEvalCount: Flow<Int> = allEvents.map { events ->
        events.count { it.skill == LearningSkill.SHADOWING_SELF }
    }

    fun prioritizeQueue(
        states: List<FsrsReviewState>,
        nowEpochMs: Long = System.currentTimeMillis(),
        includeUpcomingFallback: Boolean = false,
    ): List<FsrsReviewState> = scheduler.prioritizeDueQueue(
        states = states,
        nowEpochMs = nowEpochMs,
        includeUpcomingFallback = includeUpcomingFallback,
    )

    fun previewIntervalsTr(
        previous: FsrsReviewState?,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Map<FsrsRating, String> = scheduler.previewIntervalLabelsTr(previous, nowEpochMs)

    /**
     * Atomically appends a [ReviewEvent] and advances the corresponding skill-scoped FSRS-6 state.
     *
     * Idempotency guarantee: if [eventId] was already recorded, this method is a safe no-op and
     * returns the existing [FsrsReviewState] without double-advancing reps or stability.
     */
    suspend fun recordMeasuredAttempt(
        eventId: String = UUID.randomUUID().toString(),
        targetKey: String,
        skill: LearningSkill,
        taskType: ExerciseTaskType,
        evidenceSource: EvidenceSource,
        targetLabel: String,
        targetMeaningTr: String,
        sampleSentenceEn: String?,
        sampleSentenceTr: String?,
        isCorrect: Boolean,
        hintLevel: Int,
        latencyMs: Long,
        clipId: String?,
        contentVersion: String,
        overrideRating: FsrsRating? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): FsrsReviewState = database.withTransaction {
        val existingEvent = dao.getReviewEventById(eventId)
        val existingState = dao.getFsrsState(targetKey, skill.storageKey)?.toDomain()
        if (existingEvent != null && existingState != null) {
            return@withTransaction existingState
        }

        val calibratedRating = overrideRating ?: FsrsScheduler.deriveMeasuredRating(
            isCorrect = isCorrect,
            hintLevel = hintLevel,
            latencyMs = latencyMs,
        )

        val insertedRowId = dao.insertReviewEventIgnore(
            ReviewEventEntity(
                eventId = eventId,
                targetKey = targetKey,
                skill = skill.storageKey,
                taskType = taskType.storageKey,
                evidenceSource = evidenceSource.storageKey,
                isCorrect = isCorrect,
                hintLevel = hintLevel.coerceAtLeast(0),
                rating = calibratedRating.value,
                latencyMs = latencyMs.coerceAtLeast(0L),
                createdAtEpochMs = nowEpochMs,
                clipId = clipId,
                contentVersion = contentVersion,
            ),
        )
        if (insertedRowId == -1L && existingState != null) {
            return@withTransaction existingState
        }

        val updatedState = scheduler.schedule(
            previous = existingState,
            targetKey = targetKey,
            skill = skill,
            targetLabel = targetLabel,
            targetMeaningTr = targetMeaningTr,
            sampleSentenceEn = sampleSentenceEn,
            sampleSentenceTr = sampleSentenceTr,
            clipId = clipId,
            rating = calibratedRating,
            nowEpochMs = nowEpochMs,
            eventId = eventId,
        )
        dao.upsertFsrsState(updatedState.toEntity())
        updatedState
    }

    private fun ReviewEventEntity.toDomain() = ReviewEvent(
        eventId = eventId,
        targetKey = targetKey,
        skill = LearningSkill.fromStorage(skill),
        taskType = ExerciseTaskType.fromStorage(taskType),
        evidenceSource = EvidenceSource.fromStorage(evidenceSource),
        isCorrect = isCorrect,
        hintLevel = hintLevel,
        rating = FsrsRating.fromValue(rating),
        latencyMs = latencyMs,
        createdAtEpochMs = createdAtEpochMs,
        clipId = clipId,
        contentVersion = contentVersion,
    )

    private fun FsrsReviewStateEntity.toDomain() = FsrsReviewState(
        targetKey = targetKey,
        skill = LearningSkill.fromStorage(skill),
        targetLabel = targetLabel,
        targetMeaningTr = targetMeaningTr,
        sampleSentenceEn = sampleSentenceEn,
        sampleSentenceTr = sampleSentenceTr,
        clipId = clipId,
        stabilityDays = stabilityDays,
        difficulty = difficulty,
        reps = reps,
        lapses = lapses,
        cardState = FsrsCardState.fromStorage(cardState),
        lastReviewedAtEpochMs = lastReviewedAtEpochMs,
        nextDueAtEpochMs = nextDueAtEpochMs,
        algorithmVersion = algorithmVersion,
        lastEventId = lastEventId,
    )

    private fun FsrsReviewState.toEntity() = FsrsReviewStateEntity(
        targetKey = targetKey,
        skill = skill.storageKey,
        targetLabel = targetLabel,
        targetMeaningTr = targetMeaningTr,
        sampleSentenceEn = sampleSentenceEn,
        sampleSentenceTr = sampleSentenceTr,
        clipId = clipId,
        stabilityDays = stabilityDays,
        difficulty = difficulty,
        reps = reps,
        lapses = lapses,
        cardState = cardState.storageKey,
        lastReviewedAtEpochMs = lastReviewedAtEpochMs,
        nextDueAtEpochMs = nextDueAtEpochMs,
        algorithmVersion = algorithmVersion,
        lastEventId = lastEventId,
    )
}
