package com.example.feature.shadowing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.design.SceneTheme
import com.example.core.design.TimecodeTextStyle

/**
 * Editorial, high-precision Canvas waveform track for Shadowing Studio.
 * Renders real PCM RMS amplitude bars with an active playhead sweep —
 * never fabricates synthetic bars when waveform extraction is unavailable.
 */
@Composable
fun StudioWaveformTrack(
    label: String,
    durationText: String,
    bars: List<Float>?,
    progressFraction: Float,
    isActive: Boolean,
    accentColor: Color,
    emptyHint: String,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val baselineColor = SceneTheme.colors.subtleDivider
    val mutedBarColor = accentColor.copy(alpha = 0.28f)
    val playedBarColor = accentColor
    val playheadColor = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isActive) accentColor else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = durationText,
                style = TimecodeTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (bars.isNullOrEmpty()) {
            // Honest timeline bar when decoded PCM waveform is absent or not yet recorded
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            ) {
                val centerY = size.height / 2f
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = 2.dp.toPx(),
                )
                if (isActive && progressFraction > 0f) {
                    val sweepX = (size.width * progressFraction.coerceIn(0f, 1f))
                    drawLine(
                        color = accentColor,
                        start = Offset(0f, centerY),
                        end = Offset(sweepX, centerY),
                        strokeWidth = 4.dp.toPx(),
                    )
                }
            }
            Text(
                text = emptyHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                val count = bars.size.coerceAtLeast(1)
                val centerY = size.height / 2f
                val maxHalfHeight = (size.height / 2f) - 4.dp.toPx()
                val slotWidth = size.width / count.toFloat()
                val barWidth = (slotWidth * 0.56f).coerceIn(2.dp.toPx(), 6.dp.toPx())
                val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

                // Subtle center studio baseline
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = 1.dp.toPx(),
                )

                val clampedProgress = progressFraction.coerceIn(0f, 1f)
                val activeIndexThreshold = if (isActive && clampedProgress > 0f) {
                    (clampedProgress * count).toInt()
                } else {
                    -1
                }

                for (i in 0 until count) {
                    val amp = bars[i].coerceIn(0.05f, 1f)
                    val halfH = (amp * maxHalfHeight).coerceAtLeast(2.dp.toPx())
                    val left = i * slotWidth + (slotWidth - barWidth) / 2f
                    val color = when {
                        isActive && activeIndexThreshold < 0 -> playedBarColor
                        isActive && i <= activeIndexThreshold -> playedBarColor
                        !isActive -> accentColor.copy(alpha = 0.72f)
                        else -> mutedBarColor
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, centerY - halfH),
                        size = Size(barWidth, halfH * 2f),
                        cornerRadius = corner,
                    )
                }

                if (isActive && clampedProgress > 0f) {
                    val headX = size.width * clampedProgress
                    drawLine(
                        color = playheadColor,
                        start = Offset(headX, 2.dp.toPx()),
                        end = Offset(headX, size.height - 2.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
        }
    }
}
