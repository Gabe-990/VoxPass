package com.voxpass.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.voxpass.app.core.util.DspParamBounds
import kotlin.math.abs

/**
 * Expressive precision slider with haptic center-detent snapping (e.g. 0.0 neutral pitch/formant).
 */
@Composable
fun DetentSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formattedValue: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    detentValue: Float? = 0f,
    snapWindow: Float = 0.25f,
    steps: Int = 0
) {
    val haptic = LocalHapticFeedback.current
    var wasAtDetent by remember { mutableStateOf(detentValue != null && abs(value - detentValue) <= snapWindow) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = formattedValue,
                style = MaterialTheme.typography.labelLarge,
                color = if (detentValue != null && abs(value - detentValue) < 0.01f) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = { raw ->
                val adjusted = if (detentValue != null) {
                    DspParamBounds.snapToDetent(raw, detentValue, snapWindow)
                } else {
                    raw
                }
                val isAtDetent = detentValue != null && abs(adjusted - detentValue) < 0.001f
                if (isAtDetent && !wasAtDetent) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                wasAtDetent = isAtDetent
                onValueChange(adjusted)
            },
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}
