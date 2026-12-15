package com.example.feature.youtube

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.snappyPressScale
import com.example.core.model.SubtitleMode

/**
 * Netflix / Prime Video grade Subtitles & Appearance Bottom Sheet.
 * Every control applies immediately to the live in-video subtitles with zero reload.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeSubtitlesSheet(
    subtitleMode: SubtitleMode,
    textScale: SubtitleTextScale,
    backdropStyle: SubtitleBackdropStyle,
    onSelectSubtitleMode: (SubtitleMode) -> Unit,
    onSelectTextScale: (SubtitleTextScale) -> Unit,
    onSelectBackdropStyle: (SubtitleBackdropStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 560.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .horizontalCutoutSafePadding(true)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("youtube_subtitles_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SheetHeaderRow(
                icon = Icons.Outlined.Subtitles,
                title = stringResource(R.string.feed_subtitles_sheet_title),
                onDismiss = onDismiss,
            )

            // 1) Subtitle Language Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetSectionTitle(text = stringResource(R.string.feed_subtitles_mode_section))
                SelectableOptionRow(
                    label = stringResource(R.string.feed_subtitles_mode_en_tr),
                    selected = subtitleMode == SubtitleMode.EN_TR,
                    onClick = { onSelectSubtitleMode(SubtitleMode.EN_TR) },
                    testTag = "sub_sheet_mode_en_tr",
                )
                SelectableOptionRow(
                    label = stringResource(R.string.feed_subtitles_mode_en_only),
                    selected = subtitleMode == SubtitleMode.EN_ONLY,
                    onClick = { onSelectSubtitleMode(SubtitleMode.EN_ONLY) },
                    testTag = "sub_sheet_mode_en_only",
                )
                SelectableOptionRow(
                    label = stringResource(R.string.feed_subtitles_mode_off),
                    selected = subtitleMode == SubtitleMode.OFF,
                    onClick = { onSelectSubtitleMode(SubtitleMode.OFF) },
                    testTag = "sub_sheet_mode_off",
                )
            }

            HorizontalDivider(color = SceneTheme.colors.subtleDivider)

            // 2) Text Scale
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetSectionTitle(text = stringResource(R.string.feed_subtitles_size_section))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SegmentedChoiceChip(
                        label = stringResource(R.string.feed_subtitles_size_small),
                        selected = textScale == SubtitleTextScale.SMALL,
                        onClick = { onSelectTextScale(SubtitleTextScale.SMALL) },
                        modifier = Modifier.weight(1f),
                        testTag = "sub_sheet_scale_small",
                    )
                    SegmentedChoiceChip(
                        label = stringResource(R.string.feed_subtitles_size_medium),
                        selected = textScale == SubtitleTextScale.MEDIUM,
                        onClick = { onSelectTextScale(SubtitleTextScale.MEDIUM) },
                        modifier = Modifier.weight(1f),
                        testTag = "sub_sheet_scale_medium",
                    )
                    SegmentedChoiceChip(
                        label = stringResource(R.string.feed_subtitles_size_large),
                        selected = textScale == SubtitleTextScale.LARGE,
                        onClick = { onSelectTextScale(SubtitleTextScale.LARGE) },
                        modifier = Modifier.weight(1f),
                        testTag = "sub_sheet_scale_large",
                    )
                }
            }

            // 3) Backdrop Style
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetSectionTitle(text = stringResource(R.string.feed_subtitles_style_section))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SegmentedChoiceChip(
                        label = stringResource(R.string.feed_subtitles_style_cinema),
                        selected = backdropStyle == SubtitleBackdropStyle.CINEMA_DARK,
                        onClick = { onSelectBackdropStyle(SubtitleBackdropStyle.CINEMA_DARK) },
                        modifier = Modifier.weight(1f),
                        testTag = "sub_sheet_style_cinema",
                    )
                    SegmentedChoiceChip(
                        label = stringResource(R.string.feed_subtitles_style_high_contrast),
                        selected = backdropStyle == SubtitleBackdropStyle.HIGH_CONTRAST,
                        onClick = { onSelectBackdropStyle(SubtitleBackdropStyle.HIGH_CONTRAST) },
                        modifier = Modifier.weight(1f),
                        testTag = "sub_sheet_style_high_contrast",
                    )
                    SegmentedChoiceChip(
                        label = stringResource(R.string.feed_subtitles_style_minimal),
                        selected = backdropStyle == SubtitleBackdropStyle.MINIMAL,
                        onClick = { onSelectBackdropStyle(SubtitleBackdropStyle.MINIMAL) },
                        modifier = Modifier.weight(1f),
                        testTag = "sub_sheet_style_minimal",
                    )
                }
            }
        }
    }
}

/**
 * Unified Cinema Player Settings Bottom Sheet (`⋮` menu) shared across ALL online and offline players.
 * - Optional Video Quality selector (shown for online streams, hidden for local offline clips)
 * - Playback Speed (0.5x – 1.5x)
 * - Audio Mute / Unmute
 * - Scene/Clip Loop & optional Auto-Next Scene
 * - Screen Lock (blocks accidental touches)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CinemaPlayerSettingsSheet(
    supportedSpeeds: List<Float>,
    currentSpeed: Float,
    isMuted: Boolean,
    loopActive: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLoop: () -> Unit,
    onLockScreen: () -> Unit,
    onDismiss: () -> Unit,
    showQualitySection: Boolean = false,
    activeQuality: String = "auto",
    preferredQuality: String = "auto",
    availableQualities: List<String> = emptyList(),
    onSelectQuality: ((String) -> Unit)? = null,
    autoAdvanceActive: Boolean? = null,
    onToggleAutoAdvance: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reportedLevels = availableQualities
        .filter { it.isNotBlank() && it != "auto" && it != "default" && it != "unknown" }
    val qualityOptions = buildList {
        add("auto")
        if (reportedLevels.isNotEmpty()) {
            addAll(reportedLevels)
        } else {
            addAll(listOf("hd1080", "hd720", "large", "medium"))
        }
    }.distinct()

    val activeQualityLabel = CueNavigationPolicy.qualityDisplayLabel(activeQuality)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 560.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .horizontalCutoutSafePadding(true)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("youtube_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SheetHeaderRow(
                icon = Icons.Rounded.Hd,
                title = stringResource(R.string.feed_settings_sheet_title),
                onDismiss = onDismiss,
            )

            // 1) Optional HD Video Quality (Online streams only)
            if (showQualitySection && onSelectQuality != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SheetSectionTitle(text = stringResource(R.string.feed_settings_quality_section))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        ) {
                            Text(
                                text = stringResource(R.string.feed_settings_quality_active, activeQualityLabel),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        qualityOptions.forEach { token ->
                            val isSelected = preferredQuality.equals(token, ignoreCase = true) ||
                                (token == "auto" && preferredQuality == "default")
                            val badgeLabel = if (token == "auto") {
                                CueNavigationPolicy.qualityDisplayLabel("auto")
                            } else {
                                CueNavigationPolicy.qualityShortBadge(token)
                                    ?: CueNavigationPolicy.qualityDisplayLabel(token)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        SceneTheme.colors.subtleDivider
                                    },
                                ),
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectQuality(token) }
                                    .testTag("settings_quality_$token"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Text(
                                        text = badgeLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) {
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

                HorizontalDivider(color = SceneTheme.colors.subtleDivider)
            }

            // 2) Playback Speed
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    SheetSectionTitle(text = stringResource(R.string.feed_settings_speed_section))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    supportedSpeeds.forEach { speed ->
                        val isSelected = kotlin.math.abs(currentSpeed - speed) < 0.01f
                        SegmentedChoiceChip(
                            label = "${speed}x",
                            selected = isSelected,
                            onClick = { onSelectSpeed(speed) },
                            modifier = Modifier.weight(1f),
                            testTag = "settings_speed_$speed",
                        )
                    }
                }
            }

            HorizontalDivider(color = SceneTheme.colors.subtleDivider)

            // 3) Audio, Loop, optional Auto-Next & Screen Lock
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsToggleRow(
                    icon = if (isMuted) {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    title = stringResource(R.string.feed_settings_audio_label),
                    subtitle = stringResource(
                        if (isMuted) R.string.feed_settings_audio_muted else R.string.feed_settings_audio_on,
                    ),
                    checked = !isMuted,
                    onToggle = onToggleMute,
                    testTag = "settings_mute_row",
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Repeat,
                    title = stringResource(R.string.feed_settings_loop_label),
                    subtitle = null,
                    checked = loopActive,
                    onToggle = onToggleLoop,
                    testTag = "settings_loop_row",
                )

                if (autoAdvanceActive != null && onToggleAutoAdvance != null) {
                    SettingsToggleRow(
                        icon = Icons.Rounded.AutoMode,
                        title = stringResource(R.string.feed_settings_auto_next_label),
                        subtitle = stringResource(R.string.feed_settings_auto_next_desc),
                        checked = autoAdvanceActive,
                        onToggle = onToggleAutoAdvance,
                        testTag = "settings_auto_next_row",
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onLockScreen()
                        }
                        .testTag("settings_lock_row"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.feed_settings_lock_label),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
fun YouTubePlayerSettingsSheet(
    uiState: YouTubeFeedUiState,
    onSelectQuality: (String) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleAutoAdvance: () -> Unit,
    onLockScreen: () -> Unit,
    onDismiss: () -> Unit,
) {
    CinemaPlayerSettingsSheet(
        supportedSpeeds = uiState.capabilities.supportedSpeeds,
        currentSpeed = uiState.playerState.playbackSpeed,
        isMuted = uiState.isMuted,
        loopActive = uiState.loopSegment,
        onSelectSpeed = onSelectSpeed,
        onToggleMute = onToggleMute,
        onToggleLoop = onToggleLoop,
        onLockScreen = onLockScreen,
        onDismiss = onDismiss,
        showQualitySection = true,
        activeQuality = uiState.activeQuality,
        preferredQuality = uiState.preferredQuality,
        availableQualities = uiState.availableQualities,
        onSelectQuality = onSelectQuality,
        autoAdvanceActive = uiState.autoAdvance,
        onToggleAutoAdvance = onToggleAutoAdvance,
    )
}

@Composable
private fun SheetHeaderRow(
    icon: ImageVector,
    title: String,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.close_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SheetSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SelectableOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else SceneTheme.colors.subtleDivider,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .snappyPressScale(interactionSource, pressedScale = 0.97f)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun SegmentedChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else SceneTheme.colors.subtleDivider,
        ),
        modifier = modifier
            .heightIn(min = 44.dp)
            .snappyPressScale(interactionSource, pressedScale = 0.94f)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    Color.Unspecified
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onToggle: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onToggle,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .snappyPressScale(interactionSource, pressedScale = 0.98f)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() },
            )
        }
    }
}
