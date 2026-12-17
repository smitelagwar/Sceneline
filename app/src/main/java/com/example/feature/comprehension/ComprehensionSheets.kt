package com.example.feature.comprehension

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.snappyPressScale
import com.example.core.network.YouTubePosterCache
import kotlin.math.abs

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f)

/**
 * YouTube-style `⋮` three-dot overflow sheet consolidating every secondary control in `Sahne Testi`
 * (Playback Speed, Mute, Shuffle, Scene Queue & Filters, and subtle progress summary) so the
 * main portrait and landscape stages remain 100% pure cinema and English choices.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComprehensionMoreSheet(
    currentSpeed: Float,
    isMuted: Boolean,
    progress: ComprehensionProgress,
    totalChallenges: Int,
    onSelectSpeed: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onShuffle: () -> Unit,
    onOpenQueue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("comprehension_more_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.comprehension_more_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (progress.attemptCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (progress.currentStreak >= 1) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.comprehension_streak_summary, progress.currentStreak),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                        Text(
                            text = stringResource(
                                R.string.comprehension_solved_count,
                                progress.solvedIds.size,
                                totalChallenges,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Playback speed selector (0.5x – 1.5x)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.comprehension_speed_section),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(PLAYBACK_SPEEDS, key = { it.toString() }) { speed ->
                        val selected = abs(currentSpeed - speed) < 0.05f
                        val label = if (speed == 1.0f) "1.0×" else "${speed}×"
                        FilterPill(
                            label = label,
                            selected = selected,
                            onClick = { onSelectSpeed(speed) },
                            testTag = "comprehension_speed_${(speed * 100).toInt()}",
                        )
                    }
                }
            }

            HorizontalDivider(
                color = SceneTheme.colors.subtleDivider,
                modifier = Modifier.padding(vertical = 4.dp),
            )

            MoreSheetActionRow(
                icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                label = if (isMuted) {
                    stringResource(R.string.comprehension_unmute_action)
                } else {
                    stringResource(R.string.comprehension_mute_action)
                },
                onClick = {
                    onToggleMute()
                    onDismiss()
                },
                testTag = "comprehension_more_mute",
            )

            MoreSheetActionRow(
                icon = Icons.Rounded.Shuffle,
                label = stringResource(R.string.comprehension_shuffle_action),
                onClick = {
                    onShuffle()
                    onDismiss()
                },
                testTag = "comprehension_more_shuffle",
            )

            MoreSheetActionRow(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = stringResource(R.string.comprehension_queue_action),
                trailingChevron = true,
                onClick = {
                    onDismiss()
                    onOpenQueue()
                },
                testTag = "comprehension_more_queue",
            )
        }
    }
}

@Composable
private fun MoreSheetActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    trailingChevron: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (trailingChevron) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Clean Queue & Category/CEFR filter sheet (opened via the `⋮` three-dot sheet) with zero
 * spoiler titles — shows only franchise name, category, CEFR, duration, and solved status.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComprehensionQueueSheet(
    allChallenges: List<ComprehensionChallenge>,
    filteredChallenges: List<ComprehensionChallenge>,
    currentChallengeId: String?,
    selectedCategory: ComprehensionCategory,
    selectedCefr: String?,
    solvedIds: Set<String>,
    onSelectCategory: (ComprehensionCategory) -> Unit,
    onSelectCefr: (String?) -> Unit,
    onSelectChallenge: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("comprehension_queue_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.comprehension_queue_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(
                        R.string.comprehension_solved_count,
                        solvedIds.count { id -> allChallenges.any { it.challengeId == id } },
                        allChallenges.size,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val categories = listOf(
                    ComprehensionCategory.ALL to R.string.comprehension_filter_all,
                    ComprehensionCategory.MOVIE to R.string.comprehension_filter_movie,
                    ComprehensionCategory.SERIES to R.string.comprehension_filter_series,
                    ComprehensionCategory.ANIMATION to R.string.comprehension_filter_animation,
                )
                items(categories, key = { it.first.name }) { (cat, labelRes) ->
                    FilterPill(
                        label = stringResource(labelRes),
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        testTag = "comprehension_filter_${cat.name.lowercase()}",
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val levels = listOf<String?>(null, "A2", "B1", "B2", "C1")
                items(levels, key = { it ?: "ALL" }) { level ->
                    FilterPill(
                        label = level ?: stringResource(R.string.comprehension_filter_all),
                        selected = selectedCefr == level,
                        onClick = { onSelectCefr(level) },
                        testTag = "comprehension_cefr_${level ?: "all"}",
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = filteredChallenges,
                    key = { it.challengeId },
                    contentType = { "queue_challenge" },
                ) { item ->
                    val isCurrent = item.challengeId == currentChallengeId
                    val isSolved = item.challengeId in solvedIds
                    val categoryLabel = when (item.category) {
                        ComprehensionCategory.MOVIE -> stringResource(R.string.comprehension_filter_movie)
                        ComprehensionCategory.SERIES -> stringResource(R.string.comprehension_filter_series)
                        ComprehensionCategory.ANIMATION -> stringResource(R.string.comprehension_filter_animation)
                        ComprehensionCategory.ALL -> stringResource(R.string.comprehension_filter_all)
                    }
                    Surface(
                        onClick = {
                            onSelectChallenge(item.challengeId)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                SceneTheme.colors.subtleDivider
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            QueueMiniPoster(
                                videoId = item.videoId,
                                contentDescription = item.franchise,
                                modifier = Modifier
                                    .width(76.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = item.franchise,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "$categoryLabel · ${item.cefrLevel} · ${
                                        stringResource(R.string.comprehension_duration_seconds, item.durationSeconds)
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isSolved) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = SceneTheme.colors.success,
                                    modifier = Modifier.size(20.dp),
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
internal fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else SceneTheme.colors.subtleDivider,
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .snappyPressScale(interactionSource)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

@Composable
private fun QueueMiniPoster(
    videoId: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val bmp by produceState<ImageBitmap?>(
        initialValue = YouTubePosterCache.getCached(videoId),
        key1 = videoId,
    ) {
        if (value == null) value = YouTubePosterCache.getOrFetch(videoId)
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bmp
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
