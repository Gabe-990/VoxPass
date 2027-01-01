package com.voxpass.app.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class RoutingMode(val nativeValue: Int, val label: String, val shortLabel: String, val summary: String) {
    HARDWARE_LOOPBACK(
        0,
        "External Audio Output",
        "Hardware",
        "Processes the microphone and sends audio to a physical output. To feed another app, compatible external loopback/mixer hardware and Android input selection are required; this mode alone does not replace the microphone."
    ),
    ROOT_VIRTUAL_MIC_IPC(
        1,
        "Root Virtual-Mic IPC (Developer Prototype)",
        "Root Prototype",
        "Experimental PCM IPC endpoint only. The companion HAL consumer is a stub; this is not a working system-wide microphone and is not verified with Roblox."
    ),
    SIDETONE_MONITOR(
        2,
        "Live Sidetone / Monitor",
        "Monitor",
        "Plays processed audio for monitoring. It does not send processed audio to another app's microphone."
    )
}

@Serializable
enum class AudioApiOverride(val nativeValue: Int, val label: String) {
    AUTO(0, "Auto (AAudio preferred)"),
    AAUDIO(1, "AAudio"),
    OPENSL_ES(2, "OpenSL ES")
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

@Serializable
data class EngineSettings(
    val routingMode: RoutingMode = RoutingMode.SIDETONE_MONITOR,
    val inputDeviceId: Int = 0,
    val outputDeviceId: Int = 0,
    val sampleRateHz: Int = 48000,
    val framesPerBurst: Int = 0, // 0 = Auto
    val exclusiveMode: Boolean = true,
    val audioApiOverride: AudioApiOverride = AudioApiOverride.AUTO,
    val dynamicColor: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val reducedMotion: Boolean = false
)

data class AudioDeviceInfo(
    val id: Int,
    val name: String,
    val typeLabel: String,
    val isInput: Boolean,
    val isBuiltInSpeaker: Boolean = false,
    val isBluetooth: Boolean = false
)

data class AudioTelemetry(
    val inputPeakDb: Float = -90f,
    val outputPeakDb: Float = -90f,
    val inputRmsDb: Float = -90f,
    val outputRmsDb: Float = -90f,
    val nrGainReductionDb: Float = 0f,
    val vadProbability: Float = 0f,
    val vadActive: Boolean = false,
    val totalLatencyMs: Float = 0f,
    val streamLatencyMs: Float = 0f,
    val dspLatencyMs: Float = 0f,
    val actualSampleRateHz: Int = 48000,
    val framesPerBurst: Int = 0,
    val bufferSizeFrames: Int = 0,
    val xRunCount: Int = 0,
    val isAAudio: Boolean = false,
    val isExclusive: Boolean = false,
    val isResampling: Boolean = false,
    val ipcClientConnected: Boolean = false,
    val running: Boolean = false
) {
    companion object {
        const val TELEMETRY_FLOAT_COUNT = 14
        const val FLAG_AAUDIO = 1 shl 0
        const val FLAG_EXCLUSIVE = 1 shl 1
        const val FLAG_RESAMPLING = 1 shl 2
        const val FLAG_IPC_CLIENT = 1 shl 3
        const val FLAG_RUNNING = 1 shl 4

        fun fromNative(data: FloatArray, flags: Int): AudioTelemetry = AudioTelemetry(
            inputPeakDb = data.getOrElse(0) { -90f },
            outputPeakDb = data.getOrElse(1) { -90f },
            inputRmsDb = data.getOrElse(2) { -90f },
            outputRmsDb = data.getOrElse(3) { -90f },
            nrGainReductionDb = data.getOrElse(4) { 0f },
            vadProbability = data.getOrElse(5) { 0f },
            vadActive = data.getOrElse(6) { 0f } >= 0.5f,
            totalLatencyMs = data.getOrElse(7) { 0f },
            streamLatencyMs = data.getOrElse(8) { 0f },
            dspLatencyMs = data.getOrElse(9) { 0f },
            actualSampleRateHz = data.getOrElse(10) { 48000f }.toInt(),
            framesPerBurst = data.getOrElse(11) { 0f }.toInt(),
            bufferSizeFrames = data.getOrElse(12) { 0f }.toInt(),
            xRunCount = data.getOrElse(13) { 0f }.toInt(),
            isAAudio = (flags and FLAG_AAUDIO) != 0,
            isExclusive = (flags and FLAG_EXCLUSIVE) != 0,
            isResampling = (flags and FLAG_RESAMPLING) != 0,
            ipcClientConnected = (flags and FLAG_IPC_CLIENT) != 0,
            running = (flags and FLAG_RUNNING) != 0
        )
    }
}

data class RootBridgeStatus(
    val rootBinaryPresent: Boolean = false,
    val magiskModuleInstalled: Boolean = false,
    val ipcConsumerConnected: Boolean = false
)
