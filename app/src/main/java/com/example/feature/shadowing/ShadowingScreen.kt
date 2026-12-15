package com.example.feature.shadowing

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.ActiveSubtitleEnStyle
import com.example.core.design.ActiveSubtitleTrStyle
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.components.RecoverableErrorPanel
import com.example.core.model.FsrsRating
import com.example.core.model.LocalAsrAvailability
import com.example.core.model.MicPermissionState
import com.example.core.model.ShadowingAsrComparison
import com.example.core.model.ShadowingPlaybackRole
import com.example.core.model.TokenDiffKind
import com.example.domain.timing.CueTimelineIndex
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShadowingScreen(
    viewModel: ShadowingViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onBackgrounded()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onMicPermissionResult(granted = granted, startRecordingIfGranted = true)
    }

    val onRecordButtonClick: () -> Unit = {
        if (uiState.isRecording) {
            viewModel.stopRecording()
        } else if (uiState.micPermissionState == MicPermissionState.GRANTED) {
            viewModel.startRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ShadowingTopBar(
            title = uiState.clip?.title ?: stringResource(R.string.shadowing_title),
            subtitle = uiState.clip?.let { "${it.accent} · ${it.cefrEstimate} · Yalnız Yerel Kayıt" } ?: "",
            storedCount = uiState.storageStats.fileCount,
            onBack = {
                viewModel.onBackgrounded()
                onBack()
            },
            onDeleteAllRecordings = viewModel::deleteAllRecordings,
        )

        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            uiState.loadError != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SceneTheme.spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    RecoverableErrorPanel(
                        title = stringResource(R.string.shadowing_error_title),
                        detail = uiState.loadError.orEmpty(),
                        onRetry = viewModel::loadStudio,
                    )
                }
            }

            uiState.clip != null && uiState.activeCue != null -> {
                val clip = uiState.clip!!
                val cue = uiState.activeCue!!
                val cueDurationMs = (cue.endMs - cue.startMs).coerceAtLeast(1L)

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .testTag("shadowing_studio_list"),
                        contentPadding = PaddingValues(
                            horizontal = SceneTheme.spacing.screenHorizontal,
                            vertical = SceneTheme.spacing.md,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // 1. Passive Mode / Permission Banner (never blocks studio!)
                        if (uiState.isPassiveMode) {
                            item(key = "passive_mode_banner", contentType = "passive_banner") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("shadowing_passive_banner"),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    border = BorderStroke(1.dp, SceneTheme.colors.activeCueAccent),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MicOff,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                            Text(
                                                text = stringResource(R.string.shadowing_passive_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.shadowing_passive_body),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        OutlinedButton(
                                            onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("shadowing_request_mic_again"),
                                        ) {
                                            Text(text = stringResource(R.string.shadowing_request_permission_cta))
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Cue Selector & Active Script Card
                        item(key = "cue_stage_card", contentType = "cue_stage_card") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("shadowing_cue_card"),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            IconButton(
                                                onClick = viewModel::selectPreviousCue,
                                                enabled = uiState.selectedCueIndex > 0,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("shadowing_prev_cue"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.SkipPrevious,
                                                    contentDescription = stringResource(R.string.player_prev_cue_cd),
                                                )
                                            }
                                            Text(
                                                text = "Replik ${uiState.selectedCueIndex + 1}/${clip.cues.size}",
                                                style = TimecodeTextStyle,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            IconButton(
                                                onClick = viewModel::selectNextCue,
                                                enabled = uiState.selectedCueIndex < clip.cues.lastIndex,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("shadowing_next_cue"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.SkipNext,
                                                    contentDescription = stringResource(R.string.player_next_cue_cd),
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = viewModel::toggleTranslationVisibility,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("shadowing_toggle_tr"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Subtitles,
                                                contentDescription = stringResource(R.string.shadowing_toggle_tr_cd),
                                                tint = if (uiState.showTranslation) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                    }

                                    Text(
                                        text = cue.textEn,
                                        style = ActiveSubtitleEnStyle,
                                        color = SceneTheme.colors.subtitlePrimary,
                                    )

                                    AnimatedVisibility(visible = uiState.showTranslation) {
                                        Text(
                                            text = cue.textTr,
                                            style = ActiveSubtitleTrStyle,
                                            color = SceneTheme.colors.subtitleTranslation,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (cue.hasVerifiedWordTimings) {
                                                stringResource(R.string.shadowing_timing_word_verified)
                                            } else {
                                                stringResource(R.string.shadowing_timing_cue_only)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "${CueTimelineIndex.formatTimecode(cue.startMs)} – ${CueTimelineIndex.formatTimecode(cue.endMs)}",
                                            style = TimecodeTextStyle,
                                            color = SceneTheme.colors.activeCueAccent,
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Dual Waveform Comparison & Studio Transport Deck
                        item(key = "waveform_and_controls", contentType = "waveform_deck") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("shadowing_waveform_card"),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    val isRefPlaying = uiState.playbackRole == ShadowingPlaybackRole.REFERENCE_CUE ||
                                        uiState.playbackRole == ShadowingPlaybackRole.AB_SEQUENCE_REFERENCE
                                    val isUserPlaying = uiState.playbackRole == ShadowingPlaybackRole.USER_RECORDING ||
                                        uiState.playbackRole == ShadowingPlaybackRole.AB_SEQUENCE_USER

                                    StudioWaveformTrack(
                                        label = stringResource(R.string.shadowing_track_reference),
                                        durationText = formatSeconds(cueDurationMs),
                                        bars = uiState.referenceWaveform?.bars,
                                        progressFraction = uiState.referenceProgressFraction,
                                        isActive = isRefPlaying,
                                        accentColor = SceneTheme.colors.activeCueAccent,
                                        emptyHint = stringResource(R.string.shadowing_reference_waveform_fallback),
                                        testTag = "shadowing_reference_waveform",
                                    )

                                    HorizontalDivider(color = SceneTheme.colors.subtleDivider)

                                    val userBars = when {
                                        uiState.isRecording -> uiState.liveRecordingBars
                                        uiState.currentRecording != null -> uiState.currentRecording!!.waveform.bars
                                        else -> null
                                    }
                                    val userDurationLabel = when {
                                        uiState.isRecording -> formatSeconds(uiState.recordingElapsedMs)
                                        uiState.currentRecording != null -> formatSeconds(uiState.currentRecording!!.waveform.durationMs)
                                        else -> "—"
                                    }

                                    StudioWaveformTrack(
                                        label = stringResource(R.string.shadowing_track_user),
                                        durationText = userDurationLabel,
                                        bars = userBars,
                                        progressFraction = if (uiState.isRecording) 0f else uiState.userProgressFraction,
                                        isActive = uiState.isRecording || isUserPlaying,
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        emptyHint = stringResource(R.string.shadowing_user_waveform_empty),
                                        testTag = "shadowing_user_waveform",
                                    )

                                    // Objective rhythm & duration metrics (NO fake pronunciation score!)
                                    uiState.pacingComparison?.let { pacing ->
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("shadowing_pacing_summary"),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = pacing.pacingLabelTr,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = stringResource(
                                                        R.string.shadowing_pacing_detail,
                                                        pacing.userPauseCount,
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }

                                    // Reference playback + Record + User playback controls
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        FilledTonalButton(
                                            onClick = { viewModel.playReferenceCue(speed = 1.0f) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("shadowing_play_ref_normal"),
                                        ) {
                                            Icon(
                                                imageVector = if (isRefPlaying && uiState.referencePlaybackSpeed >= 0.9f) {
                                                    Icons.Rounded.Stop
                                                } else {
                                                    Icons.Rounded.Hearing
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text(text = stringResource(R.string.shadowing_ref_normal_cta))
                                        }

                                        FilledIconButton(
                                            onClick = onRecordButtonClick,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .testTag("shadowing_record_button"),
                                            shape = CircleShape,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = if (uiState.isRecording) {
                                                    SceneTheme.colors.error
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                                contentColor = if (uiState.isRecording) {
                                                    MaterialTheme.colorScheme.onError
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                },
                                            ),
                                        ) {
                                            Icon(
                                                imageVector = if (uiState.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                                contentDescription = stringResource(
                                                    if (uiState.isRecording) R.string.shadowing_stop_record_cd
                                                    else R.string.shadowing_start_record_cd,
                                                ),
                                                modifier = Modifier.size(30.dp),
                                            )
                                        }

                                        FilledTonalButton(
                                            onClick = { viewModel.playReferenceCue(speed = 0.75f) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("shadowing_play_ref_slow"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SlowMotionVideo,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text(text = stringResource(R.string.shadowing_ref_slow_cta))
                                        }
                                    }

                                    // Post-recording A/B compare & local delete strip
                                    if (uiState.currentRecording != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            OutlinedButton(
                                                onClick = viewModel::playUserRecording,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("shadowing_play_mine_button"),
                                            ) {
                                                Icon(
                                                    imageVector = if (isUserPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(modifier = Modifier.size(4.dp))
                                                Text(
                                                    text = stringResource(R.string.shadowing_play_mine_cta),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }

                                            Button(
                                                onClick = viewModel::playAbComparison,
                                                modifier = Modifier
                                                    .weight(1.15f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("shadowing_ab_compare_button"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(modifier = Modifier.size(4.dp))
                                                Text(
                                                    text = stringResource(R.string.shadowing_ab_compare_cta),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }

                                            IconButton(
                                                onClick = viewModel::deleteCurrentRecording,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("shadowing_delete_current_button"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = stringResource(R.string.shadowing_delete_recording_cd),
                                                    tint = SceneTheme.colors.error,
                                                )
                                            }
                                        }
                                    }

                                    uiState.statusBannerTr?.let { banner ->
                                        Text(
                                            text = banner,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("shadowing_status_banner"),
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Honest Self-Evaluation Card (SHADOWING_SELF, strictly separated from exam accuracy)
                        item(key = "self_eval_card", contentType = "self_eval_card") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("shadowing_self_eval_card"),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.shadowing_self_eval_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.shadowing_self_eval_honest_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        SelfEvalButton(
                                            label = stringResource(R.string.shadowing_eval_again),
                                            selected = uiState.lastSelfEvaluationRating == FsrsRating.AGAIN,
                                            onClick = { viewModel.recordSelfEvaluation(FsrsRating.AGAIN) },
                                            testTag = "shadowing_eval_again",
                                            modifier = Modifier.weight(1f),
                                        )
                                        SelfEvalButton(
                                            label = stringResource(R.string.shadowing_eval_close),
                                            selected = uiState.lastSelfEvaluationRating == FsrsRating.HARD,
                                            onClick = { viewModel.recordSelfEvaluation(FsrsRating.HARD) },
                                            testTag = "shadowing_eval_close",
                                            modifier = Modifier.weight(1f),
                                        )
                                        SelfEvalButton(
                                            label = stringResource(R.string.shadowing_eval_natural),
                                            selected = uiState.lastSelfEvaluationRating == FsrsRating.GOOD,
                                            onClick = { viewModel.recordSelfEvaluation(FsrsRating.GOOD) },
                                            testTag = "shadowing_eval_natural",
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }

                        // 5. Optional On-Device ASR & Honest Spike Status Card
                        item(key = "optional_asr_card", contentType = "optional_asr_card") {
                            OptionalLocalAsrCard(
                                uiState = uiState,
                                onRunAsr = {
                                    if (uiState.micPermissionState == MicPermissionState.GRANTED) {
                                        viewModel.runOnDeviceAsrCheck()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onCancelAsr = viewModel::cancelOnDeviceAsr,
                            )
                        }

                        item(key = "privacy_footer", contentType = "privacy_footer") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.shadowing_privacy_footer),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShadowingTopBar(
    title: String,
    subtitle: String,
    storedCount: Int,
    onBack: () -> Unit,
    onDeleteAllRecordings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("shadowing_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.player_back_cd),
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
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (storedCount > 0) {
            IconButton(
                onClick = onDeleteAllRecordings,
                modifier = Modifier.testTag("shadowing_delete_all_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.shadowing_delete_all_cd),
                    tint = SceneTheme.colors.error,
                )
            }
        }
    }
}

@Composable
private fun SelfEvalButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    if (selected) {
        Button(
            onClick = onClick,
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag(testTag),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag(testTag),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionalLocalAsrCard(
    uiState: ShadowingUiState,
    onRunAsr: () -> Unit,
    onCancelAsr: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shadowing_asr_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.shadowing_asr_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = stringResource(R.string.shadowing_asr_honest_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            uiState.deviceAsrReadiness?.let { readiness ->
                Text(
                    text = readiness.explanationTr,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (uiState.asrAvailability == LocalAsrAvailability.ON_DEVICE_ANDROID_READY) {
                OutlinedButton(
                    onClick = if (uiState.isAsrListening) onCancelAsr else onRunAsr,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("shadowing_asr_run_button"),
                ) {
                    Text(
                        text = stringResource(
                            if (uiState.isAsrListening) R.string.shadowing_asr_stop_cta
                            else R.string.shadowing_asr_run_cta,
                        ),
                    )
                }
            } else {
                Text(
                    text = uiState.primaryModelSpec?.statusNoteTr
                        ?: stringResource(R.string.shadowing_asr_unavailable_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = SceneTheme.colors.unmeasured,
                )
            }

            uiState.asrStatusMessageTr?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            uiState.asrComparison?.let { comp ->
                AsrTranscriptDiffBlock(comparison = comp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AsrTranscriptDiffBlock(
    comparison: ShadowingAsrComparison,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shadowing_asr_diff_block"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Algılanan metin: \"${comparison.recognizedTranscript}\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                comparison.evaluation.diffs.forEach { diff ->
                    val (bg, fg, label, strike) = when (diff.kind) {
                        TokenDiffKind.MATCH -> Quad(
                            SceneTheme.colors.success.copy(alpha = 0.16f),
                            SceneTheme.colors.success,
                            diff.expected.orEmpty(),
                            false,
                        )
                        TokenDiffKind.SUBSTITUTION -> Quad(
                            SceneTheme.colors.activeCueAccent.copy(alpha = 0.18f),
                            SceneTheme.colors.activeCueAccent,
                            "${diff.actual.orEmpty()} → ${diff.expected.orEmpty()}",
                            false,
                        )
                        TokenDiffKind.DELETION -> Quad(
                            SceneTheme.colors.error.copy(alpha = 0.16f),
                            SceneTheme.colors.error,
                            diff.expected.orEmpty(),
                            false,
                        )
                        TokenDiffKind.INSERTION -> Quad(
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.20f),
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            diff.actual.orEmpty(),
                            true,
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = bg,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                textDecoration = if (strike) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                            color = fg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Text(
                text = comparison.disclaimerTr,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun formatSeconds(ms: Long): String =
    String.format(Locale.US, "%.1f sn", ms.coerceAtLeast(0L) / 1000.0)
