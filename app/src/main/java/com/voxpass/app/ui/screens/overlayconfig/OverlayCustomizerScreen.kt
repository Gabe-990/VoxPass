package com.voxpass.app.ui.screens.overlayconfig

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxpass.app.core.model.OverlayGestureAction
import com.voxpass.app.core.model.OverlayPillSize
import com.voxpass.app.ui.components.DetentSlider
import com.voxpass.app.ui.overlay.CollapsedFloatingPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlayCustomizerScreen(
    viewModel: OverlayCustomizerViewModel,
    bottomClearanceDp: Int
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cfg = state.overlayConfig
    val context = LocalContext.current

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
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Floating Overlay",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Non-intrusive pill controller with spring edge-snap and auto-fade",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Interactive Live Preview Stage
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerLowest,
                                RoundedCornerShape(20.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CollapsedFloatingPill(
                                    dsp = state.dsp,
                                    activePreset = state.activePreset,
                                    telemetry = state.telemetry,
                                    pillDiameterDp = cfg.pillSize.diameterDp
                                )
                                Text("Active", style = MaterialTheme.typography.labelSmall)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CollapsedFloatingPill(
                                    dsp = state.dsp,
                                    activePreset = state.activePreset,
                                    telemetry = state.telemetry,
                                    pillDiameterDp = cfg.pillSize.diameterDp,
                                    modifier = Modifier.alpha(cfg.idleOpacity)
                                )
                                Text("Idle (${(cfg.idleOpacity * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.hasOverlayPermission) {
                            Button(onClick = { viewModel.toggleOverlayLive() }, shape = CircleShape) {
                                Text(if (state.overlayVisible) "Hide Live Pill" else "Show Live Pill")
                            }
                        } else {
                            Button(
                                onClick = { runCatching { context.startActivity(viewModel.overlaySettingsIntent()) } },
                                shape = CircleShape
                            ) {
                                Text("Grant Overlay Permission")
                            }
                        }
                    }
                }
            }
        }

        // Appearance & Auto-Fade Controls
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Size & Fade", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OverlayPillSize.entries.forEach { size ->
                            FilterChip(
                                selected = cfg.pillSize == size,
                                onClick = { viewModel.updateOverlayConfig { it.copy(pillSize = size) } },
                                label = { Text("${size.label} (${size.diameterDp}dp)") },
                                shape = CircleShape
                            )
                        }
                    }

                    DetentSlider(
                        label = "Idle Opacity",
                        value = cfg.idleOpacity * 100f,
                        valueRange = 15f..100f,
                        detentValue = 35f,
                        snapWindow = 2f,
                        formattedValue = "${(cfg.idleOpacity * 100f).toInt()}%",
                        onValueChange = { v -> viewModel.updateOverlayConfig { it.copy(idleOpacity = v / 100f) } }
                    )

                    DetentSlider(
                        label = "Auto-Fade Delay",
                        value = cfg.autoFadeDelaySec.toFloat(),
                        valueRange = 1f..15f,
                        detentValue = 4f,
                        snapWindow = 0.3f,
                        formattedValue = "${cfg.autoFadeDelaySec}s",
                        onValueChange = { v -> viewModel.updateOverlayConfig { it.copy(autoFadeDelaySec = v.toInt()) } }
                    )

                    ToggleRow(
                        title = "Snap to Screen Edge",
                        subtitle = "Spring-snaps pill cleanly to left or right edge after drag",
                        checked = cfg.snapToEdge,
                        onCheckedChange = { on -> viewModel.updateOverlayConfig { it.copy(snapToEdge = on) } }
                    )

                    ToggleRow(
                        title = "Auto-Start with Audio Engine",
                        subtitle = "Launch the floating pill whenever passthrough starts",
                        checked = cfg.autoStartWithEngine,
                        onCheckedChange = { on -> viewModel.updateOverlayConfig { it.copy(autoStartWithEngine = on) } }
                    )

                    Text("Double-Tap Action", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OverlayGestureAction.entries.forEach { action ->
                            FilterChip(
                                selected = cfg.doubleTapAction == action,
                                onClick = { viewModel.updateOverlayConfig { it.copy(doubleTapAction = action) } },
                                label = { Text(action.label) },
                                shape = CircleShape
                            )
                        }
                    }
                    Text(
                        "Single tap expands controls. Long press toggles instant Mic Mute. Drag to bottom edge to hide.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Optional Per-App Auto-Show Trigger
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Per-App Auto-Show (Optional)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    ToggleRow(
                        title = "Show only in selected apps",
                        subtitle = "Uses Usage Access locally on-device to show the pill inside chosen games/call apps",
                        checked = cfg.autoShowForSelectedApps,
                        onCheckedChange = { on ->
                            viewModel.updateOverlayConfig { it.copy(autoShowForSelectedApps = on) }
                        }
                    )
                    if (!state.hasUsageAccess) {
                        OutlinedButton(
                            onClick = { runCatching { context.startActivity(viewModel.usageAccessIntent()) } },
                            shape = CircleShape
                        ) {
                            Text("Grant Usage Access")
                        }
                    }
                }
            }
        }

        if (cfg.autoShowForSelectedApps) {
            items(state.installedApps.take(40), key = { it.packageName }) { app ->
                val checked = app.packageName in cfg.triggerPackageNames
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { viewModel.toggleAppTrigger(app.packageName) }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
