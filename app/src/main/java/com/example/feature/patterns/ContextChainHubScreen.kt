package com.example.feature.patterns

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.snappyPressScale

private val PickerSheetSurface = Color(0xFF0E121A)
private val PickerCardSurface = Color(0xFF171D28)
private val PickerBorderSubtle = Color.White.copy(alpha = 0.11f)
private val PickerAmberAccent = Color(0xFFF5B749)

/**
 * Minimal obsidian-glass Pattern Picker & Instant Search sheet opened by tapping the
 * floating phrase pill at the top of the Kalıplar Reels stage.
 * Zero source/channel clutter, zero CEFR badges — just clean tactile expressions.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PatternPickerBottomSheet(
    pickerState: PatternPickerUiState,
    activePatternKey: String?,
    onSearchQueryChange: (String) -> Unit,
    onSelectPattern: (phraseEn: String, meaningTr: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 560.dp,
        containerColor = PickerSheetSurface,
        contentColor = Color.White,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .background(Color.White.copy(alpha = 0.24f), CircleShape),
            )
        },
        modifier = Modifier.testTag("patterns_picker_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Instant optical search input
            OutlinedTextField(
                value = pickerState.searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.patterns_search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.48f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_scene_search),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (pickerState.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("patterns_search_clear"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.feed_queue_search_clear_cd),
                                tint = Color.White.copy(alpha = 0.7f),
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = PickerCardSurface,
                    unfocusedContainerColor = PickerCardSurface,
                    focusedBorderColor = PickerAmberAccent.copy(alpha = 0.85f),
                    unfocusedBorderColor = PickerBorderSubtle,
                    cursorColor = PickerAmberAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("patterns_search_input"),
            )

            // Instant live search match
            if (pickerState.searchQuery.trim().length >= 2) {
                when {
                    pickerState.isSearching -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = PickerAmberAccent,
                            )
                            Text(
                                text = stringResource(R.string.patterns_searching_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.7f),
                            )
                        }
                    }
                    pickerState.searchHit != null -> {
                        val hit = pickerState.searchHit
                        val interaction = remember(hit.id) { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                onSelectPattern(hit.phraseEn, hit.meaningTr)
                                onDismiss()
                            },
                            interactionSource = interaction,
                            shape = RoundedCornerShape(16.dp),
                            color = PickerAmberAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.2.dp, PickerAmberAccent.copy(alpha = 0.75f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .snappyPressScale(interaction, pressedScale = 0.97f)
                                .testTag("patterns_search_match_card"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = hit.phraseEn,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = hit.meaningTr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PickerAmberAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(PickerAmberAccent, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_scene_play),
                                        contentDescription = null,
                                        tint = Color(0xFF0A0D13),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                    pickerState.searchHasNoMatch -> {
                        Text(
                            text = stringResource(R.string.patterns_search_no_match),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.56f),
                            modifier = Modifier
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("patterns_search_empty"),
                        )
                    }
                }
            }

            // Clean tactile expression chips
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("patterns_picker_list"),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                pickerState.options.forEach { option ->
                    val isSelected = option.normalizedKey == activePatternKey
                    val interaction = remember(option.id) { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            onSelectPattern(option.phraseEn, option.meaningTr)
                            onDismiss()
                        },
                        interactionSource = interaction,
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            PickerAmberAccent.copy(alpha = 0.16f)
                        } else {
                            PickerCardSurface
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.3.dp else 1.dp,
                            color = if (isSelected) PickerAmberAccent else PickerBorderSubtle,
                        ),
                        modifier = Modifier
                            .snappyPressScale(interaction, pressedScale = 0.95f)
                            .testTag("pattern_pick_${option.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = option.phraseEn,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) PickerAmberAccent else Color.White,
                                maxLines = 1,
                            )
                            Text(
                                text = option.meaningTr,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.62f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/**
 * Consolidated obsidian-glass controls sheet for the Kalıplar stage (both Portrait & Landscape).
 * Gathers playback speed (`0.5×`–`2.0×`), subtitles, sequential/shuffle order, loop/auto-advance,
 * mute, and quick next-pattern jump into a single clean, scrollable surface.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReelsControlsBottomSheet(
    subtitleMode: com.example.core.model.SubtitleMode,
    currentSpeed: Float,
    supportedSpeeds: List<Float>,
    orderMode: ReelOrderMode,
    hasNextPattern: Boolean,
    isMuted: Boolean,
    loopSegment: Boolean,
    autoAdvance: Boolean,
    onSelectSubtitleMode: (com.example.core.model.SubtitleMode) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectOrderMode: (ReelOrderMode) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleAutoAdvance: () -> Unit,
    onNextPattern: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 560.dp,
        containerColor = PickerSheetSurface,
        contentColor = Color.White,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .background(Color.White.copy(alpha = 0.24f), CircleShape),
            )
        },
        modifier = Modifier.testTag("patterns_controls_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1) Playback Speed (0.5x – 2.0x) + TikTok 2x hold hint
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.feed_settings_speed_section),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                    Text(
                        text = stringResource(R.string.patterns_speed_hold_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = PickerAmberAccent.copy(alpha = 0.85f),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    supportedSpeeds.forEach { spd ->
                        val isSelected = kotlin.math.abs(currentSpeed - spd) < 0.04f
                        val label = if (spd == spd.toInt().toFloat()) {
                            "${spd.toInt()}×"
                        } else {
                            "${spd}×"
                        }
                        ReelsControlChip(
                            label = label,
                            selected = isSelected,
                            testTag = "patterns_speed_${spd}",
                            onClick = { onSelectSpeed(spd) },
                        )
                    }
                }
            }

            // 2) Subtitle Language
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.feed_subtitles_mode_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.65f),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        com.example.core.model.SubtitleMode.EN_TR to R.string.player_sub_mode_both,
                        com.example.core.model.SubtitleMode.EN_ONLY to R.string.player_sub_mode_en,
                        com.example.core.model.SubtitleMode.OFF to R.string.player_sub_mode_off,
                    ).forEach { (mode, labelRes) ->
                        ReelsControlChip(
                            label = stringResource(labelRes),
                            selected = subtitleMode == mode,
                            onClick = { onSelectSubtitleMode(mode) },
                        )
                    }
                }
            }

            // 3) Stream Order & Playback Toggles (consolidated into one clean section)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.patterns_order_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.65f),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReelsControlChip(
                        label = stringResource(R.string.patterns_order_sequential),
                        selected = orderMode == ReelOrderMode.SEQUENTIAL,
                        testTag = "patterns_order_sequential",
                        onClick = {
                            if (orderMode != ReelOrderMode.SEQUENTIAL) {
                                onSelectOrderMode(ReelOrderMode.SEQUENTIAL)
                            }
                        },
                    )
                    ReelsControlChip(
                        label = stringResource(R.string.patterns_order_shuffled),
                        selected = orderMode == ReelOrderMode.SHUFFLED,
                        testTag = "patterns_order_shuffled",
                        onClick = {
                            if (orderMode != ReelOrderMode.SHUFFLED) {
                                onSelectOrderMode(ReelOrderMode.SHUFFLED)
                            }
                        },
                    )
                    ReelsControlChip(
                        label = stringResource(R.string.feed_auto_next_toggle),
                        selected = autoAdvance,
                        onClick = onToggleAutoAdvance,
                    )
                    ReelsControlChip(
                        label = stringResource(R.string.feed_loop_toggle),
                        selected = loopSegment,
                        onClick = onToggleLoop,
                    )
                    ReelsControlChip(
                        label = stringResource(
                            if (isMuted) R.string.feed_settings_audio_muted else R.string.feed_settings_audio_on,
                        ),
                        selected = !isMuted,
                        onClick = onToggleMute,
                    )
                }
            }

            if (hasNextPattern) {
                val nextInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        onNextPattern()
                        onDismiss()
                    },
                    interactionSource = nextInteraction,
                    shape = RoundedCornerShape(14.dp),
                    color = PickerCardSurface,
                    border = BorderStroke(1.dp, PickerBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .snappyPressScale(nextInteraction, pressedScale = 0.97f)
                        .testTag("patterns_sheet_next_pattern_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_scene_next_pattern),
                            contentDescription = null,
                            tint = PickerAmberAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.patterns_next_pattern_action),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReelsControlChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    val interaction = remember(label) { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) PickerAmberAccent.copy(alpha = 0.18f) else PickerCardSurface,
        border = BorderStroke(
            width = if (selected) 1.2.dp else 1.dp,
            color = if (selected) PickerAmberAccent else PickerBorderSubtle,
        ),
        modifier = Modifier
            .snappyPressScale(interaction, pressedScale = 0.95f)
            .let { if (testTag != null) it.testTag(testTag) else it },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) PickerAmberGlowText else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

private val PickerAmberGlowText = Color(0xFFF5B749)
