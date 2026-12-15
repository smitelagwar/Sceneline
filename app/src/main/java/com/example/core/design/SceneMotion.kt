package com.example.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.launch

/**
 * Centralized motion tokens for SceneLine (09_TASARIM_MARKA_LOGO_MOTION.md §7).
 * Tuned for ultra-snappy, lightweight tactile transitions that never feel sluggish.
 * Every transition respects the user's reduced-motion preference without losing state changes.
 */
@Immutable
data class SceneMotionTokens(
    val reducedMotion: Boolean = false,
) {
    val tapFeedbackMs: Int get() = if (reducedMotion) 0 else 65
    val cueHighlightMs: Int get() = if (reducedMotion) 0 else 80
    val hudEnterMs: Int get() = if (reducedMotion) 0 else 110
    val hudExitMs: Int get() = if (reducedMotion) 0 else 140
    val screenTransitionMs: Int get() = if (reducedMotion) 0 else 135
    val sceneSwitchMs: Int get() = if (reducedMotion) 0 else 165
    val sheetTransitionMs: Int get() = if (reducedMotion) 0 else 180
    val logoMorphTotalMs: Int get() = if (reducedMotion) 0 else 420
    val launchIntroTotalMs: Int get() = if (reducedMotion) 280 else 3100
    val launchIntroDissolveStartFraction: Float get() = if (reducedMotion) 0.35f else 0.70f

    val emphasizedDecelerate: Easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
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
            dampingRatio = 0.82f,
            stiffness = 900f,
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
    pressedScale: Float = 0.94f,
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

val LocalSceneMotion = staticCompositionLocalOf { SceneMotionTokens() }

