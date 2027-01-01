package com.voxpass.app.core.audio

import com.voxpass.app.core.model.RootBridgeStatus
import com.voxpass.app.core.model.RoutingMode
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Clean Kotlin routing abstraction mirroring the native C++ `AudioRoutingBackend`.
 * Performs honest platform checks for Root/Magisk Mode 2 availability.
 */
interface AudioRoutingBackend {
    val mode: RoutingMode
    val requiresOutputDevice: Boolean
    fun probeAvailability(): Boolean
}

class HardwareLoopbackBackend : AudioRoutingBackend {
    override val mode = RoutingMode.HARDWARE_LOOPBACK
    override val requiresOutputDevice = true
    override fun probeAvailability(): Boolean = true
}

class RootVirtualMicBridgeBackend : AudioRoutingBackend {
    override val mode = RoutingMode.ROOT_VIRTUAL_MIC_IPC
    override val requiresOutputDevice = false

    override fun probeAvailability(): Boolean = probeStatus().rootBinaryPresent

    fun probeStatus(ipcConnected: Boolean = false): RootBridgeStatus {
        val suPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/magisk"
        )
        val hasRoot = suPaths.any { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
        val moduleInstalled = runCatching {
            File("/data/adb/modules/voxpass_hal_bridge/module.prop").exists()
        }.getOrDefault(false)
        return RootBridgeStatus(
            rootBinaryPresent = hasRoot,
            magiskModuleInstalled = moduleInstalled,
            ipcConsumerConnected = ipcConnected
        )
    }
}

class SidetoneMonitorBackend : AudioRoutingBackend {
    override val mode = RoutingMode.SIDETONE_MONITOR
    override val requiresOutputDevice = true
    override fun probeAvailability(): Boolean = true
}

@Singleton
class AudioRoutingRegistry @Inject constructor() {
    val rootBackend = RootVirtualMicBridgeBackend()
    private val backends: Map<RoutingMode, AudioRoutingBackend> = mapOf(
        RoutingMode.HARDWARE_LOOPBACK to HardwareLoopbackBackend(),
        RoutingMode.ROOT_VIRTUAL_MIC_IPC to rootBackend,
        RoutingMode.SIDETONE_MONITOR to SidetoneMonitorBackend()
    )

    fun backendFor(mode: RoutingMode): AudioRoutingBackend =
        backends[mode] ?: SidetoneMonitorBackend()

    fun probeRootStatus(ipcConnected: Boolean): RootBridgeStatus =
        rootBackend.probeStatus(ipcConnected)
}
