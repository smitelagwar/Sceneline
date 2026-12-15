package com.example.feature.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.components.EmptyStatePanel
import com.example.core.model.FsrsRating
import com.example.core.model.FsrsReviewState
import java.util.Locale

@Composable
fun FsrsReviewScreen(
    viewModel: FsrsReviewViewModel,
    onBack: () -> Unit,
    onOpenClipLesson: ((clipId: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        FsrsTopBar(
            subtitle = if (uiState.isEarlyPracticeMode) {
                stringResource(R.string.fsrs_early_practice_subtitle)
            } else {
                stringResource(R.string.fsrs_queue_subtitle)
            },
            counterText = if (uiState.queue.isNotEmpty() && !uiState.isSessionFinished) {
                "${(uiState.currentIndex + 1).coerceAtMost(uiState.queue.size)} / ${uiState.queue.size}"
            } else {
                null
            },
            onBack = onBack,
        )

        if (uiState.queue.isNotEmpty()) {
            val fraction = if (uiState.isSessionFinished) {
                1f
            } else {
                (uiState.currentIndex.toFloat() / uiState.queue.size.toFloat()).coerceIn(0f, 1f)
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                uiState.isSessionFinished -> {
                    FsrsSessionCompletedCard(
                        reviewedCount = uiState.reviewedCount,
                        recalledCount = uiState.recalledCount,
                        onDone = onBack,
                    )
                }

                uiState.currentCard == null -> {
                    FsrsEmptyOrCaughtUpState(
                        totalTrackedCards = uiState.totalTrackedCards,
                        onStartEarlyPractice = { viewModel.loadQueue(includeUpcomingFallback = true) },
                        onBack = onBack,
                    )
                }

                else -> {
                    FsrsActiveCardBody(
                        card = uiState.currentCard!!,
                        isRevealed = uiState.isAnswerRevealed,
                        intervalPreviewsTr = uiState.intervalPreviewsTr,
                        onReveal = viewModel::revealAnswer,
                        onRate = viewModel::submitRating,
                        onOpenClipLesson = onOpenClipLesson,
                    )
                }
            }
        }
    }
}

@Composable
private fun FsrsTopBar(
    subtitle: String,
    counterText: String?,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("fsrs_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.player_back_cd),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.fsrs_review_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (counterText != null) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = counterText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun FsrsActiveCardBody(
    card: FsrsReviewState,
    isRevealed: Boolean,
    intervalPreviewsTr: Map<FsrsRating, String>,
    onReveal: () -> Unit,
    onRate: (FsrsRating) -> Unit,
    onOpenClipLesson: ((clipId: String) -> Unit)?,
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = SceneTheme.spacing.screenHorizontal, vertical = SceneTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fsrs_review_card"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = card.skill.labelTr,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            text = String.format(
                                Locale.US,
                                "Tekrar %d · S=%.1fg · D=%.1f",
                                card.reps,
                                card.stabilityDays,
                                card.difficulty,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        text = card.targetLabel,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    if (!card.sampleSentenceEn.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = SceneTheme.colors.activeCueSurface,
                        ) {
                            Text(
                                text = card.sampleSentenceEn,
                                style = MaterialTheme.typography.bodyLarge,
                                color = SceneTheme.colors.onActiveCueSurface,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = isRevealed) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                            Text(
                                text = card.targetMeaningTr,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (!card.sampleSentenceTr.isNullOrBlank()) {
                                Text(
                                    text = card.sampleSentenceTr,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (card.clipId != null && onOpenClipLesson != null) {
                                OutlinedButton(
                                    onClick = { onOpenClipLesson(card.clipId) },
                                    modifier = Modifier.heightIn(min = 44.dp),
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Text(stringResource(R.string.fsrs_open_source_lesson))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Rating Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SceneTheme.spacing.screenHorizontal, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!isRevealed) {
                    Button(
                        onClick = onReveal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .height(48.dp)
                            .testTag("fsrs_reveal_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.review_reveal_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FsrsRating.entries.forEach { rating ->
                            val accent = when (rating) {
                                FsrsRating.AGAIN -> SceneTheme.colors.error
                                FsrsRating.HARD -> SceneTheme.colors.activeCueAccent
                                FsrsRating.GOOD -> MaterialTheme.colorScheme.primary
                                FsrsRating.EASY -> SceneTheme.colors.success
                            }
                            Button(
                                onClick = { onRate(rating) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .testTag("fsrs_rate_${rating.name.lowercase(Locale.ROOT)}"),
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent.copy(alpha = 0.16f),
                                    contentColor = accent,
                                ),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 4.dp,
                                    vertical = 8.dp,
                                ),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = rating.labelTr,
                                        style = MaterialTheme.typography.labelLarge,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = intervalPreviewsTr[rating].orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FsrsEmptyOrCaughtUpState(
    totalTrackedCards: Int,
    onStartEarlyPractice: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .padding(SceneTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyStatePanel(
            icon = if (totalTrackedCards > 0) Icons.Outlined.CheckCircle else Icons.Outlined.AutoAwesome,
            title = if (totalTrackedCards > 0) {
                stringResource(R.string.fsrs_caught_up_title)
            } else {
                stringResource(R.string.fsrs_no_cards_title)
            },
            body = if (totalTrackedCards > 0) {
                stringResource(R.string.fsrs_caught_up_body, totalTrackedCards)
            } else {
                stringResource(R.string.fsrs_no_cards_body)
            },
        )
        if (totalTrackedCards > 0) {
            Button(
                onClick = onStartEarlyPractice,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("fsrs_early_practice_button"),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(stringResource(R.string.fsrs_early_practice_cta))
            }
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(stringResource(R.string.lesson_complete_done_cta))
        }
    }
}

@Composable
private fun FsrsSessionCompletedCard(
    reviewedCount: Int,
    recalledCount: Int,
    onDone: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .padding(SceneTheme.spacing.lg)
            .testTag("fsrs_session_completed"),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyStatePanel(
            icon = Icons.Outlined.CheckCircle,
            title = stringResource(R.string.fsrs_session_done_title),
            body = stringResource(R.string.fsrs_session_done_body, reviewedCount, recalledCount),
        )
        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(stringResource(R.string.lesson_complete_done_cta))
        }
    }
}
