package com.example.core.model

/**
 * Distinct language skills tracked independently (06_ENGLISH_REPO_VE_OGRENME.md).
 * Recognizing a word is never conflated with dictation or active transfer/production.
 */
enum class LearningSkill(val storageKey: String, val labelTr: String) {
    READ_RECOGNITION("READ_RECOGNITION", "Okuma ve Boşluk"),
    LISTEN_RECOGNITION("LISTEN_RECOGNITION", "Dinleme Ayrımı"),
    CONTEXT("CONTEXT", "Bağlamsal Anlam"),
    DICTATION("DICTATION", "Dikte"),
    PRODUCTION("PRODUCTION", "Bağlam Transferi"),
    SHADOWING_SELF("SHADOWING_SELF", "Gölgeleme (Öz Değerlendirme)"),
    ;

    companion object {
        fun fromStorage(raw: String): LearningSkill =
            entries.firstOrNull { it.storageKey == raw } ?: CONTEXT
    }
}

enum class ExerciseTaskType(val storageKey: String, val stageIndex: Int, val labelTr: String) {
    MEANING_CHOICE("MEANING_CHOICE", 1, "Anlam"),
    CLOZE_FILL("CLOZE_FILL", 2, "Boşluk"),
    DICTATION("DICTATION", 3, "Dikte"),
    MINIMAL_PAIR("MINIMAL_PAIR", 4, "Ses Ayrımı"),
    CONTEXT_TRANSFER("CONTEXT_TRANSFER", 5, "Transfer"),
    SHADOWING_PRACTICE("SHADOWING_PRACTICE", 6, "Gölgeleme"),
    ;

    companion object {
        fun fromStorage(raw: String): ExerciseTaskType =
            entries.firstOrNull { it.storageKey == raw } ?: MEANING_CHOICE
    }
}

enum class EvidenceSource(val storageKey: String) {
    CLIP_LESSON("CLIP_LESSON"),
    FSRS_REVIEW("FSRS_REVIEW"),
    SELF_REPORT("SELF_REPORT"),
    ;

    companion object {
        fun fromStorage(raw: String): EvidenceSource =
            entries.firstOrNull { it.storageKey == raw } ?: CLIP_LESSON
    }
}

enum class FsrsRating(val value: Int, val labelTr: String) {
    AGAIN(1, "Tekrar"),
    HARD(2, "Zor"),
    GOOD(3, "İyi"),
    EASY(4, "Kolay"),
    ;

    companion object {
        fun fromValue(value: Int): FsrsRating =
            entries.firstOrNull { it.value == value } ?: GOOD
    }
}

enum class FsrsCardState(val storageKey: String) {
    NEW("NEW"),
    LEARNING("LEARNING"),
    REVIEW("REVIEW"),
    RELEARNING("RELEARNING"),
    ;

    companion object {
        fun fromStorage(raw: String): FsrsCardState =
            entries.firstOrNull { it.storageKey == raw } ?: NEW
    }
}

/**
 * Append-only learning evidence record (06_ENGLISH_REPO_VE_OGRENME.md).
 * Keyed by UUID [eventId] for strict idempotency.
 */
data class ReviewEvent(
    val eventId: String,
    val targetKey: String,
    val skill: LearningSkill,
    val taskType: ExerciseTaskType,
    val evidenceSource: EvidenceSource,
    val isCorrect: Boolean,
    val hintLevel: Int,
    val rating: FsrsRating,
    val latencyMs: Long,
    val createdAtEpochMs: Long,
    val clipId: String?,
    val contentVersion: String,
)

/**
 * Skill-scoped FSRS-6 memory state for a given learning target.
 */
data class FsrsReviewState(
    val targetKey: String,
    val skill: LearningSkill,
    val targetLabel: String,
    val targetMeaningTr: String,
    val sampleSentenceEn: String?,
    val sampleSentenceTr: String?,
    val clipId: String?,
    val stabilityDays: Double,
    val difficulty: Double,
    val reps: Int,
    val lapses: Int,
    val cardState: FsrsCardState,
    val lastReviewedAtEpochMs: Long?,
    val nextDueAtEpochMs: Long,
    val algorithmVersion: String,
    val lastEventId: String?,
)

/**
 * Real measured skill evidence aggregated strictly from append-only ReviewEvents.
 * Unmeasured skills have [attemptCount] == 0 and are NEVER reported as 0%.
 */
data class SkillEvidenceSummary(
    val skill: LearningSkill,
    val attemptCount: Int,
    val correctCount: Int,
    val noHintCorrectCount: Int,
    val trackedTargets: Int,
) {
    val isMeasured: Boolean get() = attemptCount > 0
    val accuracyPercent: Int?
        get() = if (attemptCount > 0) ((correctCount * 100.0) / attemptCount).toInt() else null
}

enum class TokenDiffKind {
    MATCH,
    SUBSTITUTION,
    INSERTION,
    DELETION,
}

data class DictationTokenDiff(
    val kind: TokenDiffKind,
    val expected: String?,
    val actual: String?,
)

data class DictationEvaluation(
    val isAccepted: Boolean,
    val exactNormalizedMatch: Boolean,
    val matchedVariant: String,
    val wordAccuracy: Float,
    val substitutions: Int,
    val insertions: Int,
    val deletions: Int,
    val diffs: List<DictationTokenDiff>,
)

data class LessonChoiceOption(
    val id: String,
    val text: String,
    val phoneticHint: String? = null,
)

sealed interface LessonExercise {
    val exerciseId: String
    val clipId: String
    val targetKey: String
    val targetLabel: String
    val targetMeaningTr: String
    val skill: LearningSkill
    val taskType: ExerciseTaskType
    val promptTr: String
    val contextSentenceEn: String
    val contextSentenceTr: String
    val explanationTr: String
    val hintTextTr: String
    val cueStartMs: Long?
    val cueEndMs: Long?

    data class MeaningChoice(
        override val exerciseId: String,
        override val clipId: String,
        override val targetKey: String,
        override val targetLabel: String,
        override val targetMeaningTr: String,
        override val promptTr: String,
        override val contextSentenceEn: String,
        override val contextSentenceTr: String,
        override val explanationTr: String,
        override val hintTextTr: String,
        override val cueStartMs: Long?,
        override val cueEndMs: Long?,
        val highlightedTerm: String,
        val options: List<LessonChoiceOption>,
        val correctOptionId: String,
    ) : LessonExercise {
        override val skill: LearningSkill = LearningSkill.CONTEXT
        override val taskType: ExerciseTaskType = ExerciseTaskType.MEANING_CHOICE
    }

    data class ClozeFill(
        override val exerciseId: String,
        override val clipId: String,
        override val targetKey: String,
        override val targetLabel: String,
        override val targetMeaningTr: String,
        override val promptTr: String,
        override val contextSentenceEn: String,
        override val contextSentenceTr: String,
        override val explanationTr: String,
        override val hintTextTr: String,
        override val cueStartMs: Long?,
        override val cueEndMs: Long?,
        val maskedSentenceEn: String,
        val expectedAnswer: String,
        val acceptedVariants: List<String>,
        val wordBankOptions: List<String>,
    ) : LessonExercise {
        override val skill: LearningSkill = LearningSkill.READ_RECOGNITION
        override val taskType: ExerciseTaskType = ExerciseTaskType.CLOZE_FILL
    }

    data class Dictation(
        override val exerciseId: String,
        override val clipId: String,
        override val targetKey: String,
        override val targetLabel: String,
        override val targetMeaningTr: String,
        override val promptTr: String,
        override val contextSentenceEn: String,
        override val contextSentenceTr: String,
        override val explanationTr: String,
        override val hintTextTr: String,
        override val cueStartMs: Long?,
        override val cueEndMs: Long?,
        val expectedTranscriptEn: String,
        val acceptedVariants: List<String>,
    ) : LessonExercise {
        override val skill: LearningSkill = LearningSkill.DICTATION
        override val taskType: ExerciseTaskType = ExerciseTaskType.DICTATION
    }

    data class MinimalPair(
        override val exerciseId: String,
        override val clipId: String,
        override val targetKey: String,
        override val targetLabel: String,
        override val targetMeaningTr: String,
        override val promptTr: String,
        override val contextSentenceEn: String,
        override val contextSentenceTr: String,
        override val explanationTr: String,
        override val hintTextTr: String,
        override val cueStartMs: Long?,
        override val cueEndMs: Long?,
        val contrastNoteTr: String,
        val options: List<LessonChoiceOption>,
        val correctOptionId: String,
    ) : LessonExercise {
        override val skill: LearningSkill = LearningSkill.LISTEN_RECOGNITION
        override val taskType: ExerciseTaskType = ExerciseTaskType.MINIMAL_PAIR
    }

    data class ContextTransfer(
        override val exerciseId: String,
        override val clipId: String,
        override val targetKey: String,
        override val targetLabel: String,
        override val targetMeaningTr: String,
        override val promptTr: String,
        override val contextSentenceEn: String,
        override val contextSentenceTr: String,
        override val explanationTr: String,
        override val hintTextTr: String,
        override val cueStartMs: Long?,
        override val cueEndMs: Long?,
        val newSituationTr: String,
        val options: List<LessonChoiceOption>,
        val correctOptionId: String,
    ) : LessonExercise {
        override val skill: LearningSkill = LearningSkill.PRODUCTION
        override val taskType: ExerciseTaskType = ExerciseTaskType.CONTEXT_TRANSFER
    }
}

data class ClipLesson(
    val clipId: String,
    val clipTitle: String,
    val contentVersion: String,
    val exercises: List<LessonExercise>,
)
