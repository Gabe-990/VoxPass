package com.voxpass.app.ui.screens.overlayconfig

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxpass.app.core.audio.VoxPassEngineManager
import com.voxpass.app.core.data.LaunchableAppInfo
import com.voxpass.app.core.data.OverlayUsageDetector
import com.voxpass.app.core.data.PresetRepository
import com.voxpass.app.core.model.AudioTelemetry
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.OverlayConfig
import com.voxpass.app.core.model.VoicePreset
import com.voxpass.app.core.permissions.PermissionManager
import com.voxpass.app.di.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OverlayCustomizerUiState(
    val overlayConfig: OverlayConfig = OverlayConfig(),
    val overlayVisible: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasUsageAccess: Boolean = false,
    val dsp: DspConfig = DspConfig.Neutral,
    val activePreset: VoicePreset? = null,
    val telemetry: AudioTelemetry = AudioTelemetry(),
    val installedApps: List<LaunchableAppInfo> = emptyList()
)

@HiltViewModel
class OverlayCustomizerViewModel @Inject constructor(
    private val engineManager: VoxPassEngineManager,
    private val permissionManager: PermissionManager,
    private val usageDetector: OverlayUsageDetector,
    presetRepository: PresetRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val installedApps = MutableStateFlow<List<LaunchableAppInfo>>(emptyList())

    val uiState: StateFlow<OverlayCustomizerUiState> = combine(
        engineManager.overlayConfig,
        engineManager.overlayVisible,
        engineManager.dspConfig,
        engineManager.activePresetId,
        presetRepository.allPresets,
        engineManager.telemetry,
        installedApps
    ) { values ->
        val cfg = values[0] as OverlayConfig
        val visible = values[1] as Boolean
        val dsp = values[2] as DspConfig
        val presetId = values[3] as String
        @Suppress("UNCHECKED_CAST")
        val presets = values[4] as List<VoicePreset>
        val telemetry = values[5] as AudioTelemetry
        @Suppress("UNCHECKED_CAST")
        val apps = values[6] as List<LaunchableAppInfo>

        OverlayCustomizerUiState(
            overlayConfig = cfg,
            overlayVisible = visible,
            hasOverlayPermission = permissionManager.hasOverlay(),
            hasUsageAccess = permissionManager.hasUsageStatsAccess(),
            dsp = dsp,
            activePreset = presets.firstOrNull { it.id == presetId },
            telemetry = telemetry,
            installedApps = apps
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OverlayCustomizerUiState())

    init {
        viewModelScope.launch(ioDispatcher) {
            installedApps.value = usageDetector.listInstalledUserApps()
        }
    }

    fun updateOverlayConfig(transform: (OverlayConfig) -> OverlayConfig) {
        engineManager.updateOverlayConfig(transform)
    }

    fun toggleAppTrigger(packageName: String) {
        engineManager.updateOverlayConfig { cfg ->
            val next = if (packageName in cfg.triggerPackageNames) {
                cfg.triggerPackageNames - packageName
            } else {
                cfg.triggerPackageNames + packageName
            }
            cfg.copy(triggerPackageNames = next)
        }
    }

    fun toggleOverlayLive() = engineManager.requestToggleOverlay()
    fun overlaySettingsIntent() = permissionManager.overlaySettingsIntent()
    fun usageAccessIntent() = permissionManager.usageAccessIntent()
}
