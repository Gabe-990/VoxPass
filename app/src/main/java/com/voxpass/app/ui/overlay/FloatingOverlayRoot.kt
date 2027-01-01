package com.voxpass.app.ui.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voxpass.app.core.model.AudioTelemetry
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.NoiseReductionMode
import com.voxpass.app.core.model.OverlayConfig
import com.voxpass.app.core.model.OverlayGestureAction
import com.voxpass.app.core.model.RoutingMode
import com.voxpass.app.core.model.VoicePreset
import com.voxpass.app.core.util.DspParamBounds
import com.voxpass.app.ui.components.DetentSlider
import com.voxpass.app.ui.components.StatusPillBadge
import com.voxpass.app.ui.components.WaveformSparkline
import com.voxpass.app.ui.components.presetIconFor
import kotlinx.coroutines.delay

@Composable
fun FloatingOverlayRoot(
    dsp: DspConfig,
    presets: List<VoicePreset>,
    activePresetId: String,
    telemetry: AudioTelemetry,
    waveform: List<Float>,
    overlayConfig: OverlayConfig,
    routingMode: RoutingMode,
    onDragDelta: (Float, Float) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: (Boolean) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    onToggleFilter: () -> Unit,
    onToggleNr: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleMonitor: () -> Unit,
    onSelectPreset: (VoicePreset) -> Unit,
    onUpdateDsp: ((DspConfig) -> DspConfig) -> Unit,
    onOpenFullApp: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    var pinned by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isDimmed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }

    val activePreset = presets.firstOrNull { it.id == activePresetId }

    LaunchedEffect(expanded, isDragging, interactionTick, overlayConfig.autoFadeDelaySec, pinned) {
        isDimmed = false
        if (!expanded && !isDragging && !pinned) {
            delay(overlayConfig.autoFadeDelaySec * 1000L)
            isDimmed = true
        }
    }

    val targetAlpha by animateFloatAsState(
        targetValue = if (isDimmed && !expanded) overlayConfig.idleOpacity else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f),
        label = "overlay_alpha"
    )

    AnimatedContent(
        targetState = expanded,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "overlay_expand_morph"
    ) { isExpanded ->
        if (!isExpanded) {
            CollapsedFloatingPill(
                dsp = dsp,
                activePreset = activePreset,
                telemetry = telemetry,
                pillDiameterDp = overlayConfig.pillSize.diameterDp,
                modifier = Modifier
                    .alpha(targetAlpha)
                    .pointerInput(overlayConfig.doubleTapAction) {
                        detectTapGestures(
                            onTap = {
                                interactionTick++
                                expanded = true
                                onExpandedChange(true)
                            },
                            onDoubleTap = {
                                interactionTick++
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (overlayConfig.doubleTapAction) {
                                    OverlayGestureAction.TOGGLE_FILTER_BYPASS -> onToggleFilter()
                                    OverlayGestureAction.TOGGLE_MUTE -> onToggleMute()
                                    OverlayGestureAction.TOGGLE_NR -> onToggleNr()
                                    OverlayGestureAction.OPEN_FULL_APP -> onOpenFullApp()
                                }
                            },
                            onLongPress = {
                                interactionTick++
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleMute()
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                interactionTick++
                                onDragStart()
                            },
                            onDragEnd = {
                                isDragging = false
                                interactionTick++
                                onDragEnd(false)
                            },
                            onDragCancel = {
                                isDragging = false
                                onDragEnd(false)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount.x, dragAmount.y)
                            }
                        )
                    }
            )
        } else {
            ExpandedQuickControlCard(
                dsp = dsp,
                presets = presets,
                activePresetId = activePresetId,
                telemetry = telemetry,
                waveform = waveform,
                routingMode = routingMode,
                pinned = pinned,
                onTogglePin = {
                    pinned = !pinned
                    interactionTick++
                },
                onCollapse = {
                    expanded = false
                    interactionTick++
                    onExpandedChange(false)
                },
                onToggleFilter = {
                    interactionTick++
                    onToggleFilter()
                },
                onToggleNr = {
                    interactionTick++
                    onToggleNr()
                },
                onToggleMute = {
                    interactionTick++
                    onToggleMute()
                },
                onToggleMonitor = {
                    interactionTick++
                    onToggleMonitor()
                },
                onSelectPreset = {
                    interactionTick++
                    onSelectPreset(it)
                },
                onUpdateDsp = {
                    interactionTick++
                    onUpdateDsp(it)
                },
                onOpenFullApp = {
                    expanded = false
                    onExpandedChange(false)
                    onOpenFullApp()
                }
            )
        }
    }
}

@Composable
fun CollapsedFloatingPill(
    dsp: DspConfig,
    activePreset: VoicePreset?,
    telemetry: AudioTelemetry,
    pillDiameterDp: Int,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = when {
            dsp.muted -> MaterialTheme.colorScheme.errorContainer
            !dsp.filterEnabled -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        label = "pill_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            dsp.muted -> MaterialTheme.colorScheme.onErrorContainer
            !dsp.filterEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        },
        label = "pill_fg"
    )
    val amp = DspParamBounds.dbToMeterFraction(telemetry.outputPeakDb, floorDb = -52f)
    val pulseScale by animateFloatAsState(
        targetValue = if (telemetry.vadActive && !dsp.muted) 1f + (amp * 0.08f) else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "pill_pulse"
    )
    val ringColor = when {
        dsp.muted -> MaterialTheme.colorScheme.error
        telemetry.vadActive && dsp.filterEnabled -> Color(activePreset?.colorTagHex ?: 0xFF6CF0D6)
        dsp.filterEnabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier
            .size(pillDiameterDp.dp)
            .scale(pulseScale),
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 10.dp,
        tonalElevation = 6.dp,
        border = BorderStroke(
            width = if (telemetry.vadActive && !dsp.muted) 3.dp else 1.5.dp,
            color = ringColor
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = when {
                    dsp.muted -> Icons.Rounded.MicOff
                    activePreset != null -> presetIconFor(activePreset.iconKey)
                    else -> Icons.Rounded.Mic
                },
                contentDescription = "VoxPass floating controller",
                modifier = Modifier.size((pillDiameterDp * 0.44f).dp)
            )
        }
    }
}

@Composable
fun ExpandedQuickControlCard(
    dsp: DspConfig,
    presets: List<VoicePreset>,
    activePresetId: String,
    telemetry: AudioTelemetry,
    waveform: List<Float>,
    routingMode: RoutingMode,
    pinned: Boolean,
    onTogglePin: () -> Unit,
    onCollapse: () -> Unit,
    onToggleFilter: () -> Unit,
    onToggleNr: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleMonitor: () -> Unit,
    onSelectPreset: (VoicePreset) -> Unit,
    onUpdateDsp: ((DspConfig) -> DspConfig) -> Unit,
    onOpenFullApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    var slidersExpanded by remember { mutableStateOf(false) }
    val activePreset = presets.firstOrNull { it.id == activePresetId }
    val latencyLabel = if (telemetry.totalLatencyMs > 0.1f) {
        "${telemetry.totalLatencyMs.toInt()} ms"
    } else {
        "— ms"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 14.dp,
        tonalElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Preset name, waveform, latency badge, Pin, Collapse
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activePreset?.name ?: "Custom",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPillBadge(
                            text = latencyLabel,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (telemetry.vadActive && !dsp.muted) {
                            StatusPillBadge(
                                text = "VOICE",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                WaveformSparkline(
                    samples = waveform.takeLast(16),
                    modifier = Modifier
                        .width(68.dp)
                        .height(28.dp)
                )
                IconButton(onClick = onTogglePin, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = if (pinned) "Unpin overlay" else "Pin overlay",
                        tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onCollapse, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.CloseFullscreen,
                        contentDescription = "Collapse overlay",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Quick Toggles Row (Material 3 Expressive ButtonGroup)
            ButtonGroup(
                overflowIndicator = { menuState ->
                    ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = dsp.filterEnabled,
                            onCheckedChange = { onToggleFilter() },
                            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Filter", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    menuContent = { state ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Filter") },
                            onClick = { onToggleFilter(); state.dismiss() }
                        )
                    }
                )
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = dsp.nrEnabled && dsp.nrMode != NoiseReductionMode.OFF,
                            onCheckedChange = { onToggleNr() },
                            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.NoiseAware, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("NR", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    menuContent = { state ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Noise Reduction") },
                            onClick = { onToggleNr(); state.dismiss() }
                        )
                    }
                )
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = dsp.muted,
                            onCheckedChange = { onToggleMute() },
                            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                            colors = ToggleButtonDefaults.toggleButtonColors(
                                checkedContainerColor = MaterialTheme.colorScheme.error,
                                checkedContentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                if (dsp.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Mute", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    menuContent = { state ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Mute") },
                            onClick = { onToggleMute(); state.dismiss() }
                        )
                    }
                )
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = routingMode == RoutingMode.SIDETONE_MONITOR,
                            onCheckedChange = { onToggleMonitor() },
                            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Hear", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    menuContent = { state ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Monitor") },
                            onClick = { onToggleMonitor(); state.dismiss() }
                        )
                    }
                )
            }

            // Preset Quick Carousel
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(presets, key = { it.id }) { preset ->
                    val selected = preset.id == activePresetId
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.name, maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                presetIconFor(preset.iconKey),
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                            )
                        },
                        shape = CircleShape
                    )
                }
            }

            // Collapsible Live Mini Sliders
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { slidersExpanded = !slidersExpanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Quick Tune Sliders", style = MaterialTheme.typography.labelLarge)
                Icon(
                    if (slidersExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = slidersExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DetentSlider(
                        label = "Pitch",
                        value = dsp.pitchSemitones,
                        valueRange = -12f..12f,
                        formattedValue = "${if (dsp.pitchSemitones > 0f) "+" else ""}${String.format("%.1f", dsp.pitchSemitones)} st",
                        onValueChange = { v -> onUpdateDsp { it.copy(pitchSemitones = v) } }
                    )
                    DetentSlider(
                        label = "Formant",
                        value = dsp.formantPct,
                        valueRange = -100f..100f,
                        formattedValue = "${if (dsp.formantPct > 0f) "+" else ""}${dsp.formantPct.toInt()}%",
                        snapWindow = 3f,
                        onValueChange = { v -> onUpdateDsp { it.copy(formantPct = v) } }
                    )
                    DetentSlider(
                        label = "Input Gain",
                        value = dsp.inputGainDb,
                        valueRange = -24f..24f,
                        formattedValue = "${if (dsp.inputGainDb > 0f) "+" else ""}${String.format("%.1f", dsp.inputGainDb)} dB",
                        snapWindow = 0.6f,
                        onValueChange = { v -> onUpdateDsp { it.copy(inputGainDb = v) } }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NoiseReductionMode.entries.forEach { mode ->
                            FilterChip(
                                selected = dsp.nrMode == mode,
                                onClick = {
                                    onUpdateDsp {
                                        it.copy(nrMode = mode, nrEnabled = mode != NoiseReductionMode.OFF)
                                    }
                                },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            // Footer: Open Full App
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onOpenFullApp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        "Open Full App",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
