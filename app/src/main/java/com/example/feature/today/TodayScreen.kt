package com.example.feature.today

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.snappyPressScale
import com.example.core.design.components.AssetThumbnail
import com.example.core.design.components.RecoverableErrorPanel
import com.example.core.design.components.SceneLineLogoMark
import androidx.compose.material.icons.outlined.Style
import com.example.core.model.ClipCoverageReport
import com.example.core.model.PlaybackProgress
import com.example.core.model.SceneClip
import com.example.domain.timing.CueTimelineIndex
import com.example.feature.main.CatalogLoadState
import com.example.feature.main.MainAppUiState

private val TodayHeroScrimBrush = Brush.verticalGradient(
    colors = listOf(
        Color.Black.copy(alpha = 0.12f),
        Color.Black.copy(alpha = 0.68f),
    ),
)

@Composable
fun TodayScreen(
    uiState: MainAppUiState,
    onOpenClip: (clipId: String, startMs: Long?) -> Unit,
    onStartLesson: ((clipId: String) -> Unit)? = null,
    onOpenFsrsReview: (() -> Unit)? = null,
    onOpenPreClipDeck: ((SceneClip) -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onRetryCatalog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (val state = uiState.catalogState) {
            CatalogLoadState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            is CatalogLoadState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SceneTheme.spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    RecoverableErrorPanel(
                        title = "Katalog yüklenemedi",
                        detail = state.message,
                        onRetry = onRetryCatalog,
                    )
                }
            }

            is CatalogLoadState.Ready -> {
                val primaryClip = uiState.primaryClip
                val primaryProgress = primaryClip?.let { uiState.progressByClipId[it.clipId] }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("today_list"),
                    contentPadding = PaddingValues(
                        horizontal = SceneTheme.spacing.screenHorizontal,
                        vertical = SceneTheme.spacing.lg,
                    ),
                    verticalArrangement = Arrangement.spacedBy(SceneTheme.spacing.lg),
                ) {
                    item(key = "header", contentType = "today_header") {
                        TodayBrandHeader(onOpenSettings = onOpenSettings)
                    }

                    if (primaryClip != null) {
                        item(key = "hero_scene", contentType = "today_hero") {
                            val resumeMs = primaryProgress
                                ?.takeIf { it.lastPositionMs > 0L && !it.completed }
                                ?.lastPositionMs
                            PrimarySceneHeroCard(
                                clip = primaryClip,
                                progress = primaryProgress,
                                coverage = uiState.coverageByClipId[primaryClip.clipId],
                                onOpen = { onOpenClip(primaryClip.clipId, resumeMs) },
                                onStartLesson = onStartLesson?.let { cb -> { cb(primaryClip.clipId) } },
                                onOpenPreClipDeck = onOpenPreClipDeck?.let { cb -> { cb(primaryClip) } },
                            )
                        }
                    }

                    if (onOpenFsrsReview != null) {
                        item(key = "fsrs_daily_queue", contentType = "today_fsrs_card") {
                            FsrsDailyReviewCard(
                                dueCount = uiState.dueFsrsCount(),
                                totalTracked = uiState.fsrsStates.size,
                                onOpenReview = onOpenFsrsReview,
                            )
                        }
                    }

                    item(key = "session_summary", contentType = "today_summary_strip") {
                        RealStudySummaryStrip(
                            watchedCount = uiState.watchedClipCount,
                            totalClips = uiState.clips.size,
                            completedCount = uiState.completedClipCount,
                            replayCount = uiState.totalReplays,
                        )
                    }

                    item(key = "pilot_heading", contentType = "section_heading") {
                        val licensesLabel = remember(uiState.clips) {
                            uiState.clips
                                .map { it.rights.license }
                                .distinct()
                                .joinToString(" / ")
                                .ifBlank { "Açık Lisans" }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.today_pilot_scenes_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "${uiState.clips.size} sahne · $licensesLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    items(
                        items = uiState.clips,
                        key = { it.clipId },
                        contentType = { "compact_scene_row" },
                    ) { clip ->
                        CompactSceneRow(
                            clip = clip,
                            progress = uiState.progressByClipId[clip.clipId],
                            coverage = uiState.coverageByClipId[clip.clipId],
                            onClick = { onOpenClip(clip.clipId, null) },
                            onOpenPreClipDeck = onOpenPreClipDeck?.let { cb -> { cb(clip) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayBrandHeader(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SceneLineLogoMark(
                size = 34.dp,
                animateOnEnter = false,
                contentDescriptionText = stringResource(R.string.app_name),
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.today_header_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("today_settings_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = stringResource(R.string.settings_cd),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun PrimarySceneHeroCard(
    clip: SceneClip,
    progress: PlaybackProgress?,
    coverage: ClipCoverageReport? = null,
    onOpen: () -> Unit,
    onStartLesson: (() -> Unit)? = null,
    onOpenPreClipDeck: (() -> Unit)? = null,
) {
    val hasStarted = progress != null && progress.lastPositionMs > 0L && !progress.completed
    val fraction = if (progress != null && progress.durationMs > 0L) {
        (progress.lastPositionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_hero_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2.15f)
                    .clickable(onClick = onOpen),
            ) {
                AssetThumbnail(
                    assetPath = clip.thumbAssetPath,
                    contentDescription = clip.title,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TodayHeroScrimBrush),
                )

                // Top metadata bar over real frame
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = Color.Black.copy(alpha = 0.68f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OfflinePin,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "${clip.cefrEstimate} · ${clip.accent}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                            )
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = Color.Black.copy(alpha = 0.68f),
                    ) {
                        Text(
                            text = CueTimelineIndex.formatShortDuration(clip.durationMs),
                            style = TimecodeTextStyle,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // Bottom title overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = clip.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = clip.subtitleTr,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (hasStarted) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = SceneTheme.colors.activeCueAccent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Odak ifade: ${clip.focusExpression}",
                            style = MaterialTheme.typography.labelLarge,
                            color = SceneTheme.colors.activeCueAccent,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = clip.focusNoteTr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (coverage != null && coverage.uniqueContentLemmas > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val pct = coverage.lemmaCoveragePercent ?: 0
                            Text(
                                text = "Kişisel kapsama: %$pct tanıdık · ${coverage.newLemmaCount} yeni kök",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (onOpenPreClipDeck != null) {
                        IconButton(
                            onClick = onOpenPreClipDeck,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("today_hero_pre_clip_deck_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Style,
                                contentDescription = stringResource(R.string.pre_clip_deck_title),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val primaryCtaInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onOpen,
                        interactionSource = primaryCtaInteraction,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .snappyPressScale(primaryCtaInteraction, pressedScale = 0.96f)
                            .testTag("today_primary_cta_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasStarted) {
                                "Devam et (${CueTimelineIndex.formatTimecode(progress.lastPositionMs)})"
                            } else {
                                stringResource(R.string.today_start_cta)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (onStartLesson != null) {
                        val lessonCtaInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = onStartLesson,
                            interactionSource = lessonCtaInteraction,
                            modifier = Modifier
                                .height(48.dp)
                                .snappyPressScale(lessonCtaInteraction, pressedScale = 0.95f)
                                .testTag("today_start_lesson_button"),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.School,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.today_lesson_cta),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FsrsDailyReviewCard(
    dueCount: Int,
    totalTracked: Int,
    onOpenReview: () -> Unit,
) {
    val reviewInteraction = remember { MutableInteractionSource() }
    Surface(
        onClick = onOpenReview,
        interactionSource = reviewInteraction,
        modifier = Modifier
            .fillMaxWidth()
            .snappyPressScale(reviewInteraction, pressedScale = 0.98f)
            .testTag("today_fsrs_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (dueCount > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else SceneTheme.colors.subtleDivider,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = if (dueCount > 0) MaterialTheme.colorScheme.primary else SceneTheme.colors.activeCueAccent,
                modifier = Modifier.size(24.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.today_fsrs_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = when {
                        dueCount > 0 -> stringResource(R.string.today_fsrs_due_subtitle, dueCount)
                        totalTracked > 0 -> stringResource(R.string.today_fsrs_caught_up_subtitle, totalTracked)
                        else -> stringResource(R.string.today_fsrs_empty_subtitle)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = if (dueCount > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = if (dueCount > 0) "$dueCount vadesi geldi" else "$totalTracked kart",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (dueCount > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun RealStudySummaryStrip(
    watchedCount: Int,
    totalClips: Int,
    completedCount: Int,
    replayCount: Int,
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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MetricCell(
                value = "$watchedCount/$totalClips",
                label = stringResource(R.string.today_watched_clips_label),
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = "$completedCount",
                label = stringResource(R.string.today_completed_clips_label),
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = "$replayCount",
                label = stringResource(R.string.today_replays_label),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CompactSceneRow(
    clip: SceneClip,
    progress: PlaybackProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverage: ClipCoverageReport? = null,
    onOpenPreClipDeck: (() -> Unit)? = null,
) {
    val rowInteraction = remember(clip.clipId) { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = rowInteraction,
        modifier = modifier
            .fillMaxWidth()
            .snappyPressScale(rowInteraction, pressedScale = 0.98f)
            .testTag("scene_row_${clip.clipId}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SceneTheme.colors.subtleDivider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.small),
            ) {
                AssetThumbnail(
                    assetPath = clip.thumbAssetPath,
                    contentDescription = clip.title,
                    modifier = Modifier.fillMaxSize(),
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                    color = Color.Black.copy(alpha = 0.72f),
                ) {
                    Text(
                        text = CueTimelineIndex.formatShortDuration(clip.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${clip.cefrEstimate} · ${clip.accent}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "· ${clip.cues.size} replik",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = clip.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = clip.subtitleTr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (coverage != null && coverage.uniqueContentLemmas > 0) {
                    val pct = coverage.lemmaCoveragePercent ?: 0
                    Text(
                        text = "%$pct tanıdık · ${coverage.newLemmaCount} yeni kök",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (onOpenPreClipDeck != null) {
                IconButton(
                    onClick = onOpenPreClipDeck,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("scene_pre_deck_${clip.clipId}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Style,
                        contentDescription = stringResource(R.string.pre_clip_deck_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else if (progress?.completed == true) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = stringResource(R.string.player_mark_completed),
                    tint = SceneTheme.colors.success,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
