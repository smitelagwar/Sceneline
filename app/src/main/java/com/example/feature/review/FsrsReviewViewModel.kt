package com.example.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.EvidenceSource
import com.example.core.model.ExerciseTaskType
import com.example.core.model.FsrsRating
import com.example.core.model.FsrsReviewState
import com.example.core.model.LearningSkill
import com.example.data.learning.LearningEngineRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class FsrsReviewSessionUiState(
    val isLoading: Boolean = true,
    val totalTrackedCards: Int = 0,
    val dueCountAtStart: Int = 0,
    val isEarlyPracticeMode: Boolean = false,
    val queue: List<FsrsReviewState> = emptyList(),
    val currentIndex: Int = 0,
    val isAnswerRevealed: Boolean = false,
    val intervalPreviewsTr: Map<FsrsRating, String> = emptyMap(),
    val reviewedCount: Int = 0,
    val recalledCount: Int = 0,
    val isSessionFinished: Boolean = false,
) {
    val currentCard: FsrsReviewState?
        get() = queue.getOrNull(currentIndex)
}

class FsrsReviewViewModel(
    private val learningEngineRepository: LearningEngineRepository,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(FsrsReviewSessionUiState())
    val uiState: StateFlow<FsrsReviewSessionUiState> = _uiState.asStateFlow()

    private var activeEventId: String = UUID.randomUUID().toString()
    private var cardShownAtMs: Long = clock()
    private var isSubmitting: Boolean = false

    init {
        loadQueue(includeUpcomingFallback = false)
    }

    fun loadQueue(includeUpcomingFallback: Boolean = false) {
        viewModelScope.launch {
            isSubmitting = false
            _uiState.update { it.copy(isLoading = true) }
            val nowMs = clock()
            val allStates = learningEngineRepository.allFsrsStates.first()
            val dueOnly = learningEngineRepository.prioritizeQueue(
                states = allStates,
                nowEpochMs = nowMs,
                includeUpcomingFallback = false,
            )
            val queue = if (dueOnly.isNotEmpty() || !includeUpcomingFallback) {
                dueOnly
            } else {
                learningEngineRepository.prioritizeQueue(
                    states = allStates,
                    nowEpochMs = nowMs,
                    includeUpcomingFallback = true,
                ).take(10)
            }

            activeEventId = UUID.randomUUID().toString()
            cardShownAtMs = nowMs
            val firstCard = queue.firstOrNull()
            _uiState.value = FsrsReviewSessionUiState(
                isLoading = false,
                totalTrackedCards = allStates.size,
                dueCountAtStart = dueOnly.size,
                isEarlyPracticeMode = dueOnly.isEmpty() && includeUpcomingFallback && queue.isNotEmpty(),
                queue = queue,
                currentIndex = 0,
                isAnswerRevealed = false,
                intervalPreviewsTr = firstCard?.let {
                    learningEngineRepository.previewIntervalsTr(it, nowMs)
                } ?: emptyMap(),
                reviewedCount = 0,
                recalledCount = 0,
                isSessionFinished = false,
            )
        }
    }

    fun revealAnswer() {
        _uiState.update { it.copy(isAnswerRevealed = true) }
    }

    fun submitRating(rating: FsrsRating) {
        val state = _uiState.value
        val card = state.currentCard ?: return
        if (!state.isAnswerRevealed || state.isSessionFinished || isSubmitting) return

        isSubmitting = true
        val nowMs = clock()
        val latencyMs = (nowMs - cardShownAtMs).coerceAtLeast(1L)
        val eventId = activeEventId
        val isCorrect = rating != FsrsRating.AGAIN

        viewModelScope.launch {
            try {
                learningEngineRepository.recordMeasuredAttempt(
                    eventId = eventId,
                    targetKey = card.targetKey,
                    skill = card.skill,
                    taskType = mapSkillToTaskType(card.skill),
                    evidenceSource = EvidenceSource.FSRS_REVIEW,
                    targetLabel = card.targetLabel,
                    targetMeaningTr = card.targetMeaningTr,
                    sampleSentenceEn = card.sampleSentenceEn,
                    sampleSentenceTr = card.sampleSentenceTr,
                    isCorrect = isCorrect,
                    hintLevel = 0,
                    latencyMs = latencyMs,
                    clipId = card.clipId,
                    contentVersion = "fsrs-review-v1",
                    overrideRating = rating,
                    nowEpochMs = nowMs,
                )

                val nextIndex = state.currentIndex + 1
                val finished = nextIndex >= state.queue.size
                val nextCard = state.queue.getOrNull(nextIndex)
                activeEventId = UUID.randomUUID().toString()
                cardShownAtMs = clock()

                _uiState.update { current ->
                    current.copy(
                        currentIndex = nextIndex,
                        isAnswerRevealed = false,
                        intervalPreviewsTr = nextCard?.let {
                            learningEngineRepository.previewIntervalsTr(it, cardShownAtMs)
                        } ?: emptyMap(),
                        reviewedCount = current.reviewedCount + 1,
                        recalledCount = current.recalledCount + if (isCorrect) 1 else 0,
                        isSessionFinished = finished,
                    )
                }
            } finally {
                isSubmitting = false
            }
        }
    }

    private fun mapSkillToTaskType(skill: LearningSkill): ExerciseTaskType = when (skill) {
        LearningSkill.CONTEXT -> ExerciseTaskType.MEANING_CHOICE
        LearningSkill.READ_RECOGNITION -> ExerciseTaskType.CLOZE_FILL
        LearningSkill.DICTATION -> ExerciseTaskType.DICTATION
        LearningSkill.LISTEN_RECOGNITION -> ExerciseTaskType.MINIMAL_PAIR
        LearningSkill.PRODUCTION,
        LearningSkill.SHADOWING_SELF,
        -> ExerciseTaskType.CONTEXT_TRANSFER
    }

    companion object {
        fun factory(
            learningEngineRepository: LearningEngineRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return FsrsReviewViewModel(learningEngineRepository) as T
            }
        }
    }
}
