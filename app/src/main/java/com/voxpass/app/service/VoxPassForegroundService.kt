package com.voxpass.app.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.voxpass.app.MainActivity
import com.voxpass.app.core.audio.VoxPassEngineManager
import com.voxpass.app.core.data.OverlayUsageDetector
import com.voxpass.app.core.data.PresetRepository
import com.voxpass.app.core.permissions.PermissionManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Sticky foreground service (`foregroundServiceType="microphone|specialUse"`) keeping
 * the native Oboe DSP engine and floating overlay alive across games, calls, and apps.
 */
@AndroidEntryPoint
class VoxPassForegroundService : Service() {

    @Inject lateinit var engineManager: VoxPassEngineManager
    @Inject lateinit var presetRepository: PresetRepository
    @Inject lateinit var permissionManager: PermissionManager
    @Inject lateinit var usageDetector: OverlayUsageDetector

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayController: OverlayWindowController? = null
    private var telemetryJob: Job? = null
    private var usageWatcherJob: Job? = null
    private var lastNotifSignature: String = ""

    override fun onCreate() {
        super.onCreate()
        ServiceNotificationHelper.ensureChannel(this)
        overlayController = OverlayWindowController(
            context = this,
            scope = serviceScope,
            engineManager = engineManager,
            presetRepository = presetRepository,
            onOpenFullApp = {
                startActivity(
                    Intent(this, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                )
            },
            onDismissOverlay = {
                engineManager.setOverlayVisible(false)
                overlayController?.hide()
            }
        )

        serviceScope.launch {
            engineManager.overlayVisible.collect { visible ->
                if (visible && permissionManager.hasOverlay()) {
                    overlayController?.show()
                } else {
                    overlayController?.hide()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!permissionManager.hasRecordAudio()) {
            stopSelf()
            return START_NOT_STICKY
        }

        promoteToForeground()

        when (intent?.action) {
            ACTION_STOP_ALL -> {
                stopAllAndExit()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_BYPASS -> {
                engineManager.toggleFilterBypass()
                refreshNotification(force = true)
            }
            ACTION_TOGGLE_OVERLAY -> {
                if (permissionManager.hasOverlay()) {
                    engineManager.setOverlayVisible(!engineManager.overlayVisible.value)
                }
            }
            ACTION_SHOW_OVERLAY -> {
                if (permissionManager.hasOverlay()) {
                    engineManager.setOverlayVisible(true)
                }
                if (!engineManager.engineRunning.value) {
                    startEngineLoop()
                }
            }
            ACTION_START_ENGINE, null -> {
                startEngineLoop()
                if (engineManager.overlayConfig.value.autoStartWithEngine && permissionManager.hasOverlay()) {
                    engineManager.setOverlayVisible(true)
                }
            }
        }

        ensureUsageWatcher()
        return START_STICKY
    }

    private fun promoteToForeground() {
        val dsp = engineManager.dspConfig.value
        val notif = ServiceNotificationHelper.buildNotification(
            context = this,
            presetName = "Starting engine...",
            filterEnabled = dsp.filterEnabled,
            muted = dsp.muted,
            latencyMs = engineManager.telemetry.value.totalLatencyMs
        )
        val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            ServiceNotificationHelper.NOTIFICATION_ID,
            notif,
            types
        )
    }

    private fun startEngineLoop() {
        serviceScope.launch {
            engineManager.hydrateFromDisk()
            if (!engineManager.engineRunning.value) {
                engineManager.startNativeEngineSync()
            }
            refreshNotification(force = true)
        }

        if (telemetryJob?.isActive == true) return
        telemetryJob = serviceScope.launch {
            var tick = 0
            while (isActive) {
                val t = engineManager.pollTelemetryOnce()
                tick++
                if (tick % 30 == 0) {
                    refreshNotification(force = false, latencyMs = t.totalLatencyMs)
                }
                delay(33L) // ~30 Hz smooth UI meters & VAD ring
            }
        }
    }

    private fun ensureUsageWatcher() {
        if (usageWatcherJob?.isActive == true) return
        usageWatcherJob = serviceScope.launch {
            while (isActive) {
                val cfg = engineManager.overlayConfig.value
                if (cfg.autoShowForSelectedApps &&
                    cfg.triggerPackageNames.isNotEmpty() &&
                    permissionManager.hasUsageStatsAccess() &&
                    permissionManager.hasOverlay()
                ) {
                    val fgPkg = usageDetector.getCurrentForegroundPackage()
                    if (fgPkg != null && fgPkg != packageName) {
                        val shouldShow = fgPkg in cfg.triggerPackageNames
                        if (shouldShow != engineManager.overlayVisible.value) {
                            engineManager.setOverlayVisible(shouldShow)
                        }
                    }
                }
                delay(1500L)
            }
        }
    }

    private fun refreshNotification(force: Boolean, latencyMs: Float = engineManager.telemetry.value.totalLatencyMs) {
        serviceScope.launch {
            val presets = presetRepository.allPresets.first()
            val presetName = presets.firstOrNull { it.id == engineManager.activePresetId.value }?.name
                ?: "Custom"
            val dsp = engineManager.dspConfig.value
            val sig = "$presetName|${dsp.filterEnabled}|${dsp.muted}|${latencyMs.toInt()}"
            if (force || sig != lastNotifSignature) {
                lastNotifSignature = sig
                ServiceNotificationHelper.updateNotification(
                    context = this@VoxPassForegroundService,
                    presetName = presetName,
                    filterEnabled = dsp.filterEnabled,
                    muted = dsp.muted,
                    latencyMs = latencyMs
                )
            }
        }
    }

    private fun stopAllAndExit() {
        telemetryJob?.cancel()
        usageWatcherJob?.cancel()
        engineManager.setOverlayVisible(false)
        engineManager.stopNativeEngineSync()
        overlayController?.destroy()
        overlayController = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        telemetryJob?.cancel()
        usageWatcherJob?.cancel()
        engineManager.setOverlayVisible(false)
        engineManager.stopNativeEngineSync()
        overlayController?.destroy()
        overlayController = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_ENGINE = "com.voxpass.app.action.START_ENGINE"
        const val ACTION_STOP_ALL = "com.voxpass.app.action.STOP_ALL"
        const val ACTION_TOGGLE_BYPASS = "com.voxpass.app.action.TOGGLE_BYPASS"
        const val ACTION_TOGGLE_OVERLAY = "com.voxpass.app.action.TOGGLE_OVERLAY"
        const val ACTION_SHOW_OVERLAY = "com.voxpass.app.action.SHOW_OVERLAY"
    }
}
