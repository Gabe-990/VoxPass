package com.voxpass.app

import com.voxpass.app.core.model.BuiltInPresets
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.NoiseReductionMode
import com.voxpass.app.core.model.PitchQualityMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DspConfigPackingTest {

    @Test
    fun packedArrayMatchesExactNativeAbiLengthAndOrder() {
        val cfg = DspConfig(
            inputGainDb = 6f,
            nrEnabled = true,
            nrMode = NoiseReductionMode.AGGRESSIVE,
            gateEnabled = false,
            gateThresholdDb = -36f,
            gateAttackMs = 12f,
            gateReleaseMs = 220f,
            hpfCutoffHz = 120,
            filterEnabled = false,
            muted = true,
            pitchSemitones = -3.5f,
            formantPct = -20f,
            eqBassDb = 4f,
            eqMidDb = -2f,
            eqTrebleDb = 3f,
            ringModMix = 0.5f,
            ringModHz = 180f,
            radioMix = 0.25f,
            megaphoneMix = 0.1f,
            echoMix = 0.05f,
            dryWetMix = 0.8f,
            pitchQualityMode = PitchQualityMode.HIGH_QUALITY
        )
        val arr = cfg.toNativeArray()
        assertEquals(DspConfig.NATIVE_PARAM_COUNT, arr.size)
        assertEquals(6f, arr[0], 0.001f)
        assertEquals(3f, arr[1], 0.001f)
        assertEquals(1f, arr[2], 0.001f)
        assertEquals(0f, arr[3], 0.001f)
        assertEquals(-36f, arr[4], 0.001f)
        assertEquals(120f, arr[7], 0.001f)
        assertEquals(0f, arr[8], 0.001f)
        assertEquals(1f, arr[9], 0.001f)
        assertEquals(-3.5f, arr[10], 0.001f)
        assertEquals(-20f, arr[11], 0.001f)
        assertEquals(0.8f, arr[20], 0.001f)
        assertEquals(1f, arr[21], 0.001f)
    }

    @Test
    fun outOfRangeConfigIsClampedBeforePacking() {
        val extreme = DspConfig(
            inputGainDb = 99f,
            pitchSemitones = -99f,
            formantPct = 500f,
            eqBassDb = -50f,
            ringModHz = 5000f,
            dryWetMix = 4f
        ).clamped()
        assertEquals(24f, extreme.inputGainDb, 0.001f)
        assertEquals(-12f, extreme.pitchSemitones, 0.001f)
        assertEquals(100f, extreme.formantPct, 0.001f)
        assertEquals(-12f, extreme.eqBassDb, 0.001f)
        assertEquals(800f, extreme.ringModHz, 0.001f)
        assertEquals(1f, extreme.dryWetMix, 0.001f)
    }

    @Test
    fun builtInPresetsHaveUniqueIdsAndEchoOffByDefault() {
        val all = BuiltInPresets.all
        assertEquals(7, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.isBuiltIn && it.dsp.echoMix == 0f })
    }
}
