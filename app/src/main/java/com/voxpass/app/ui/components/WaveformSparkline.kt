package com.voxpass.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

@Composable
fun WaveformSparkline(
    samples: List<Float>,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    Canvas(modifier = modifier) {
        if (samples.isEmpty()) return@Canvas
        val barCount = samples.size
        val gap = size.width * 0.015f
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val centerY = size.height / 2f
        val maxHalf = (size.height / 2f).coerceAtLeast(4f)

        samples.forEachIndexed { idx, rawAmp ->
            val amp = rawAmp.coerceIn(0f, 1f)
            val halfH = (maxHalf * (0.10f + 0.90f * amp)).coerceAtLeast(2f)
            val left = idx * (barWidth + gap)
            val color = if (amp > 0.04f) activeColor else inactiveColor
            drawRoundRect(
                color = color,
                topLeft = Offset(left, centerY - halfH),
                size = Size(barWidth, halfH * 2f),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
