package com.voxpass.app.core.model

import com.voxpass.app.core.util.DspParamBounds
import kotlinx.serialization.Serializable

@Serializable
enum class NoiseReductionMode(val nativeValue: Int, val label: String, val subtitle: String) {
    OFF(0, "Off", "Bypass denoiser (0 ms frame delay)"),
    SUBTLE(1, "Subtle", "Ambient hum & gentle hiss"),
    BALANCED(2, "Balanced", "Fan, AC & steady room noise"),
    AGGRESSIVE(3, "Aggressive", "Traffic, keyboard & crowd")
}

@Serializable
enum class PitchQualityMode(val nativeValue: Int, val label: String, val subtitle: String) {
    LOW_LATENCY(0, "Low Latency", "~11 ms STFT window (calls & gaming)"),
    HIGH_QUALITY(1, "Studio HQ", "Natural formant lock (higher latency)")
}

@Serializable
data class DspConfig(
    val inputGainDb: Float = 0f,
    val nrEnabled: Boolean = true,
    val nrMode: NoiseReductionMode = NoiseReductionMode.BALANCED,
    val gateEnabled: Boolean = true,
    val gateThresholdDb: Float = -42f,
    val gateAttackMs: Float = 6f,
    val gateReleaseMs: Float = 140f,
    val hpfCutoffHz: Int = 80,
    val filterEnabled: Boolean = true,
    val muted: Boolean = false,
    val pitchSemitones: Float = 0f,
    val formantPct: Float = 0f,
    val eqBassDb: Float = 0f,
    val eqMidDb: Float = 0f,
    val eqTrebleDb: Float = 0f,
    val ringModMix: Float = 0f,
    val ringModHz: Float = 120f,
    val radioMix: Float = 0f,
    val megaphoneMix: Float = 0f,
    val echoMix: Float = 0f,
    val dryWetMix: Float = 1f,
    val pitchQualityMode: PitchQualityMode = PitchQualityMode.LOW_LATENCY
) {
    fun clamped(): DspConfig = copy(
        inputGainDb = DspParamBounds.clampInputGainDb(inputGainDb),
        gateThresholdDb = DspParamBounds.clampGateThresholdDb(gateThresholdDb),
        gateAttackMs = DspParamBounds.clampGateAttackMs(gateAttackMs),
        gateReleaseMs = DspParamBounds.clampGateReleaseMs(gateReleaseMs),
        hpfCutoffHz = DspParamBounds.clampHpfCutoffHz(hpfCutoffHz),
        pitchSemitones = DspParamBounds.clampPitchSemitones(pitchSemitones),
        formantPct = DspParamBounds.clampFormantPct(formantPct),
        eqBassDb = DspParamBounds.clampEqDb(eqBassDb),
        eqMidDb = DspParamBounds.clampEqDb(eqMidDb),
        eqTrebleDb = DspParamBounds.clampEqDb(eqTrebleDb),
        ringModMix = DspParamBounds.clampUnitMix(ringModMix),
        ringModHz = DspParamBounds.clampRingModHz(ringModHz),
        radioMix = DspParamBounds.clampUnitMix(radioMix),
        megaphoneMix = DspParamBounds.clampUnitMix(megaphoneMix),
        echoMix = DspParamBounds.clampUnitMix(echoMix),
        dryWetMix = DspParamBounds.clampUnitMix(dryWetMix)
    )

    /**
     * Packs DSP config into the exact 22-float ABI expected by `voxpass_jni.cpp`.
     */
    fun toNativeArray(): FloatArray = floatArrayOf(
        DspParamBounds.clampInputGainDb(inputGainDb),
        nrMode.nativeValue.toFloat(),
        if (nrEnabled) 1f else 0f,
        if (gateEnabled) 1f else 0f,
        DspParamBounds.clampGateThresholdDb(gateThresholdDb),
        DspParamBounds.clampGateAttackMs(gateAttackMs),
        DspParamBounds.clampGateReleaseMs(gateReleaseMs),
        DspParamBounds.clampHpfCutoffHz(hpfCutoffHz).toFloat(),
        if (filterEnabled) 1f else 0f,
        if (muted) 1f else 0f,
        DspParamBounds.clampPitchSemitones(pitchSemitones),
        DspParamBounds.clampFormantPct(formantPct),
        DspParamBounds.clampEqDb(eqBassDb),
        DspParamBounds.clampEqDb(eqMidDb),
        DspParamBounds.clampEqDb(eqTrebleDb),
        DspParamBounds.clampUnitMix(ringModMix),
        DspParamBounds.clampRingModHz(ringModHz),
        DspParamBounds.clampUnitMix(radioMix),
        DspParamBounds.clampUnitMix(megaphoneMix),
        DspParamBounds.clampUnitMix(echoMix),
        DspParamBounds.clampUnitMix(dryWetMix),
        pitchQualityMode.nativeValue.toFloat()
    )

    companion object {
        const val NATIVE_PARAM_COUNT = 22
        val Neutral = DspConfig(nrEnabled = true, nrMode = NoiseReductionMode.BALANCED)
    }
}
