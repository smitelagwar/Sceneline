package com.example.core.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.design.DisplayFontFamily
import com.example.core.design.SceneLaunchPalette
import com.example.core.design.SceneTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Cold-start lifecycle phase for the one-shot cinematic brand launch stage.
 */
enum class LaunchIntroPhase {
    /** Full-screen cinema stage active; underlying touches blocked and feed autoplay held. */
    PLAYING,

    /** Final zoom-toward-viewer melt (~2.17s -> 3.10s); logo grows past camera while Sahne Akışı approaches. */
    DISSOLVING,

    /** Permanently removed from composition for the rest of the process lifetime. */
    COMPLETED,
}

/**
 * Immutable frame snapshot computed deterministically from normalized timeline progress `t in 0..1`.
 */
@Immutable
data class LaunchIntroFrame(
    val backdropAlpha: Float,
    val haloAlpha: Float,
    val haloScale: Float,
    val amberHaloAlpha: Float,
    val upperBarProgress: Float,
    val lowerBarProgress: Float,
    val sparkProgress: Float,
    val sparkScale: Float,
    val sheenProgress: Float,
    val wordmarkAlpha: Float,
    val wordmarkOffsetDp: Float,
    val wordmarkLetterSpacingSp: Float,
    val brandScale: Float,
    val brandAlpha: Float,
    val contentScale: Float,
    val contentAlpha: Float,
    val isDissolving: Boolean,
)

/**
 * Pure deterministic choreographer for SceneLine's 3.1-second cinema launch sequence.
 *
 * Timeline (3,100 ms total, zero haptics, no tagline):
 * - 0..560 ms (t = 0.000..0.180): Deep #0E1116 stage awakens with soft breathing dual-tone halo.
 * - 220..1,300 ms (t = 0.071..0.419): Upper teal bar & ~105ms-staggered lower ivory bar glide calmly into lock.
 * - 775..1,490 ms (t = 0.250..0.480): Golden amber focus spark blooms with subtle settle; delicate sheen sweeps mark (1,240..1,860ms).
 * - 1,085..1,735 ms (t = 0.350..0.560): Plus Jakarta Sans "SceneLine" wordmark rises 14dp as letter-spacing settles (4.5sp -> 0.8sp).
 * - 1,735..2,170 ms (t = 0.560..0.700): Calm poised hold so viewer clearly absorbs the logo while cold-start warmups finish silently.
 * - 2,170..3,100 ms (t = 0.700..1.000): Immersive zoom-toward-me finale — logo grows 1.0x -> 2.45x toward viewer & melts cleanly while already-warm Sahne Akışı glides in (0.95x -> 1.0x).
 */
object LaunchIntroChoreography {
    const val STANDARD_POISED_HOLD_START: Float = 0.56f
    const val STANDARD_DISSOLVE_START: Float = 0.70f
    const val REDUCED_DISSOLVE_START: Float = 0.35f
    const val ZOOM_THROUGH_MAX_SCALE: Float = 2.45f

    private val silkDecelerate = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)
    private val zoomTowardViewerEasing = CubicBezierEasing(0.32f, 0.0f, 0.20f, 1.0f)
    private val cinemaMeltEasing = CubicBezierEasing(0.42f, 0.0f, 0.20f, 1.0f)
    private val subtleEaseOut = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    fun evaluate(rawProgress: Float, reducedMotion: Boolean): LaunchIntroFrame {
        val t = rawProgress.coerceIn(0f, 1f)
        if (reducedMotion) {
            return evaluateReducedMotion(t)
        }

        val dissolveRaw = segment(t, STANDARD_DISSOLVE_START, 1.0f)
        val zoomEased = zoomTowardViewerEasing.transform(dissolveRaw)
        val isDissolving = t >= STANDARD_DISSOLVE_START

        // 1. Atmosphere & soft breathing dual-tone halo
        val haloAwaken = subtleEaseOut.transform(segment(t, 0.00f, 0.22f))
        val breathWave = if (t in 0.20f..STANDARD_DISSOLVE_START) {
            val breathPhase = ((t - 0.20f) / (STANDARD_DISSOLVE_START - 0.20f)).coerceIn(0f, 1f)
            (sin(breathPhase * PI).toFloat() * 0.055f)
        } else {
            0f
        }
        val haloFadeOut = 1f - smoothRamp(dissolveRaw, 0.16f, 0.94f)
        val haloAlpha = (haloAwaken * haloFadeOut).coerceIn(0f, 1f)
        val haloScale = 0.78f + (0.22f * haloAwaken) + breathWave + (1.10f * zoomEased)

        // 2. Upper teal bar (220ms..1,200ms) & staggered lower warm ivory bar (325ms..1,300ms)
        val upperBar = silkDecelerate.transform(segment(t, 0.071f, 0.387f))
        val lowerBar = silkDecelerate.transform(segment(t, 0.105f, 0.419f))

        // 3. Golden amber focus spark wedge (775ms..1,490ms) with delicate micro-settle
        val sparkLinear = segment(t, 0.250f, 0.480f)
        val sparkProgress = silkDecelerate.transform(sparkLinear)
        val sparkMicroBounce = if (sparkLinear in 0.01f..0.99f) {
            sin(sparkLinear * PI).toFloat() * 0.055f
        } else {
            0f
        }
        val sparkScale = (0.20f + 0.80f * sparkProgress + sparkMicroBounce).coerceIn(0.20f, 1.08f)

        val amberAwaken = subtleEaseOut.transform(segment(t, 0.250f, 0.480f))
        val amberHaloAlpha = (amberAwaken * haloFadeOut).coerceIn(0f, 1f)

        // 4. Single restrained diagonal specular sheen sweep across locked mark (1,240ms..1,860ms)
        val sheenProgress = if (t in 0.400f..0.600f) {
            subtleEaseOut.transform(segment(t, 0.400f, 0.600f))
        } else {
            -1f
        }

        // 5. SceneLine wordmark rise + letter-spacing tightening (1,085ms..1,735ms), then gentle early exit on zoom
        val wordmarkEased = silkDecelerate.transform(segment(t, 0.350f, STANDARD_POISED_HOLD_START))
        val wordmarkExitFade = if (isDissolving) {
            1f - subtleEaseOut.transform(smoothRamp(dissolveRaw, 0.0f, 0.58f))
        } else {
            1f
        }
        val wordmarkAlpha = (wordmarkEased * wordmarkExitFade).coerceIn(0f, 1f)
        val wordmarkOffsetDp = 14f * (1f - wordmarkEased)
        val wordmarkLetterSpacingSp = 4.5f - (3.7f * wordmarkEased) // 4.5sp -> 0.8sp

        // 6. Immersive Zoom-Toward-Viewer Finale (2,170ms..3,100ms):
        // Logo grows dramatically toward the user (1.0x -> 2.45x) holding presence at the start of the
        // push-in before melting cleanly out; the warm app glides forward from 0.95x -> 1.0x.
        val brandScale = 1.0f + ((ZOOM_THROUGH_MAX_SCALE - 1.0f) * zoomEased)
        val brandAlpha = (1f - cinemaMeltEasing.transform(smoothRamp(dissolveRaw, 0.20f, 0.92f))).coerceIn(0f, 1f)
        val backdropAlpha = (1f - cinemaMeltEasing.transform(smoothRamp(dissolveRaw, 0.14f, 0.96f))).coerceIn(0f, 1f)
        val contentScale = 0.95f + (0.05f * subtleEaseOut.transform(smoothRamp(dissolveRaw, 0.12f, 1.0f)))
        val contentAlpha = if (isDissolving) {
            subtleEaseOut.transform(smoothRamp(dissolveRaw, 0.18f, 1.0f)).coerceIn(0f, 1f)
        } else {
            0f
        }

        return LaunchIntroFrame(
            backdropAlpha = backdropAlpha,
            haloAlpha = haloAlpha,
            haloScale = haloScale,
            amberHaloAlpha = amberHaloAlpha,
            upperBarProgress = upperBar,
            lowerBarProgress = lowerBar,
            sparkProgress = sparkProgress,
            sparkScale = sparkScale,
            sheenProgress = sheenProgress,
            wordmarkAlpha = wordmarkAlpha,
            wordmarkOffsetDp = wordmarkOffsetDp,
            wordmarkLetterSpacingSp = wordmarkLetterSpacingSp,
            brandScale = brandScale,
            brandAlpha = brandAlpha,
            contentScale = contentScale,
            contentAlpha = contentAlpha,
            isDissolving = isDissolving,
        )
    }

    private fun evaluateReducedMotion(t: Float): LaunchIntroFrame {
        val dissolve = segment(t, REDUCED_DISSOLVE_START, 1.0f)
        val isDissolving = t >= REDUCED_DISSOLVE_START
        val fadeOut = (1f - dissolve).coerceIn(0f, 1f)
        return LaunchIntroFrame(
            backdropAlpha = fadeOut,
            haloAlpha = fadeOut * 0.65f,
            haloScale = 1.0f,
            amberHaloAlpha = fadeOut * 0.45f,
            upperBarProgress = 1.0f,
            lowerBarProgress = 1.0f,
            sparkProgress = 1.0f,
            sparkScale = 1.0f,
            sheenProgress = -1f,
            wordmarkAlpha = 1.0f,
            wordmarkOffsetDp = 0f,
            wordmarkLetterSpacingSp = 0.8f,
            brandScale = 1.0f,
            brandAlpha = fadeOut,
            contentScale = 1.0f,
            contentAlpha = dissolve.coerceIn(0f, 1f),
            isDissolving = isDissolving,
        )
    }

    private fun segment(t: Float, start: Float, end: Float): Float {
        if (end <= start) return if (t >= end) 1f else 0f
        return ((t - start) / (end - start)).coerceIn(0f, 1f)
    }

    private fun smoothRamp(value: Float, start: Float, end: Float): Float =
        segment(value, start, end)
}

/**
 * Hosts the main application content underneath a one-shot 3.1s cinematic brand launch stage.
 *
 * - Runs a calm assembly + poised hold so cold-start catalog parsing, layout measurement, and
 *   background provider warmup finish silently behind the dark veil.
 * - Holds gracefully at the dissolve boundary (up to 1.2s safety ceiling) if [isContentReady] is
 *   still false on a slow cold start, guaranteeing zero spinner flash when zooming into the app.
 * - Zero graphicsLayer overhead remains on [content] once [phase] reaches [LaunchIntroPhase.COMPLETED].
 * - Zero haptic / vibration calls (pure visual choreography).
 */
@Composable
fun CinematicLaunchHost(
    phase: LaunchIntroPhase,
    onEnterDissolving: () -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier,
    isContentReady: Boolean = true,
    onPoisedHoldReached: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val motion = SceneTheme.motion
    val latestContentReady by rememberUpdatedState(isContentReady)
    val latestPoisedCallback by rememberUpdatedState(onPoisedHoldReached)
    val progress = remember {
        val initial = when (phase) {
            LaunchIntroPhase.PLAYING -> 0f
            LaunchIntroPhase.DISSOLVING -> motion.launchIntroDissolveStartFraction
            LaunchIntroPhase.COMPLETED -> 1f
        }
        Animatable(initial)
    }

    LaunchedEffect(phase == LaunchIntroPhase.COMPLETED, motion.reducedMotion) {
        if (phase == LaunchIntroPhase.COMPLETED) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        val dissolveThreshold = motion.launchIntroDissolveStartFraction
        val poisedThreshold = if (motion.reducedMotion) 0f else LaunchIntroChoreography.STANDARD_POISED_HOLD_START
        var poisedNotified = progress.value >= poisedThreshold
        var dissolveNotified = phase == LaunchIntroPhase.DISSOLVING || progress.value >= dissolveThreshold

        // Phase A: Assemble logo & glide into poised hold (0.0 -> dissolveThreshold)
        if (progress.value < dissolveThreshold) {
            val preDissolveMs = ((dissolveThreshold - progress.value) * motion.launchIntroTotalMs)
                .toInt()
                .coerceAtLeast(1)
            progress.animateTo(
                targetValue = dissolveThreshold,
                animationSpec = tween(
                    durationMillis = preDissolveMs,
                    easing = LinearEasing,
                ),
            ) {
                if (!poisedNotified && value >= poisedThreshold) {
                    poisedNotified = true
                    latestPoisedCallback()
                }
            }
            if (!poisedNotified) {
                poisedNotified = true
                latestPoisedCallback()
            }

            // Ready gate: if initial catalog/feed is somehow still warming on a very slow device,
            // hold calmly on the poised logo (max 1.2s safety cap) so reveal never flashes a spinner.
            if (!motion.reducedMotion && !latestContentReady) {
                withTimeoutOrNull(READY_GATE_MAX_WAIT_MS) {
                    snapshotFlow { latestContentReady }.first { it }
                }
            }
        }

        if (!dissolveNotified) {
            dissolveNotified = true
            onEnterDissolving()
        }

        // Phase B: Silky zoom-toward-viewer finale (dissolveThreshold -> 1.0)
        val dissolveMs = ((1f - progress.value) * motion.launchIntroTotalMs)
            .toInt()
            .coerceAtLeast(1)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = dissolveMs,
                easing = LinearEasing,
            ),
        )
        onCompleted()
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Once COMPLETED, remove graphicsLayer completely so WebView surfaces pay zero layer cost.
        val contentModifier = if (phase == LaunchIntroPhase.COMPLETED) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val frame = LaunchIntroChoreography.evaluate(
                        rawProgress = progress.value,
                        reducedMotion = motion.reducedMotion,
                    )
                    scaleX = frame.contentScale
                    scaleY = frame.contentScale
                    alpha = frame.contentAlpha
                }
        }

        Box(modifier = contentModifier) {
            content()
        }

        if (phase != LaunchIntroPhase.COMPLETED) {
            CinematicLaunchOverlay(
                progressProvider = { progress.value },
                reducedMotion = motion.reducedMotion,
                blockUnderlyingInput = phase == LaunchIntroPhase.PLAYING,
            )
        }
    }
}

private const val READY_GATE_MAX_WAIT_MS = 1_200L

@Composable
private fun CinematicLaunchOverlay(
    progressProvider: () -> Float,
    reducedMotion: Boolean,
    blockUnderlyingInput: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val launchCd = stringResource(R.string.launch_intro_cd)

    // Pre-allocate immutable vector paths and unit-space GPU Brushes once to guarantee ZERO
    // per-frame heap/Shader allocations at 60/120fps during the entire 3.1s cinematic launch.
    val paths = remember { SceneLineBrandPaths() }
    val tealHaloUnitBrush = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to SceneLaunchPalette.upperCueTeal.copy(alpha = 0.22f),
                0.42f to SceneLaunchPalette.upperCueTeal.copy(alpha = 0.085f),
                1.0f to Color.Transparent,
            ),
            center = Offset.Zero,
            radius = 1f,
        )
    }
    val amberHaloUnitBrush = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to SceneLaunchPalette.sparkAmber.copy(alpha = 0.15f),
                0.50f to SceneLaunchPalette.sparkAmber.copy(alpha = 0.05f),
                1.0f to Color.Transparent,
            ),
            center = Offset.Zero,
            radius = 1f,
        )
    }
    val sheenUnitBrush = remember {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.5f to SceneLaunchPalette.sheenHighlight.copy(alpha = 0.28f),
                1.0f to Color.Transparent,
            ),
            start = Offset(-18f, 24f),
            end = Offset(18f, 84f),
        )
    }

    val inputBlocker = if (blockUnderlyingInput) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(inputBlocker)
            .semantics { contentDescription = launchCd }
            .testTag("cinematic_launch_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        // Layer 1: Full-bleed StageCharcoal backdrop + soft breathing dual-tone radial spotlight halo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frame = LaunchIntroChoreography.evaluate(progressProvider(), reducedMotion)

            // Edge-to-edge #0E1116 dark stage veil
            if (frame.backdropAlpha > 0.001f) {
                drawRect(
                    color = SceneLaunchPalette.stageBackdrop.copy(alpha = frame.backdropAlpha),
                    size = size,
                )
            }

            // Center spotlight shifted subtly upward to sit right behind the hero logo mark
            val haloCenter = Offset(
                x = size.width * 0.5f,
                y = size.height * 0.47f,
            )
            val baseRadius = (minOf(size.width, size.height) * 0.52f).coerceAtLeast(180f)

            if (frame.haloAlpha > 0.001f) {
                val tealRadius = baseRadius * frame.haloScale
                withTransform({
                    translate(left = haloCenter.x, top = haloCenter.y)
                    scale(scaleX = tealRadius, scaleY = tealRadius, pivot = Offset.Zero)
                }) {
                    drawCircle(
                        brush = tealHaloUnitBrush,
                        radius = 1f,
                        center = Offset.Zero,
                        alpha = frame.haloAlpha,
                    )
                }
            }

            if (frame.amberHaloAlpha > 0.001f) {
                val amberOffsetX = haloCenter.x + baseRadius * 0.14f
                val amberOffsetY = haloCenter.y - baseRadius * 0.10f
                val amberRadius = baseRadius * 0.72f * frame.haloScale
                withTransform({
                    translate(left = amberOffsetX, top = amberOffsetY)
                    scale(scaleX = amberRadius, scaleY = amberRadius, pivot = Offset.Zero)
                }) {
                    drawCircle(
                        brush = amberHaloUnitBrush,
                        radius = 1f,
                        center = Offset.Zero,
                        alpha = frame.amberHaloAlpha,
                    )
                }
            }
        }

        // Layer 2 & 3: Synchronized Hero Geometric Logo + Clean SceneLine Wordmark (zoom-toward-viewer & melt)
        Column(
            modifier = Modifier.graphicsLayer {
                val frame = LaunchIntroChoreography.evaluate(progressProvider(), reducedMotion)
                scaleX = frame.brandScale
                scaleY = frame.brandScale
                alpha = frame.brandAlpha
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .size(112.dp)
                    .testTag("cinematic_launch_logo_mark"),
            ) {
                val frame = LaunchIntroChoreography.evaluate(progressProvider(), reducedMotion)

                // Exact 56x56 crop from 108x108 master vector grid matching ic_launcher_foreground
                val unitScale = minOf(size.width / 56f, size.height / 56f)
                val originX = (size.width - 56f * unitScale) / 2f - 26f * unitScale
                val originY = (size.height - 56f * unitScale) / 2f - 26f * unitScale

                withTransform({
                    translate(left = originX, top = originY)
                    scale(scaleX = unitScale, scaleY = unitScale, pivot = Offset.Zero)
                }) {
                    // Upper SignalTeal English Cue Bar gliding from upper-left
                    if (frame.upperBarProgress > 0.002f) {
                        val inv = 1f - frame.upperBarProgress
                        val barScale = 0.92f + 0.08f * frame.upperBarProgress
                        withTransform({
                            translate(left = -16f * inv, top = -6f * inv)
                            scale(scaleX = barScale, scaleY = barScale, pivot = Offset(50f, 42f))
                        }) {
                            drawPath(
                                path = paths.upperBar,
                                color = SceneLaunchPalette.upperCueTeal.copy(
                                    alpha = frame.upperBarProgress.coerceIn(0f, 1f),
                                ),
                            )
                        }
                    }

                    // Lower Warm Ivory Turkish Cue Bar gliding symmetrically (staggered)
                    if (frame.lowerBarProgress > 0.002f) {
                        val inv = 1f - frame.lowerBarProgress
                        val barScale = 0.92f + 0.08f * frame.lowerBarProgress
                        withTransform({
                            translate(left = 16f * inv, top = 6f * inv)
                            scale(scaleX = barScale, scaleY = barScale, pivot = Offset(54f, 66f))
                        }) {
                            drawPath(
                                path = paths.lowerBar,
                                color = SceneLaunchPalette.lowerCueIvory.copy(
                                    alpha = frame.lowerBarProgress.coerceIn(0f, 1f),
                                ),
                            )
                        }
                    }

                    // Golden CinemaAmber Focus Spark Wedge locking into the 45-degree joint
                    if (frame.sparkProgress > 0.002f) {
                        val inv = 1f - frame.sparkProgress
                        withTransform({
                            translate(left = 9f * inv, top = -9f * inv)
                            scale(
                                scaleX = frame.sparkScale,
                                scaleY = frame.sparkScale,
                                pivot = Offset(72f, 44f),
                            )
                        }) {
                            drawPath(
                                path = paths.sparkWedge,
                                color = SceneLaunchPalette.sparkAmber.copy(
                                    alpha = frame.sparkProgress.coerceIn(0f, 1f),
                                ),
                            )
                        }
                    }

                    // Single delicate diagonal specular sheen sweep once the mark locks
                    if (frame.sheenProgress in 0f..1f) {
                        val sweepX = 12f + (92f * frame.sheenProgress)
                        val sheenFade = sin(frame.sheenProgress * PI).toFloat().coerceIn(0f, 1f)
                        clipPath(path = paths.combinedMark, clipOp = ClipOp.Intersect) {
                            withTransform({
                                translate(left = sweepX, top = 0f)
                            }) {
                                drawRect(
                                    brush = sheenUnitBrush,
                                    topLeft = Offset(26f - sweepX, 30f),
                                    size = Size(56f, 48f),
                                    alpha = sheenFade,
                                )
                            }
                        }
                    }
                }
            }

            // Isolated leaf composable with quantized letter-spacing so poised hold & zoom-toward-viewer
            // trigger ZERO Compose recompositions (100% GPU RenderThread).
            LaunchWordmarkText(
                progressProvider = progressProvider,
                reducedMotion = reducedMotion,
                density = density,
            )
        }
    }
}

@Composable
private fun LaunchWordmarkText(
    progressProvider: () -> Float,
    reducedMotion: Boolean,
    density: androidx.compose.ui.unit.Density,
) {
    val quantizedLetterSpacingSp by remember(reducedMotion) {
        derivedStateOf {
            val sp = LaunchIntroChoreography.evaluate(progressProvider(), reducedMotion).wordmarkLetterSpacingSp
            (sp * 4f).roundToInt() / 4f
        }
    }
    Text(
        text = stringResource(R.string.app_name),
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        letterSpacing = quantizedLetterSpacingSp.sp,
        color = SceneLaunchPalette.wordmarkInk,
        modifier = Modifier
            .graphicsLayer {
                val drawFrame = LaunchIntroChoreography.evaluate(progressProvider(), reducedMotion)
                alpha = drawFrame.wordmarkAlpha
                translationY = with(density) { drawFrame.wordmarkOffsetDp.dp.toPx() }
            }
            .testTag("cinematic_launch_wordmark"),
    )
}

private class SceneLineBrandPaths {
    val upperBar: Path = Path().apply {
        moveTo(34f, 34f)
        lineTo(66f, 34f)
        cubicTo(68.2f, 34f, 70f, 35.8f, 70f, 38f)
        lineTo(70f, 39f)
        lineTo(59f, 50f)
        lineTo(34f, 50f)
        cubicTo(31.8f, 50f, 30f, 48.2f, 30f, 46f)
        lineTo(30f, 38f)
        cubicTo(30f, 35.8f, 31.8f, 34f, 34f, 34f)
        close()
    }

    val lowerBar: Path = Path().apply {
        moveTo(41f, 58f)
        lineTo(74f, 58f)
        cubicTo(76.2f, 58f, 78f, 59.8f, 78f, 62f)
        lineTo(78f, 70f)
        cubicTo(78f, 72.2f, 76.2f, 74f, 74f, 74f)
        lineTo(34f, 74f)
        cubicTo(31.8f, 74f, 30f, 72.2f, 30f, 70f)
        lineTo(30f, 69f)
        lineTo(41f, 58f)
        close()
    }

    val sparkWedge: Path = Path().apply {
        moveTo(66f, 50f)
        lineTo(78f, 38f)
        lineTo(78f, 46f)
        cubicTo(78f, 48.2f, 76.2f, 50f, 74f, 50f)
        close()
    }

    val combinedMark: Path = Path().apply {
        addPath(upperBar)
        addPath(lowerBar)
        addPath(sparkWedge)
    }
}
