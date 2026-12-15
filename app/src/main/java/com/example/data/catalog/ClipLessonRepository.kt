package com.example.data.catalog

import android.content.Context
import com.example.core.model.ClipLesson
import com.example.core.model.LessonChoiceOption
import com.example.core.model.LessonExercise
import com.example.domain.learning.AnswerEvaluator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class ClipLessonsBundleDto(
    val schemaVersion: Int,
    val contentVersion: String,
    val lessons: List<ClipLessonDto>,
)

@Serializable
private data class ClipLessonDto(
    val clipId: String,
    val clipTitle: String,
    val exercises: List<LessonExerciseDto>,
)

@Serializable
private data class LessonChoiceOptionDto(
    val id: String,
    val text: String,
    val phoneticHint: String? = null,
)

@Serializable
private data class LessonExerciseDto(
    val type: String,
    val exerciseId: String,
    val targetKey: String,
    val targetLabel: String,
    val targetMeaningTr: String,
    val promptTr: String,
    val contextSentenceEn: String,
    val contextSentenceTr: String,
    val explanationTr: String,
    val hintTextTr: String,
    val cueStartMs: Long? = null,
    val cueEndMs: Long? = null,
    val highlightedTerm: String? = null,
    val maskedSentenceEn: String? = null,
    val expectedAnswer: String? = null,
    val expectedTranscriptEn: String? = null,
    val acceptedVariants: List<String> = emptyList(),
    val wordBankOptions: List<String> = emptyList(),
    val contrastNoteTr: String? = null,
    val newSituationTr: String? = null,
    val options: List<LessonChoiceOptionDto> = emptyList(),
    val correctOptionId: String? = null,
)

/**
 * Loads verified 5-stage clip lessons from bundled JSON and enforces strict ambiguity validation
 * at load time so no multiple-choice question with duplicate/ambiguous answers can ever surface.
 */
class ClipLessonRepository(
    private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var cachedByClipId: Map<String, ClipLesson>? = null

    suspend fun getAllLessons(): Map<String, ClipLesson> = mutex.withLock {
        cachedByClipId?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            val raw = context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val dto = json.decodeFromString(ClipLessonsBundleDto.serializer(), raw)
            dto.lessons.associate { lessonDto ->
                val verifiedExercises = lessonDto.exercises.mapNotNull { ex ->
                    ex.toVerifiedDomainOrNull(lessonDto.clipId)
                }
                lessonDto.clipId to ClipLesson(
                    clipId = lessonDto.clipId,
                    clipTitle = lessonDto.clipTitle,
                    contentVersion = dto.contentVersion,
                    exercises = verifiedExercises,
                )
            }
        }
        cachedByClipId = loaded
        loaded
    }

    suspend fun getLessonForClip(clipId: String): ClipLesson? = getAllLessons()[clipId]

    /**
     * Deterministically generates a real cue-backed active lesson (Cloze Fill + Audio Dictation)
     * directly from verified SRT cues for newly ingested A5 catalog clips that do not yet have a
     * hand-authored 5-stage JSON entry, preventing any dead-end lesson action.
     */
    fun buildCueBackedLesson(clip: com.example.core.model.SceneClip): ClipLesson? {
        val candidateCues = clip.cues.filter { it.textEn.isNotBlank() && it.textTr.isNotBlank() }
        if (candidateCues.isEmpty()) return null

        val exercises = mutableListOf<LessonExercise>()
        val primaryCue = candidateCues.maxByOrNull { it.textEn.length } ?: candidateCues.first()
        val tokenRegex = Regex("[A-Za-z][A-Za-z'’-]{2,}")
        val stopWords = setOf("the", "and", "for", "you", "are", "was", "were", "that", "this", "with", "have", "from", "just", "your", "her", "his", "not", "but")
        val contentWords = tokenRegex.findAll(primaryCue.textEn).map { it.value }.toList()
        val chosenWord = contentWords.firstOrNull { it.lowercase() !in stopWords && it.length >= 4 }
            ?: contentWords.maxByOrNull { it.length }

        if (chosenWord != null) {
            val masked = primaryCue.textEn.replaceFirst(chosenWord, "_____", ignoreCase = true)
            if (masked != primaryCue.textEn) {
                val targetKey = "clip:${clip.clipId}:cloze:${chosenWord.lowercase()}"
                exercises.add(
                    LessonExercise.ClozeFill(
                        exerciseId = "${clip.clipId}_auto_cloze",
                        clipId = clip.clipId,
                        targetKey = targetKey,
                        targetLabel = chosenWord,
                        targetMeaningTr = clip.focusNoteTr.ifBlank { primaryCue.textTr },
                        promptTr = "Sahne repliğindeki eksik İngilizce sözcüğü bağlama göre tamamlayın.",
                        contextSentenceEn = primaryCue.textEn,
                        contextSentenceTr = primaryCue.textTr,
                        explanationTr = clip.focusNoteTr.ifBlank { "Doğru ifade: \"$chosenWord\"" },
                        hintTextTr = "Türkçe karşılık: ${primaryCue.textTr}",
                        cueStartMs = primaryCue.startMs,
                        cueEndMs = primaryCue.endMs,
                        maskedSentenceEn = masked,
                        expectedAnswer = chosenWord,
                        acceptedVariants = emptyList(),
                        wordBankOptions = listOf(chosenWord),
                    ),
                )
            }
        }

        val dictationCue = candidateCues.firstOrNull { it.textEn.split(" ").size in 3..12 } ?: primaryCue
        exercises.add(
            LessonExercise.Dictation(
                exerciseId = "${clip.clipId}_auto_dictation",
                clipId = clip.clipId,
                targetKey = "clip:${clip.clipId}:dictation:${dictationCue.cueId}",
                targetLabel = clip.focusExpression.ifBlank { clip.title },
                targetMeaningTr = dictationCue.textTr,
                promptTr = "Sahne sesini dinleyin ve duyduğunuz İngilizce repliği yazın.",
                contextSentenceEn = dictationCue.textEn,
                contextSentenceTr = dictationCue.textTr,
                explanationTr = clip.focusNoteTr.ifBlank { dictationCue.textTr },
                hintTextTr = "Anlam ipucu: ${dictationCue.textTr}",
                cueStartMs = dictationCue.startMs,
                cueEndMs = dictationCue.endMs,
                expectedTranscriptEn = dictationCue.textEn,
                acceptedVariants = emptyList(),
            ),
        )

        return ClipLesson(
            clipId = clip.clipId,
            clipTitle = clip.title,
            contentVersion = "cue-derived-a5.v1",
            exercises = exercises,
        )
    }

    private fun LessonExerciseDto.toVerifiedDomainOrNull(clipId: String): LessonExercise? {
        val domainOptions = options.map { LessonChoiceOption(it.id, it.text, it.phoneticHint) }
        return when (type) {
            "MEANING_CHOICE" -> {
                val correctId = correctOptionId ?: return null
                if (!AnswerEvaluator.validateMultipleChoiceOptions(domainOptions, correctId)) return null
                LessonExercise.MeaningChoice(
                    exerciseId = exerciseId,
                    clipId = clipId,
                    targetKey = targetKey,
                    targetLabel = targetLabel,
                    targetMeaningTr = targetMeaningTr,
                    promptTr = promptTr,
                    contextSentenceEn = contextSentenceEn,
                    contextSentenceTr = contextSentenceTr,
                    explanationTr = explanationTr,
                    hintTextTr = hintTextTr,
                    cueStartMs = cueStartMs,
                    cueEndMs = cueEndMs,
                    highlightedTerm = highlightedTerm ?: targetLabel,
                    options = domainOptions,
                    correctOptionId = correctId,
                )
            }

            "CLOZE_FILL" -> {
                val masked = maskedSentenceEn?.takeIf { it.isNotBlank() } ?: return null
                val expected = expectedAnswer?.takeIf { it.isNotBlank() } ?: return null
                LessonExercise.ClozeFill(
                    exerciseId = exerciseId,
                    clipId = clipId,
                    targetKey = targetKey,
                    targetLabel = targetLabel,
                    targetMeaningTr = targetMeaningTr,
                    promptTr = promptTr,
                    contextSentenceEn = contextSentenceEn,
                    contextSentenceTr = contextSentenceTr,
                    explanationTr = explanationTr,
                    hintTextTr = hintTextTr,
                    cueStartMs = cueStartMs,
                    cueEndMs = cueEndMs,
                    maskedSentenceEn = masked,
                    expectedAnswer = expected,
                    acceptedVariants = acceptedVariants,
                    wordBankOptions = wordBankOptions,
                )
            }

            "DICTATION" -> {
                val transcript = expectedTranscriptEn?.takeIf { it.isNotBlank() } ?: return null
                LessonExercise.Dictation(
                    exerciseId = exerciseId,
                    clipId = clipId,
                    targetKey = targetKey,
                    targetLabel = targetLabel,
                    targetMeaningTr = targetMeaningTr,
                    promptTr = promptTr,
                    contextSentenceEn = contextSentenceEn,
                    contextSentenceTr = contextSentenceTr,
                    explanationTr = explanationTr,
                    hintTextTr = hintTextTr,
                    cueStartMs = cueStartMs,
                    cueEndMs = cueEndMs,
                    expectedTranscriptEn = transcript,
                    acceptedVariants = acceptedVariants,
                )
            }

            "MINIMAL_PAIR" -> {
                val correctId = correctOptionId ?: return null
                if (!AnswerEvaluator.validateMultipleChoiceOptions(domainOptions, correctId)) return null
                LessonExercise.MinimalPair(
                    exerciseId = exerciseId,
                    clipId = clipId,
                    targetKey = targetKey,
                    targetLabel = targetLabel,
                    targetMeaningTr = targetMeaningTr,
                    promptTr = promptTr,
                    contextSentenceEn = contextSentenceEn,
                    contextSentenceTr = contextSentenceTr,
                    explanationTr = explanationTr,
                    hintTextTr = hintTextTr,
                    cueStartMs = cueStartMs,
                    cueEndMs = cueEndMs,
                    contrastNoteTr = contrastNoteTr ?: explanationTr,
                    options = domainOptions,
                    correctOptionId = correctId,
                )
            }

            "CONTEXT_TRANSFER" -> {
                val correctId = correctOptionId ?: return null
                if (!AnswerEvaluator.validateMultipleChoiceOptions(domainOptions, correctId)) return null
                LessonExercise.ContextTransfer(
                    exerciseId = exerciseId,
                    clipId = clipId,
                    targetKey = targetKey,
                    targetLabel = targetLabel,
                    targetMeaningTr = targetMeaningTr,
                    promptTr = promptTr,
                    contextSentenceEn = contextSentenceEn,
                    contextSentenceTr = contextSentenceTr,
                    explanationTr = explanationTr,
                    hintTextTr = hintTextTr,
                    cueStartMs = cueStartMs,
                    cueEndMs = cueEndMs,
                    newSituationTr = newSituationTr ?: promptTr,
                    options = domainOptions,
                    correctOptionId = correctId,
                )
            }

            else -> null
        }
    }

    companion object {
        const val ASSET_PATH = "seed/clip_lessons.v1.json"
    }
}
