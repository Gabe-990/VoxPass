package com.voxpass.app.core.audio

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.voxpass.app.core.data.PreferencesRepository
import com.voxpass.app.core.data.PresetRepository
import com.voxpass.app.core.model.AudioDeviceInfo
import com.voxpass.app.core.model.AudioTelemetry
import com.voxpass.app.core.model.BuiltInPresets
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.EngineSettings
import com.voxpass.app.core.model.OverlayConfig
import com.voxpass.app.core.model.RootBridgeStatus
import com.voxpass.app.core.model.RoutingMode
import com.voxpass.app.core.model.VoicePreset
import com.voxpass.app.core.permissions.PermissionManager
import com.voxpass.app.core.util.DspParamBounds
import com.voxpass.app.di.AppScope
import com.voxpass.app.service.VoxPassForegroundService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single authoritative runtime coordinator injected into both the ForegroundService
 * and all Compose ViewModels. Keeps DSP parameter updates lock-free and instant.
 */
@Singleton
class VoxPassEngineManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioEngine: AudioEngineController,
    private val deviceRepository: AudioDeviceRepository,
    private val routingRegistry: AudioRoutingRegistry,
    private val preferences: PreferencesRepository,
    private val presetRepository: PresetRepository,
    private val permissionManager: PermissionManager,
    @AppScope private val appScope: CoroutineScope
) {
    private val _engineRunning = MutableStateFlow(false)
    val engineRunning: StateFlow<Boolean> = _engineRunning.asStateFlow()

    private val _overlayVisible = MutableStateFlow(false)
    val overlayVisible: StateFlow<Boolean> = _overlayVisible.asStateFlow()

    private val _dspConfig = MutableStateFlow(BuiltInPresets.CleanStudio.dsp)
    val dspConfig: StateFlow<DspConfig> = _dspConfig.asStateFlow()

    private val _activePresetId = MutableStateFlow(BuiltInPresets.CleanStudio.id)
    val activePresetId: StateFlow<String> = _activePresetId.asStateFlow()

    private val _engineSettings = MutableStateFlow(EngineSettings())
    val engineSettings: StateFlow<EngineSettings> = _engineSettings.asStateFlow()

    private val _overlayConfig = MutableStateFlow(OverlayConfig())
    val overlayConfig: StateFlow<OverlayConfig> = _overlayConfig.asStateFlow()

    private val _telemetry = MutableStateFlow(AudioTelemetry())
    val telemetry: StateFlow<AudioTelemetry> = _telemetry.asStateFlow()

    private val _waveformSamples = MutableStateFlow(List(32) { 0f })
    val waveformSamples: StateFlow<List<Float>> = _waveformSamples.asStateFlow()

    private val _inputDevices = MutableStateFlow<List<AudioDeviceInfo>>(emptyList())
    val inputDevices: StateFlow<List<AudioDeviceInfo>> = _inputDevices.asStateFlow()

    private val _outputDevices = MutableStateFlow<List<AudioDeviceInfo>>(emptyList())
    val outputDevices: StateFlow<List<AudioDeviceInfo>> = _outputDevices.asStateFlow()

    private val _headsetConnected = MutableStateFlow(false)
    val headsetConnected: StateFlow<Boolean> = _headsetConnected.asStateFlow()

    private val _rootBridgeStatus = MutableStateFlow(RootBridgeStatus())
    val rootBridgeStatus: StateFlow<RootBridgeStatus> = _rootBridgeStatus.asStateFlow()

    private val _previousNonMonitorMode = MutableStateFlow(RoutingMode.HARDWARE_LOOPBACK)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    @Volatile
    private var hydrated = false

    init {
        appScope.launch {
            hydrateFromDisk()
            refreshDevicesAndRoot()
        }
    }

    suspend fun hydrateFromDisk() {
        if (hydrated) return
        val settings = preferences.engineSettings.first()
        val dsp = preferences.activeDspConfig.first().clamped()
        val overlay = preferences.overlayConfig.first().clamped()
        val presetId = preferences.activePresetId.first()
        _engineSettings.value = settings
        _dspConfig.value = dsp
        _overlayConfig.value = overlay
        _activePresetId.value = presetId
        if (settings.routingMode != RoutingMode.SIDETONE_MONITOR) {
            _previousNonMonitorMode.value = settings.routingMode
        }
        audioEngine.pushParams(dsp)
        hydrated = true
    }

    fun refreshDevicesAndRoot() {
        _inputDevices.value = deviceRepository.listInputDevices()
        _outputDevices.value = deviceRepository.listOutputDevices()
        _headsetConnected.value = deviceRepository.isHeadsetConnected()
        _rootBridgeStatus.value = routingRegistry.probeRootStatus(_telemetry.value.ipcClientConnected)
    }

    fun requestStartServiceAndEngine(): Boolean {
        if (!permissionManager.hasRecordAudio()) {
            _events.tryEmit("Grant Microphone permission first.")
            return false
        }
        val intent = Intent(context, VoxPassForegroundService::class.java).apply {
            action = VoxPassForegroundService.ACTION_START_ENGINE
        }
        ContextCompat.startForegroundService(context, intent)
        return true
    }

    fun requestStopService() {
        val intent = Intent(context, VoxPassForegroundService::class.java).apply {
            action = VoxPassForegroundService.ACTION_STOP_ALL
        }
        context.startService(intent)
    }

    fun requestToggleOverlay() {
        if (_overlayVisible.value) {
            setOverlayVisible(false)
            return
        }
        if (!permissionManager.hasOverlay()) {
            _events.tryEmit("Grant Display Over Other Apps permission first.")
            return
        }
        if (!permissionManager.hasRecordAudio()) {
            _events.tryEmit("Grant Microphone permission to launch overlay.")
            return
        }
        val intent = Intent(context, VoxPassForegroundService::class.java).apply {
            action = VoxPassForegroundService.ACTION_SHOW_OVERLAY
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun startNativeEngineSync(): Boolean {
        if (!NativeAudioBridge.isLibraryLoaded) {
            _events.tryEmit("Native DSP library libvoxpass.so failed to load.")
            return false
        }
        val settings = _engineSettings.value
        val dsp = _dspConfig.value
        deviceRepository.activateBluetoothScoIfNeeded(settings.inputDeviceId, settings.outputDeviceId)
        val result = audioEngine.start(settings, dsp)
        if (result != 0) {
            _engineRunning.value = false
            _events.tryEmit("Audio engine start error (code $result).")
            return false
        }
        _engineRunning.value = true
        refreshDevicesAndRoot()
        return true
    }

    fun stopNativeEngineSync() {
        audioEngine.stop()
        _engineRunning.value = false
        _telemetry.value = AudioTelemetry()
        _waveformSamples.value = List(32) { 0f }
        _rootBridgeStatus.value = routingRegistry.probeRootStatus(false)
    }

    fun pollTelemetryOnce(): AudioTelemetry {
        val t = audioEngine.readTelemetry()
        _telemetry.value = t
        val amp = DspParamBounds.dbToMeterFraction(t.outputPeakDb, floorDb = -54f)
        val next = _waveformSamples.value.drop(1) + amp
        _waveformSamples.value = next
        if (_rootBridgeStatus.value.ipcConsumerConnected != t.ipcClientConnected) {
            _rootBridgeStatus.value = _rootBridgeStatus.value.copy(ipcConsumerConnected = t.ipcClientConnected)
        }
        if (!t.running && _engineRunning.value) {
            _engineRunning.value = false
        }
        return t
    }

    fun setOverlayVisible(visible: Boolean) {
        if (visible && !permissionManager.hasOverlay()) {
            _events.tryEmit("Display Over Other Apps permission required.")
            return
        }
        _overlayVisible.value = visible
    }

    fun updateDsp(transform: (DspConfig) -> DspConfig) {
        val updated = transform(_dspConfig.value).clamped()
        _dspConfig.value = updated
        audioEngine.pushParams(updated)
        appScope.launch { preferences.saveActiveDspConfig(updated) }
    }

    fun toggleFilterBypass() {
        val next = !_dspConfig.value.filterEnabled
        _dspConfig.value = _dspConfig.value.copy(filterEnabled = next)
        audioEngine.setFilterEnabled(next)
        appScope.launch { preferences.saveActiveDspConfig(_dspConfig.value) }
    }

    fun toggleNoiseReduction() {
        val next = !_dspConfig.value.nrEnabled
        _dspConfig.value = _dspConfig.value.copy(nrEnabled = next)
        audioEngine.setNoiseReductionEnabled(next)
        appScope.launch { preferences.saveActiveDspConfig(_dspConfig.value) }
    }

    fun toggleMute() {
        val next = !_dspConfig.value.muted
        _dspConfig.value = _dspConfig.value.copy(muted = next)
        audioEngine.setMuted(next)
        appScope.launch { preferences.saveActiveDspConfig(_dspConfig.value) }
    }

    fun toggleMonitorMode() {
        val current = _engineSettings.value.routingMode
        if (current != RoutingMode.SIDETONE_MONITOR) {
            _previousNonMonitorMode.value = current
            if (!deviceRepository.isHeadsetConnected()) {
                _events.tryEmit("Use headphones to prevent acoustic feedback in Monitor mode.")
            }
            updateEngineSettings { it.copy(routingMode = RoutingMode.SIDETONE_MONITOR) }
        } else {
            updateEngineSettings { it.copy(routingMode = _previousNonMonitorMode.value) }
        }
    }

    fun applyPreset(preset: VoicePreset) {
        val keepMuted = _dspConfig.value.muted
        val nextDsp = preset.dsp.clamped().copy(filterEnabled = true, muted = keepMuted)
        _dspConfig.value = nextDsp
        _activePresetId.value = preset.id
        audioEngine.pushParams(nextDsp)
        appScope.launch {
            preferences.saveActiveDspConfig(nextDsp)
            preferences.saveActivePresetId(preset.id)
        }
    }

    fun resetToNeutral() {
        val nextDsp = DspConfig.Neutral.copy(muted = _dspConfig.value.muted)
        _dspConfig.value = nextDsp
        audioEngine.pushParams(nextDsp)
        appScope.launch { preferences.saveActiveDspConfig(nextDsp) }
    }

    fun updateEngineSettings(restartIfRunning: Boolean = true, transform: (EngineSettings) -> EngineSettings) {
        val previous = _engineSettings.value
        val updated = transform(previous)
        if (updated.routingMode != RoutingMode.SIDETONE_MONITOR) {
            _previousNonMonitorMode.value = updated.routingMode
        }
        _engineSettings.value = updated
        appScope.launch { preferences.saveEngineSettings(updated) }

        val needsStreamRestart = restartIfRunning && _engineRunning.value && (
            previous.routingMode != updated.routingMode ||
                previous.inputDeviceId != updated.inputDeviceId ||
                previous.outputDeviceId != updated.outputDeviceId ||
                previous.sampleRateHz != updated.sampleRateHz ||
                previous.framesPerBurst != updated.framesPerBurst ||
                previous.exclusiveMode != updated.exclusiveMode ||
                previous.audioApiOverride != updated.audioApiOverride
            )
        if (needsStreamRestart) {
            appScope.launch { startNativeEngineSync() }
        }
    }

    fun updateOverlayConfig(transform: (OverlayConfig) -> OverlayConfig) {
        val updated = transform(_overlayConfig.value).clamped()
        _overlayConfig.value = updated
        appScope.launch { preferences.saveOverlayConfig(updated) }
    }

    fun resetXRuns() {
        audioEngine.resetXRunCount()
    }

    fun saveCurrentAsPreset(name: String, description: String, colorTagHex: Long) {
        appScope.launch {
            val created = presetRepository.createCustomPreset(name, description, colorTagHex, _dspConfig.value)
            _activePresetId.value = created.id
            preferences.saveActivePresetId(created.id)
            _events.emit("Saved preset \"${created.name}\"")
        }
    }

    fun emitMessage(msg: String) {
        _events.tryEmit(msg)
    }
}
