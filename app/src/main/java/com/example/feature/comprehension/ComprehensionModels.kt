package com.example.feature.comprehension

import androidx.compose.runtime.Immutable
import com.example.core.media.PlaybackPhase
import com.example.core.media.PlayerState
import com.example.core.model.SceneCue

@Immutable
enum class ComprehensionCategory(val rawKey: String) {
    ALL("ALL"),
    MOVIE("MOVIE"),
    SERIES("SERIES"),
    ANIMATION("ANIMATION"),
    ;

    companion object {
        fun fromRaw(raw: String?): ComprehensionCategory = when (raw?.trim()?.uppercase()) {
            "MOVIE" -> MOVIE
            "SERIES" -> SERIES
            "ANIMATION" -> ANIMATION
            else -> MOVIE
        }
    }
}

@Immutable
data class ComprehensionOption(
    val optionId: String,
    val textEn: String,
)

@Immutable
data class ComprehensionChallenge(
    val challengeId: String,
    val videoId: String,
    val franchise: String,
    val category: ComprehensionCategory,
    val cefrLevel: String,
    val accent: String,
    val startSeconds: Int,
    val endSeconds: Int,
    val sentenceCount: Int,
    val correctOptionId: String,
    val options: List<ComprehensionOption>,
    val cues: List<SceneCue>,
) {
    val startMs: Long get() = startSeconds * 1000L
    val endMs: Long get() = endSeconds * 1000L
    val durationMs: Long get() = ((endSeconds - startSeconds).coerceAtLeast(1)) * 1000L
    val durationSeconds: Int get() = (endSeconds - startSeconds).coerceAtLeast(1)
}

@Immutable
data class ComprehensionProgress(
    val solvedIds: Set<String> = emptySet(),
    val correctCount: Int = 0,
    val attemptCount: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
) {
    /** Real measured percentage; null when no attempts have been made (never fake 0%). */
    val accuracyPercent: Int?
        get() = if (attemptCount <= 0) null else ((correctCount * 100) / attemptCount).coerceIn(0, 100)
}

@Immutable
data class ComprehensionPlaybackChrome(
    val phase: PlaybackPhase = PlaybackPhase.IDLE,
    val playbackSpeed: Float = 1.0f,
    val isMuted: Boolean = false,
    val errorMessage: String? = null,
) {
    val isPlaying: Boolean get() = phase == PlaybackPhase.PLAYING
    val isBuffering: Boolean
        get() = phase == PlaybackPhase.LOADING || phase == PlaybackPhase.BUFFERING
}

@Immutable
data class ComprehensionUiState(
    val isLoading: Boolean = true,
    val isOnline: Boolean = true,
    val allChallenges: List<ComprehensionChallenge> = emptyList(),
    val filteredChallenges: List<ComprehensionChallenge> = emptyList(),
    val currentIndex: Int = 0,
    val selectedCategory: ComprehensionCategory = ComprehensionCategory.ALL,
    val selectedCefr: String? = null,
    val presentedOptions: List<ComprehensionOption> = emptyList(),
    val selectedOptionId: String? = null,
    val hasClipEnded: Boolean = false,
    val progress: ComprehensionProgress = ComprehensionProgress(),
    val playbackChrome: ComprehensionPlaybackChrome = ComprehensionPlaybackChrome(),
    val webViewEpoch: Int = 0,
    val statusBannerTr: String? = null,
) {
    val currentChallenge: ComprehensionChallenge?
        get() = filteredChallenges.getOrNull(currentIndex)

    val isAnswered: Boolean
        get() = selectedOptionId != null

    val isAnswerCorrect: Boolean?
        get() {
            val chosen = selectedOptionId ?: return null
            val challenge = currentChallenge ?: return null
            return chosen == challenge.correctOptionId
        }
}

internal fun PlayerState.toComprehensionChrome(): ComprehensionPlaybackChrome =
    ComprehensionPlaybackChrome(
        phase = phase,
        playbackSpeed = playbackSpeed,
        isMuted = isMuted,
        errorMessage = errorMessage,
    )
