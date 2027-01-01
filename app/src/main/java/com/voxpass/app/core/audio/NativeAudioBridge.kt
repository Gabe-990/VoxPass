package com.voxpass.app.core.audio

import com.voxpass.app.core.model.AudioTelemetry
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.EngineSettings

/**
 * Pure JNI binding to `libvoxpass.so`.
 * Method names MUST match `app/src/main/cpp/jni/voxpass_jni.cpp`.
 */
object NativeAudioBridge {
    private var loaded: Boolean = false

    init {
        loaded = try {
            System.loadLibrary("voxpass")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    val isLibraryLoaded: Boolean get() = loaded

    external fun nativeCreate(): Long
    external fun nativeDestroy(handle: Long)
    external fun nativeStart(
        handle: Long,
        routingMode: Int,
        inputDeviceId: Int,
        outputDeviceId: Int,
        sampleRateHz: Int,
        framesPerBurst: Int,
        exclusiveMode: Boolean,
        audioApiOverride: Int
    ): Int
    external fun nativeStop(handle: Long)
    external fun nativeIsRunning(handle: Long): Boolean
    external fun nativeSetParams(handle: Long, params: FloatArray)
    external fun nativeSetFilterEnabled(handle: Long, enabled: Boolean)
    external fun nativeSetNoiseReductionEnabled(handle: Long, enabled: Boolean)
    external fun nativeSetMuted(handle: Long, muted: Boolean)
    external fun nativeSetMonitorMix(handle: Long, enabled: Boolean)
    external fun nativeReadTelemetry(handle: Long, outTelemetry: FloatArray): Int
    external fun nativeReadStatusFlags(handle: Long): Int
    external fun nativeResetXRunCount(handle: Long)
}

/**
 * Testable abstraction over the native Oboe audio engine.
 */
interface AudioEngineController {
    fun start(settings: EngineSettings, dsp: DspConfig): Int
    fun stop()
    fun isRunning(): Boolean
    fun pushParams(dsp: DspConfig)
    fun setFilterEnabled(enabled: Boolean)
    fun setNoiseReductionEnabled(enabled: Boolean)
    fun setMuted(muted: Boolean)
    fun setMonitorMix(enabled: Boolean)
    fun readTelemetry(): AudioTelemetry
    fun resetXRunCount()
}

class NativeAudioEngineController : AudioEngineController {
    private val telemetryScratch = FloatArray(AudioTelemetry.TELEMETRY_FLOAT_COUNT)
    private var handle: Long = 0L

    @Synchronized
    private fun ensureHandle(): Long {
        if (!NativeAudioBridge.isLibraryLoaded) return 0L
        if (handle == 0L) {
            handle = NativeAudioBridge.nativeCreate()
        }
        return handle
    }

    override fun start(settings: EngineSettings, dsp: DspConfig): Int {
        val h = ensureHandle()
        if (h == 0L) return -999
        NativeAudioBridge.nativeSetParams(h, dsp.toNativeArray())
        return NativeAudioBridge.nativeStart(
            handle = h,
            routingMode = settings.routingMode.nativeValue,
            inputDeviceId = settings.inputDeviceId,
            outputDeviceId = settings.outputDeviceId,
            sampleRateHz = settings.sampleRateHz,
            framesPerBurst = settings.framesPerBurst,
            exclusiveMode = settings.exclusiveMode,
            audioApiOverride = settings.audioApiOverride.nativeValue
        )
    }

    override fun stop() {
        val h = handle
        if (h != 0L && NativeAudioBridge.isLibraryLoaded) {
            NativeAudioBridge.nativeStop(h)
        }
    }

    override fun isRunning(): Boolean {
        val h = handle
        return h != 0L && NativeAudioBridge.isLibraryLoaded && NativeAudioBridge.nativeIsRunning(h)
    }

    override fun pushParams(dsp: DspConfig) {
        val h = handle
        if (h != 0L && NativeAudioBridge.isLibraryLoaded) {
            NativeAudioBridge.nativeSetParams(h, dsp.toNativeArray())
        }
    }

    override fun setFilterEnabled(enabled: Boolean) {
        val h = handle
        if (h != 0L && NativeAudioBridge.isLibraryLoaded) {
            NativeAudioBridge.nativeSetFilterEnabled(h, enabled)
        }
    }

    override fun setNoiseReductionEnabled(enabled: Boolean) {
        val h = handle
        if (h != 0L && NativeAudioBridge.isLibraryLoaded) {
            NativeAudioBridge.nativeSetNoiseReductionEnabled(h, enabled)
        }
    }

    override fun setMuted(muted: Boolean) {
        val h = handle
        if (h != 0L && NativeAudioBridge.isLibraryLoaded) {
            NativeAudioBridge.nativeSetMuted(h, muted)
        }
    }

    override fun setMonitorMix(enabled: Boolean) {
        val h = handle
        if (h != 0L && NativeAudioBridge.isLibraryLoaded) {
            NativeAudioBridge.nativeSetMonitorMix(h, enabled)
        }
    }

    override fun readTelemetry(): AudioTelemetry {
        val h = handle
        if (h == 0L || !NativeAudioBridge.isLibraryLoaded) return AudioTelemetry()
        val count = NativeAudioBridge.nativeReadTelemetry(h, telemetryScratch)
        if (count < AudioTelemetry.TELEMETRY_FLOAT_COUNT) return AudioTelemetry()
        val flags = NativeAudioBridge.nativeReadStatusFlags(h)
        return AudioTelemetry.fromNative(telemetryScratch, flags)
    }

    override fun resetXRunCount() {
        val h = handle
        if (h != 0L && NativeAudioBridge.isLibraryLoaded) {
            NativeAudioBridge.nativeResetXRunCount(h)
        }
    }
}
