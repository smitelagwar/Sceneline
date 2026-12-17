package com.example.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Centralized motion tokens for SceneLine (09_TASARIM_MARKA_LOGO_MOTION.md §7).
 * Tuned for flagship speed, crisp spring physics, and zero-recomposition GPU transitions.
 * Every transition respects the user's reduced-motion preference without losing state changes.
 */
@Immutable
data class SceneMotionTokens(
    val reducedMotion: Boolean = false,
) {
    val tapFeedbackMs: Int get() = if (reducedMotion) 0 else 55
    val cueHighlightMs: Int get() = if (reducedMotion) 0 else 75
    val hudEnterMs: Int get() = if (reducedMotion) 0 else 105
    val hudExitMs: Int get() = if (reducedMotion) 0 else 130
    val screenTransitionMs: Int get() = if (reducedMotion) 0 else 160
    val sceneSwitchMs: Int get() = if (reducedMotion) 0 else 150
    val sheetTransitionMs: Int get() = if (reducedMotion) 0 else 175
    val logoMorphTotalMs: Int get() = if (reducedMotion) 0 else 360
    val launchIntroTotalMs: Int get() = if (reducedMotion) 200 else 1850
    val launchIntroDissolveStartFraction: Float get() = if (reducedMotion) 0.35f else 0.70f

    val emphasizedDecelerate: Easing = CubicBezierEasing(0.20f, 1.0f, 0.34f, 1.0f)
    val cinemaSilkEasing: Easing = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)
    val standardEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    fun <T> cueSpec(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = cueHighlightMs, easing = standardEasing)

    fun <T> screenSpec(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = screenTransitionMs, easing = emphasizedDecelerate)

    fun <T> sceneSwitchSpec(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = sceneSwitchMs, easing = emphasizedDecelerate)

    fun <T> hudEnterSpec(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = hudEnterMs, easing = emphasizedDecelerate)

    fun <T> hudExitSpec(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis = hudExitMs, easing = standardEasing)

    fun <T> snappySpring(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.80f,
            stiffness = 1050f,
        )

    fun <T> springBouncyPop(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.62f,
            stiffness = 720f,
        )

    fun <T> springCrispSettle(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.86f,
            stiffness = 580f,
        )

    fun <T> tactileSpring(): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        )
}

/**
 * Zero-recomposition, lazy-allocated press-scale micro-interaction implemented via [Modifier.Node].
 * - At rest (`scale == 1f`): ZERO `graphicsLayer` render node and ZERO `Animatable` allocated.
 * - On touch: animates purely in the placement/GPU layer phase (0 Compose recompositions).
 * - Automatically becomes a no-op when `reducedMotion == true` or `enabled == false`.
 * - NEVER apply this to a WebView or any ancestor wrapping a WebView.
 */
fun Modifier.snappyPressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
): Modifier {
    if (!enabled) return this
    return this then SnappyPressScaleElement(
        interactionSource = interactionSource,
        pressedScale = pressedScale,
    )
}

private data class SnappyPressScaleElement(
    val interactionSource: InteractionSource,
    val pressedScale: Float,
) : ModifierNodeElement<SnappyPressScaleNode>() {
    override fun create(): SnappyPressScaleNode = SnappyPressScaleNode(
        interactionSource = interactionSource,
        pressedScale = pressedScale,
    )

    override fun update(node: SnappyPressScaleNode) {
        node.updateParams(interactionSource, pressedScale)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "snappyPressScale"
        properties["pressedScale"] = pressedScale
    }
}

private class SnappyPressScaleNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float,
) : Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {

    private var currentScale: Float = 1f
    private var scaleAnimatable: Animatable<Float, *>? = null
    private var collectJob: Job? = null
    private var animJob: Job? = null

    fun updateParams(newSource: InteractionSource, newPressedScale: Float) {
        val sourceChanged = interactionSource !== newSource
        interactionSource = newSource
        pressedScale = newPressedScale
        if (sourceChanged && isAttached) {
            restartCollection()
        }
    }

    override fun onAttach() {
        restartCollection()
    }

    override fun onDetach() {
        collectJob?.cancel()
        collectJob = null
        animJob?.cancel()
        animJob = null
        currentScale = 1f
    }

    private fun restartCollection() {
        collectJob?.cancel()
        collectJob = coroutineScope.launch {
            var activePressCount = 0
            interactionSource.interactions.collect { interaction ->
                val wasPressed = activePressCount > 0
                when (interaction) {
                    is PressInteraction.Press -> activePressCount += 1
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        activePressCount = (activePressCount - 1).coerceAtLeast(0)
                    }
                }
                val isPressed = activePressCount > 0
                if (isPressed != wasPressed) {
                    animateToTarget(isPressed)
                }
            }
        }
    }

    private fun animateToTarget(isPressed: Boolean) {
        val motion = currentValueOf(LocalSceneMotion)
        if (motion.reducedMotion) {
            if (currentScale != 1f) {
                currentScale = 1f
                invalidatePlacement()
            }
            return
        }
        val target = if (isPressed) pressedScale else 1f
        val anim = scaleAnimatable ?: Animatable(currentScale).also { scaleAnimatable = it }
        animJob?.cancel()
        animJob = coroutineScope.launch {
            anim.animateTo(
                targetValue = target,
                animationSpec = motion.snappySpring(),
            ) {
                if (currentScale != value) {
                    currentScale = value
                    invalidatePlacement()
                }
            }
            if (currentScale != target) {
                currentScale = target
                invalidatePlacement()
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            val scale = currentScale
            if (scale == 1f) {
                placeable.place(0, 0)
            } else {
                placeable.placeWithLayer(0, 0) {
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
    }
}

/**
 * Zero-recomposition staggered entrance modifier implemented via [Modifier.Node].
 * Animates alpha (0 -> 1) and subtle upward glide (`slideDp -> 0`) once on attach or [triggerKey]
 * change, then drops the `graphicsLayer` completely at rest (`progress >= 0.999f`) for 0 GPU cost.
 *
 * - Stagger delay is capped to [maxStaggerSteps] so long lists never feel sluggish.
 * - Becomes an instant no-op when `reducedMotion == true`.
 * - NEVER apply to a WebView or any ancestor wrapping a WebView.
 */
fun Modifier.staggeredEntrance(
    index: Int,
    triggerKey: Any? = Unit,
    stepDelayMs: Int = 26,
    maxStaggerSteps: Int = 4,
    slideDp: Float = 10f,
    durationMs: Int = 185,
): Modifier = this then StaggeredEntranceElement(
    index = index.coerceAtLeast(0),
    triggerKey = triggerKey,
    stepDelayMs = stepDelayMs,
    maxStaggerSteps = maxStaggerSteps,
    slideDp = slideDp,
    durationMs = durationMs,
)

private data class StaggeredEntranceElement(
    val index: Int,
    val triggerKey: Any?,
    val stepDelayMs: Int,
    val maxStaggerSteps: Int,
    val slideDp: Float,
    val durationMs: Int,
) : ModifierNodeElement<StaggeredEntranceNode>() {
    override fun create(): StaggeredEntranceNode = StaggeredEntranceNode(
        index = index,
        triggerKey = triggerKey,
        stepDelayMs = stepDelayMs,
        maxStaggerSteps = maxStaggerSteps,
        slideDp = slideDp,
        durationMs = durationMs,
    )

    override fun update(node: StaggeredEntranceNode) {
        node.updateParams(index, triggerKey, stepDelayMs, maxStaggerSteps, slideDp, durationMs)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "staggeredEntrance"
        properties["index"] = index
        properties["triggerKey"] = triggerKey
    }
}

private class StaggeredEntranceNode(
    private var index: Int,
    private var triggerKey: Any?,
    private var stepDelayMs: Int,
    private var maxStaggerSteps: Int,
    private var slideDp: Float,
    private var durationMs: Int,
) : Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {

    private var progress: Float = 1f
    private var animJob: Job? = null

    fun updateParams(
        newIndex: Int,
        newTriggerKey: Any?,
        newStepDelayMs: Int,
        newMaxStaggerSteps: Int,
        newSlideDp: Float,
        newDurationMs: Int,
    ) {
        val keyChanged = triggerKey != newTriggerKey
        index = newIndex
        triggerKey = newTriggerKey
        stepDelayMs = newStepDelayMs
        maxStaggerSteps = newMaxStaggerSteps
        slideDp = newSlideDp
        durationMs = newDurationMs
        if (keyChanged && isAttached) {
            runEntrance()
        }
    }

    override fun onAttach() {
        runEntrance()
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
        progress = 1f
    }

    private fun runEntrance() {
        animJob?.cancel()
        val motion = currentValueOf(LocalSceneMotion)
        if (motion.reducedMotion) {
            if (progress != 1f) {
                progress = 1f
                invalidatePlacement()
            }
            return
        }
        progress = 0f
        invalidatePlacement()
        val delayMs = (index.coerceAtMost(maxStaggerSteps) * stepDelayMs).toLong()
        animJob = coroutineScope.launch {
            if (delayMs > 0L) delay(delayMs)
            val anim = Animatable(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = durationMs,
                    easing = motion.emphasizedDecelerate,
                ),
            ) {
                progress = value
                invalidatePlacement()
            }
            progress = 1f
            invalidatePlacement()
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val slidePx = slideDp * density
        return layout(placeable.width, placeable.height) {
            val p = progress
            if (p >= 0.999f) {
                placeable.place(0, 0)
            } else {
                placeable.placeWithLayer(0, 0) {
                    alpha = p.coerceIn(0f, 1f)
                    translationY = slidePx * (1f - p)
                }
            }
        }
    }
}

/**
 * Lightweight GPU-only shimmer placeholder sweep for loading poster cards.
 * Only allocates an infinite transition while [active] is true and `reducedMotion` is false.
 */
@Composable
fun Modifier.shimmerBackdrop(
    active: Boolean,
    baseColor: Color,
    highlightColor: Color,
): Modifier {
    val reducedMotion = SceneTheme.motion.reducedMotion
    if (!active || reducedMotion) return this
    val transition = rememberInfiniteTransition(label = "poster_shimmer")
    val phase = transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "poster_shimmer_phase",
    )
    return this.drawWithCache {
        onDrawBehind {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            val centerX = w * phase.value
            val band = w * 0.55f
            val brush = Brush.linearGradient(
                colors = listOf(baseColor, highlightColor, baseColor),
                start = Offset(centerX - band, 0f),
                end = Offset(centerX + band, h * 0.45f),
            )
            drawRect(brush = brush)
        }
    }
}

val LocalSceneMotion = staticCompositionLocalOf { SceneMotionTokens() }
