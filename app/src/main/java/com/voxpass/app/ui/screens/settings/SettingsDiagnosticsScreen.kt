package com.voxpass.app.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxpass.app.core.model.AudioApiOverride
import com.voxpass.app.core.model.RoutingMode
import com.voxpass.app.core.model.ThemeMode
import com.voxpass.app.core.util.DspParamBounds
import com.voxpass.app.ui.components.StatusPillBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDiagnosticsScreen(
    viewModel: SettingsDiagnosticsViewModel,
    bottomClearanceDp: Int,
    onRequestMicPermission: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var exportedJson by remember { mutableStateOf<String?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
            Text(
                text = "Settings & Diagnostics",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Audio Routing Mode
        item {
            SettingsCard(title = "Audio Routing Mode") {
                RoutingMode.entries.forEach { mode ->
                    val selected = settings.routingMode == mode
                    Surface(
                        onClick = { viewModel.updateSettings { it.copy(routingMode = mode) } },
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = mode.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                if (settings.routingMode == RoutingMode.HARDWARE_LOOPBACK) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Using processed audio in another app", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "This mode sends processed audio to a physical output; Android does not automatically turn that output into Roblox's microphone. A compatible external audio interface or mixer with loopback is required. Route VoxPass output into that hardware, then select its microphone/input in Android and Roblox. Compatibility depends on the hardware and phone.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Use headphones and keep speaker monitoring off to avoid feedback. If Roblox still shows the built-in microphone, the route is not working.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (settings.routingMode == RoutingMode.ROOT_VIRTUAL_MIC_IPC) {
                    val root = state.rootBridgeStatus
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Root Virtual-HAL Bridge Probe", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "Root binary: ${if (root.rootBinaryPresent) "Detected" else "Not found"} • " +
                                    "Magisk stub: ${if (root.magiskModuleInstalled) "Installed" else "Not installed"} • " +
                                    "HAL client: ${if (root.ipcConsumerConnected) "Connected" else "Waiting on @voxpass_vmic_ipc"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Device Selection
        item {
            SettingsCard(title = "Audio Devices") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Input Microphone", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { viewModel.refreshStatus() }) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rescan")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.inputDevices.forEach { dev ->
                        FilterChip(
                            selected = settings.inputDeviceId == dev.id,
                            onClick = { viewModel.updateSettings { it.copy(inputDeviceId = dev.id) } },
                            label = { Text("${dev.name} (${dev.typeLabel})", maxLines = 1) },
                            shape = CircleShape
                        )
                    }
                }

                Text("Output Device", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.outputDevices.forEach { dev ->
                        FilterChip(
                            selected = settings.outputDeviceId == dev.id,
                            onClick = { viewModel.updateSettings { it.copy(outputDeviceId = dev.id) } },
                            label = { Text("${dev.name} (${dev.typeLabel})", maxLines = 1) },
                            shape = CircleShape
                        )
                    }
                }
            }
        }

        // Low-Latency Engine Settings
        item {
            SettingsCard(title = "Low-Latency Engine (Oboe)") {
                Text("Sample Rate", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DspParamBounds.VALID_SAMPLE_RATES_HZ.forEach { sr ->
                        FilterChip(
                            selected = settings.sampleRateHz == sr,
                            onClick = { viewModel.updateSettings { it.copy(sampleRateHz = sr) } },
                            label = { Text(if (sr == 48000) "48 kHz (RNNoise Native)" else "44.1 kHz") },
                            shape = CircleShape
                        )
                    }
                }

                Text("Buffer / Frames per Burst", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DspParamBounds.VALID_BURST_FRAMES.forEach { frames ->
                        FilterChip(
                            selected = settings.framesPerBurst == frames,
                            onClick = { viewModel.updateSettings { it.copy(framesPerBurst = frames) } },
                            label = { Text(if (frames == 0) "Auto" else "$frames frames") },
                            shape = CircleShape
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Oboe Exclusive Mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Lowest latency; falls back to Shared automatically",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.exclusiveMode,
                        onCheckedChange = { on -> viewModel.updateSettings { it.copy(exclusiveMode = on) } }
                    )
                }

                Text("Audio Backend API", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioApiOverride.entries.forEach { api ->
                        FilterChip(
                            selected = settings.audioApiOverride == api,
                            onClick = { viewModel.updateSettings { it.copy(audioApiOverride = api) } },
                            label = { Text(api.label) },
                            shape = CircleShape
                        )
                    }
                }
            }
        }

        // Permissions & Reliability Center
        item {
            SettingsCard(title = "Permissions & Reliability") {
                PermissionRow("Microphone (RECORD_AUDIO)", state.permissions.recordAudio, onRequestMicPermission)
                PermissionRow(
                    "Display Over Other Apps",
                    state.permissions.overlay,
                    { runCatching { context.startActivity(viewModel.overlaySettingsIntent()) } }
                )
                PermissionRow("Notifications", state.permissions.notifications, onRequestNotifPermission)
                PermissionRow("Bluetooth Routing", state.permissions.bluetoothConnect, onRequestBluetoothPermission)
                PermissionRow(
                    "Unrestricted Battery",
                    state.permissions.batteryUnrestricted,
                    { runCatching { context.startActivity(viewModel.batteryIntent()) } }
                )
                PermissionRow(
                    "Usage Access (Optional)",
                    state.permissions.usageAccess,
                    { runCatching { context.startActivity(viewModel.usageAccessIntent()) } }
                )
            }
        }

        // Live Audio Diagnostics
        item {
            val t = state.telemetry
            SettingsCard(title = "Live Audio Diagnostics") {
                DiagRow("Engine State", if (state.engineRunning) "Running" else "Stopped")
                DiagRow("Active Audio API", if (t.isAAudio) "AAudio" else if (state.engineRunning) "OpenSL ES" else "—")
                DiagRow("Sharing Mode", if (!state.engineRunning) "—" else if (t.isExclusive) "Exclusive" else "Shared")
                DiagRow("Sample Rate", if (state.engineRunning) "${t.actualSampleRateHz} Hz${if (t.isResampling) " (resampled for NR)" else ""}" else "—")
                DiagRow("Frames / Burst", if (state.engineRunning) "${t.framesPerBurst} frames" else "—")
                DiagRow("Buffer Size", if (state.engineRunning) "${t.bufferSizeFrames} frames" else "—")
                DiagRow(
                    "Latency Breakdown",
                    if (state.engineRunning) {
                        String.format("%.1f ms total (%.1f stream + %.1f DSP)", t.totalLatencyMs, t.streamLatencyMs, t.dspLatencyMs)
                    } else "—"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Buffer Underruns (XRuns)", style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPillBadge(
                            text = "${t.xRunCount}",
                            containerColor = if (t.xRunCount == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (t.xRunCount == 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                        TextButton(onClick = { viewModel.resetXRuns() }) { Text("Reset") }
                    }
                }
            }
        }

        // Theme, Accessibility & JSON Export/Import
        item {
            SettingsCard(title = "Theme, Accessibility & Presets") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dynamic Color (Android 12+)", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = settings.dynamicColor,
                        onCheckedChange = { on -> viewModel.updateSettings { it.copy(dynamicColor = on) } }
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) },
                            shape = CircleShape
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reduced Motion", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = settings.reducedMotion,
                        onCheckedChange = { on -> viewModel.updateSettings { it.copy(reducedMotion = on) } }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.exportPresets { exportedJson = it } },
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Upload, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import JSON")
                    }
                }
            }
        }
    }

    exportedJson?.let { raw ->
        AlertDialog(
            onDismissRequest = { exportedJson = null },
            title = { Text("Exported Custom Presets") },
            text = {
                OutlinedTextField(
                    value = raw,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("VoxPass Presets", raw))
                    exportedJson = null
                }) { Text("Copy & Close") }
            },
            dismissButton = {
                TextButton(onClick = { exportedJson = null }) { Text("Close") }
            }
        )
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Presets JSON") },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    label = { Text("Paste exported JSON") },
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.importPresets(jsonInput)
                    showImportDialog = false
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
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
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        if (!granted) {
            TextButton(onClick = onAction) { Text("Grant") }
        } else {
            Text(
                "Ready",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
