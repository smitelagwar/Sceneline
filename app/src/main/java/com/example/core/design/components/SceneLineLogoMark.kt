package com.example.core.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.design.SceneTheme

/**
 * SceneLine signature vector brand mark with 420ms geometric deconstruct-and-lock choreography.
 * Honors reducedMotion by rendering the settled geometry immediately with zero animation frames.
 */
@Composable
fun SceneLineLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    animateOnEnter: Boolean = false,
    contentDescriptionText: String? = "SceneLine",
    upperColor: Color = MaterialTheme.colorScheme.primary,
    sparkColor: Color = SceneTheme.colors.activeCueAccent,
    lowerColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    val motion = SceneTheme.motion
    val progress = remember { Animatable(if (animateOnEnter && !motion.reducedMotion) 0f else 1f) }

    LaunchedEffect(animateOnEnter, motion.reducedMotion) {
        if (animateOnEnter && !motion.reducedMotion) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = motion.logoMorphTotalMs,
                    easing = motion.emphasizedDecelerate,
                ),
            )
        } else {
            progress.snapTo(1f)
        }
    }

    val semanticModifier = if (contentDescriptionText != null) {
        modifier.semantics { contentDescription = contentDescriptionText }
    } else {
        modifier
    }

    Canvas(modifier = semanticModifier.size(size)) {
        // Coordinate system normalized from the 48x40 mark bounding box inside 108x108 master
        val scale = minOf(this.size.width / 56f, this.size.height / 56f)
        val offsetX = (this.size.width - 56f * scale) / 2f - 26f * scale
        val offsetY = (this.size.height - 56f * scale) / 2f - 26f * scale

        val t = progress.value
        val barT = (t / 0.72f).coerceIn(0f, 1f)
        val sparkT = ((t - 0.33f) / 0.67f).coerceIn(0f, 1f)

        withTransform({
            translate(left = offsetX, top = offsetY)
            scale(scaleX = scale, scaleY = scale, pivot = androidx.compose.ui.geometry.Offset.Zero)
        }) {
            // Upper English Cue Bar
            val upperDx = -10f * (1f - barT)
            val upperDy = -4f * (1f - barT)
            val upperPath = Path().apply {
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
            withTransform({ translate(left = upperDx, top = upperDy) }) {
                drawPath(path = upperPath, color = upperColor.copy(alpha = 0.25f + 0.75f * barT))
            }

            // Lower Context / Turkish Cue Bar
            val lowerDx = 10f * (1f - barT)
            val lowerDy = 4f * (1f - barT)
            val lowerPath = Path().apply {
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
            withTransform({ translate(left = lowerDx, top = lowerDy) }) {
                drawPath(path = lowerPath, color = lowerColor.copy(alpha = 0.25f + 0.75f * barT))
            }

            // Active Focus Spark Wedge
            if (sparkT > 0.01f) {
                val sparkDx = 6f * (1f - sparkT)
                val sparkDy = -6f * (1f - sparkT)
                val sparkScale = 0.25f + 0.75f * sparkT
                val sparkPath = Path().apply {
                    moveTo(66f, 50f)
                    lineTo(78f, 38f)
                    lineTo(78f, 46f)
                    cubicTo(78f, 48.2f, 76.2f, 50f, 74f, 50f)
                    close()
                }
                withTransform({
                    translate(left = sparkDx, top = sparkDy)
                    scale(
                        scaleX = sparkScale,
                        scaleY = sparkScale,
                        pivot = androidx.compose.ui.geometry.Offset(72f, 44f),
                    )
                }) {
                    drawPath(path = sparkPath, color = sparkColor.copy(alpha = sparkT))
                }
            }
        }
    }
}
