package com.voxpass.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxpass.app.core.audio.VoxPassEngineManager
import com.voxpass.app.core.data.PresetRepository
import com.voxpass.app.core.model.AudioDeviceInfo
import com.voxpass.app.core.model.AudioTelemetry
import com.voxpass.app.core.model.EngineSettings
import com.voxpass.app.core.model.RootBridgeStatus
import com.voxpass.app.core.permissions.PermissionManager
import com.voxpass.app.core.permissions.PermissionStatusSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsDiagnosticsUiState(
    val settings: EngineSettings = EngineSettings(),
    val inputDevices: List<AudioDeviceInfo> = emptyList(),
    val outputDevices: List<AudioDeviceInfo> = emptyList(),
    val telemetry: AudioTelemetry = AudioTelemetry(),
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(),
    val rootBridgeStatus: RootBridgeStatus = RootBridgeStatus(),
    val engineRunning: Boolean = false
)

@HiltViewModel
class SettingsDiagnosticsViewModel @Inject constructor(
    private val engineManager: VoxPassEngineManager,
    private val permissionManager: PermissionManager,
    private val presetRepository: PresetRepository
) : ViewModel() {

    private val permissionsTick = MutableStateFlow(permissionManager.snapshot())

    val uiState: StateFlow<SettingsDiagnosticsUiState> = combine(
        engineManager.engineSettings,
        engineManager.inputDevices,
        engineManager.outputDevices,
        engineManager.telemetry,
        permissionsTick,
        engineManager.rootBridgeStatus,
        engineManager.engineRunning
    ) { values ->
        val settings = values[0] as EngineSettings
        @Suppress("UNCHECKED_CAST")
        val inputs = values[1] as List<AudioDeviceInfo>
        @Suppress("UNCHECKED_CAST")
        val outputs = values[2] as List<AudioDeviceInfo>
        val telemetry = values[3] as AudioTelemetry
        val perms = values[4] as PermissionStatusSnapshot
        val root = values[5] as RootBridgeStatus
        val running = values[6] as Boolean

        SettingsDiagnosticsUiState(
            settings = settings,
            inputDevices = inputs,
            outputDevices = outputs,
            telemetry = telemetry,
            permissions = perms,
            rootBridgeStatus = root,
            engineRunning = running
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsDiagnosticsUiState())

    fun refreshStatus() {
        permissionsTick.value = permissionManager.snapshot()
        engineManager.refreshDevicesAndRoot()
    }

    fun updateSettings(transform: (EngineSettings) -> EngineSettings) {
        engineManager.updateEngineSettings(restartIfRunning = true, transform = transform)
    }

    fun resetXRuns() = engineManager.resetXRunCount()

    fun overlaySettingsIntent() = permissionManager.overlaySettingsIntent()
    fun batteryIntent() = permissionManager.batteryOptimizationIntent()
    fun usageAccessIntent() = permissionManager.usageAccessIntent()
    fun appDetailsIntent() = permissionManager.appDetailsIntent()

    fun exportPresets(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val jsonStr = presetRepository.exportCustomPresetsJson()
            onReady(jsonStr)
        }
    }

    fun importPresets(rawJson: String) {
        viewModelScope.launch {
            presetRepository.importPresetsJson(rawJson)
                .onSuccess { count -> engineManager.emitMessage("Imported $count custom preset(s).") }
                .onFailure { err -> engineManager.emitMessage("Import failed: ${err.message ?: "invalid JSON"}") }
        }
    }
}
