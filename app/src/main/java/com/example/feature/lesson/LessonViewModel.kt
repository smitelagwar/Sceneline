package com.example.feature.lesson

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.media.Media3ScenePlayer
import com.example.core.media.PlaybackPhase
import com.example.core.media.SceneMediaSource
import com.example.core.media.ScenePlayer
import com.example.core.model.ClipLesson
import com.example.core.model.DictationEvaluation
import com.example.core.model.EvidenceSource
import com.example.core.model.FsrsRating
import com.example.core.model.FsrsReviewState
import com.example.core.model.LearningSkill
import com.example.core.model.LessonExercise
import com.example.core.model.SceneClip
import com.example.data.catalog.ClipLessonRepository
import com.example.data.catalog.PilotCatalogRepository
import com.example.data.learning.LearningEngineRepository
import com.example.domain.learning.AnswerEvaluator
import com.example.domain.learning.FsrsScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ExerciseSubmissionResult(
    val isCorrect: Boolean,
    val derivedRating: FsrsRating,
    val nextIntervalLabelTr: String,
    val expectedDisplay: String,
    val dictationEvaluation: DictationEvaluation? = null,
    val scheduledState: FsrsReviewState,
)

data class CompletedExerciseSummary(
    val exerciseId: String,
    val stageNumber: Int,
    val skill: LearningSkill,
    val targetLabel: String,
    val isCorrect: Boolean,
    val hintLevel: Int,
    val rating: FsrsRating,
    val nextIntervalLabelTr: String,
)

data class LessonScreenUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val lesson: ClipLesson? = null,
    val clip: SceneClip? = null,
    val currentIndex: Int = 0,
    val selectedOptionId: String? = null,
    val textInput: String = "",
    val hintLevel: Int = 0,
    val submission: ExerciseSubmissionResult? = null,
    val completedResults: List<CompletedExerciseSummary> = emptyList(),
    val isFinished: Boolean = false,
    val isAudioAvailable: Boolean = false,
    val isAudioPlaying: Boolean = false,
    val audioSpeed: Float = 1.0f,
) {
    val totalSteps: Int get() = lesson?.exercises?.size ?: 0
    val currentExercise: LessonExercise?
        get() = lesson?.exercises?.getOrNull(currentIndex)
    val correctCount: Int get() = completedResults.count { it.isCorrect }
    val canSubmit: Boolean
        get() {
            if (submission != null || isFinished) return false
            return when (currentExercise) {
                is LessonExercise.MeaningChoice,
                is LessonExercise.MinimalPair,
                is LessonExercise.ContextTransfer,
                -> selectedOptionId != null

                is LessonExercise.ClozeFill,
                is LessonExercise.Dictation,
                -> textInput.isNotBlank()

                null -> false
            }
        }
}

class LessonViewModel(
    private val clipId: String,
    private val clipLessonRepository: ClipLessonRepository,
    private val catalogRepository: PilotCatalogRepository,
    private val learningEngineRepository: LearningEngineRepository,
    private val scenePlayer: ScenePlayer? = null,
    private val ownedPlayerScope: CoroutineScope? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(LessonScreenUiState())
    val uiState: StateFlow<LessonScreenUiState> = _uiState.asStateFlow()

    private var activeEventId: String = UUID.randomUUID().toString()
    private var stepStartedAtMs: Long = clock()
    private var activeClipEndBoundMs: Long? = null
    private var playerObserverJob: Job? = null

    init {
        observePlayerIfPresent()
        loadLesson()
    }

    fun loadLesson() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val clip = runCatching { catalogRepository.getClipById(clipId) }.getOrNull()
            val lesson = runCatching { clipLessonRepository.getLessonForClip(clipId) }.getOrNull()
                ?: clip?.let { clipLessonRepository.buildCueBackedLesson(it) }

            if (lesson == null || lesson.exercises.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Bu sahne için doğrulanmış ders bulunamadı ($clipId).",
                    )
                }
                return@launch
            }

            if (clip != null && scenePlayer != null) {
                scenePlayer.prepare(
                    source = SceneMediaSource.BundledAsset(
                        clipId = clip.clipId,
                        assetPath = clip.mediaAssetPath,
                        durationMs = clip.durationMs,
                        startPositionMs = 0L,
                    ),
                    initialSpeed = 1.0f,
                    autoPlay = false,
                )
            }

            activeEventId = UUID.randomUUID().toString()
            stepStartedAtMs = clock()
            _uiState.value = LessonScreenUiState(
                isLoading = false,
                lesson = lesson,
                clip = clip,
                currentIndex = 0,
                isAudioAvailable = clip != null && scenePlayer != null,
            )
        }
    }

    private fun observePlayerIfPresent() {
        val player = scenePlayer ?: return
        playerObserverJob?.cancel()
        playerObserverJob = viewModelScope.launch {
            player.state.collect { state ->
                val endBound = activeClipEndBoundMs
                if (endBound != null && state.isPlaying && state.positionMs >= endBound) {
                    activeClipEndBoundMs = null
                    player.pause()
                }
                _uiState.update { current ->
                    current.copy(
                        isAudioPlaying = state.isPlaying && state.phase != PlaybackPhase.ENDED,
                        audioSpeed = state.playbackSpeed,
                    )
                }
            }
        }
    }

    fun playCurrentCueAudio(slow: Boolean = false) {
        val player = scenePlayer ?: return
        val exercise = _uiState.value.currentExercise ?: return
        val startMs = exercise.cueStartMs ?: return
        val endMs = exercise.cueEndMs ?: (_uiState.value.clip?.durationMs ?: return)
        val speed = if (slow) 0.75f else 1.0f

        activeClipEndBoundMs = endMs
        player.setCueLoop(null)
        player.setSpeed(speed)
        player.seekTo(startMs)
        player.play()
    }

    fun stopAudio() {
        activeClipEndBoundMs = null
        scenePlayer?.pause()
    }

    fun selectOption(optionId: String) {
        if (_uiState.value.submission != null) return
        _uiState.update { it.copy(selectedOptionId = optionId) }
    }

    fun updateTextInput(value: String) {
        if (_uiState.value.submission != null) return
        _uiState.update { it.copy(textInput = value) }
    }

    fun pickWordBankChip(word: String) {
        if (_uiState.value.submission != null) return
        _uiState.update { it.copy(textInput = word) }
    }

    fun requestHint() {
        if (_uiState.value.submission != null) return
        _uiState.update { current ->
            current.copy(hintLevel = (current.hintLevel + 1).coerceAtMost(2))
        }
    }

    fun submitCurrentAnswer() {
        val state = _uiState.value
        val lesson = state.lesson ?: return
        val exercise = state.currentExercise ?: return
        if (state.submission != null || !state.canSubmit) return

        stopAudio()

        var dictationEval: DictationEvaluation? = null
        val expectedDisplay: String
        val isCorrect: Boolean

        when (exercise) {
            is LessonExercise.MeaningChoice -> {
                isCorrect = state.selectedOptionId == exercise.correctOptionId
                expectedDisplay = exercise.options.firstOrNull { it.id == exercise.correctOptionId }?.text
                    ?: exercise.targetMeaningTr
            }

            is LessonExercise.MinimalPair -> {
                isCorrect = state.selectedOptionId == exercise.correctOptionId
                expectedDisplay = exercise.options.firstOrNull { it.id == exercise.correctOptionId }?.text
                    ?: exercise.targetLabel
            }

            is LessonExercise.ContextTransfer -> {
                isCorrect = state.selectedOptionId == exercise.correctOptionId
                expectedDisplay = exercise.options.firstOrNull { it.id == exercise.correctOptionId }?.text
                    ?: exercise.targetLabel
            }

            is LessonExercise.ClozeFill -> {
                isCorrect = AnswerEvaluator.isClozeAnswerCorrect(
                    userInput = state.textInput,
                    expected = exercise.expectedAnswer,
                    acceptedVariants = exercise.acceptedVariants,
                )
                expectedDisplay = exercise.expectedAnswer
            }

            is LessonExercise.Dictation -> {
                val eval = AnswerEvaluator.evaluateDictation(
                    userInput = state.textInput,
                    expected = exercise.expectedTranscriptEn,
                    acceptedVariants = exercise.acceptedVariants,
                )
                dictationEval = eval
                isCorrect = eval.isAccepted
                expectedDisplay = exercise.expectedTranscriptEn
            }
        }

        val nowMs = clock()
        val latencyMs = (nowMs - stepStartedAtMs).coerceAtLeast(1L)
        val derivedRating = FsrsScheduler.deriveMeasuredRating(
            isCorrect = isCorrect,
            hintLevel = state.hintLevel,
            latencyMs = latencyMs,
        )
        val eventId = activeEventId

        viewModelScope.launch {
            val updatedFsrs = learningEngineRepository.recordMeasuredAttempt(
                eventId = eventId,
                targetKey = exercise.targetKey,
                skill = exercise.skill,
                taskType = exercise.taskType,
                evidenceSource = EvidenceSource.CLIP_LESSON,
                targetLabel = exercise.targetLabel,
                targetMeaningTr = exercise.targetMeaningTr,
                sampleSentenceEn = exercise.contextSentenceEn,
                sampleSentenceTr = exercise.contextSentenceTr,
                isCorrect = isCorrect,
                hintLevel = state.hintLevel,
                latencyMs = latencyMs,
                clipId = exercise.clipId,
                contentVersion = lesson.contentVersion,
                overrideRating = derivedRating,
                nowEpochMs = nowMs,
            )

            val intervalLabel = formatIntervalLabelTr(
                rating = derivedRating,
                nextDueAtEpochMs = updatedFsrs.nextDueAtEpochMs,
                nowEpochMs = nowMs,
            )

            val submissionResult = ExerciseSubmissionResult(
                isCorrect = isCorrect,
                derivedRating = derivedRating,
                nextIntervalLabelTr = intervalLabel,
                expectedDisplay = expectedDisplay,
                dictationEvaluation = dictationEval,
                scheduledState = updatedFsrs,
            )

            val summaryItem = CompletedExerciseSummary(
                exerciseId = exercise.exerciseId,
                stageNumber = state.currentIndex + 1,
                skill = exercise.skill,
                targetLabel = exercise.targetLabel,
                isCorrect = isCorrect,
                hintLevel = state.hintLevel,
                rating = derivedRating,
                nextIntervalLabelTr = intervalLabel,
            )

            _uiState.update { current ->
                current.copy(
                    submission = submissionResult,
                    completedResults = current.completedResults + summaryItem,
                )
            }
        }
    }

    fun advanceToNext() {
        val state = _uiState.value
        val lesson = state.lesson ?: return
        stopAudio()

        val nextIdx = state.currentIndex + 1
        if (nextIdx >= lesson.exercises.size) {
            _uiState.update {
                it.copy(
                    isFinished = true,
                    submission = null,
                )
            }
            return
        }

        activeEventId = UUID.randomUUID().toString()
        stepStartedAtMs = clock()
        _uiState.update {
            it.copy(
                currentIndex = nextIdx,
                selectedOptionId = null,
                textInput = "",
                hintLevel = 0,
                submission = null,
            )
        }
    }

    fun restartLesson() {
        stopAudio()
        activeEventId = UUID.randomUUID().toString()
        stepStartedAtMs = clock()
        _uiState.update {
            it.copy(
                currentIndex = 0,
                selectedOptionId = null,
                textInput = "",
                hintLevel = 0,
                submission = null,
                completedResults = emptyList(),
                isFinished = false,
            )
        }
    }

    override fun onCleared() {
        playerObserverJob?.cancel()
        scenePlayer?.release()
        ownedPlayerScope?.coroutineContext?.get(Job)?.cancel()
        super.onCleared()
    }

    companion object {
        fun formatIntervalLabelTr(
            rating: FsrsRating,
            nextDueAtEpochMs: Long,
            nowEpochMs: Long,
        ): String {
            if (rating == FsrsRating.AGAIN) {
                return "${FsrsScheduler.SAME_DAY_RELEARN_MINUTES} dk"
            }
            val days = ((nextDueAtEpochMs - nowEpochMs) / FsrsScheduler.MILLIS_PER_DAY).coerceAtLeast(1L)
            return "$days gün"
        }

        fun factory(
            context: Context,
            clipId: String,
            clipLessonRepository: ClipLessonRepository,
            catalogRepository: PilotCatalogRepository,
            learningEngineRepository: LearningEngineRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                val player = Media3ScenePlayer(
                    context = context.applicationContext,
                    scope = playerScope,
                )
                return LessonViewModel(
                    clipId = clipId,
                    clipLessonRepository = clipLessonRepository,
                    catalogRepository = catalogRepository,
                    learningEngineRepository = learningEngineRepository,
                    scenePlayer = player,
                    ownedPlayerScope = playerScope,
                ) as T
            }
        }
    }
}
