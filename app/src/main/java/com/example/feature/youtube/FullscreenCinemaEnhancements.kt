package com.example.feature.youtube

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle
import com.example.core.design.snappyPressScale
import kotlin.math.roundToInt

internal enum class FullscreenVerticalGestureMode {
    NONE,
    BRIGHTNESS,
    VOLUME,
}

internal data class FullscreenGestureOverlayState(
    val mode: FullscreenVerticalGestureMode = FullscreenVerticalGestureMode.NONE,
    val level: Float = 0.5f,
)

/**
 * Keeps the device display awake cleanly while video playback or fullscreen cinema mode is active,
 * restoring normal screen sleep immediately on pause, exit, or disposal.
 */
@Composable
fun KeepScreenOnEffect(keepAwake: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, keepAwake) {
        val previous = view.keepScreenOn
        if (keepAwake) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = previous
        }
    }
}

/**
 * Forces light-on-dark system status bar icons (clock, Wi-Fi, battery) while on dark edge-to-edge
 * cinema screens such as Kalıplar in portrait mode, restoring the previous polarity on dispose.
 */
@Composable
fun DarkStatusBarIconsEffect(enabled: Boolean) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    DisposableEffect(activity, enabled) {
        var previousLightStatusBars: Boolean? = null
        if (activity != null && enabled) {
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            previousLightStatusBars = controller.isAppearanceLightStatusBars
            controller.isAppearanceLightStatusBars = false
        }
        onDispose {
            val prev = previousLightStatusBars
            if (activity != null && prev != null) {
                val window = activity.window
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = prev
            }
        }
    }
}

/**
 * Manages native landscape orientation, edge-to-edge display cutout rendering, screen-lock aware
 * Back navigation, window brightness restoration, and immersive system-bar re-assertion after
 * modal sheets or window focus changes.
 *
 * When [lockLandscapeOrientation] is `false`, hides system bars and extends into display cutouts
 * cleanly for natural landscape rotation (phones & tablets) without overriding device sensor orientation.
 */
@Composable
fun FullscreenSystemBarsEffect(
    isFullscreen: Boolean,
    onExitFullscreen: () -> Unit,
    isScreenLocked: Boolean = false,
    reassertImmersiveTrigger: Boolean = false,
    onBackBlockedByLock: () -> Unit = {},
    lockLandscapeOrientation: Boolean = true,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    val windowInfo = LocalWindowInfo.current
    val isWindowFocused = windowInfo.isWindowFocused

    BackHandler(enabled = isFullscreen) {
        if (isScreenLocked) {
            onBackBlockedByLock()
        } else {
            onExitFullscreen()
        }
    }

    // Re-hide system bars whenever window focus returns (e.g., notification shade, Recents) or a
    // fullscreen modal sheet (Subtitles, Settings, Word Lookup, Scene Queue) closes.
    LaunchedEffect(activity, isFullscreen, isWindowFocused, reassertImmersiveTrigger) {
        if (activity != null && isFullscreen && isWindowFocused) {
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(activity, isFullscreen, lockLandscapeOrientation) {
        var previousCutoutMode: Int? = null
        if (activity != null) {
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                if (lockLandscapeOrientation) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (Build.VERSION.SDK_INT in Build.VERSION_CODES.P..Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val attrs = window.attributes
                    previousCutoutMode = attrs.layoutInDisplayCutoutMode
                    attrs.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    window.attributes = attrs
                }
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                restoreFullscreenWindowState(activity, previousCutoutMode)
            }
        }
        onDispose {
            if (activity != null && isFullscreen) {
                restoreFullscreenWindowState(activity, previousCutoutMode)
            }
        }
    }
}

private fun restoreFullscreenWindowState(
    activity: Activity,
    previousCutoutMode: Int?,
) {
    val window = activity.window
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    val attrs = window.attributes
    var attrsChanged = false
    if (attrs.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
        attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        attrsChanged = true
    }
    if (previousCutoutMode != null && Build.VERSION.SDK_INT in Build.VERSION_CODES.P..Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        attrs.layoutInDisplayCutoutMode = previousCutoutMode
        attrsChanged = true
    }
    if (attrsChanged) {
        window.attributes = attrs
    }
    controller.show(WindowInsetsCompat.Type.systemBars())
}

/**
 * Applies horizontal display cutout safe insets (punch-hole / notch) in landscape fullscreen so
 * HUD controls, scrubber ends, subtitles, and Up Next cards never clip behind camera cutouts.
 * Uses native `Modifier.windowInsetsPadding` (`Modifier.Node`) with ZERO `composed` subcomposition.
 */
@Composable
internal fun Modifier.horizontalCutoutSafePadding(enabled: Boolean): Modifier {
    if (!enabled) return this
    val cutoutInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
    return this.windowInsetsPadding(cutoutInsets)
}

internal fun Context.findActivityOrNull(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

internal fun readNormalizedWindowBrightness(context: Context): Float {
    val windowBrightness = context.findActivityOrNull()?.window?.attributes?.screenBrightness ?: -1f
    if (windowBrightness in 0f..1f) return windowBrightness
    val sysBrightness = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    }.getOrDefault(128)
    return (sysBrightness / 255f).coerceIn(0.05f, 1f)
}

internal fun applyWindowBrightness(context: Context, normalized: Float): Float {
    val clamped = normalized.coerceIn(0.05f, 1f)
    val activity = context.findActivityOrNull() ?: return clamped
    val attrs = activity.window.attributes
    attrs.screenBrightness = clamped
    activity.window.attributes = attrs
    return clamped
}

internal fun readNormalizedMediaVolume(context: Context): Float {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0.5f
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
    return current.toFloat() / max.toFloat()
}

internal fun applyMediaVolume(context: Context, normalized: Float): Float {
    val clamped = normalized.coerceIn(0f, 1f)
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return clamped
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val targetIndex = (clamped * max).roundToInt().coerceIn(0, max)
    if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) != targetIndex) {
        runCatching {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        }
    }
    return clamped
}

/**
 * Sleek Netflix / Prime-grade 3-second cancelable "Up Next" overlay card shown after a scene ends.
 * - Animated GPU circular countdown arc (`3 -> 2 -> 1`)
 * - One-tap "İptal" button cancels auto-advance so the user can study subtitles or replay
 * - One-tap "Şimdi Geç" jumps immediately to the pre-buffered next scene
 * - Compact non-intrusive badge when Screen Lock is enabled
 */
@Composable
internal fun UpNextCountdownCard(
    countdown: UpNextCountdownState,
    isFullscreen: Boolean,
    isScreenLocked: Boolean,
    onCancel: () -> Unit,
    onPlayNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val remainingSec = countdown.remainingSecondsCeil

    if (isScreenLocked) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xCC0B1018),
            border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.22f)),
            modifier = modifier.testTag("up_next_locked_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CountdownRingBadge(
                    progress = countdown.progressFraction,
                    secondsLabel = remainingSec.toString(),
                    accentColor = accent,
                    sizeDp = 26,
                )
                Text(
                    text = stringResource(R.string.feed_up_next_locked_label, remainingSec),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
        return
    }

    val cancelInteraction = remember { MutableInteractionSource() }
    val playNowInteraction = remember { MutableInteractionSource() }

    Surface(
        shape = RoundedCornerShape(if (isFullscreen) 18.dp else 14.dp),
        color = Color(0xE00B1018),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        tonalElevation = 0.dp,
        modifier = modifier
            .widthIn(max = if (isFullscreen) 336.dp else 292.dp)
            .testTag("up_next_countdown_card"),
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (isFullscreen) 16.dp else 12.dp,
                vertical = if (isFullscreen) 14.dp else 10.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 12.dp else 8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CountdownRingBadge(
                    progress = countdown.progressFraction,
                    secondsLabel = remainingSec.toString(),
                    accentColor = accent,
                    sizeDp = if (isFullscreen) 42 else 36,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.feed_up_next_label, remainingSec),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp,
                        ),
                        color = accent,
                        maxLines = 1,
                    )
                    Text(
                        text = countdown.nextSceneTitle,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = if (isFullscreen) 14.5.sp else 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = countdown.nextSceneMetadata,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.70f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onCancel,
                    interactionSource = cancelInteraction,
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .snappyPressScale(cancelInteraction, pressedScale = 0.94f)
                        .testTag("up_next_cancel_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(16.dp),
                        )
                        Box(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.feed_up_next_cancel),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }

                Surface(
                    onClick = onPlayNow,
                    interactionSource = playNowInteraction,
                    shape = RoundedCornerShape(12.dp),
                    color = accent,
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 44.dp)
                        .snappyPressScale(playNowInteraction, pressedScale = 0.94f)
                        .testTag("up_next_play_now_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.feed_up_next_play_now),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CountdownRingBadge(
    progress: Float,
    secondsLabel: String,
    accentColor: Color,
    sizeDp: Int,
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .drawWithCache {
                val strokePx = 3.dp.toPx()
                val inset = strokePx / 2f
                val topLeft = Offset(inset, inset)
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                val trackColor = Color.White.copy(alpha = 0.20f)
                onDrawBehind {
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke,
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = secondsLabel,
            style = TimecodeTextStyle.copy(
                fontSize = if (sizeDp >= 40) 15.sp else 12.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
        )
    }
}

/**
 * Frosted-glass vertical level pill for fullscreen Left-Swipe (Brightness) and Right-Swipe (Volume).
 */
@Composable
internal fun FullscreenGestureFeedbackPill(
    overlayState: FullscreenGestureOverlayState,
    modifier: Modifier = Modifier,
) {
    val visible = overlayState.mode != FullscreenVerticalGestureMode.NONE
    val motion = SceneTheme.motion
    val accent = MaterialTheme.colorScheme.primary
    val percent = (overlayState.level.coerceIn(0f, 1f) * 100f).roundToInt()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(if (motion.reducedMotion) snap() else tween(90)),
        exit = fadeOut(if (motion.reducedMotion) snap() else tween(180)),
        modifier = modifier,
    ) {
        val isBrightness = overlayState.mode == FullscreenVerticalGestureMode.BRIGHTNESS
        val icon = when {
            isBrightness -> Icons.Rounded.Brightness6
            percent == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
            else -> Icons.AutoMirrored.Rounded.VolumeUp
        }
        val tag = if (isBrightness) "fullscreen_brightness_indicator" else "fullscreen_volume_indicator"

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xCC0B1018),
            border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier.testTag(tag),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(
                        if (isBrightness) R.string.feed_gesture_brightness_label else R.string.feed_gesture_volume_label,
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                val barFillColor = if (isBrightness) Color(0xFFF5C26B) else accent
                val normalizedLevel = overlayState.level.coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(92.dp)
                        .drawWithCache {
                            val corner = CornerRadius(size.width / 2f, size.width / 2f)
                            val trackColor = Color.White.copy(alpha = 0.20f)
                            onDrawBehind {
                                drawRoundRect(
                                    color = trackColor,
                                    size = size,
                                    cornerRadius = corner,
                                )
                                val fillH = size.height * normalizedLevel
                                if (fillH > 0.5f) {
                                    drawRoundRect(
                                        color = barFillColor,
                                        topLeft = Offset(0f, size.height - fillH),
                                        size = Size(size.width, fillH),
                                        cornerRadius = corner,
                                    )
                                }
                            }
                        },
                )
                Text(
                    text = "$percent%",
                    style = TimecodeTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.92f),
                )
            }
        }
    }
}

/**
 * Compact top-center frosted pill shown while the user holds anywhere on the video for temporary 1.5x speed.
 */
@Composable
internal fun SpeedBoostOverlayPill(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = SceneTheme.motion
    AnimatedVisibility(
        visible = visible,
        enter = if (motion.reducedMotion) {
            fadeIn(snap())
        } else {
            fadeIn(tween(90)) + slideInVertically(tween(110)) { -it / 3 }
        },
        exit = if (motion.reducedMotion) {
            fadeOut(snap())
        } else {
            fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 4 }
        },
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xCC0B1018),
            border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
            modifier = Modifier.testTag("cinema_speed_boost_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FastForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.feed_speed_boost_pill),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * Live scrub preview pill rendered directly above the timeline scrubber showing relative clip
 * timecode + the exact spoken English cue at the scrubbed timestamp.
 */
@Composable
internal fun LiveScrubPreviewPill(
    relativeElapsedMs: Long,
    segmentDurationMs: Long,
    previewTextEn: String?,
    isFullscreen: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xD4090D14),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.24f)),
        modifier = modifier
            .widthIn(max = if (isFullscreen) 460.dp else 280.dp)
            .testTag("cinema_scrub_preview_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${CueNavigationPolicy.formatRelativeClipTime(relativeElapsedMs)} / ${CueNavigationPolicy.formatRelativeClipTime(segmentDurationMs)}",
                style = TimecodeTextStyle.copy(
                    fontSize = if (isFullscreen) 12.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            if (!previewTextEn.isNullOrBlank()) {
                Text(
                    text = previewTextEn,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = if (isFullscreen) 12.sp else 11.sp,
                    ),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
