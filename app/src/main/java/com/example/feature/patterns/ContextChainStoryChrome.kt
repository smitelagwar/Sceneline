package com.example.feature.patterns

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.snappyPressScale
import com.example.core.network.YouTubePosterCache
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

internal val ReelsObsidian = Color(0xFF06080D)
internal val ReelsAmberGlow = Color(0xFFF5B749)
internal val ReelsGlassFill = Color(0xA60E131D)
internal val ReelsGlassBorder = Color.White.copy(alpha = 0.16f)
internal val ReelsTopVignette = Brush.verticalGradient(
    colors = listOf(Color(0xE006080D), Color(0x7006080D), Color.Transparent),
)

internal enum class StageCenterFeedback {
    PLAY,
    REPLAY,
}

internal enum class StoryEdgeTapSide {
    LEFT,
    RIGHT,
}

/**
 * RAM-backed HD YouTube poster frame shown immediately on adjacent 2D Story/Reel pages,
 * during initial player settle, and cleanly while paused (masking YouTube's native pause overlay).
 */
@Composable
internal fun ReelPosterCurtain(
    videoId: String,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(videoId) { mutableStateOf<ImageBitmap?>(YouTubePosterCache.getCached(videoId)) }
    LaunchedEffect(videoId) {
        if (bitmap == null) {
            bitmap = YouTubePosterCache.getOrFetch(videoId)
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(90)),
        modifier = modifier,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0E16)),
            )
        }
    }
}

/**
 * Interactive Instagram-Story segmented live progress bar.
 *
 * - Collects 10 Hz [playbackPositionMsFlow] inside a coroutine and drives a smooth draw-phase
 *   [Animatable] read strictly inside `Canvas { ... }` -> **0 Compose recompositions/sec** and
 *   buttery 60/120fps linear bar progression!
 * - Tapping any segment (`0..segmentCount-1`) jumps directly to that video of the current expression.
 */
@Composable
internal fun StorySegmentedProgressBar(
    activeSegmentIndex: Int,
    segmentCount: Int,
    segmentStartMs: Long,
    segmentEndMs: Long,
    playbackPositionMsFlow: StateFlow<Long>,
    onSelectSegment: (Int) -> Unit,
    modifier: Modifier = Modifier,
    barHeight: Dp = 3.5.dp,
    touchHeight: Dp = 22.dp,
    subtleAlpha: Float = 1f,
) {
    val motion = SceneTheme.motion
    val safeCount = segmentCount.coerceAtLeast(1)
    val safeDuration = (segmentEndMs - segmentStartMs).coerceAtLeast(1_000L)
    val smoothFraction = remember(activeSegmentIndex, segmentStartMs, segmentEndMs) {
        Animatable(0f)
    }
    LaunchedEffect(playbackPositionMsFlow, activeSegmentIndex, segmentStartMs, segmentEndMs, motion.reducedMotion) {
        val durationFloat = safeDuration.toFloat()
        playbackPositionMsFlow.collect { posMs ->
            val targetFrac = ((posMs - segmentStartMs).toFloat() / durationFloat).coerceIn(0f, 1f)
            if (motion.reducedMotion || targetFrac < smoothFraction.value || abs(targetFrac - smoothFraction.value) > 0.24f) {
                smoothFraction.snapTo(targetFrac)
            } else {
                smoothFraction.animateTo(
                    targetValue = targetFrac,
                    animationSpec = tween(durationMillis = 120, easing = LinearEasing),
                )
            }
        }
    }
    val latestOnSelect by rememberUpdatedState(onSelectSegment)
    val barCd = stringResource(R.string.patterns_story_bar_cd)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(touchHeight)
            .graphicsLayer { alpha = subtleAlpha }
            .semantics { contentDescription = barCd }
            .pointerInput(safeCount) {
                detectTapGestures { offset ->
                    if (size.width <= 0) return@detectTapGestures
                    val tappedIndex = ((offset.x / size.width.toFloat()) * safeCount)
                        .toInt()
                        .coerceIn(0, safeCount - 1)
                    latestOnSelect(tappedIndex)
                }
            }
            .testTag("patterns_burst_progress"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
        ) {
            val activeFraction = smoothFraction.value.coerceIn(0f, 1f)
            val gapPx = 5.dp.toPx()
            val totalGaps = gapPx * (safeCount - 1)
            val segWidth = ((size.width - totalGaps) / safeCount).coerceAtLeast(4f)
            val radius = CornerRadius(size.height / 2f, size.height / 2f)

            for (i in 0 until safeCount) {
                val left = i * (segWidth + gapPx)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(left, 0f),
                    size = Size(segWidth, size.height),
                    cornerRadius = radius,
                )
                when {
                    i < activeSegmentIndex -> {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.92f),
                            topLeft = Offset(left, 0f),
                            size = Size(segWidth, size.height),
                            cornerRadius = radius,
                        )
                    }
                    i == activeSegmentIndex -> {
                        val fillW = (segWidth * activeFraction).coerceAtLeast(segWidth * 0.08f)
                        drawRoundRect(
                            color = ReelsAmberGlow,
                            topLeft = Offset(left, 0f),
                            size = Size(fillW, size.height),
                            cornerRadius = radius,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating obsidian-glass phrase pill centered beneath the Story bar (`actually · Aslında ⌄`).
 * Animates vertically when swiping between expression decks in the outer Reels pager.
 */
@Composable
internal fun FloatingPhrasePill(
    displayPhrase: String,
    meaningTr: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val motion = SceneTheme.motion
    val interaction = remember { MutableInteractionSource() }
    val openCd = stringResource(R.string.patterns_picker_open_cd)
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = CircleShape,
        color = ReelsGlassFill,
        border = BorderStroke(1.dp, ReelsGlassBorder),
        modifier = modifier
            .snappyPressScale(interaction, pressedScale = 0.95f)
            .semantics { contentDescription = openCd }
            .testTag("patterns_active_phrase_pill"),
    ) {
        AnimatedContent(
            targetState = displayPhrase to meaningTr,
            transitionSpec = {
                if (motion.reducedMotion) {
                    fadeIn(snap()).togetherWith(fadeOut(snap()))
                } else {
                    (slideInVertically(tween(165, easing = motion.emphasizedDecelerate)) { it / 2 } + fadeIn(tween(150)))
                        .togetherWith(slideOutVertically(tween(120, easing = motion.standardEasing)) { -it / 2 } + fadeOut(tween(110)))
                }
            },
            label = "phrase_pill_transition",
        ) { (phrase, meaning) ->
            Row(
                modifier = Modifier.padding(
                    horizontal = if (compact) 14.dp else 16.dp,
                    vertical = if (compact) 7.dp else 9.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = phrase,
                    style = (if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium).copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                    ),
                    color = ReelsAmberGlow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("patterns_active_phrase"),
                )
                if (!meaning.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .size(3.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.36f)),
                    )
                    Text(
                        text = meaning,
                        style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    painter = painterResource(id = R.drawable.ic_scene_chevron_down),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Subtle ambient edge shimmer rendered for ~180ms when the user taps the left or right
 * Instagram Story edge zone, providing crisp tactile feedback without visual clutter.
 */
@Composable
internal fun StoryEdgeGlowOverlay(
    side: StoryEdgeTapSide?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = side == StoryEdgeTapSide.LEFT,
            enter = fadeIn(tween(60)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(72.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                        ),
                    ),
            )
        }
        AnimatedVisibility(
            visible = side == StoryEdgeTapSide.RIGHT,
            enter = fadeIn(tween(60)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(72.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.14f)),
                        ),
                    ),
            )
        }
    }
}

/**
 * Intentional TikTok / Instagram Reels style centered Play (`▶`) button shown ONLY when the user
 * has explicitly paused playback — never a lingering `||` pause overlay during playback.
 */
@Composable
internal fun PausedCenterPlayOverlay(
    visible: Boolean,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.hudEnterSpec()) + scaleIn(initialScale = 0.84f, animationSpec = motion.springBouncyPop()),
        exit = fadeOut(motion.hudExitSpec()) + scaleOut(targetScale = 1.08f, animationSpec = motion.hudExitSpec()),
        modifier = modifier,
    ) {
        val interaction = remember { MutableInteractionSource() }
        val playCd = stringResource(R.string.patterns_play_cd)
        Surface(
            onClick = onResume,
            interactionSource = interaction,
            shape = CircleShape,
            color = Color(0xB8090D15),
            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.28f)),
            modifier = Modifier
                .size(68.dp)
                .snappyPressScale(interaction, pressedScale = 0.90f)
                .testTag("patterns_paused_play_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_scene_play),
                    contentDescription = playCd,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

/**
 * Brief, subtle glass center emblem shown ONLY on intentional Replay or Play resume tap
 * (never flashes an unwanted pause `||` icon).
 */
@Composable
internal fun StageCenterFeedbackBadge(
    feedback: StageCenterFeedback?,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    AnimatedVisibility(
        visible = feedback != null,
        enter = fadeIn(motion.cueSpec()) + scaleIn(initialScale = 0.78f, animationSpec = motion.springBouncyPop()),
        exit = fadeOut(motion.hudExitSpec()) + scaleOut(targetScale = 1.08f, animationSpec = motion.hudExitSpec()),
        modifier = modifier,
    ) {
        val iconRes = when (feedback) {
            StageCenterFeedback.PLAY -> R.drawable.ic_scene_play
            StageCenterFeedback.REPLAY -> R.drawable.ic_scene_replay
            null -> R.drawable.ic_scene_play
        }
        Surface(
            shape = CircleShape,
            color = Color(0xB3090D15),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = if (feedback == StageCenterFeedback.REPLAY) ReelsAmberGlow else Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

/**
 * TikTok-style amber `2× Hızlı` pill displayed cleanly at top center while press-and-holding.
 */
@Composable
internal fun SpeedBoost2xPill(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.cueSpec()) + slideInVertically(motion.hudEnterSpec()) { -it / 3 },
        exit = fadeOut(motion.hudExitSpec()) + slideOutVertically(motion.hudExitSpec()) { -it / 4 },
        modifier = modifier,
    ) {
        Surface(
            shape = CircleShape,
            color = ReelsAmberGlow,
            shadowElevation = 6.dp,
            modifier = Modifier.testTag("patterns_speed_boost_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FastForward,
                    contentDescription = null,
                    tint = Color(0xFF0A0D13),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.patterns_speed_boost_badge),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.2.sp,
                    ),
                    color = Color(0xFF0A0D13),
                )
            }
        }
    }
}

/**
 * Streamlined Portrait right-edge glass Action Rail — consolidated to ONLY 3 essential,
 * tactile bespoke SVG controls (`Replay`, `Fullscreen`, `Options`).
 */
@Composable
internal fun ReelsRightActionRail(
    onReplay: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onOpenControls: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val replayRotation = remember { Animatable(0f) }

    Column(
        modifier = modifier.testTag("patterns_action_rail"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ReelsGlassActionButton(
            iconRes = R.drawable.ic_scene_replay,
            contentDescription = stringResource(R.string.patterns_replay_cd),
            highlighted = false,
            testTag = "patterns_replay_button",
            iconModifier = Modifier.graphicsLayer { rotationZ = replayRotation.value },
            onClick = {
                onReplay()
                scope.launch {
                    replayRotation.snapTo(0f)
                    replayRotation.animateTo(
                        targetValue = -360f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                    )
                    replayRotation.snapTo(0f)
                }
            },
        )

        ReelsGlassActionButton(
            iconRes = R.drawable.ic_scene_fullscreen,
            contentDescription = stringResource(R.string.patterns_fullscreen_cd),
            highlighted = false,
            testTag = "patterns_fullscreen_button",
            onClick = onEnterFullscreen,
        )

        ReelsGlassActionButton(
            iconRes = R.drawable.ic_scene_sliders,
            contentDescription = stringResource(R.string.patterns_controls_cd),
            highlighted = false,
            testTag = "patterns_controls_button",
            onClick = onOpenControls,
        )
    }
}

/**
 * YouTube × Reels × Story auto-hiding top control row for Landscape & Tablet Fullscreen Cinema.
 * Keeps the sides and center of the film 100% unobstructed.
 */
@Composable
internal fun LandscapeCinemaControlRow(
    displayPhrase: String,
    meaningTr: String?,
    isPlaying: Boolean,
    isImmersiveCinema: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenPicker: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onReplay: () -> Unit,
    onOpenControls: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val replayRotation = remember { Animatable(0f) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("patterns_landscape_hud_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ReelsGlassActionButton(
            iconRes = if (isImmersiveCinema) {
                R.drawable.ic_scene_exit_fullscreen
            } else {
                R.drawable.ic_scene_fullscreen
            },
            contentDescription = stringResource(
                if (isImmersiveCinema) {
                    R.string.patterns_exit_fullscreen_cd
                } else {
                    R.string.patterns_fullscreen_cd
                },
            ),
            highlighted = false,
            testTag = if (isImmersiveCinema) {
                "patterns_exit_fullscreen_button"
            } else {
                "patterns_fullscreen_button"
            },
            buttonSize = 48.dp,
            onClick = onToggleFullscreen,
        )

        FloatingPhrasePill(
            displayPhrase = displayPhrase,
            meaningTr = meaningTr,
            compact = true,
            onClick = onOpenPicker,
            modifier = Modifier.padding(horizontal = 10.dp),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReelsGlassActionButton(
                iconRes = if (isPlaying) R.drawable.ic_scene_pause else R.drawable.ic_scene_play,
                contentDescription = stringResource(
                    if (isPlaying) R.string.patterns_pause_cd else R.string.patterns_play_cd,
                ),
                highlighted = false,
                testTag = "patterns_landscape_play_pause_button",
                buttonSize = 48.dp,
                onClick = onTogglePlayPause,
            )

            ReelsGlassActionButton(
                iconRes = R.drawable.ic_scene_replay,
                contentDescription = stringResource(R.string.patterns_replay_cd),
                highlighted = false,
                testTag = "patterns_replay_button",
                buttonSize = 48.dp,
                iconModifier = Modifier.graphicsLayer { rotationZ = replayRotation.value },
                onClick = {
                    onReplay()
                    scope.launch {
                        replayRotation.snapTo(0f)
                        replayRotation.animateTo(
                            targetValue = -360f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                        )
                        replayRotation.snapTo(0f)
                    }
                },
            )

            ReelsGlassActionButton(
                iconRes = R.drawable.ic_scene_sliders,
                contentDescription = stringResource(R.string.patterns_controls_cd),
                highlighted = false,
                testTag = "patterns_controls_button",
                buttonSize = 48.dp,
                onClick = onOpenControls,
            )
        }
    }
}

@Composable
internal fun ReelsGlassActionButton(
    iconRes: Int,
    contentDescription: String,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit,
    iconModifier: Modifier = Modifier,
    buttonSize: Dp = 48.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = CircleShape,
        color = if (highlighted) ReelsAmberGlow.copy(alpha = 0.22f) else ReelsGlassFill,
        border = BorderStroke(
            width = if (highlighted) 1.3.dp else 1.dp,
            color = if (highlighted) ReelsAmberGlow else ReelsGlassBorder,
        ),
        modifier = Modifier
            .size(buttonSize)
            .snappyPressScale(interaction, pressedScale = 0.90f)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = contentDescription,
                tint = if (highlighted) ReelsAmberGlow else Color.White,
                modifier = Modifier
                    .size(21.dp)
                    .then(iconModifier),
            )
        }
    }
}

/**
 * Quiet breathing vertical-swipe chevron shown only until the user's first vertical Reels swipe.
 */
@Composable
internal fun FirstSwipeWhisperHint(
    onTapNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = SceneTheme.motion.reducedMotion
    val offsetY: Float
    val alpha: Float
    if (reducedMotion) {
        offsetY = 0f
        alpha = 0.65f
    } else {
        val infinite = rememberInfiniteTransition(label = "swipe_whisper")
        offsetY = infinite.animateFloat(
            initialValue = 0f,
            targetValue = -6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_100),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "swipe_whisper_y",
        ).value
        alpha = infinite.animateFloat(
            initialValue = 0.36f,
            targetValue = 0.78f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_100),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "swipe_whisper_alpha",
        ).value
    }
    val hintCd = stringResource(R.string.patterns_swipe_hint_cd)
    Surface(
        onClick = onTapNext,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = hintCd }
            .testTag("patterns_swipe_whisper"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(id = R.drawable.ic_scene_swipe_up),
                contentDescription = null,
                tint = Color.White.copy(alpha = alpha),
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { translationY = offsetY },
            )
        }
    }
}
