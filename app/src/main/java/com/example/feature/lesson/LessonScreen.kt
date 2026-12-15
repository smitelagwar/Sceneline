package com.example.feature.lesson

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.components.RecoverableErrorPanel
import com.example.core.model.DictationEvaluation
import com.example.core.model.LessonChoiceOption
import com.example.core.model.LessonExercise
import com.example.core.model.TokenDiffKind

@Composable
fun LessonScreen(
    viewModel: LessonViewModel,
    onBack: () -> Unit,
    onOpenFsrsReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.stopAudio()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        LessonTopBar(
            title = uiState.lesson?.clipTitle ?: stringResource(R.string.lesson_title_default),
            currentStep = if (uiState.isFinished) uiState.totalSteps else (uiState.currentIndex + 1).coerceAtMost(uiState.totalSteps),
            totalSteps = uiState.totalSteps,
            onBack = {
                viewModel.stopAudio()
                onBack()
            },
        )

        if (uiState.totalSteps > 0) {
            val fraction = if (uiState.isFinished) {
                1f
            } else {
                ((uiState.currentIndex + if (uiState.submission != null) 1 else 0).toFloat() / uiState.totalSteps.toFloat())
                    .coerceIn(0f, 1f)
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

                uiState.errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(SceneTheme.spacing.lg),
                        contentAlignment = Alignment.Center,
                    ) {
                        RecoverableErrorPanel(
                            title = stringResource(R.string.lesson_error_title),
                            detail = uiState.errorMessage.orEmpty(),
                            onRetry = viewModel::loadLesson,
                        )
                    }
                }

                uiState.isFinished -> {
                    LessonCompletionView(
                        uiState = uiState,
                        onOpenFsrsReview = onOpenFsrsReview,
                        onRestart = viewModel::restartLesson,
                        onDone = onBack,
                    )
                }

                uiState.currentExercise != null -> {
                    val motion = SceneTheme.motion
                    AnimatedContent(
                        targetState = uiState.currentIndex,
                        transitionSpec = {
                            fadeIn(motion.screenSpec()) togetherWith fadeOut(motion.screenSpec())
                        },
                        label = "lesson_stage_transition",
                    ) { _ ->
                        val exercise = uiState.currentExercise ?: return@AnimatedContent
                        LessonExerciseContent(
                            exercise = exercise,
                            uiState = uiState,
                            onPlayAudio = { slow -> viewModel.playCurrentCueAudio(slow) },
                            onSelectOption = viewModel::selectOption,
                            onTextChange = viewModel::updateTextInput,
                            onPickWordBank = viewModel::pickWordBankChip,
                            onRequestHint = viewModel::requestHint,
                            onSubmit = viewModel::submitCurrentAnswer,
                            onNext = viewModel::advanceToNext,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonTopBar(
    title: String,
    currentStep: Int,
    totalSteps: Int,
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
            modifier = Modifier.testTag("lesson_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.player_back_cd),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.lesson_subtitle_5stage),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (totalSteps > 0) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = "$currentStep / $totalSteps",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonExerciseContent(
    exercise: LessonExercise,
    uiState: LessonScreenUiState,
    onPlayAudio: (slow: Boolean) -> Unit,
    onSelectOption: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onPickWordBank: (String) -> Unit,
    onRequestHint: () -> Unit,
    onSubmit: () -> Unit,
    onNext: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val submission = uiState.submission
    val isLastStep = uiState.currentIndex + 1 >= uiState.totalSteps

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
            // Stage & skill header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "Aşama ${exercise.taskType.stageIndex} · ${exercise.taskType.labelTr}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = exercise.skill.labelTr,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Prompt
            Text(
                text = exercise.promptTr,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )

            // Offline clip audio cue bar when timestamps exist
            if (uiState.isAudioAvailable && exercise.cueStartMs != null && exercise.cueEndMs != null) {
                CueAudioBar(
                    isPlaying = uiState.isAudioPlaying,
                    currentSpeed = uiState.audioSpeed,
                    onPlayNormal = { onPlayAudio(false) },
                    onPlaySlow = { onPlayAudio(true) },
                )
            }

            // Stage-specific prompt card + interaction
            when (exercise) {
                is LessonExercise.MeaningChoice -> {
                    ContextQuoteCard(
                        badgeText = "Hedef ifade: ${exercise.highlightedTerm}",
                        primaryText = exercise.contextSentenceEn,
                        secondaryText = null,
                    )
                    ChoiceOptionsList(
                        options = exercise.options,
                        selectedOptionId = uiState.selectedOptionId,
                        correctOptionId = if (submission != null) exercise.correctOptionId else null,
                        enabled = submission == null,
                        onSelect = onSelectOption,
                    )
                }

                is LessonExercise.ClozeFill -> {
                    ContextQuoteCard(
                        badgeText = "Cümledeki boşluğu tamamlayın",
                        primaryText = exercise.maskedSentenceEn,
                        secondaryText = exercise.contextSentenceTr,
                    )
                    OutlinedTextField(
                        value = uiState.textInput,
                        onValueChange = onTextChange,
                        enabled = submission == null,
                        singleLine = true,
                        label = { Text(stringResource(R.string.lesson_cloze_input_label)) },
                        placeholder = { Text(stringResource(R.string.lesson_cloze_input_placeholder)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (uiState.canSubmit) onSubmit() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = SceneTheme.colors.subtleDivider,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lesson_text_input"),
                    )
                    if (exercise.wordBankOptions.isNotEmpty() && submission == null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.lesson_word_bank_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                exercise.wordBankOptions.forEachIndexed { idx, chipText ->
                                    val selected = uiState.textInput.equals(chipText, ignoreCase = true)
                                    Surface(
                                        modifier = Modifier
                                            .heightIn(min = 44.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable { onPickWordBank(chipText) }
                                            .testTag("lesson_word_bank_$idx"),
                                        shape = MaterialTheme.shapes.small,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else SceneTheme.colors.subtleDivider,
                                        ),
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = chipText,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                is LessonExercise.Dictation -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.lesson_dictation_instruction),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (uiState.hintLevel >= 1) {
                                Text(
                                    text = "Bağlam (TR): ${exercise.contextSentenceTr}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SceneTheme.colors.activeCueAccent,
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = uiState.textInput,
                        onValueChange = onTextChange,
                        enabled = submission == null,
                        minLines = 2,
                        maxLines = 4,
                        label = { Text(stringResource(R.string.lesson_dictation_input_label)) },
                        placeholder = { Text(stringResource(R.string.lesson_dictation_input_placeholder)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (uiState.canSubmit) onSubmit() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = SceneTheme.colors.subtleDivider,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lesson_text_input"),
                    )
                }

                is LessonExercise.MinimalPair -> {
                    ContextQuoteCard(
                        badgeText = "Ses ayrımı odağı",
                        primaryText = exercise.contrastNoteTr,
                        secondaryText = if (submission != null) exercise.contextSentenceEn else null,
                    )
                    ChoiceOptionsList(
                        options = exercise.options,
                        selectedOptionId = uiState.selectedOptionId,
                        correctOptionId = if (submission != null) exercise.correctOptionId else null,
                        enabled = submission == null,
                        onSelect = onSelectOption,
                    )
                }

                is LessonExercise.ContextTransfer -> {
                    ContextQuoteCard(
                        badgeText = "Yeni bağlam",
                        primaryText = exercise.newSituationTr,
                        secondaryText = "Sahne referansı: ${exercise.targetLabel}",
                    )
                    ChoiceOptionsList(
                        options = exercise.options,
                        selectedOptionId = uiState.selectedOptionId,
                        correctOptionId = if (submission != null) exercise.correctOptionId else null,
                        enabled = submission == null,
                        onSelect = onSelectOption,
                    )
                }
            }

            // Progressive Hint Panel
            if (submission == null) {
                HintPanel(
                    hintLevel = uiState.hintLevel,
                    hintTextTr = exercise.hintTextTr,
                    structuralHint = buildStructuralHint(exercise),
                    onRequestHint = onRequestHint,
                )
            }

            // Feedback & FSRS card after submission
            AnimatedVisibility(visible = submission != null) {
                if (submission != null) {
                    SubmissionFeedbackCard(
                        exercise = exercise,
                        submission = submission,
                    )
                }
            }
        }

        // Sticky bottom action bar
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
                if (submission == null) {
                    Button(
                        onClick = onSubmit,
                        enabled = uiState.canSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .height(48.dp)
                            .testTag("lesson_submit_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(
                            text = stringResource(R.string.lesson_check_answer_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    Button(
                        onClick = onNext,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .height(48.dp)
                            .testTag("lesson_next_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(
                            text = if (isLastStep) {
                                stringResource(R.string.lesson_finish_cta)
                            } else {
                                stringResource(R.string.lesson_next_stage_cta)
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CueAudioBar(
    isPlaying: Boolean,
    currentSpeed: Float,
    onPlayNormal: () -> Unit,
    onPlaySlow: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPlayNormal,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("lesson_audio_play_normal"),
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isPlaying && currentSpeed >= 0.9f) {
                        stringResource(R.string.lesson_audio_playing)
                    } else {
                        stringResource(R.string.lesson_audio_play_normal)
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            OutlinedButton(
                onClick = onPlaySlow,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("lesson_audio_play_slow"),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SlowMotionVideo,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "0.75x",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ContextQuoteCard(
    badgeText: String,
    primaryText: String,
    secondaryText: String?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = SceneTheme.colors.activeCueSurface,
        border = BorderStroke(1.dp, SceneTheme.colors.activeCueAccent.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium,
                color = SceneTheme.colors.activeCueAccent,
            )
            Text(
                text = primaryText,
                style = MaterialTheme.typography.titleMedium,
                color = SceneTheme.colors.onActiveCueSurface,
            )
            if (!secondaryText.isNullOrBlank()) {
                Text(
                    text = secondaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ChoiceOptionsList(
    options: List<LessonChoiceOption>,
    selectedOptionId: String?,
    correctOptionId: String?,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEachIndexed { index, option ->
            val isSelected = selectedOptionId == option.id
            val isRevealed = correctOptionId != null
            val isCorrectOption = option.id == correctOptionId

            val borderColor = when {
                isRevealed && isCorrectOption -> SceneTheme.colors.success
                isRevealed && isSelected && !isCorrectOption -> SceneTheme.colors.error
                isSelected -> MaterialTheme.colorScheme.primary
                else -> SceneTheme.colors.subtleDivider
            }

            val containerColor = when {
                isRevealed && isCorrectOption -> SceneTheme.colors.success.copy(alpha = 0.12f)
                isRevealed && isSelected && !isCorrectOption -> SceneTheme.colors.error.copy(alpha = 0.12f)
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.surface
            }

            val letter = ('A' + index).toString()

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(enabled = enabled) { onSelect(option.id) }
                    .testTag("lesson_option_${option.id}"),
                shape = MaterialTheme.shapes.medium,
                color = containerColor,
                border = BorderStroke(if (isSelected || (isRevealed && isCorrectOption)) 1.5.dp else 1.dp, borderColor),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = option.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!option.phoneticHint.isNullOrBlank()) {
                            Text(
                                text = option.phoneticHint,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (isRevealed && isCorrectOption) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Doğru seçenek",
                            tint = SceneTheme.colors.success,
                            modifier = Modifier.size(20.dp),
                        )
                    } else if (isRevealed && isSelected && !isCorrectOption) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Yanlış seçenek",
                            tint = SceneTheme.colors.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HintPanel(
    hintLevel: Int,
    hintTextTr: String,
    structuralHint: String?,
    onRequestHint: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val maxHints = if (structuralHint != null) 2 else 1
        if (hintLevel < maxHints) {
            TextButton(
                onClick = onRequestHint,
                modifier = Modifier.testTag("lesson_hint_button"),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lightbulb,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (hintLevel == 0) {
                        stringResource(R.string.lesson_show_hint)
                    } else {
                        stringResource(R.string.lesson_show_second_hint)
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        if (hintLevel >= 1) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = hintTextTr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (hintLevel >= 2 && structuralHint != null) {
                        Text(
                            text = structuralHint,
                            style = MaterialTheme.typography.labelMedium,
                            color = SceneTheme.colors.activeCueAccent,
                        )
                    }
                    Text(
                        text = stringResource(R.string.lesson_hint_fsrs_cap_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubmissionFeedbackCard(
    exercise: LessonExercise,
    submission: ExerciseSubmissionResult,
) {
    val accentColor = if (submission.isCorrect) SceneTheme.colors.success else SceneTheme.colors.error
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lesson_feedback_card"),
        shape = MaterialTheme.shapes.medium,
        color = accentColor.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (submission.isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (submission.isCorrect) {
                            stringResource(R.string.lesson_feedback_correct)
                        } else {
                            stringResource(R.string.lesson_feedback_incorrect)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = accentColor,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Text(
                        text = "FSRS: ${submission.derivedRating.labelTr} · ${submission.nextIntervalLabelTr}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            if (!submission.isCorrect) {
                Text(
                    text = "Doğru yanıt: ${submission.expectedDisplay}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            val dictationEval = submission.dictationEvaluation
            if (dictationEval != null) {
                DictationDiffStrip(evaluation = dictationEval)
            }

            Text(
                text = exercise.explanationTr,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = "${exercise.contextSentenceEn}\n${exercise.contextSentenceTr}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictationDiffStrip(evaluation: DictationEvaluation) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val pct = (evaluation.wordAccuracy * 100f).toInt()
        Text(
            text = "Kelime hizalama doğruluğu: %$pct",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            evaluation.diffs.forEach { diff ->
                val (label, bgColor, fgColor) = when (diff.kind) {
                    TokenDiffKind.MATCH -> Triple(
                        diff.expected.orEmpty(),
                        SceneTheme.colors.success.copy(alpha = 0.16f),
                        SceneTheme.colors.success,
                    )
                    TokenDiffKind.SUBSTITUTION -> Triple(
                        "${diff.actual.orEmpty()} → ${diff.expected.orEmpty()}",
                        SceneTheme.colors.error.copy(alpha = 0.16f),
                        SceneTheme.colors.error,
                    )
                    TokenDiffKind.DELETION -> Triple(
                        "+${diff.expected.orEmpty()}",
                        SceneTheme.colors.activeCueAccent.copy(alpha = 0.18f),
                        SceneTheme.colors.activeCueAccent,
                    )
                    TokenDiffKind.INSERTION -> Triple(
                        "−${diff.actual.orEmpty()}",
                        SceneTheme.colors.error.copy(alpha = 0.14f),
                        SceneTheme.colors.error,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = bgColor,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = fgColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LessonCompletionView(
    uiState: LessonScreenUiState,
    onOpenFsrsReview: () -> Unit,
    onRestart: () -> Unit,
    onDone: () -> Unit,
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .verticalScroll(scrollState)
            .padding(SceneTheme.spacing.screenHorizontal, SceneTheme.spacing.xl)
            .testTag("lesson_completion_view"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.lesson_complete_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${uiState.correctCount}/${uiState.completedResults.size} aşama doğru · FSRS-6 planlandı",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.lesson_complete_honest_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.lesson_complete_breakdown_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                uiState.completedResults.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        HorizontalDivider(color = SceneTheme.colors.subtleDivider)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "${item.stageNumber}. ${item.skill.labelTr}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${item.targetLabel} · ${if (item.isCorrect) "Doğru" else "Tekrar gerekli"}" +
                                    if (item.hintLevel > 0) " (İpucu)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = if (item.isCorrect) {
                                SceneTheme.colors.success.copy(alpha = 0.14f)
                            } else {
                                SceneTheme.colors.error.copy(alpha = 0.14f)
                            },
                        ) {
                            Text(
                                text = "${item.rating.labelTr} · ${item.nextIntervalLabelTr}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (item.isCorrect) SceneTheme.colors.success else SceneTheme.colors.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = onOpenFsrsReview,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("lesson_complete_review_cta"),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = stringResource(R.string.lesson_complete_go_review_cta),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onRestart,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("lesson_complete_restart_cta"),
                shape = MaterialTheme.shapes.medium,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.lesson_complete_restart_cta))
            }
            OutlinedButton(
                onClick = onDone,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("lesson_complete_done_cta"),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(stringResource(R.string.lesson_complete_done_cta))
            }
        }
    }
}

private fun buildStructuralHint(exercise: LessonExercise): String? = when (exercise) {
    is LessonExercise.ClozeFill -> {
        val words = exercise.expectedAnswer.split(' ').filter { it.isNotBlank() }
        val preview = words.joinToString(" ") { w -> "${w.first()}…" }
        "Baş harf ipucu: $preview (${words.size} kelime)"
    }
    is LessonExercise.Dictation -> {
        val words = exercise.expectedTranscriptEn.split(' ').filter { it.isNotBlank() }
        val preview = words.joinToString(" ") { w -> "${w.first()}…" }
        "Yapı ipucu (${words.size} kelime): $preview"
    }
    else -> null
}
