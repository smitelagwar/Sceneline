package com.example.feature.comprehension

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.snappyPressScale
import com.example.core.network.YouTubePosterCache
import com.example.feature.youtube.horizontalCutoutSafePadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

private val TopHudScrim = Brush.verticalGradient(
    colors = listOf(Color(0xB806090F), Color(0x4406090F), Color.Transparent),
)

private val BottomHudScrim = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color(0x6606090F), Color(0xD806090F)),
)

/**
 * Pure, subtitle-free YouTube-style cinema player viewport for `Sahne Testi`.
 *
 * Works seamlessly in BOTH portrait (`16:9` edge-to-edge) and immersive landscape (`fillMaxSize()`):
 * - Zero subtitles, zero hint badges, zero permanent text over faces.
 * - Tap stage to toggle auto-hiding YouTube HUD (`2.8s` auto-hide while playing).
 * - Isolates 10 Hz playback ticks strictly into [ComprehensionScrubberBar]'s Canvas draw phase.
 * - Shows HD poster curtain on pause/end/switch so YouTube's native pause shelf NEVER leaks.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComprehensionVideoViewport(
    challenge: ComprehensionChallenge,
    currentIndex: Int,
    totalCount: Int,
    playbackChrome: ComprehensionPlaybackChrome,
    playbackPositionFlow: StateFlow<Long>,
    isOnline: Boolean,
    hasClipEnded: Boolean,
    isFullscreen: Boolean,
    suppressHud: Boolean,
    canMountWebView: Boolean,
    webViewHost: @Composable () -> Unit,
    onTogglePlayPause: () -> Unit,
    onReplay: () -> Unit,
    onSeekToAbsoluteMs: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenLandscapeOptions: (() -> Unit)? = null,
    onRetry: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    val scope = rememberCoroutineScope()
    val replaySpin = remember { Animatable(0f) }

    val posterBitmap by produceState<ImageBitmap?>(
        initialValue = YouTubePosterCache.getCached(challenge.videoId),
        key1 = challenge.videoId,
    ) {
        if (value == null) {
            value = YouTubePosterCache.getOrFetch(challenge.videoId)
        }
    }

    var hudVisible by remember(challenge.challengeId, isFullscreen) { mutableStateOf(false) }
    var hudAutoHideToken by remember(challenge.challengeId) { mutableStateOf(0) }

    // Auto-hide HUD cleanly after 2.8s during active playback (just like YouTube)
    LaunchedEffect(hudVisible, hudAutoHideToken, playbackChrome.isPlaying, suppressHud) {
        if (suppressHud) {
            hudVisible = false
            return@LaunchedEffect
        }
        if (hudVisible && playbackChrome.isPlaying) {
            delay(2_800L)
            hudVisible = false
        }
    }

    // Show HD poster curtain whenever video isn't actively playing so YouTube pause chrome NEVER appears
    val showPosterCurtain = !playbackChrome.isPlaying || !isOnline || !canMountWebView

    // 450 ms debounced spinner prevents jittery flashes on hot preloaded scene switches
    var showDebouncedSpinner by remember(challenge.challengeId) { mutableStateOf(false) }
    LaunchedEffect(playbackChrome.isBuffering, challenge.challengeId, isOnline, playbackChrome.errorMessage) {
        if (playbackChrome.isBuffering && isOnline && playbackChrome.errorMessage == null) {
            delay(450L)
            showDebouncedSpinner = true
        } else {
            showDebouncedSpinner = false
        }
    }

    val stageModifier = if (isFullscreen) {
        modifier
            .fillMaxSize()
            .background(Color(0xFF06080D))
    } else {
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(SceneTheme.colors.videoStageBackdrop)
    }

    var hasEverBeenOnline by remember { mutableStateOf(isOnline) }
    LaunchedEffect(isOnline) {
        if (isOnline) hasEverBeenOnline = true
    }

    val effectiveHudVisible = !suppressHud &&
        isOnline &&
        playbackChrome.errorMessage == null &&
        (hudVisible || !playbackChrome.isPlaying)

    Box(
        modifier = stageModifier
            .pointerInput(challenge.challengeId, isOnline, suppressHud) {
                detectTapGestures(
                    onTap = {
                        if (isOnline && !suppressHud) {
                            hudVisible = !hudVisible
                            hudAutoHideToken += 1
                        }
                    },
                )
            }
            .testTag("comprehension_video_viewport"),
    ) {
        // Keep WebView mounted across brief network blips once booted online so reconnecting
        // never triggers a costly WebView detach/reattach flicker.
        if (canMountWebView && (isOnline || hasEverBeenOnline)) {
            webViewHost()
        }

        // Instant-enter / smooth-fade-out HD poster curtain prevents black frames & YouTube pause chrome
        AnimatedVisibility(
            visible = showPosterCurtain,
            enter = EnterTransition.None,
            exit = fadeOut(tween(110)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val loadedPoster = posterBitmap
                if (loadedPoster != null) {
                    Image(
                        bitmap = loadedPoster,
                        contentDescription = challenge.franchise,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                )
            }
        }

        // Offline / Error / Debounced Buffering states
        when {
            !isOnline -> {
                Text(
                    text = stringResource(R.string.comprehension_video_unavailable),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                        .testTag("comprehension_video_unavailable_text"),
                )
            }

            playbackChrome.errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.comprehension_video_unavailable),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("comprehension_video_unavailable_text"),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            onClick = onRetry,
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("comprehension_retry_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.comprehension_retry),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                )
                            }
                        }
                        Surface(
                            onClick = onSkipNext,
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("comprehension_error_skip_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.comprehension_next_scene),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            showDebouncedSpinner -> {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            else -> Unit
        }

        // Top HUD (Landscape fullscreen only — always stays reachable when offline or on error)
        AnimatedVisibility(
            visible = isFullscreen && (effectiveHudVisible || !isOnline || playbackChrome.errorMessage != null),
            enter = fadeIn(motion.hudEnterSpec()),
            exit = fadeOut(motion.hudExitSpec()),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TopHudScrim)
                    .horizontalCutoutSafePadding(enabled = true)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.testTag("comprehension_landscape_exit_back"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.patterns_exit_fullscreen_cd),
                            tint = Color.White,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = challenge.franchise,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (totalCount > 0) {
                            Text(
                                text = "${currentIndex + 1} / $totalCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.74f),
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenMore,
                        modifier = Modifier.testTag("comprehension_more_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.comprehension_more_cd),
                            tint = Color.White,
                        )
                    }
                }
            }
        }

        // Center YouTube-style Playback Controls (Replay + Play/Pause, or crisp "Tekrar İzle" when ended)
        AnimatedVisibility(
            visible = effectiveHudVisible && !showDebouncedSpinner,
            enter = fadeIn(motion.hudEnterSpec()) + scaleIn(
                initialScale = 0.88f,
                animationSpec = motion.springBouncyPop(),
            ),
            exit = fadeOut(motion.hudExitSpec()) + scaleOut(
                targetScale = 1.06f,
                animationSpec = motion.hudExitSpec(),
            ),
            modifier = Modifier.align(Alignment.Center),
        ) {
            if (hasClipEnded && !playbackChrome.isPlaying) {
                val replayInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        hudVisible = false
                        onReplay()
                    },
                    interactionSource = replayInteraction,
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .snappyPressScale(replayInteraction)
                        .testTag("comprehension_center_replay_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.comprehension_replay),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    val replayInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            hudAutoHideToken += 1
                            onReplay()
                            if (!motion.reducedMotion) {
                                scope.launch {
                                    replaySpin.snapTo(0f)
                                    replaySpin.animateTo(
                                        targetValue = -360f,
                                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 460f),
                                    )
                                    replaySpin.snapTo(0f)
                                }
                            }
                        },
                        interactionSource = replayInteraction,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                        modifier = Modifier
                            .size(48.dp)
                            .snappyPressScale(replayInteraction)
                            .testTag("comprehension_replay_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = stringResource(R.string.comprehension_replay),
                                tint = Color.White,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { rotationZ = replaySpin.value },
                            )
                        }
                    }

                    val playInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            hudAutoHideToken += 1
                            onTogglePlayPause()
                        },
                        interactionSource = playInteraction,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.68f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.26f)),
                        modifier = Modifier
                            .size(if (isFullscreen) 62.dp else 56.dp)
                            .snappyPressScale(playInteraction)
                            .testTag("comprehension_play_pause_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playbackChrome.isPlaying) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = if (playbackChrome.isPlaying) {
                                    stringResource(R.string.patterns_pause_cd)
                                } else {
                                    stringResource(R.string.patterns_play_cd)
                                },
                                tint = Color.White,
                                modifier = Modifier.size(if (isFullscreen) 34.dp else 30.dp),
                            )
                        }
                    }
                }
            }
        }

        // Bottom Scrubber & Fullscreen Bar (subtle during playback; expands with Fullscreen / Options on HUD)
        if (!suppressHud && isOnline && playbackChrome.errorMessage == null) {
            val bottomScrimHeight by animateDpAsState(
                targetValue = if (effectiveHudVisible) 64.dp else 24.dp,
                animationSpec = motion.hudEnterSpec(),
                label = "comp_bottom_scrim_height",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bottomScrimHeight)
                    .background(BottomHudScrim)
                    .align(Alignment.BottomCenter),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .horizontalCutoutSafePadding(enabled = isFullscreen)
                    .padding(
                        start = if (isFullscreen) 16.dp else 12.dp,
                        end = if (isFullscreen) 8.dp else 4.dp,
                        bottom = if (isFullscreen) 10.dp else 4.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ComprehensionScrubberBar(
                    challenge = challenge,
                    playbackPositionFlow = playbackPositionFlow,
                    isPlaying = playbackChrome.isPlaying,
                    showTimecodes = effectiveHudVisible,
                    onSeekToAbsoluteMs = { ms ->
                        hudAutoHideToken += 1
                        onSeekToAbsoluteMs(ms)
                    },
                    modifier = Modifier.weight(1f),
                )

                if (isFullscreen && effectiveHudVisible && onOpenLandscapeOptions != null) {
                    val optBtnInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = onOpenLandscapeOptions,
                        interactionSource = optBtnInteraction,
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .snappyPressScale(optBtnInteraction)
                            .testTag("comprehension_landscape_show_options_button"),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.comprehension_show_options),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }

                // Always-reachable YouTube-style Fullscreen toggle in bottom-right corner
                if (effectiveHudVisible || !isFullscreen) {
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.testTag("comprehension_fullscreen_button"),
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) {
                                Icons.Rounded.FullscreenExit
                            } else {
                                Icons.Rounded.Fullscreen
                            },
                            contentDescription = if (isFullscreen) {
                                stringResource(R.string.patterns_exit_fullscreen_cd)
                            } else {
                                stringResource(R.string.patterns_fullscreen_cd)
                            },
                            tint = Color.White.copy(alpha = if (effectiveHudVisible) 0.96f else 0.72f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Isolated ultra-thin relative scrubber (`0:04 / 0:23`).
 *
 * - Reads 10 Hz [playbackPositionFlow] via smooth draw-phase [Animatable] (0 parent recompositions).
 * - Sends a single seek on tap or drag end so YouTube IFrame is never spammed.
 */
@Composable
private fun ComprehensionScrubberBar(
    challenge: ComprehensionChallenge,
    playbackPositionFlow: StateFlow<Long>,
    isPlaying: Boolean,
    showTimecodes: Boolean,
    onSeekToAbsoluteMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    val livePosMsState = remember(challenge.challengeId) { mutableLongStateOf(challenge.startMs) }
    val smoothFraction = remember(challenge.challengeId) { Animatable(0f) }
    var dragFraction by remember(challenge.challengeId) { mutableStateOf<Float?>(null) }

    LaunchedEffect(playbackPositionFlow, challenge.challengeId, motion.reducedMotion) {
        val safeDuration = challenge.durationMs.coerceAtLeast(1L).toFloat()
        playbackPositionFlow.collect { pos ->
            livePosMsState.longValue = pos
            val targetFrac = ((pos - challenge.startMs).coerceIn(0L, challenge.durationMs).toFloat() / safeDuration)
                .coerceIn(0f, 1f)
            if (motion.reducedMotion || targetFrac < smoothFraction.value || abs(targetFrac - smoothFraction.value) > 0.22f) {
                smoothFraction.snapTo(targetFrac)
            } else {
                smoothFraction.animateTo(
                    targetValue = targetFrac,
                    animationSpec = tween(durationMillis = 120, easing = LinearEasing),
                )
            }
        }
    }

    val wholeSeconds by remember(challenge.challengeId, challenge.startMs, challenge.durationMs) {
        derivedStateOf {
            val activeRelMs = dragFraction?.let { (it * challenge.durationMs).toLong() }
                ?: (livePosMsState.longValue - challenge.startMs).coerceIn(0L, challenge.durationMs)
            (activeRelMs / 1000L).toInt()
        }
    }

    val accentColor = MaterialTheme.colorScheme.primary
    val showThumb = dragFraction != null || showTimecodes || !isPlaying
    val trackHeightDp by animateDpAsState(
        targetValue = if (showThumb) 3.5.dp else 2.dp,
        animationSpec = motion.hudEnterSpec(),
        label = "comp_scrubber_height",
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (dragFraction != null) 1.25f else if (showThumb) 1f else 0f,
        animationSpec = motion.snappySpring(),
        label = "comp_scrubber_thumb",
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showTimecodes) {
            Text(
                text = formatRelativeSeconds(wholeSeconds * 1000L),
                style = TimecodeTextStyle,
                color = Color.White.copy(alpha = 0.90f),
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(24.dp)
                .pointerInput(challenge.challengeId, challenge.startMs, challenge.durationMs) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeekToAbsoluteMs(challenge.startMs + (frac * challenge.durationMs).toLong())
                    }
                }
                .pointerInput(challenge.challengeId, challenge.startMs, challenge.durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val finalFrac = dragFraction
                            dragFraction = null
                            if (finalFrac != null) {
                                onSeekToAbsoluteMs(
                                    challenge.startMs + (finalFrac * challenge.durationMs).toLong(),
                                )
                            }
                        },
                        onDragCancel = {
                            dragFraction = null
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeightDp),
            ) {
                val frac = (dragFraction ?: smoothFraction.value).coerceIn(0f, 1f)
                val trackHeight = size.height
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.24f),
                    size = size,
                    cornerRadius = corner,
                )
                val activeW = (size.width * frac).coerceIn(0f, size.width)
                if (activeW > 0f) {
                    drawRoundRect(
                        color = accentColor,
                        size = Size(activeW, trackHeight),
                        cornerRadius = corner,
                    )
                }
                if (thumbScale > 0.02f) {
                    drawCircle(
                        color = Color.White,
                        radius = 4.5.dp.toPx() * thumbScale,
                        center = Offset(activeW, trackHeight / 2f),
                    )
                }
            }
        }
        if (showTimecodes) {
            Text(
                text = formatRelativeSeconds(challenge.durationMs),
                style = TimecodeTextStyle,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

/**
 * Tactile 1-of-3 English comprehension option card (`A`, `B`, `C`) with crisp emerald/coral reveal,
 * celebration scale pulse on correct pick, and damped horizontal micro-shake on wrong pick.
 * Adapts effortlessly between normal surface cards (portrait) and dark-glass cinema cards (landscape).
 */
@Composable
internal fun ComprehensionOptionCard(
    badgeLetter: String,
    option: ComprehensionOption,
    isAnswered: Boolean,
    isSelected: Boolean,
    isCorrectOption: Boolean,
    onSelect: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    darkGlassStyle: Boolean = false,
) {
    val motion = SceneTheme.motion
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val successColor = SceneTheme.colors.success
    val errorColor = SceneTheme.colors.error
    val baseSurface = if (darkGlassStyle) Color(0xCC121824) else MaterialTheme.colorScheme.surfaceContainer
    val baseBorder = if (darkGlassStyle) Color.White.copy(alpha = 0.16f) else SceneTheme.colors.subtleDivider
    val baseText = if (darkGlassStyle) Color.White else MaterialTheme.colorScheme.onSurface
    val baseBadgeBg = if (darkGlassStyle) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }

    val feedbackScale = remember(option.optionId) { Animatable(1f) }
    val shakeOffsetPx = remember(option.optionId) { Animatable(0f) }
    LaunchedEffect(isAnswered, isSelected, isCorrectOption, motion.reducedMotion) {
        if (!isAnswered || motion.reducedMotion) {
            feedbackScale.snapTo(1f)
            shakeOffsetPx.snapTo(0f)
            return@LaunchedEffect
        }
        when {
            isSelected && isCorrectOption -> {
                feedbackScale.animateTo(1.024f, tween(70, easing = motion.emphasizedDecelerate))
                feedbackScale.animateTo(1f, motion.springBouncyPop())
            }
            isSelected && !isCorrectOption -> {
                val amp = with(density) { 7.dp.toPx() }
                shakeOffsetPx.animateTo(amp, tween(42))
                shakeOffsetPx.animateTo(-amp * 0.85f, tween(48))
                shakeOffsetPx.animateTo(amp * 0.55f, tween(44))
                shakeOffsetPx.animateTo(-amp * 0.25f, tween(40))
                shakeOffsetPx.animateTo(0f, tween(40))
            }
        }
    }

    val containerColor by animateColorAsState(
        targetValue = when {
            !isAnswered -> baseSurface
            isCorrectOption -> successColor.copy(alpha = if (darkGlassStyle) 0.24f else 0.16f)
            isSelected -> errorColor.copy(alpha = if (darkGlassStyle) 0.24f else 0.16f)
            else -> baseSurface.copy(alpha = 0.50f)
        },
        animationSpec = motion.hudEnterSpec(),
        label = "opt_bg_$testTag",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !isAnswered -> baseBorder
            isCorrectOption -> successColor
            isSelected -> errorColor
            else -> baseBorder.copy(alpha = 0.35f)
        },
        animationSpec = motion.hudEnterSpec(),
        label = "opt_border_$testTag",
    )
    val badgeBg by animateColorAsState(
        targetValue = when {
            !isAnswered -> baseBadgeBg
            isCorrectOption -> successColor
            isSelected -> errorColor
            else -> baseBadgeBg.copy(alpha = 0.5f)
        },
        animationSpec = motion.hudEnterSpec(),
        label = "opt_badge_$testTag",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (isAnswered && !isCorrectOption && !isSelected) 0.48f else 1f,
        animationSpec = motion.hudEnterSpec(),
        label = "opt_alpha_$testTag",
    )
    val badgeIconScale by animateFloatAsState(
        targetValue = if (isAnswered && (isCorrectOption || isSelected)) 1.06f else 1f,
        animationSpec = motion.springBouncyPop(),
        label = "opt_badge_pop_$testTag",
    )

    Surface(
        onClick = { if (!isAnswered) onSelect() },
        enabled = !isAnswered,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (isAnswered && (isCorrectOption || isSelected)) 1.5.dp else 1.dp,
            color = borderColor,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                alpha = contentAlpha
                scaleX = feedbackScale.value
                scaleY = feedbackScale.value
                translationX = shakeOffsetPx.value
            }
            .snappyPressScale(interactionSource)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (darkGlassStyle) 11.dp else 13.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(28.dp)
                    .graphicsLayer {
                        scaleX = badgeIconScale
                        scaleY = badgeIconScale
                    }
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isAnswered && isCorrectOption -> {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color(0xFF06160E),
                            modifier = Modifier.size(17.dp),
                        )
                    }

                    isAnswered && isSelected -> {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                    }

                    else -> {
                        Text(
                            text = badgeLetter,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = baseText,
                        )
                    }
                }
            }

            Text(
                text = option.textEn,
                style = MaterialTheme.typography.bodyMedium.copy(
                    lineHeight = 20.sp,
                ),
                fontWeight = if (isAnswered && isCorrectOption) FontWeight.SemiBold else FontWeight.Normal,
                color = baseText,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

internal fun formatRelativeSeconds(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val min = totalSec / 60
    val sec = totalSec % 60
    return "$min:${sec.toString().padStart(2, '0')}"
}
