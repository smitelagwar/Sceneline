package com.example.feature.youtube

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.snappyPressScale
import com.example.core.media.PlaybackPhase
import com.example.core.media.PlayerState
import com.example.core.model.AnalyzedSentence
import com.example.core.model.SceneCue
import com.example.core.model.SubtitleMode
import com.example.core.model.YouTubeReferenceClip
import com.example.core.network.YouTubePosterCache
import com.example.feature.player.ActiveWordLookupState
import com.example.feature.player.AlignedTurkishSubtitleText
import com.example.feature.player.InteractiveEnglishSubtitleText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private enum class CueJumpFeedback {
    NONE,
    PREVIOUS,
    NEXT,
}

private val HudTopScrimBrush = Brush.verticalGradient(
    colors = listOf(Color(0xD9070B12), Color(0x66070B12), Color.Transparent),
)
private val HudBottomScrimBrush = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color(0x6E070B12), Color(0xE6070B12)),
)
private val CinemaDarkSubtitleBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
private val HighContrastSubtitleBorder = BorderStroke(1.5.dp, Color(0xFFFFD84D).copy(alpha = 0.85f))

/**
 * Unified state model for [SceneCinemaViewport] so EVERY online and offline video screen
 * (`YouTubeFeedScreen`, `PlayerScreen`, `YouTubeStudyScreen`) shares the exact same spotless
 * cinema player experience without exception.
 */
@Immutable
data class CinemaViewportState(
    val sceneKey: String,
    val title: String,
    val metadataLine: String,
    val playerState: PlayerState,
    val segmentStartMs: Long,
    val segmentEndMs: Long,
    val cues: List<SceneCue>,
    val primaryDisplayCue: SceneCue?,
    val analyzedByCueId: Map<String, AnalyzedSentence>,
    val activeLookup: ActiveWordLookupState?,
    val subtitleMode: SubtitleMode,
    val subtitleTextScale: SubtitleTextScale = SubtitleTextScale.MEDIUM,
    val subtitleBackdropStyle: SubtitleBackdropStyle = SubtitleBackdropStyle.CINEMA_DARK,
    val isMuted: Boolean = false,
    val activeQuality: String = "auto",
    val showQualityBadge: Boolean = false,
    val loopActive: Boolean = false,
    val autoAdvanceActive: Boolean = false,
    val upNextCountdown: UpNextCountdownState? = null,
    val hasActiveUpNextCountdown: Boolean = upNextCountdown != null,
    val hasOpenOverlay: Boolean = false,
    val hasPreviousCue: Boolean = false,
    val hasNextCue: Boolean = false,
    val activeCueOrdinal: Int = 0,
    val totalCueCount: Int = cues.size,
    val sceneCounterLabel: String? = null,
    val hasPreviousScene: Boolean = false,
    val hasNextScene: Boolean = false,
    val showRandomSceneButton: Boolean = false,
    val sceneTransitionNonce: Int = 0,
    val sceneTransitionDirection: Int = 0,
    val posterVideoId: String? = null,
    val viewportTestTag: String = "feed_youtube_viewport",
    val highlightedPhrase: String? = null,
) {
    val segmentDurationMs: Long
        get() = (segmentEndMs - segmentStartMs).coerceAtLeast(1_000L)

    val relativePositionMs: Long
        get() = CueNavigationPolicy.relativeClipPositionMs(
            absolutePositionMs = playerState.positionMs,
            segmentStartMs = segmentStartMs,
            segmentEndMs = segmentEndMs,
        )
}

@Composable
fun YouTubeCinemaViewport(
    scene: YouTubeReferenceClip,
    uiState: YouTubeFeedUiState,
    isFullscreen: Boolean,
    isScreenLocked: Boolean,
    webViewSlot: @Composable () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekToPositionMs: (Long) -> Unit,
    onPreviousCue: () -> Unit,
    onNextCue: () -> Boolean,
    onReplayScene: () -> Unit,
    onPreviousScene: () -> Unit,
    onNextScene: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onToggleScreenLock: () -> Unit,
    onWordTapped: (SceneCue, Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    onRandomScene: (() -> Unit)? = null,
    hasOpenOverlay: Boolean = false,
    lockFlashNonce: Int = 0,
    onOpenQueueSheet: (() -> Unit)? = null,
    onCancelUpNext: (() -> Unit)? = null,
    onPlayUpNextNow: (() -> Unit)? = null,
    onHoldSpeedBoostChange: ((Boolean) -> Unit)? = null,
    playbackPositionMsFlow: StateFlow<Long>? = null,
    upNextCountdownFlow: StateFlow<UpNextCountdownState?>? = null,
) {
    val viewportState = CinemaViewportState(
        sceneKey = scene.referenceId,
        title = scene.title,
        metadataLine = "${scene.cefrEstimate} · ${scene.accent}",
        playerState = uiState.playerState,
        segmentStartMs = uiState.segmentStartMs,
        segmentEndMs = uiState.segmentEndMs,
        cues = scene.licensedCues,
        primaryDisplayCue = uiState.primaryDisplayCue,
        analyzedByCueId = uiState.analyzedByCueId,
        activeLookup = uiState.activeLookup,
        subtitleMode = uiState.subtitleMode,
        subtitleTextScale = uiState.subtitleTextScale,
        subtitleBackdropStyle = uiState.subtitleBackdropStyle,
        isMuted = uiState.isMuted,
        activeQuality = uiState.activeQuality,
        showQualityBadge = true,
        loopActive = uiState.loopSegment,
        autoAdvanceActive = uiState.autoAdvance,
        upNextCountdown = uiState.upNextCountdown,
        hasActiveUpNextCountdown = uiState.hasActiveUpNextCountdown,
        hasOpenOverlay = hasOpenOverlay || uiState.activeLookup != null,
        hasPreviousCue = uiState.hasPreviousCue,
        hasNextCue = uiState.hasNextCue,
        activeCueOrdinal = uiState.activeCueOrdinal,
        totalCueCount = uiState.totalCueCount,
        sceneCounterLabel = "${uiState.activeIndex + 1} / ${uiState.filteredSceneCount}",
        hasPreviousScene = uiState.hasPrevious,
        hasNextScene = uiState.hasNext,
        showRandomSceneButton = uiState.canRandom && onRandomScene != null,
        sceneTransitionNonce = uiState.sceneTransitionNonce,
        sceneTransitionDirection = uiState.sceneTransitionDirection,
        posterVideoId = scene.videoId,
        viewportTestTag = "feed_youtube_viewport",
    )
    SceneCinemaViewport(
        state = viewportState,
        isFullscreen = isFullscreen,
        isScreenLocked = isScreenLocked,
        videoSurfaceSlot = webViewSlot,
        onTogglePlayPause = onTogglePlayPause,
        onSeekToPositionMs = onSeekToPositionMs,
        onPreviousCue = onPreviousCue,
        onNextCue = onNextCue,
        onReplayScene = onReplayScene,
        onToggleMute = onToggleMute,
        onOpenSubtitlesSheet = onOpenSubtitlesSheet,
        onOpenSettingsSheet = onOpenSettingsSheet,
        onToggleScreenLock = onToggleScreenLock,
        onWordTapped = onWordTapped,
        onToggleFullscreen = onToggleFullscreen,
        modifier = modifier,
        onPreviousScene = onPreviousScene,
        onNextScene = onNextScene,
        onRandomScene = onRandomScene,
        lockFlashNonce = lockFlashNonce,
        onOpenQueueSheet = onOpenQueueSheet,
        onCancelUpNext = onCancelUpNext,
        onPlayUpNextNow = onPlayUpNextNow,
        onHoldSpeedBoostChange = onHoldSpeedBoostChange,
        playbackPositionMsFlow = playbackPositionMsFlow,
        upNextCountdownFlow = upNextCountdownFlow,
    )
}

/**
 * Unified Netflix / Prime Video-grade cinema video player HUD rendered directly over ANY
 * video surface (online YouTube WebView OR offline Media3 PlayerView):
 * - Spotless launch & scene switch: zero controls shown until the user taps
 * - Keep-screen-awake + display cutout safe insets + immersive bar re-assertion
 * - Fullscreen vertical gestures: Left swipe (Brightness) & Right swipe (Media Volume)
 * - Press-and-hold temporary 1.5x speed boost with instant restore on release
 * - 3-second cancelable "Up Next" countdown card with Cancel & Play Now actions
 * - Live scrub preview showing relative timecode + spoken English sentence
 * - Permanently anchored translucent bottom progress bar + sentence cue timestamps
 * - Natural in-video synchronized EN+TR cinema subtitles with live size/style & tap-to-lookup
 */
@Composable
fun SceneCinemaViewport(
    state: CinemaViewportState,
    isFullscreen: Boolean,
    isScreenLocked: Boolean,
    videoSurfaceSlot: @Composable () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekToPositionMs: (Long) -> Unit,
    onPreviousCue: () -> Unit,
    onNextCue: () -> Boolean,
    onReplayScene: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onToggleScreenLock: () -> Unit,
    onWordTapped: (SceneCue, Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    onPreviousScene: (() -> Unit)? = null,
    onNextScene: (() -> Unit)? = null,
    onRandomScene: (() -> Unit)? = null,
    lockFlashNonce: Int = 0,
    onOpenQueueSheet: (() -> Unit)? = null,
    onCancelUpNext: (() -> Unit)? = null,
    onPlayUpNextNow: (() -> Unit)? = null,
    onHoldSpeedBoostChange: ((Boolean) -> Unit)? = null,
    playbackPositionMsFlow: StateFlow<Long>? = null,
    upNextCountdownFlow: StateFlow<UpNextCountdownState?>? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val playerState = state.playerState
    val isPlaying = playerState.phase == PlaybackPhase.PLAYING
    val isBufferingOrLoading = playerState.phase == PlaybackPhase.LOADING ||
        playerState.phase == PlaybackPhase.BUFFERING
    val isEnded = playerState.phase == PlaybackPhase.ENDED
    val hasActiveUpNext = state.hasActiveUpNextCountdown

    // Keep the screen awake automatically while watching or in fullscreen cinema mode
    KeepScreenOnEffect(keepAwake = isFullscreen || isPlaying)

    // Debounce spinner by 220ms so instant pre-buffered scene swaps NEVER flash a loading circle
    var showBufferingSpinner by remember { mutableStateOf(false) }
    LaunchedEffect(isBufferingOrLoading) {
        if (isBufferingOrLoading) {
            delay(220L)
            showBufferingSpinner = true
        } else {
            showBufferingSpinner = false
        }
    }

    // Start 100% spotless: zero pause/settings overlay until the user explicitly taps the video.
    var showControls by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var showUnlockPill by remember { mutableStateOf(false) }
    var cueFeedback by remember { mutableStateOf(CueJumpFeedback.NONE) }
    var cueFeedbackTick by remember { mutableIntStateOf(0) }
    var holdSpeedBoostActive by remember { mutableStateOf(false) }
    var gestureOverlay by remember { mutableStateOf(FullscreenGestureOverlayState()) }
    var gestureOverlayTick by remember { mutableIntStateOf(0) }

    var isScrubbing by remember(state.sceneKey) { mutableStateOf(false) }
    var scrubProgress by remember(state.sceneKey) { mutableFloatStateOf(0f) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestIsMuted by rememberUpdatedState(state.isMuted)
    val latestIsScrubbing by rememberUpdatedState(isScrubbing)
    val latestOnHoldSpeedBoost by rememberUpdatedState(onHoldSpeedBoostChange)
    val latestOnToggleMute by rememberUpdatedState(onToggleMute)

    // Flash unlock hint pill if Back button was intercepted while screen-locked in fullscreen
    LaunchedEffect(lockFlashNonce) {
        if (lockFlashNonce > 0 && isScreenLocked) {
            showUnlockPill = true
        }
    }

    // Auto-hide HUD cleanly after 3.2s during playback, paused while user scrubs or inspects a sheet.
    LaunchedEffect(showControls, isPlaying, interactionTick, isScreenLocked, isScrubbing, state.hasOpenOverlay) {
        if (isScreenLocked) {
            showControls = false
            return@LaunchedEffect
        }
        if (showControls && isPlaying && !isScrubbing && !state.hasOpenOverlay) {
            delay(3_200L)
            showControls = false
        }
    }

    // Auto-hide unlock hint pill when screen is locked.
    LaunchedEffect(showUnlockPill, isScreenLocked) {
        if (isScreenLocked && showUnlockPill) {
            delay(2_600L)
            showUnlockPill = false
        }
    }

    // Auto-dismiss double-tap sentence jump feedback toast.
    LaunchedEffect(cueFeedbackTick) {
        if (cueFeedback != CueJumpFeedback.NONE) {
            delay(850L)
            cueFeedback = CueJumpFeedback.NONE
        }
    }

    // Auto-dismiss fullscreen brightness/volume vertical gesture pill after finger lifts.
    LaunchedEffect(gestureOverlayTick) {
        if (gestureOverlay.mode != FullscreenVerticalGestureMode.NONE) {
            delay(750L)
            gestureOverlay = FullscreenGestureOverlayState()
        }
    }

    // Guarantee a completely spotless video frame on every Next / Previous / Random / Clip switch.
    LaunchedEffect(state.sceneKey) {
        showControls = false
        if (holdSpeedBoostActive) {
            holdSpeedBoostActive = false
            latestOnHoldSpeedBoost?.invoke(false)
        }
    }

    // Ensure temporary 1.5x hold boost always restores cleanly if viewport leaves composition.
    DisposableEffect(Unit) {
        onDispose {
            if (holdSpeedBoostActive) {
                holdSpeedBoostActive = false
                latestOnHoldSpeedBoost?.invoke(false)
            }
        }
    }

    val segmentStartMs = state.segmentStartMs
    val segmentDurationMs = state.segmentDurationMs
    val fallbackProgress = if (playbackPositionMsFlow == null) {
        (state.relativePositionMs.toFloat() / segmentDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val scrubElapsedMs = (scrubProgress * segmentDurationMs).toLong().coerceIn(0L, segmentDurationMs)

    val cueMarkerFractions = remember(state.sceneKey, state.cues, segmentStartMs, segmentDurationMs) {
        state.cues.map { cue ->
            val rel = CueNavigationPolicy.relativeCueOffsetMs(
                cueStartMs = cue.startMs,
                segmentStartMs = segmentStartMs,
                segmentEndMs = state.segmentEndMs,
            )
            (rel.toFloat() / segmentDurationMs.toFloat()).coerceIn(0f, 1f)
        }
    }

    val motion = SceneTheme.motion
    val hudVisible = showControls && !isScreenLocked

    // Brief 165ms directional light-edge shimmer on scene switches (pure overlay — never disturbs video surface)
    val transitionPulseAlpha = remember { Animatable(0f) }
    LaunchedEffect(state.sceneTransitionNonce) {
        if (state.sceneTransitionNonce > 0 && !motion.reducedMotion) {
            transitionPulseAlpha.snapTo(0.85f)
            transitionPulseAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = motion.sceneSwitchMs, easing = motion.emphasizedDecelerate),
            )
        } else {
            transitionPulseAlpha.snapTo(0f)
        }
    }

    val subtitleBottomPadding by animateDpAsState(
        targetValue = when {
            isFullscreen && hudVisible -> 108.dp
            isFullscreen && !hudVisible -> 28.dp
            !isFullscreen && hudVisible -> 76.dp
            else -> 16.dp
        },
        animationSpec = if (motion.reducedMotion) snap() else tween(
            durationMillis = motion.screenTransitionMs,
            easing = motion.emphasizedDecelerate,
        ),
        label = "in_video_subtitle_bottom_pad",
    )

    val containerModifier = if (isFullscreen) {
        modifier
            .fillMaxSize()
            .background(Color.Black)
    } else {
        modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(SceneTheme.colors.videoStageBackdrop)
    }

    val tapControlsCd = stringResource(R.string.feed_tap_controls_cd)
    val qualityBadge = if (state.showQualityBadge) {
        CueNavigationPolicy.qualityShortBadge(state.activeQuality)
    } else {
        null
    }
    val verticalEdgeGuardPx = with(density) { 36.dp.toPx() }

    Box(
        modifier = containerModifier.testTag(state.viewportTestTag),
        contentAlignment = Alignment.Center,
    ) {
        // 1) Persistent Video Surface (ZERO reload across Portrait <-> Fullscreen)
        Box(modifier = Modifier.fillMaxSize()) {
            videoSurfaceSlot()
        }

        // 1.5) Instant Cached Scene Poster Curtain: displays the real movie scene frame at t=0ms
        // while the official IFrame player initializes or buffers, dissolving seamlessly on PLAYING.
        val posterVideoId = state.posterVideoId
        if (posterVideoId != null) {
            ScenePosterCurtain(
                sceneKey = state.sceneKey,
                videoId = posterVideoId,
                phase = playerState.phase,
                reducedMotion = motion.reducedMotion,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 2) Full-viewport cinema gesture layer:
        //    - Single tap: toggle HUD (or unlock hint when locked)
        //    - Double tap left/right thirds: Previous/Next sentence; center: Play/Pause/Replay
        //    - Press & hold while playing: temporary 1.5x speed boost (restores on release)
        //    - Fullscreen vertical swipe (with 36dp system edge guard): Left = Brightness, Right = Volume
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = tapControlsCd }
                .pointerInput(isScreenLocked, state.hasNextCue, isEnded) {
                    detectTapGestures(
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                if (holdSpeedBoostActive) {
                                    holdSpeedBoostActive = false
                                    latestOnHoldSpeedBoost?.invoke(false)
                                }
                            }
                        },
                        onLongPress = {
                            if (!isScreenLocked && latestIsPlaying && !latestIsScrubbing && latestOnHoldSpeedBoost != null) {
                                holdSpeedBoostActive = true
                                latestOnHoldSpeedBoost?.invoke(true)
                            }
                        },
                        onTap = {
                            if (isScreenLocked) {
                                showUnlockPill = !showUnlockPill
                            } else {
                                showControls = !showControls
                                interactionTick += 1
                            }
                        },
                        onDoubleTap = { offset ->
                            if (isScreenLocked) {
                                showUnlockPill = true
                                return@detectTapGestures
                            }
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            when {
                                offset.x < width * 0.35f -> {
                                    onPreviousCue()
                                    cueFeedback = CueJumpFeedback.PREVIOUS
                                    cueFeedbackTick += 1
                                    interactionTick += 1
                                }
                                offset.x > width * 0.65f -> {
                                    if (onNextCue()) {
                                        cueFeedback = CueJumpFeedback.NEXT
                                        cueFeedbackTick += 1
                                        interactionTick += 1
                                    }
                                }
                                else -> {
                                    if (isEnded) onReplayScene() else onTogglePlayPause()
                                    interactionTick += 1
                                }
                            }
                        },
                    )
                }
                .then(
                    if (isFullscreen && !isScreenLocked) {
                        Modifier.pointerInput(context, verticalEdgeGuardPx) {
                            var activeMode = FullscreenVerticalGestureMode.NONE
                            var currentLevel = 0.5f
                            detectVerticalDragGestures(
                                onDragStart = { startOffset ->
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    // Never fight Android's top notification shade or bottom gesture bar
                                    if (startOffset.y < verticalEdgeGuardPx || startOffset.y > h - verticalEdgeGuardPx) {
                                        activeMode = FullscreenVerticalGestureMode.NONE
                                        return@detectVerticalDragGestures
                                    }
                                    val isLeftHalf = startOffset.x < size.width * 0.5f
                                    if (isLeftHalf) {
                                        activeMode = FullscreenVerticalGestureMode.BRIGHTNESS
                                        currentLevel = readNormalizedWindowBrightness(context)
                                    } else {
                                        activeMode = FullscreenVerticalGestureMode.VOLUME
                                        currentLevel = readNormalizedMediaVolume(context)
                                    }
                                    gestureOverlay = FullscreenGestureOverlayState(
                                        mode = activeMode,
                                        level = currentLevel,
                                    )
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (activeMode == FullscreenVerticalGestureMode.NONE) return@detectVerticalDragGestures
                                    change.consume()
                                    val sensitivityPx = (size.height * 0.62f).coerceAtLeast(140f)
                                    val delta = -dragAmount / sensitivityPx
                                    currentLevel = (currentLevel + delta).coerceIn(
                                        if (activeMode == FullscreenVerticalGestureMode.BRIGHTNESS) 0.05f else 0f,
                                        1f,
                                    )
                                    val applied = when (activeMode) {
                                        FullscreenVerticalGestureMode.BRIGHTNESS ->
                                            applyWindowBrightness(context, currentLevel)
                                        FullscreenVerticalGestureMode.VOLUME -> {
                                            if (delta > 0f && latestIsMuted) {
                                                latestOnToggleMute()
                                            }
                                            applyMediaVolume(context, currentLevel)
                                        }
                                        FullscreenVerticalGestureMode.NONE -> currentLevel
                                    }
                                    gestureOverlay = FullscreenGestureOverlayState(
                                        mode = activeMode,
                                        level = applied,
                                    )
                                },
                                onDragEnd = {
                                    if (activeMode != FullscreenVerticalGestureMode.NONE) {
                                        gestureOverlayTick += 1
                                        activeMode = FullscreenVerticalGestureMode.NONE
                                    }
                                },
                                onDragCancel = {
                                    if (activeMode != FullscreenVerticalGestureMode.NONE) {
                                        gestureOverlayTick += 1
                                        activeMode = FullscreenVerticalGestureMode.NONE
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        )

        // 3) Subtle debounced buffering spinner or minimal clean Replay pill when HUD is hidden
        if (showBufferingSpinner && !hudVisible) {
            CircularProgressIndicator(
                modifier = Modifier.size(32.dp),
                color = Color.White.copy(alpha = 0.85f),
                strokeWidth = 2.6.dp,
            )
        } else if (isEnded && !hudVisible && !isScreenLocked && !state.loopActive && !hasActiveUpNext) {
            FrostedCircleIconButton(
                onClick = onReplayScene,
                visualSize = if (isFullscreen) 60.dp else 48.dp,
                testTag = "feed_clean_replay_button",
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay,
                    contentDescription = stringResource(R.string.feed_replay_scene_cd),
                    tint = Color.White,
                    modifier = Modifier.size(if (isFullscreen) 30.dp else 24.dp),
                )
            }
        }

        // 3.2) Temporary 1.5x hold speed boost indicator (top-center frosted pill)
        SpeedBoostOverlayPill(
            visible = holdSpeedBoostActive,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                .padding(top = if (isFullscreen) 14.dp else 10.dp),
        )

        // 3.3) Fullscreen vertical gesture feedback pill (shown on opposite side of user's finger)
        if (isFullscreen) {
            val pillAlignment = if (gestureOverlay.mode == FullscreenVerticalGestureMode.BRIGHTNESS) {
                Alignment.CenterEnd
            } else {
                Alignment.CenterStart
            }
            FullscreenGestureFeedbackPill(
                overlayState = gestureOverlay,
                modifier = Modifier
                    .align(pillAlignment)
                    .horizontalCutoutSafePadding(true)
                    .padding(horizontal = 36.dp),
            )
        }

        // 3.5) Zero-recomposition GPU directional light-edge pulse on scene switch (never transforms video surface)
        val accentColor = MaterialTheme.colorScheme.primary
        val transitionDir = state.sceneTransitionDirection
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val edgeBrush = when {
                        transitionDir > 0 -> Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Transparent, accentColor.copy(alpha = 0.26f)),
                        )
                        transitionDir < 0 -> Brush.horizontalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.26f), Color.Transparent, Color.Transparent),
                        )
                        else -> Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.16f), Color.Transparent),
                        )
                    }
                    onDrawBehind {
                        val pulseAlpha = transitionPulseAlpha.value
                        if (pulseAlpha > 0.01f) {
                            drawRect(brush = edgeBrush, alpha = pulseAlpha)
                        }
                    }
                },
        )

        // 4) Double-tap sentence jump frosted glass feedback pill
        AnimatedVisibility(
            visible = cueFeedback != CueJumpFeedback.NONE,
            enter = if (motion.reducedMotion) {
                fadeIn(snap())
            } else {
                fadeIn(tween(95)) + slideInHorizontally(tween(120, easing = motion.emphasizedDecelerate)) { fullW ->
                    if (cueFeedback == CueJumpFeedback.PREVIOUS) -fullW / 4 else fullW / 4
                }
            },
            exit = fadeOut(if (motion.reducedMotion) snap() else tween(150)),
            modifier = Modifier
                .align(
                    if (cueFeedback == CueJumpFeedback.PREVIOUS) Alignment.CenterStart else Alignment.CenterEnd,
                )
                .padding(horizontal = if (isFullscreen) 48.dp else 18.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xB8090D14),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.24f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (cueFeedback == CueJumpFeedback.PREVIOUS) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = stringResource(
                            if (cueFeedback == CueJumpFeedback.PREVIOUS) {
                                R.string.feed_prev_cue_toast
                            } else {
                                R.string.feed_next_cue_toast
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    if (cueFeedback == CueJumpFeedback.NEXT) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // 5) Natural In-Video Cinema Subtitles (single-pass GPU cue fade — avoids mounting two FlowRow trees)
        val activeCue = state.primaryDisplayCue
        val hideSubtitlesForPortraitUpNext = !isFullscreen && hasActiveUpNext
        if (state.subtitleMode != SubtitleMode.OFF && activeCue != null && !hideSubtitlesForPortraitUpNext) {
            val cueReveal = remember { Animatable(1f) }
            val risePx = with(LocalDensity.current) { 5.dp.toPx() }
            LaunchedEffect(activeCue.cueId, motion.reducedMotion) {
                if (motion.reducedMotion) {
                    cueReveal.snapTo(1f)
                } else {
                    cueReveal.snapTo(0f)
                    cueReveal.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 105, easing = motion.emphasizedDecelerate),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .horizontalCutoutSafePadding(isFullscreen)
                    .padding(
                        start = if (isFullscreen) 56.dp else 12.dp,
                        end = if (isFullscreen) 56.dp else 12.dp,
                        bottom = subtitleBottomPadding,
                    )
                    .graphicsLayer {
                        val p = cueReveal.value
                        alpha = p
                        translationY = (1f - p) * risePx
                    },
            ) {
                InVideoCinemaSubtitles(
                    cue = activeCue,
                    analyzed = state.analyzedByCueId[activeCue.cueId],
                    matchedLookup = state.activeLookup?.takeIf { it.cue.cueId == activeCue.cueId },
                    subtitleMode = state.subtitleMode,
                    subtitleTextScale = state.subtitleTextScale,
                    subtitleBackdropStyle = state.subtitleBackdropStyle,
                    isFullscreen = isFullscreen,
                    highlightedPhrase = state.highlightedPhrase,
                    onWordTapped = { wordIdx ->
                        if (!isScreenLocked) {
                            interactionTick += 1
                            onWordTapped(activeCue, wordIdx)
                        }
                    },
                )
            }
        }

        // 6) Screen Lock unlock pill (only visible when locked and user taps or hits Back)
        AnimatedVisibility(
            visible = isScreenLocked && showUnlockPill,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .horizontalCutoutSafePadding(isFullscreen)
                .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                .padding(bottom = if (isFullscreen) 24.dp else 12.dp),
        ) {
            Surface(
                onClick = {
                    showUnlockPill = false
                    showControls = true
                    onToggleScreenLock()
                },
                shape = RoundedCornerShape(24.dp),
                color = Color(0xCC0D131D),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("feed_unlock_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.feed_unlock_screen_cta),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
            }
        }

        // 7) Netflix / Prime Video / Vidstack Frosted-Glass Player HUD
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(motion.hudEnterSpec()),
            exit = fadeOut(motion.hudExitSpec()),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.24f)),
            ) {
                // TOP BAR: Left status/navigation + Right 3 Frosted Circular Action Buttons (Fullscreen, Captions, More ⋮)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .animateEnterExit(
                            enter = if (motion.reducedMotion) fadeIn(snap()) else slideInVertically(motion.hudEnterSpec()) { -it / 4 },
                            exit = if (motion.reducedMotion) fadeOut(snap()) else slideOutVertically(motion.hudExitSpec()) { -it / 5 },
                        )
                        .background(HudTopScrimBrush)
                        .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                        .horizontalCutoutSafePadding(isFullscreen)
                        .padding(
                            horizontal = if (isFullscreen) 20.dp else 10.dp,
                            vertical = if (isFullscreen) 12.dp else 8.dp,
                        ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isFullscreen) {
                            FrostedCircleIconButton(
                                onClick = {
                                    interactionTick += 1
                                    onToggleFullscreen()
                                },
                                visualSize = 42.dp,
                                testTag = "feed_fullscreen_back_button",
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.feed_fullscreen_exit_cd),
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp),
                                )
                            }

                            // Compact scene switcher in landscape Fullscreen (tapping counter opens Scene Queue!)
                            if (state.sceneCounterLabel != null && onPreviousScene != null && onNextScene != null) {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = Color(0x730B1018),
                                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                                        modifier = Modifier.padding(horizontal = 2.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = state.hasPreviousScene) {
                                                    interactionTick += 1
                                                    onPreviousScene()
                                                }
                                                .testTag("fullscreen_prev_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                                contentDescription = stringResource(R.string.feed_prev_scene_cta),
                                                tint = if (state.hasPreviousScene) Color.White else Color.White.copy(alpha = 0.30f),
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .then(
                                                    if (onOpenQueueSheet != null) {
                                                        Modifier
                                                            .clickable {
                                                                interactionTick += 1
                                                                onOpenQueueSheet()
                                                            }
                                                            .testTag("fullscreen_queue_button")
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                .padding(horizontal = 8.dp),
                                        ) {
                                            Text(
                                                text = state.sceneCounterLabel,
                                                style = TimecodeTextStyle.copy(fontSize = 12.sp),
                                                color = Color.White.copy(alpha = 0.94f),
                                            )
                                        }
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = state.hasNextScene) {
                                                    interactionTick += 1
                                                    onNextScene()
                                                }
                                                .testTag("fullscreen_next_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = stringResource(R.string.feed_next_scene_cta),
                                                tint = if (state.hasNextScene) Color.White else Color.White.copy(alpha = 0.30f),
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.showRandomSceneButton && onRandomScene != null) {
                                FrostedCircleIconButton(
                                    onClick = {
                                        interactionTick += 1
                                        onRandomScene()
                                    },
                                    visualSize = 40.dp,
                                    testTag = "fullscreen_random_button",
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = stringResource(R.string.feed_random_scene_cd),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            FrostedCircleIconButton(
                                onClick = {
                                    showControls = false
                                    showUnlockPill = true
                                    onToggleScreenLock()
                                },
                                visualSize = 40.dp,
                                testTag = "feed_lock_button",
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = stringResource(R.string.feed_lock_screen_cd),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            // Portrait top-left minimal status pills: optional Scene index + optional HD badge + muted quick-unmute
                            if (state.sceneCounterLabel != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0x78090D14),
                                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.16f)),
                                ) {
                                    Text(
                                        text = state.sceneCounterLabel,
                                        style = TimecodeTextStyle.copy(fontSize = 11.sp),
                                        color = Color.White.copy(alpha = 0.92f),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            if (qualityBadge != null) {
                                val isHd = CueNavigationPolicy.isHdQuality(state.activeQuality)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isHd) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                    } else {
                                        Color(0x78090D14)
                                    },
                                    border = BorderStroke(
                                        0.7.dp,
                                        if (isHd) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                        } else {
                                            Color.White.copy(alpha = 0.18f)
                                        },
                                    ),
                                    modifier = Modifier.testTag("feed_quality_badge"),
                                ) {
                                    Text(
                                        text = qualityBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }

                        if (state.isMuted) {
                            FrostedCircleIconButton(
                                onClick = {
                                    interactionTick += 1
                                    onToggleMute()
                                },
                                visualSize = if (isFullscreen) 40.dp else 36.dp,
                                testTag = "feed_muted_indicator",
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = stringResource(R.string.feed_settings_audio_muted),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // TOP-RIGHT 3 FROSTED-GLASS CIRCULAR BUTTONS (Exact Vidstack / Netflix Silhouette):
                        // 1) Fullscreen / Exit Fullscreen
                        val topCircleSize = if (isFullscreen) 44.dp else 38.dp
                        val topIconSize = if (isFullscreen) 22.dp else 19.dp

                        FrostedCircleIconButton(
                            onClick = {
                                interactionTick += 1
                                onToggleFullscreen()
                            },
                            visualSize = topCircleSize,
                            testTag = "feed_fullscreen_button",
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = stringResource(
                                    if (isFullscreen) R.string.feed_fullscreen_exit_cd else R.string.feed_fullscreen_enter_cd,
                                ),
                                tint = Color.White,
                                modifier = Modifier.size(topIconSize),
                            )
                        }

                        // 2) Subtitles / Captions Options Menu
                        FrostedCircleIconButton(
                            onClick = {
                                interactionTick += 1
                                onOpenSubtitlesSheet()
                            },
                            visualSize = topCircleSize,
                            highlighted = state.subtitleMode != SubtitleMode.OFF,
                            testTag = "feed_captions_menu_button",
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Subtitles,
                                contentDescription = stringResource(R.string.feed_captions_menu_cd),
                                tint = Color.White,
                                modifier = Modifier.size(topIconSize),
                            )
                        }

                        // 3) More Settings (HD Quality, Speed, Mute, Loop, Auto-Next, Screen Lock)
                        FrostedCircleIconButton(
                            onClick = {
                                interactionTick += 1
                                onOpenSettingsSheet()
                            },
                            visualSize = topCircleSize,
                            testTag = "feed_more_settings_button",
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.feed_more_settings_cd),
                                tint = Color.White,
                                modifier = Modifier.size(topIconSize),
                            )
                        }
                    }
                }

                // CENTER 3 FROSTED-GLASS CIRCULAR TRANSPORT CONTROLS:
                // [Previous Sentence]   [Play / Pause / Replay]   [Next Sentence]
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .animateEnterExit(
                            enter = if (motion.reducedMotion) {
                                fadeIn(snap())
                            } else {
                                scaleIn(initialScale = 0.93f, animationSpec = motion.hudEnterSpec())
                            },
                            exit = if (motion.reducedMotion) {
                                fadeOut(snap())
                            } else {
                                scaleOut(targetScale = 0.96f, animationSpec = motion.hudExitSpec())
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isFullscreen) 32.dp else 20.dp),
                ) {
                    val sideCircleSize = if (isFullscreen) 58.dp else 46.dp
                    val centerCircleSize = if (isFullscreen) 74.dp else 60.dp

                    // Previous Sentence (Önceki Replik)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        FrostedCircleIconButton(
                            onClick = {
                                interactionTick += 1
                                onPreviousCue()
                            },
                            enabled = state.hasPreviousCue,
                            visualSize = sideCircleSize,
                            testTag = "feed_prev_cue_button",
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.feed_prev_cue_cd),
                                tint = if (state.hasPreviousCue) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(if (isFullscreen) 30.dp else 24.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.feed_prev_scene_cta),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (isFullscreen) 11.sp else 9.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = Color.White.copy(alpha = if (state.hasPreviousCue) 0.85f else 0.35f),
                            maxLines = 1,
                        )
                    }

                    // Primary Center Play / Pause / Replay Button
                    val playInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            interactionTick += 1
                            if (isEnded) onReplayScene() else onTogglePlayPause()
                        },
                        interactionSource = playInteraction,
                        shape = CircleShape,
                        color = Color(0xA6090D14),
                        border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.30f)),
                        modifier = Modifier
                            .size(centerCircleSize)
                            .snappyPressScale(playInteraction, pressedScale = 0.90f)
                            .testTag("feed_play_pause_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isBufferingOrLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(if (isFullscreen) 30.dp else 26.dp),
                                    color = Color.White,
                                    strokeWidth = 2.6.dp,
                                )
                            } else {
                                val icon = when {
                                    isEnded -> Icons.Rounded.Replay
                                    isPlaying -> Icons.Rounded.Pause
                                    else -> Icons.Rounded.PlayArrow
                                }
                                val cd = when {
                                    isEnded -> stringResource(R.string.feed_replay_scene_cd)
                                    isPlaying -> stringResource(R.string.feed_pause_cd)
                                    else -> stringResource(R.string.feed_play_cd)
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = cd,
                                    tint = Color.White,
                                    modifier = Modifier.size(if (isFullscreen) 40.dp else 34.dp),
                                )
                            }
                        }
                    }

                    // Next Sentence (Sonraki Replik)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        FrostedCircleIconButton(
                            onClick = {
                                interactionTick += 1
                                onNextCue()
                            },
                            enabled = state.hasNextCue,
                            visualSize = sideCircleSize,
                            testTag = "feed_next_cue_button",
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.feed_next_cue_cd),
                                tint = if (state.hasNextCue) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(if (isFullscreen) 30.dp else 24.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.feed_next_cue_short),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (isFullscreen) 11.sp else 9.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = Color.White.copy(alpha = if (state.hasNextCue) 0.85f else 0.35f),
                            maxLines = 1,
                        )
                    }
                }

                // BOTTOM BAR (HUD): Title + Metadata (Left), Standalone Relative Clip Timecode (Right),
                // positioned cleanly right above the permanently anchored bottom progress strip.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .animateEnterExit(
                            enter = if (motion.reducedMotion) fadeIn(snap()) else slideInVertically(motion.hudEnterSpec()) { it / 4 },
                            exit = if (motion.reducedMotion) fadeOut(snap()) else slideOutVertically(motion.hudExitSpec()) { it / 5 },
                        )
                        .background(HudBottomScrimBrush)
                        .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                        .horizontalCutoutSafePadding(isFullscreen)
                        .padding(
                            start = if (isFullscreen) 24.dp else 14.dp,
                            end = if (isFullscreen) 24.dp else 14.dp,
                            bottom = if (isFullscreen) 36.dp else 26.dp,
                            top = 18.dp,
                        ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = state.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = if (isFullscreen) 18.sp else 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val cueOrdinalPart = if (state.totalCueCount > 0) {
                                " · ${stringResource(R.string.feed_cue_counter_label, state.activeCueOrdinal, state.totalCueCount)}"
                            } else {
                                ""
                            }
                            val speedPart = if (kotlin.math.abs(playerState.playbackSpeed - 1.0f) > 0.01f) {
                                " · ${playerState.playbackSpeed}x"
                            } else {
                                ""
                            }
                            Text(
                                text = "${state.metadataLine}$cueOrdinalPart$speedPart",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (isFullscreen) 12.5.sp else 11.sp,
                                ),
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        // STRICT STANDALONE RELATIVE CLIP TIMECODE: 0:00 / 0:10
                        // Isolated leaf composable: recomposes at most 1x/second and ONLY while HUD is visible.
                        CinemaRelativeTimecodeText(
                            playbackPositionMsFlow = playbackPositionMsFlow,
                            fallbackRelativeMs = state.relativePositionMs,
                            isScrubbing = isScrubbing,
                            scrubElapsedMs = scrubElapsedMs,
                            segmentStartMs = segmentStartMs,
                            segmentEndMs = state.segmentEndMs,
                            segmentDurationMs = segmentDurationMs,
                            isFullscreen = isFullscreen,
                        )
                    }
                }
            }
        }

        // 7.5) 3-Second Cancelable "Up Next" Overlay Card (isolated leaf — zero parent recompositions)
        UpNextCountdownOverlayHost(
            upNextCountdownFlow = upNextCountdownFlow,
            fallbackCountdown = state.upNextCountdown,
            isFullscreen = isFullscreen,
            isScreenLocked = isScreenLocked,
            reducedMotion = motion.reducedMotion,
            onCancel = { onCancelUpNext?.invoke() },
            onPlayNow = { onPlayUpNextNow?.invoke() },
            modifier = Modifier
                .align(if (isFullscreen) Alignment.BottomEnd else Alignment.Center)
                .horizontalCutoutSafePadding(isFullscreen)
                .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                .padding(
                    start = 16.dp,
                    end = if (isFullscreen) 24.dp else 16.dp,
                    bottom = if (isFullscreen) {
                        if (hudVisible) 92.dp else 28.dp
                    } else {
                        12.dp
                    },
                ),
        )

        // 8) Permanently anchored ultra-subtle translucent bottom progress bar + sentence cue timestamps.
        // Stays flush along the very bottom rim during clean playback without breaking focus,
        // and elevates smoothly with live spoken-sentence preview when the user scrubs.
        if (!isScreenLocked) {
            val isAmbientBar = !hudVisible && !isScrubbing
            val scrubbedCue = remember(isScrubbing, scrubElapsedMs, state.cues, segmentStartMs) {
                if (isScrubbing) {
                    CueNavigationPolicy.cueAtPosition(state.cues, segmentStartMs + scrubElapsedMs)
                } else {
                    null
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .horizontalCutoutSafePadding(isFullscreen)
                    .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                    .padding(
                        start = if (isFullscreen) 20.dp else if (hudVisible) 14.dp else 4.dp,
                        end = if (isFullscreen) 20.dp else if (hudVisible) 14.dp else 4.dp,
                        bottom = if (isFullscreen) 6.dp else if (hudVisible) 2.dp else 0.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (isScrubbing) {
                    LiveScrubPreviewPill(
                        relativeElapsedMs = scrubElapsedMs,
                        segmentDurationMs = segmentDurationMs,
                        previewTextEn = scrubbedCue?.textEn,
                        isFullscreen = isFullscreen,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }

                CinemaScrubberBar(
                    sceneKey = state.sceneKey,
                    playbackPositionMsFlow = playbackPositionMsFlow,
                    segmentStartMs = segmentStartMs,
                    segmentEndMs = state.segmentEndMs,
                    segmentDurationMs = segmentDurationMs,
                    fallbackProgress = fallbackProgress,
                    scrubProgress = scrubProgress,
                    isPlaying = isPlaying,
                    isScrubbing = isScrubbing,
                    ambientMode = isAmbientBar,
                    cueMarkerFractions = cueMarkerFractions,
                    onScrubChange = { fraction ->
                        isScrubbing = true
                        scrubProgress = fraction
                        interactionTick += 1
                    },
                    onScrubCommit = { fraction ->
                        val targetMs = segmentStartMs + (fraction * segmentDurationMs).toLong()
                        isScrubbing = false
                        interactionTick += 1
                        onSeekToPositionMs(targetMs)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feed_timeline_slider"),
                )
            }
        }
    }
}

/**
 * Renders the cached HD scene poster immediately while the official YouTube IFrame player is
 * initializing or loading a cold video, then fades out smoothly once [PlaybackPhase.PLAYING] starts.
 * Never sits on top of live playback and never touches the WebView Surface layer.
 */
@Composable
private fun ScenePosterCurtain(
    sceneKey: String,
    videoId: String,
    phase: PlaybackPhase,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    var hasEverPlayedThisScene by remember(sceneKey) { mutableStateOf(phase == PlaybackPhase.PLAYING) }
    if (phase == PlaybackPhase.PLAYING) {
        hasEverPlayedThisScene = true
    }

    var posterBitmap by remember(videoId) { mutableStateOf<ImageBitmap?>(YouTubePosterCache.getCached(videoId)) }
    LaunchedEffect(videoId) {
        if (posterBitmap == null) {
            posterBitmap = YouTubePosterCache.getOrFetch(videoId)
        }
    }

    val shouldShowPoster = posterBitmap != null && !hasEverPlayedThisScene &&
        (phase == PlaybackPhase.IDLE || phase == PlaybackPhase.LOADING || phase == PlaybackPhase.BUFFERING || phase == PlaybackPhase.READY)

    val curtainAlpha = remember(sceneKey) { Animatable(if (shouldShowPoster) 1f else 0f) }
    LaunchedEffect(shouldShowPoster, reducedMotion) {
        val target = if (shouldShowPoster) 1f else 0f
        if (reducedMotion) {
            curtainAlpha.snapTo(target)
        } else {
            curtainAlpha.animateTo(target, animationSpec = tween(durationMillis = 140))
        }
    }
    val isCurtainVisible by remember(curtainAlpha) {
        derivedStateOf { curtainAlpha.value > 0.01f }
    }

    val bitmap = posterBitmap
    if (bitmap != null && isCurtainVisible) {
        Box(
            modifier = modifier.graphicsLayer { alpha = curtainAlpha.value },
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Subtle dark cinema scrim so subtitles & loading indicator stay crisp on bright posters
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.24f)),
            )
        }
    }
}

/**
 * Leaf timecode text that formats relative clip seconds (`0:00 / 0:11`).
 * Maps the 10 Hz playback clock to formatted strings with [distinctUntilChanged] so it recomposes
 * at most once per second, and ONLY while the HUD overlay is visible.
 */
@Composable
private fun CinemaRelativeTimecodeText(
    playbackPositionMsFlow: StateFlow<Long>?,
    fallbackRelativeMs: Long,
    isScrubbing: Boolean,
    scrubElapsedMs: Long,
    segmentStartMs: Long,
    segmentEndMs: Long,
    segmentDurationMs: Long,
    isFullscreen: Boolean,
) {
    val formattedDuration = remember(segmentDurationMs) {
        CueNavigationPolicy.formatRelativeClipTime(segmentDurationMs)
    }
    val liveFormattedElapsed = if (playbackPositionMsFlow != null && !isScrubbing) {
        val elapsedFlow = remember(playbackPositionMsFlow, segmentStartMs, segmentEndMs) {
            playbackPositionMsFlow
                .map { absMs ->
                    val rel = CueNavigationPolicy.relativeClipPositionMs(
                        absolutePositionMs = absMs,
                        segmentStartMs = segmentStartMs,
                        segmentEndMs = segmentEndMs,
                    )
                    CueNavigationPolicy.formatRelativeClipTime(rel)
                }
                .distinctUntilChanged()
        }
        val collected by elapsedFlow.collectAsStateWithLifecycle(
            initialValue = CueNavigationPolicy.formatRelativeClipTime(
                CueNavigationPolicy.relativeClipPositionMs(
                    absolutePositionMs = playbackPositionMsFlow.value,
                    segmentStartMs = segmentStartMs,
                    segmentEndMs = segmentEndMs,
                ),
            ),
        )
        collected
    } else if (isScrubbing) {
        CueNavigationPolicy.formatRelativeClipTime(scrubElapsedMs)
    } else {
        CueNavigationPolicy.formatRelativeClipTime(fallbackRelativeMs)
    }

    Text(
        text = "$liveFormattedElapsed / $formattedDuration",
        style = TimecodeTextStyle.copy(
            fontSize = if (isFullscreen) 13.sp else 11.5.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = Color.White.copy(alpha = 0.90f),
        modifier = Modifier.testTag("feed_relative_timecode"),
    )
}

/**
 * Isolated leaf host for the 3-second "Up Next" countdown card. Collecting [upNextCountdownFlow]
 * here guarantees zero parent viewport recompositions while the countdown ticks down.
 */
@Composable
private fun UpNextCountdownOverlayHost(
    upNextCountdownFlow: StateFlow<UpNextCountdownState?>?,
    fallbackCountdown: UpNextCountdownState?,
    isFullscreen: Boolean,
    isScreenLocked: Boolean,
    reducedMotion: Boolean,
    onCancel: () -> Unit,
    onPlayNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    val countdown = if (upNextCountdownFlow != null) {
        val collected by upNextCountdownFlow.collectAsStateWithLifecycle()
        collected
    } else {
        fallbackCountdown
    }

    AnimatedVisibility(
        visible = countdown != null,
        enter = if (reducedMotion) {
            fadeIn(snap())
        } else {
            fadeIn(tween(150)) + slideInVertically(tween(180, easing = motion.emphasizedDecelerate)) { it / 4 }
        },
        exit = if (reducedMotion) {
            fadeOut(snap())
        } else {
            fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 5 }
        },
        modifier = modifier,
    ) {
        if (countdown != null) {
            UpNextCountdownCard(
                countdown = countdown,
                isFullscreen = isFullscreen,
                isScreenLocked = isScreenLocked,
                onCancel = onCancel,
                onPlayNow = onPlayNow,
            )
        }
    }
}

/**
 * Ultra-slim translucent interactive timeline scrubber drawn via Canvas with sentence cue start
 * timestamp markers. Collects [playbackPositionMsFlow] directly inside a [LaunchedEffect] and reads
 * [smoothProgress] strictly in the GPU DrawScope — resulting in **ZERO Compose recompositions**
 * during active 60/120fps video playback.
 */
@Composable
private fun CinemaScrubberBar(
    sceneKey: String,
    playbackPositionMsFlow: StateFlow<Long>?,
    segmentStartMs: Long,
    segmentEndMs: Long,
    segmentDurationMs: Long,
    fallbackProgress: Float,
    scrubProgress: Float,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    ambientMode: Boolean,
    cueMarkerFractions: List<Float>,
    onScrubChange: (Float) -> Unit,
    onScrubCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeAccent = MaterialTheme.colorScheme.primary
    val motion = SceneTheme.motion
    val initialFraction = remember(sceneKey, playbackPositionMsFlow, segmentStartMs, segmentEndMs, segmentDurationMs) {
        if (playbackPositionMsFlow != null) {
            val rel = CueNavigationPolicy.relativeClipPositionMs(
                absolutePositionMs = playbackPositionMsFlow.value,
                segmentStartMs = segmentStartMs,
                segmentEndMs = segmentEndMs,
            )
            (rel.toFloat() / segmentDurationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            fallbackProgress.coerceIn(0f, 1f)
        }
    }
    var latestDragFraction by remember(sceneKey) { mutableFloatStateOf(initialFraction) }
    val smoothProgress = remember(sceneKey) { Animatable(initialFraction) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestIsScrubbing by rememberUpdatedState(isScrubbing)
    val latestReducedMotion by rememberUpdatedState(motion.reducedMotion)

    // Path A: Stream playback clock directly into GPU Animatable with ZERO recompositions
    if (playbackPositionMsFlow != null) {
        LaunchedEffect(sceneKey, playbackPositionMsFlow, segmentStartMs, segmentEndMs, segmentDurationMs) {
            playbackPositionMsFlow.collect { absPosMs ->
                if (latestIsScrubbing) return@collect
                val relMs = CueNavigationPolicy.relativeClipPositionMs(
                    absolutePositionMs = absPosMs,
                    segmentStartMs = segmentStartMs,
                    segmentEndMs = segmentEndMs,
                )
                val target = (relMs.toFloat() / segmentDurationMs.toFloat()).coerceIn(0f, 1f)
                val delta = target - smoothProgress.value
                val shouldSmooth = !latestReducedMotion && latestIsPlaying && delta in 0.0005f..0.15f
                if (shouldSmooth) {
                    smoothProgress.animateTo(
                        targetValue = target,
                        animationSpec = tween(durationMillis = 105, easing = LinearEasing),
                    )
                } else {
                    smoothProgress.snapTo(target)
                }
            }
        }
        LaunchedEffect(isScrubbing, scrubProgress) {
            if (isScrubbing) {
                smoothProgress.snapTo(scrubProgress.coerceIn(0f, 1f))
            }
        }
    } else {
        // Path B: Fallback for callers not supplying a split position flow
        val target = (if (isScrubbing) scrubProgress else fallbackProgress).coerceIn(0f, 1f)
        LaunchedEffect(sceneKey, target, isScrubbing, isPlaying, motion.reducedMotion) {
            val delta = target - smoothProgress.value
            val shouldSmooth = !motion.reducedMotion && !isScrubbing && isPlaying && delta in 0.0005f..0.15f
            if (shouldSmooth) {
                smoothProgress.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 105, easing = LinearEasing),
                )
            } else {
                smoothProgress.snapTo(target)
            }
        }
    }

    // Smooth GPU morph between flush ambient rim (1f) and elevated active HUD/scrubbing bar (0f)
    val ambientFactor by animateFloatAsState(
        targetValue = if (ambientMode) 1f else 0f,
        animationSpec = motion.snappySpring(),
        label = "scrubber_ambient_factor",
    )
    val scrubBoost by animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec = motion.snappySpring(),
        label = "scrubber_scrub_boost",
    )

    Box(
        modifier = modifier
            .height(24.dp)
            .pointerInput(sceneKey) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val fraction = (offset.x / width).coerceIn(0f, 1f)
                    onScrubCommit(fraction)
                }
            }
            .pointerInput(sceneKey) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        latestDragFraction = (offset.x / width).coerceIn(0f, 1f)
                        onScrubChange(latestDragFraction)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        latestDragFraction = (change.position.x / width).coerceIn(0f, 1f)
                        onScrubChange(latestDragFraction)
                    },
                    onDragEnd = {
                        onScrubCommit(latestDragFraction)
                    },
                    onDragCancel = {
                        onScrubCommit(latestDragFraction)
                    },
                )
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
        ) {
            val af = ambientFactor.coerceIn(0f, 1f)
            val sb = scrubBoost.coerceIn(0f, 1f)
            val hudY = size.height / 2f
            val ambientY = size.height - 4.dp.toPx()
            val trackY = hudY + (ambientY - hudY) * af

            val baseTrackDp = 3.2f - (0.7f * af) + (1.8f * sb)
            val trackHeight = baseTrackDp.dp.toPx()
            val radius = trackHeight / 2f
            val clampedProgress = smoothProgress.value.coerceIn(0f, 1f)
            val fillWidth = (size.width * clampedProgress).coerceIn(0f, size.width)

            // 1) Translucent inactive background track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f - (0.12f * af)),
                topLeft = Offset(0f, trackY - radius),
                size = Size(size.width, trackHeight),
                cornerRadius = CornerRadius(radius, radius),
            )

            // 2) Active progress fill (subtle translucent in ambient mode, crisp white/accent when active)
            if (fillWidth > 0f) {
                val fillColor = if (isScrubbing) {
                    activeAccent
                } else {
                    Color.White.copy(alpha = 0.94f - (0.32f * af))
                }
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(0f, trackY - radius),
                    size = Size(fillWidth, trackHeight),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }

            // 3) Subtle translucent sentence cue timestamp ticks along the timeline
            val markerWidth = (2.2f - 0.4f * af).dp.toPx()
            val markerHalfHeight = (radius + 1.5.dp.toPx()) * (1f - af) + (2.6.dp.toPx() * af)
            cueMarkerFractions.forEach { frac ->
                if (frac > 0.015f && frac < 0.985f) {
                    val mx = size.width * frac
                    val isPassed = frac <= clampedProgress
                    val tickColor = if (isPassed) {
                        Color.White.copy(alpha = 0.92f - (0.16f * af))
                    } else {
                        Color(0xFFF5C26B).copy(alpha = 0.80f - (0.18f * af))
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(mx, trackY - markerHalfHeight),
                        end = Offset(mx, trackY + markerHalfHeight),
                        strokeWidth = markerWidth,
                        cap = StrokeCap.Round,
                    )
                }
            }

            // 4) Interactive thumb knob smoothly scales in when HUD opens or user actively scrubs
            val thumbVisibility = (1f - af).coerceIn(0f, 1f)
            if (thumbVisibility > 0.03f) {
                val thumbRadius = (4.5f + 2.7f * sb).dp.toPx() * thumbVisibility
                val thumbX = fillWidth.coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius))
                if (sb > 0.03f) {
                    drawCircle(
                        color = activeAccent.copy(alpha = 0.32f * sb),
                        radius = thumbRadius + 4.dp.toPx() * sb,
                        center = Offset(thumbX, trackY),
                    )
                }
                drawCircle(
                    color = Color.White.copy(alpha = thumbVisibility),
                    radius = thumbRadius,
                    center = Offset(thumbX, trackY),
                )
            }
        }
    }
}

@Composable
private fun FrostedCircleIconButton(
    onClick: () -> Unit,
    visualSize: Dp,
    testTag: String,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = CircleShape,
            color = Color(0x8A0D131D),
            border = BorderStroke(
                width = if (highlighted) 1.2.dp else 0.8.dp,
                color = when {
                    !enabled -> Color.White.copy(alpha = 0.08f)
                    highlighted -> accent.copy(alpha = 0.85f)
                    else -> Color.White.copy(alpha = 0.22f)
                },
            ),
            modifier = Modifier
                .size(visualSize)
                .snappyPressScale(interactionSource, enabled = enabled, pressedScale = 0.90f)
                .testTag(testTag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}

@Composable
private fun InVideoCinemaSubtitles(
    cue: SceneCue,
    analyzed: AnalyzedSentence?,
    matchedLookup: ActiveWordLookupState?,
    subtitleMode: SubtitleMode,
    subtitleTextScale: SubtitleTextScale,
    subtitleBackdropStyle: SubtitleBackdropStyle,
    isFullscreen: Boolean,
    onWordTapped: (Int) -> Unit,
    modifier: Modifier = Modifier,
    highlightedPhrase: String? = null,
) {
    val selectedEnIndices = matchedLookup?.result?.selectedEnglishWordIndices.orEmpty()
    val alignedTrIndices = matchedLookup?.result?.alignedTurkishWordIndices.orEmpty()

    val scaleMultiplier = when (subtitleTextScale) {
        SubtitleTextScale.SMALL -> 0.86f
        SubtitleTextScale.MEDIUM -> 1.0f
        SubtitleTextScale.LARGE -> 1.18f
    }

    val cinemaShadow = remember(subtitleBackdropStyle) {
        Shadow(
            color = Color.Black.copy(alpha = if (subtitleBackdropStyle == SubtitleBackdropStyle.MINIMAL) 0.98f else 0.90f),
            offset = Offset(0f, 1.8f),
            blurRadius = if (subtitleBackdropStyle == SubtitleBackdropStyle.MINIMAL) 6f else 4f,
        )
    }

    val baseEnStyle = MaterialTheme.typography.bodyMedium
    val baseTrStyle = MaterialTheme.typography.bodySmall
    val enStyle = remember(isFullscreen, scaleMultiplier, cinemaShadow, baseEnStyle) {
        val baseEnSp = if (isFullscreen) 19f else 13.5f
        baseEnStyle.copy(
            fontSize = (baseEnSp * scaleMultiplier).sp,
            lineHeight = (baseEnSp * scaleMultiplier * 1.32f).sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            shadow = cinemaShadow,
        )
    }
    val trStyle = remember(isFullscreen, scaleMultiplier, cinemaShadow, baseTrStyle) {
        val baseTrSp = if (isFullscreen) 15f else 11.5f
        baseTrStyle.copy(
            fontSize = (baseTrSp * scaleMultiplier).sp,
            lineHeight = (baseTrSp * scaleMultiplier * 1.32f).sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center,
            shadow = cinemaShadow,
        )
    }

    val containerColor = when (subtitleBackdropStyle) {
        SubtitleBackdropStyle.CINEMA_DARK -> Color(0xBD090D14)
        SubtitleBackdropStyle.HIGH_CONTRAST -> Color(0xF0000000)
        SubtitleBackdropStyle.MINIMAL -> Color.Transparent
    }
    val containerBorder = when (subtitleBackdropStyle) {
        SubtitleBackdropStyle.CINEMA_DARK -> CinemaDarkSubtitleBorder
        SubtitleBackdropStyle.HIGH_CONTRAST -> HighContrastSubtitleBorder
        SubtitleBackdropStyle.MINIMAL -> null
    }
    val trTextColor = when (subtitleBackdropStyle) {
        SubtitleBackdropStyle.HIGH_CONTRAST -> Color(0xFFFFE58F)
        else -> Color(0xFFDDE7F3)
    }

    Surface(
        modifier = modifier
            .widthIn(max = if (isFullscreen) 680.dp else 420.dp)
            .testTag("in_video_subtitle_overlay"),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = containerBorder,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (isFullscreen) 16.dp else 10.dp,
                vertical = if (isFullscreen) 8.dp else 5.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            InteractiveEnglishSubtitleText(
                textEn = cue.textEn,
                analyzed = analyzed,
                selectedWordIndices = selectedEnIndices,
                style = enStyle,
                color = Color.White,
                onWordTap = onWordTapped,
                highlightedPhrase = highlightedPhrase,
            )

            if (subtitleMode == SubtitleMode.EN_TR) {
                AlignedTurkishSubtitleText(
                    textTr = cue.textTr,
                    alignedWordIndices = alignedTrIndices,
                    style = trStyle,
                    color = trTextColor,
                )
            }
        }
    }
}

