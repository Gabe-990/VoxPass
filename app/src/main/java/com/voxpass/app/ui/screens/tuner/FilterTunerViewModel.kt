package com.voxpass.app.ui.screens.tuner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxpass.app.core.audio.VoxPassEngineManager
import com.voxpass.app.core.data.PresetRepository
import com.voxpass.app.core.model.AudioTelemetry
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.VoicePreset
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FilterTunerUiState(
    val dsp: DspConfig = DspConfig.Neutral,
    val telemetry: AudioTelemetry = AudioTelemetry(),
    val customPresets: List<VoicePreset> = emptyList(),
    val activePresetId: String = ""
)

@HiltViewModel
class FilterTunerViewModel @Inject constructor(
    private val engineManager: VoxPassEngineManager,
    private val presetRepository: PresetRepository
) : ViewModel() {

    val uiState: StateFlow<FilterTunerUiState> = combine(
        engineManager.dspConfig,
        engineManager.telemetry,
        presetRepository.customPresets,
        engineManager.activePresetId
    ) { dsp, telemetry, custom, activeId ->
        FilterTunerUiState(
            dsp = dsp,
            telemetry = telemetry,
            customPresets = custom,
            activePresetId = activeId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FilterTunerUiState())

    fun updateDsp(transform: (DspConfig) -> DspConfig) = engineManager.updateDsp(transform)
    fun resetToNeutral() = engineManager.resetToNeutral()
    fun saveAsPreset(name: String, description: String, colorTagHex: Long) {
        engineManager.saveCurrentAsPreset(name, description, colorTagHex)
    }
    fun renamePreset(id: String, name: String) {
        viewModelScope.launch { presetRepository.renameCustomPreset(id, name) }
    }
    fun duplicatePreset(preset: VoicePreset) {
        viewModelScope.launch { presetRepository.duplicatePreset(preset) }
    }
    fun recolorPreset(id: String, colorTagHex: Long) {
        viewModelScope.launch { presetRepository.recolorCustomPreset(id, colorTagHex) }
    }
    fun deletePreset(id: String) {
        viewModelScope.launch { presetRepository.deleteCustomPreset(id) }
    }
}
