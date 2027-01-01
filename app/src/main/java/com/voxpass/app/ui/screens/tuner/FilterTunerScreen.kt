package com.voxpass.app.ui.screens.tuner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxpass.app.core.model.NoiseReductionMode
import com.voxpass.app.core.model.PitchQualityMode
import com.voxpass.app.core.model.VoicePreset
import com.voxpass.app.core.util.DspParamBounds
import com.voxpass.app.ui.components.DetentSlider
import com.voxpass.app.ui.components.LevelMeterBar

private val PresetColorPalette = listOf(
    0xFF00A896L,
    0xFF5B6CFAL,
    0xFFE86EA5L,
    0xFFF2994AL,
    0xFF6BCB77L,
    0xFF00C2FFL,
    0xFF9B51E0L
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterTunerScreen(
    viewModel: FilterTunerViewModel,
    bottomClearanceDp: Int
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dsp = state.dsp

    var showSaveDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<VoicePreset?>(null) }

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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Filter Tuner",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { showSaveDialog = true }, shape = CircleShape) {
                        Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Preset")
                    }
                    OutlinedButton(onClick = { viewModel.resetToNeutral() }, shape = CircleShape) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Neutral")
                    }
                }
            }
        }

        // Pitch & Formant Section
        item {
            TunerCard(title = "Pitch & Formant") {
                DetentSlider(
                    label = "Pitch Shift",
                    value = dsp.pitchSemitones,
                    valueRange = -12f..12f,
                    formattedValue = "${if (dsp.pitchSemitones > 0f) "+" else ""}${String.format("%.1f", dsp.pitchSemitones)} st",
                    onValueChange = { v -> viewModel.updateDsp { it.copy(pitchSemitones = v) } }
                )
                DetentSlider(
                    label = "Formant Shift",
                    value = dsp.formantPct,
                    valueRange = -100f..100f,
                    formattedValue = "${if (dsp.formantPct > 0f) "+" else ""}${dsp.formantPct.toInt()}%",
                    snapWindow = 3f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(formantPct = v) } }
                )
                Text("Stretcher Engine", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PitchQualityMode.entries.forEach { mode ->
                        FilterChip(
                            selected = dsp.pitchQualityMode == mode,
                            onClick = { viewModel.updateDsp { it.copy(pitchQualityMode = mode) } },
                            label = { Text(mode.label) },
                            shape = CircleShape
                        )
                    }
                }
                Text(
                    text = dsp.pitchQualityMode.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 3-Band Voice EQ & Input Gain
        item {
            TunerCard(title = "Gain & 3-Band Voice EQ") {
                DetentSlider(
                    label = "Input Gain",
                    value = dsp.inputGainDb,
                    valueRange = -24f..24f,
                    formattedValue = "${if (dsp.inputGainDb > 0f) "+" else ""}${String.format("%.1f", dsp.inputGainDb)} dB",
                    snapWindow = 0.6f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(inputGainDb = v) } }
                )
                DetentSlider(
                    label = "Bass (100 Hz)",
                    value = dsp.eqBassDb,
                    valueRange = -12f..12f,
                    formattedValue = "${if (dsp.eqBassDb > 0f) "+" else ""}${String.format("%.1f", dsp.eqBassDb)} dB",
                    snapWindow = 0.4f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(eqBassDb = v) } }
                )
                DetentSlider(
                    label = "Mid Presence (1.5 kHz)",
                    value = dsp.eqMidDb,
                    valueRange = -12f..12f,
                    formattedValue = "${if (dsp.eqMidDb > 0f) "+" else ""}${String.format("%.1f", dsp.eqMidDb)} dB",
                    snapWindow = 0.4f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(eqMidDb = v) } }
                )
                DetentSlider(
                    label = "Treble / Air (6 kHz)",
                    value = dsp.eqTrebleDb,
                    valueRange = -12f..12f,
                    formattedValue = "${if (dsp.eqTrebleDb > 0f) "+" else ""}${String.format("%.1f", dsp.eqTrebleDb)} dB",
                    snapWindow = 0.4f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(eqTrebleDb = v) } }
                )
                DetentSlider(
                    label = "Dry / Wet Mix",
                    value = dsp.dryWetMix * 100f,
                    valueRange = 0f..100f,
                    detentValue = 100f,
                    snapWindow = 2f,
                    formattedValue = "${(dsp.dryWetMix * 100f).toInt()}%",
                    onValueChange = { v -> viewModel.updateDsp { it.copy(dryWetMix = v / 100f) } }
                )
            }
        }

        // Background Noise Reduction & Gate Panel
        item {
            TunerCard(title = "Noise Reduction & Gate") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("RNNoise v0.2 Suppressor", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "On-device neural denoiser (5 ms click-free bypass)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dsp.nrEnabled,
                        onCheckedChange = { enabled -> viewModel.updateDsp { it.copy(nrEnabled = enabled) } }
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoiseReductionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = dsp.nrMode == mode,
                            onClick = {
                                viewModel.updateDsp {
                                    it.copy(nrMode = mode, nrEnabled = mode != NoiseReductionMode.OFF)
                                }
                            },
                            label = { Text(mode.label) },
                            shape = CircleShape
                        )
                    }
                }

                Text("High-Pass Rumble Filter", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DspParamBounds.VALID_HPF_CUTOFFS_HZ.forEach { hz ->
                        FilterChip(
                            selected = dsp.hpfCutoffHz == hz,
                            onClick = { viewModel.updateDsp { it.copy(hpfCutoffHz = hz) } },
                            label = { Text(if (hz == 0) "Off" else "$hz Hz") },
                            shape = CircleShape
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Noise Gate", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = dsp.gateEnabled,
                        onCheckedChange = { enabled -> viewModel.updateDsp { it.copy(gateEnabled = enabled) } }
                    )
                }

                LevelMeterBar(label = "Live Mic Level vs Gate", peakDb = state.telemetry.inputPeakDb)

                DetentSlider(
                    label = "Gate Threshold",
                    value = dsp.gateThresholdDb,
                    valueRange = -60f..-10f,
                    detentValue = -42f,
                    snapWindow = 1f,
                    formattedValue = "${dsp.gateThresholdDb.toInt()} dB",
                    onValueChange = { v -> viewModel.updateDsp { it.copy(gateThresholdDb = v) } }
                )
                DetentSlider(
                    label = "Gate Attack",
                    value = dsp.gateAttackMs,
                    valueRange = 1f..50f,
                    detentValue = null,
                    formattedValue = "${dsp.gateAttackMs.toInt()} ms",
                    onValueChange = { v -> viewModel.updateDsp { it.copy(gateAttackMs = v) } }
                )
                DetentSlider(
                    label = "Gate Release",
                    value = dsp.gateReleaseMs,
                    valueRange = 20f..500f,
                    detentValue = null,
                    formattedValue = "${dsp.gateReleaseMs.toInt()} ms",
                    onValueChange = { v -> viewModel.updateDsp { it.copy(gateReleaseMs = v) } }
                )
            }
        }

        // Vocal Texture & Modulation
        item {
            TunerCard(title = "Vocal Texture & Modulation") {
                DetentSlider(
                    label = "Ring Mod / Robotize",
                    value = dsp.ringModMix * 100f,
                    valueRange = 0f..100f,
                    formattedValue = "${(dsp.ringModMix * 100f).toInt()}%",
                    snapWindow = 2f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(ringModMix = v / 100f) } }
                )
                if (dsp.ringModMix > 0.01f) {
                    DetentSlider(
                        label = "Ring Mod Carrier",
                        value = dsp.ringModHz,
                        valueRange = 30f..800f,
                        detentValue = null,
                        formattedValue = "${dsp.ringModHz.toInt()} Hz",
                        onValueChange = { v -> viewModel.updateDsp { it.copy(ringModHz = v) } }
                    )
                }
                DetentSlider(
                    label = "Tactical Radio Bandpass",
                    value = dsp.radioMix * 100f,
                    valueRange = 0f..100f,
                    formattedValue = "${(dsp.radioMix * 100f).toInt()}%",
                    snapWindow = 2f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(radioMix = v / 100f) } }
                )
                DetentSlider(
                    label = "Megaphone Saturation",
                    value = dsp.megaphoneMix * 100f,
                    valueRange = 0f..100f,
                    formattedValue = "${(dsp.megaphoneMix * 100f).toInt()}%",
                    snapWindow = 2f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(megaphoneMix = v / 100f) } }
                )
                DetentSlider(
                    label = "Room / Echo Ambience",
                    value = dsp.echoMix * 100f,
                    valueRange = 0f..100f,
                    formattedValue = "${(dsp.echoMix * 100f).toInt()}%",
                    snapWindow = 2f,
                    onValueChange = { v -> viewModel.updateDsp { it.copy(echoMix = v / 100f) } }
                )
            }
        }

        // Custom Presets CRUD list
        if (state.customPresets.isNotEmpty()) {
            item {
                Text("Custom Presets", style = MaterialTheme.typography.titleLarge)
            }
            items(state.customPresets, key = { it.id }) { preset ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(preset.colorTagHex))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                preset.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { renameTarget = preset }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Rename preset")
                        }
                        IconButton(onClick = { viewModel.duplicatePreset(preset) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate preset")
                        }
                        IconButton(onClick = { viewModel.deletePreset(preset.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete preset")
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        SavePresetDialog(
            onDismiss = { showSaveDialog = false },
            onSave = { name, desc, color ->
                viewModel.saveAsPreset(name, desc, color)
                showSaveDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        var selectedColor by remember(target.id) { mutableLongStateOf(target.colorTagHex) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Edit Preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Preset name") },
                        singleLine = true
                    )
                    ColorTagRow(selected = selectedColor, onSelect = { selectedColor = it })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renamePreset(target.id, newName)
                    viewModel.recolorPreset(target.id, selectedColor)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TunerCard(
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
private fun SavePresetDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedColor by remember { mutableLongStateOf(PresetColorPalette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Custom Preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Short note (optional)") },
                    singleLine = true
                )
                ColorTagRow(selected = selectedColor, onSelect = { selectedColor = it })
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.ifBlank { "Custom Voice" }, desc, selectedColor) }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ColorTagRow(selected: Long, onSelect: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PresetColorPalette.forEach { hex ->
            val isSel = hex == selected
            Box(
                modifier = Modifier
                    .size(if (isSel) 30.dp else 24.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .clickable { onSelect(hex) }
            )
        }
    }
}
