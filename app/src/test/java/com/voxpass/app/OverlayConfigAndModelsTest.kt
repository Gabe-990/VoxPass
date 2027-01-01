package com.voxpass.app

import com.voxpass.app.core.model.AudioTelemetry
import com.voxpass.app.core.model.OverlayConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayConfigAndModelsTest {

    @Test
    fun overlayConfigClampsOpacityAndFadeDelay() {
        val tooLow = OverlayConfig(idleOpacity = 0.02f, autoFadeDelaySec = 0).clamped()
        assertEquals(0.15f, tooLow.idleOpacity, 0.001f)
        assertEquals(1, tooLow.autoFadeDelaySec)

        val tooHigh = OverlayConfig(idleOpacity = 1.9f, autoFadeDelaySec = 99).clamped()
        assertEquals(1.0f, tooHigh.idleOpacity, 0.001f)
        assertEquals(15, tooHigh.autoFadeDelaySec)
    }

    @Test
    fun telemetryNativeDecoderUnpacksAllFieldsAndFlags() {
        val data = FloatArray(AudioTelemetry.TELEMETRY_FLOAT_COUNT)
        data[0] = -8.5f   // inputPeakDb
        data[1] = -10.0f  // outputPeakDb
        data[4] = 14.2f   // nrGainReductionDb
        data[5] = 0.87f   // vadProbability
        data[6] = 1.0f    // vadActive
        data[7] = 11.4f   // totalLatencyMs
        data[10] = 48000f // actualSampleRateHz
        data[11] = 128f   // framesPerBurst
        data[12] = 256f   // bufferSizeFrames
        data[13] = 2f     // xRunCount

        val flags = AudioTelemetry.FLAG_AAUDIO or AudioTelemetry.FLAG_EXCLUSIVE or AudioTelemetry.FLAG_RUNNING
        val t = AudioTelemetry.fromNative(data, flags)

        assertEquals(-8.5f, t.inputPeakDb, 0.001f)
        assertEquals(14.2f, t.nrGainReductionDb, 0.001f)
        assertTrue(t.vadActive)
        assertEquals(11.4f, t.totalLatencyMs, 0.001f)
        assertEquals(48000, t.actualSampleRateHz)
        assertEquals(2, t.xRunCount)
        assertTrue(t.isAAudio)
        assertTrue(t.isExclusive)
        assertTrue(t.running)
        assertFalse(t.isResampling)
        assertFalse(t.ipcClientConnected)
    }
}
