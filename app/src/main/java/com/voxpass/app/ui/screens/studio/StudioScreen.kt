package com.voxpass.app.ui.screens.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxpass.app.core.model.NoiseReductionMode
import com.voxpass.app.core.model.RoutingMode
import com.voxpass.app.ui.components.LevelMeterBar
import com.voxpass.app.ui.components.PresetExpressiveCard
import com.voxpass.app.ui.components.StatusPillBadge
import com.voxpass.app.ui.components.WaveformSparkline

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    bottomClearanceDp: Int,
    onRequestMicPermission: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    var overlayMenuOpen by remember { mutableStateOf(false) }

    val powerCorner by animateDpAsState(
        targetValue = if (state.engineRunning) 24.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
        label = "power_corner"
    )
    val powerBg by animateColorAsState(
        targetValue = if (state.engineRunning) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "power_bg"
    )
    val powerFg by animateColorAsState(
        targetValue = if (state.engineRunning) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "power_fg"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 18.dp,
            bottom = bottomClearanceDp.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "VoxPass",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Zero-cloud real-time passthrough DSP",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPillBadge(
                    text = state.routingMode.shortLabel.uppercase(),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        // Hero Live Audio Status Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(30.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    if (state.engineRunning && state.telemetry.vadActive && !state.dsp.muted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPillBadge(
                                text = when {
                                    !state.engineRunning -> "STANDBY"
                                    state.dsp.muted -> "MUTED"
                                    !state.dsp.filterEnabled -> "BYPASSED"
                                    else -> "LIVE"
                                },
                                containerColor = when {
                                    !state.engineRunning -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    state.dsp.muted -> MaterialTheme.colorScheme.errorContainer
                                    !state.dsp.filterEnabled -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = when {
                                    !state.engineRunning -> MaterialTheme.colorScheme.onSurfaceVariant
                                    state.dsp.muted -> MaterialTheme.colorScheme.onErrorContainer
                                    !state.dsp.filterEnabled -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                            if (state.engineRunning && state.telemetry.vadActive && !state.dsp.muted) {
                                StatusPillBadge(
                                    text = "VOICE",
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            val latText = if (state.engineRunning && state.telemetry.totalLatencyMs > 0.1f) {
                                String.format("%.1f ms", state.telemetry.totalLatencyMs)
                            } else {
                                "— ms"
                            }
                            Text(
                                text = latText,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (state.engineRunning && state.dsp.nrEnabled && state.dsp.nrMode != NoiseReductionMode.OFF) {
                                    "NR -${String.format("%.1f", state.telemetry.nrGainReductionDb)} dB"
                                } else {
                                    "NR off"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    WaveformSparkline(
                        samples = state.waveform.ifEmpty { List(32) { 0f } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        activeColor = if (state.dsp.muted) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )

                    LevelMeterBar(
                        label = "Input Mic",
                        peakDb = if (state.engineRunning) state.telemetry.inputPeakDb else -90f
                    )
                    LevelMeterBar(
                        label = "Processed Out",
                        peakDb = if (state.engineRunning) state.telemetry.outputPeakDb else -90f
                    )
                }
            }
        }

        // Giant Master Power Button + Floating Overlay SplitButton
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(84.dp)
                        .clip(RoundedCornerShape(powerCorner))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val ok = viewModel.toggleEngine()
                            if (!ok) onRequestMicPermission()
                        },
                    shape = RoundedCornerShape(powerCorner),
                    color = powerBg,
                    contentColor = powerFg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (state.engineRunning) "Stop Engine" else "Start Passthrough",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (state.engineRunning) "Tap to release mic" else "Low-latency Oboe",
                                style = MaterialTheme.typography.labelSmall,
                                color = powerFg.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                Box {
                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.LeadingButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleOverlay()
                                },
                                modifier = Modifier.height(56.dp)
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.overlayVisible) "Hide Pill" else "Overlay")
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TrailingButton(
                                checked = overlayMenuOpen,
                                onCheckedChange = { overlayMenuOpen = it },
                                modifier = Modifier.height(56.dp)
                            ) {
                                Icon(Icons.Rounded.ExpandMore, contentDescription = "More overlay options")
                            }
                        }
                    )
                    DropdownMenu(
                        expanded = overlayMenuOpen,
                        onDismissRequest = { overlayMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.GraphicEq, null) },
                            text = { Text(if (state.dsp.filterEnabled) "Bypass Filter" else "Resume Filter") },
                            onClick = { viewModel.toggleBypass(); overlayMenuOpen = false }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(if (state.dsp.muted) Icons.Rounded.Mic else Icons.Rounded.MicOff, null) },
                            text = { Text(if (state.dsp.muted) "Unmute Mic" else "Mute Mic") },
                            onClick = { viewModel.toggleMute(); overlayMenuOpen = false }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                            text = { Text("Overlay Permission") },
                            onClick = {
                                overlayMenuOpen = false
                                runCatching { context.startActivity(viewModel.openOverlayPermissionIntent()) }
                            }
                        )
                    }
                }
            }
        }

        // Quick Toggles Strip + Hear Yourself Monitor Warning
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.dsp.filterEnabled,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleBypass()
                    },
                    label = { Text("Filter") },
                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, modifier = Modifier.size(16.dp)) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = state.dsp.nrEnabled && state.dsp.nrMode != NoiseReductionMode.OFF,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleNoiseReduction()
                    },
                    label = { Text("NR") },
                    leadingIcon = { Icon(Icons.Rounded.NoiseAware, null, modifier = Modifier.size(16.dp)) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = state.routingMode == RoutingMode.SIDETONE_MONITOR,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleMonitorMode()
                    },
                    label = { Text("Hear Self") },
                    leadingIcon = { Icon(Icons.Rounded.Headphones, null, modifier = Modifier.size(16.dp)) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
            }

            if (state.routingMode == RoutingMode.SIDETONE_MONITOR && !state.headsetConnected) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null)
                        Text(
                            "Plug in headphones before enabling Live Mic Test to prevent speaker feedback.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // Quick Preset Grid (2 columns inside LazyColumn)
        item {
            Text(
                text = "Voice Presets",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        val rows = state.presets.chunked(2)
        items(rows.size) { rowIndex ->
            val pair = rows[rowIndex]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { preset ->
                    PresetExpressiveCard(
                        preset = preset,
                        selected = preset.id == state.activePresetId,
                        onClick = { viewModel.selectPreset(preset) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
