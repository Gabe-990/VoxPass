package com.voxpass.app.ui.screens.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxpass.app.core.audio.VoxPassEngineManager
import com.voxpass.app.core.data.PresetRepository
import com.voxpass.app.core.model.AudioTelemetry
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.RoutingMode
import com.voxpass.app.core.model.VoicePreset
import com.voxpass.app.core.permissions.PermissionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class StudioUiState(
    val engineRunning: Boolean = false,
    val overlayVisible: Boolean = false,
    val dsp: DspConfig = DspConfig.Neutral,
    val activePresetId: String = "",
    val presets: List<VoicePreset> = emptyList(),
    val telemetry: AudioTelemetry = AudioTelemetry(),
    val waveform: List<Float> = emptyList(),
    val routingMode: RoutingMode = RoutingMode.SIDETONE_MONITOR,
    val headsetConnected: Boolean = false,
    val hasMicPermission: Boolean = false,
    val hasOverlayPermission: Boolean = false
)

@HiltViewModel
class StudioViewModel @Inject constructor(
    private val engineManager: VoxPassEngineManager,
    presetRepository: PresetRepository,
    private val permissionManager: PermissionManager
) : ViewModel() {

    val uiState: StateFlow<StudioUiState> = combine(
        engineManager.engineRunning,
        engineManager.overlayVisible,
        engineManager.dspConfig,
        engineManager.activePresetId,
        presetRepository.allPresets,
        engineManager.telemetry,
        engineManager.waveformSamples,
        engineManager.engineSettings,
        engineManager.headsetConnected
    ) { values ->
        val running = values[0] as Boolean
        val overlay = values[1] as Boolean
        val dsp = values[2] as DspConfig
        val activeId = values[3] as String
        @Suppress("UNCHECKED_CAST")
        val presets = values[4] as List<VoicePreset>
        val telemetry = values[5] as AudioTelemetry
        @Suppress("UNCHECKED_CAST")
        val waveform = values[6] as List<Float>
        val settings = values[7] as com.voxpass.app.core.model.EngineSettings
        val headset = values[8] as Boolean

        StudioUiState(
            engineRunning = running,
            overlayVisible = overlay,
            dsp = dsp,
            activePresetId = activeId,
            presets = presets,
            telemetry = telemetry,
            waveform = waveform,
            routingMode = settings.routingMode,
            headsetConnected = headset,
            hasMicPermission = permissionManager.hasRecordAudio(),
            hasOverlayPermission = permissionManager.hasOverlay()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioUiState())

    fun toggleEngine(): Boolean {
        return if (engineManager.engineRunning.value) {
            engineManager.requestStopService()
            true
        } else {
            engineManager.requestStartServiceAndEngine()
        }
    }

    fun toggleOverlay() {
        if (!permissionManager.hasOverlay()) {
            engineManager.emitMessage("Open Permissions in Settings to allow Display Over Other Apps.")
            return
        }
        engineManager.requestToggleOverlay()
    }

    fun toggleBypass() = engineManager.toggleFilterBypass()
    fun toggleNoiseReduction() = engineManager.toggleNoiseReduction()
    fun toggleMute() = engineManager.toggleMute()
    fun toggleMonitorMode() = engineManager.toggleMonitorMode()
    fun selectPreset(preset: VoicePreset) = engineManager.applyPreset(preset)
    fun openOverlayPermissionIntent() = permissionManager.overlaySettingsIntent()
}
