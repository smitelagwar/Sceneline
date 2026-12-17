package com.example.feature.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.design.SceneLaunchPalette
import com.example.core.design.SceneTheme
import com.example.core.design.components.AssetThumbnail
import com.example.core.design.shimmerBackdrop
import com.example.core.design.snappyPressScale
import com.example.core.design.staggeredEntrance
import com.example.core.model.PlaybackProgress
import com.example.core.model.SceneClip
import com.example.core.network.YouTubePosterCache

private val PosterFallbackGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF1A2232), Color(0xFF101520)),
)

private val CardBottomScrim = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.45f to Color.Black.copy(alpha = 0.22f),
    1.0f to Color.Black.copy(alpha = 0.86f),
)

private val ShimmerBaseColor = Color(0xFF151C28)
private val ShimmerHighlightColor = Color(0xFF232E42)

@Composable
internal fun HomePosterImage(
    videoId: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    val cachedInitially = remember(videoId) { YouTubePosterCache.getCached(videoId) }
    val posterBitmap by produceState<ImageBitmap?>(
        initialValue = cachedInitially,
        key1 = videoId,
    ) {
        if (value == null) {
            value = YouTubePosterCache.getOrFetch(videoId)
        }
    }
    val revealAlpha = remember(videoId) {
        Animatable(if (cachedInitially != null || motion.reducedMotion) 1f else 0f)
    }
    LaunchedEffect(videoId, posterBitmap != null, motion.reducedMotion) {
        if (posterBitmap != null && revealAlpha.value < 1f) {
            if (motion.reducedMotion) {
                revealAlpha.snapTo(1f)
            } else {
                revealAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 145, easing = motion.emphasizedDecelerate),
                )
            }
        }
    }

    Box(
        modifier = modifier
            .background(PosterFallbackGradient)
            .shimmerBackdrop(
                active = posterBitmap == null,
                baseColor = ShimmerBaseColor,
                highlightColor = ShimmerHighlightColor,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = posterBitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = revealAlpha.value },
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.22f),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
internal fun HomeHeroBillboard(
    hero: HomeSceneCard?,
    offlineFallbackClip: SceneClip?,
    isOnline: Boolean,
    onPlayHero: () -> Unit,
    onPlayRandom: () -> Unit,
    modifier: Modifier = Modifier,
    scrollOffsetPxProvider: () -> Int = { 0 },
) {
    val motion = SceneTheme.motion
    val stageBackdrop = SceneTheme.colors.videoStageBackdrop
    val heroScrim = remember(stageBackdrop) {
        Brush.verticalGradient(
            0.0f to Color.Black.copy(alpha = 0.62f),
            0.22f to Color.Black.copy(alpha = 0.18f),
            0.55f to Color.Black.copy(alpha = 0.50f),
            0.85f to stageBackdrop.copy(alpha = 0.92f),
            1.0f to stageBackdrop,
        )
    }

    val useOnlineHero = hero != null && isOnline
    val heroAnimKey = hero?.referenceId ?: offlineFallbackClip?.clipId ?: "default_hero"
    val title = when {
        useOnlineHero -> hero.displayTitle
        offlineFallbackClip != null -> offlineFallbackClip.title
        hero != null -> hero.displayTitle
        else -> stringResource(R.string.app_name)
    }
    val metaPill = when {
        useOnlineHero -> "${hero.cefrLevel} · ${categoryLabel(hero.category)}"
        offlineFallbackClip != null -> "${offlineFallbackClip.cefrEstimate} · ${stringResource(R.string.home_offline_tag)}"
        hero != null -> "${hero.cefrLevel} · ${categoryLabel(hero.category)}"
        else -> null
    }
    val parallaxModifier = if (motion.reducedMotion) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = (scrollOffsetPxProvider().coerceIn(0, 420) * 0.28f)
            }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(356.dp)
            .clipToBounds()
            .background(stageBackdrop),
    ) {
        if (useOnlineHero) {
            HomePosterImage(
                videoId = hero.videoId,
                contentDescription = title,
                modifier = parallaxModifier,
            )
        } else if (offlineFallbackClip != null) {
            AssetThumbnail(
                assetPath = offlineFallbackClip.thumbAssetPath,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = parallaxModifier,
            )
        } else if (hero != null) {
            HomePosterImage(
                videoId = hero.videoId,
                contentDescription = title,
                modifier = parallaxModifier,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(heroScrim),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (metaPill != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.46f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.staggeredEntrance(index = 0, triggerKey = heroAnimKey, slideDp = 8f),
                ) {
                    Text(
                        text = metaPill,
                        style = MaterialTheme.typography.labelSmall,
                        color = SceneLaunchPalette.lowerCueIvory,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = SceneLaunchPalette.lowerCueIvory,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.staggeredEntrance(index = 1, triggerKey = heroAnimKey, slideDp = 10f),
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(index = 2, triggerKey = heroAnimKey, slideDp = 12f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val playInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onPlayHero,
                    interactionSource = playInteraction,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SceneLaunchPalette.lowerCueIvory,
                        contentColor = SceneLaunchPalette.stageBackdrop,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .snappyPressScale(playInteraction)
                        .testTag("home_hero_play_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.home_hero_play),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                val randomInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = onPlayRandom,
                    interactionSource = randomInteraction,
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .snappyPressScale(randomInteraction)
                        .testTag("home_hero_random_button"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = SceneLaunchPalette.lowerCueIvory,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.home_hero_random),
                            style = MaterialTheme.typography.labelLarge,
                            color = SceneLaunchPalette.lowerCueIvory,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeQuickModeChip(
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    iconVector: ImageVector? = null,
    @DrawableRes iconRes: Int? = null,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .heightIn(min = 48.dp)
            .snappyPressScale(interaction)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
            } else if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun HomeSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onActionClick != null) {
            val actionInteraction = remember { MutableInteractionSource() }
            TextButton(
                onClick = onActionClick,
                interactionSource = actionInteraction,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .snappyPressScale(actionInteraction),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
internal fun HomeContinueCard(
    clip: SceneClip,
    progress: PlaybackProgress,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val fraction = if (clip.durationMs > 0L) {
        (progress.lastPositionMs.toFloat() / clip.durationMs.toFloat()).coerceIn(0.05f, 1f)
    } else {
        0.1f
    }

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .heightIn(min = 74.dp)
            .snappyPressScale(interaction)
            .testTag("home_continue_card"),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AssetThumbnail(
                assetPath = clip.thumbAssetPath,
                contentDescription = clip.title,
                modifier = Modifier
                    .width(96.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = clip.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.home_hero_play),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
internal fun HomeVerticalShortCard(
    card: HomeSceneCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = SceneTheme.colors.videoStageBackdrop,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .width(124.dp)
            .height(206.dp)
            .snappyPressScale(interaction)
            .testTag("home_short_${card.referenceId}"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HomePosterImage(
                videoId = card.videoId,
                contentDescription = card.displayTitle,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CardBottomScrim),
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            ) {
                Text(
                    text = card.cefrLevel,
                    style = MaterialTheme.typography.labelSmall,
                    color = SceneLaunchPalette.lowerCueIvory,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = card.displayTitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = SceneLaunchPalette.lowerCueIvory,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
internal fun HomeWidescreenPosterCard(
    card: HomeSceneCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(12.dp),
        color = SceneTheme.colors.videoStageBackdrop,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .width(214.dp)
            .height(121.dp)
            .snappyPressScale(interaction)
            .testTag("home_scene_${card.referenceId}"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HomePosterImage(
                videoId = card.videoId,
                contentDescription = card.displayTitle,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CardBottomScrim),
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            ) {
                Text(
                    text = "${card.cefrLevel} · ${card.durationSeconds} sn",
                    style = MaterialTheme.typography.labelSmall,
                    color = SceneLaunchPalette.lowerCueIvory,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = card.displayTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = SceneLaunchPalette.lowerCueIvory,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
internal fun HomePatternTile(
    pattern: HomePatternCard,
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val accentColor = if (index % 2 == 0) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondary
    }

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .width(158.dp)
            .height(88.dp)
            .snappyPressScale(interaction)
            .testTag("home_pattern_${pattern.normalizedKey}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = pattern.phrase,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pattern.meaningTr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun HomeLevelTile(
    cefrLevel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val levelName = when (cefrLevel.uppercase()) {
        "A1" -> stringResource(R.string.home_level_a1)
        "A2" -> stringResource(R.string.home_level_a2)
        "B1" -> stringResource(R.string.home_level_b1)
        "B2" -> stringResource(R.string.home_level_b2)
        "C1" -> stringResource(R.string.home_level_c1)
        "C2" -> stringResource(R.string.home_level_c2)
        else -> cefrLevel
    }

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .width(104.dp)
            .height(72.dp)
            .snappyPressScale(interaction)
            .testTag("home_level_$cefrLevel"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = cefrLevel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            Text(
                text = levelName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun HomeOfflineSceneCard(
    clip: SceneClip,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(12.dp),
        color = SceneTheme.colors.videoStageBackdrop,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .width(214.dp)
            .height(121.dp)
            .snappyPressScale(interaction)
            .testTag("home_offline_${clip.clipId}"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AssetThumbnail(
                assetPath = clip.thumbAssetPath,
                contentDescription = clip.title,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CardBottomScrim),
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            ) {
                Text(
                    text = "${clip.cefrEstimate} · ${stringResource(R.string.home_offline_tag)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SceneLaunchPalette.lowerCueIvory,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = clip.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = SceneLaunchPalette.lowerCueIvory,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
internal fun HomeComprehensionPosterCard(
    card: HomeComprehensionCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(12.dp),
        color = SceneTheme.colors.videoStageBackdrop,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .width(214.dp)
            .height(121.dp)
            .snappyPressScale(interaction)
            .testTag("home_comp_${card.challengeId}"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HomePosterImage(
                videoId = card.videoId,
                contentDescription = card.franchise,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CardBottomScrim),
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            ) {
                Text(
                    text = "${stringResource(R.string.comprehension_sentence_count, card.sentenceCount)} · ${card.cefrLevel}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = SceneLaunchPalette.upperCueTeal,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = card.franchise,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = SceneLaunchPalette.lowerCueIvory,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun categoryLabel(category: HomeSceneCategory): String = when (category) {
    HomeSceneCategory.MOVIE -> stringResource(R.string.home_badge_movie)
    HomeSceneCategory.SERIES -> stringResource(R.string.home_badge_series)
    HomeSceneCategory.ANIMATION -> stringResource(R.string.home_badge_animation)
    HomeSceneCategory.SHORT -> stringResource(R.string.home_badge_short)
}
