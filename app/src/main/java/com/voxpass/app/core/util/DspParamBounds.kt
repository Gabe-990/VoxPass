package com.voxpass.app.core.util

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin DSP bounds, snapping, and unit conversion helpers.
 * Safe for JVM unit tests with zero Android dependencies.
 */
object DspParamBounds {
    const val INPUT_GAIN_MIN_DB = -24f
    const val INPUT_GAIN_MAX_DB = 24f

    const val GATE_THRESH_MIN_DB = -60f
    const val GATE_THRESH_MAX_DB = -10f
    const val GATE_ATTACK_MIN_MS = 1f
    const val GATE_ATTACK_MAX_MS = 50f
    const val GATE_RELEASE_MIN_MS = 20f
    const val GATE_RELEASE_MAX_MS = 500f

    const val PITCH_MIN_ST = -12f
    const val PITCH_MAX_ST = 12f
    const val PITCH_STEP_ST = 0.1f

    const val FORMANT_MIN_PCT = -100f
    const val FORMANT_MAX_PCT = 100f

    const val EQ_MIN_DB = -12f
    const val EQ_MAX_DB = 12f

    const val RING_MOD_MIN_HZ = 30f
    const val RING_MOD_MAX_HZ = 800f

    const val OVERLAY_OPACITY_MIN = 0.15f
    const val OVERLAY_OPACITY_MAX = 1.0f

    val VALID_HPF_CUTOFFS_HZ = listOf(0, 60, 80, 120)
    val VALID_SAMPLE_RATES_HZ = listOf(48000, 44100)
    val VALID_BURST_FRAMES = listOf(0, 64, 128, 256)

    fun clampInputGainDb(v: Float): Float = v.coerceIn(INPUT_GAIN_MIN_DB, INPUT_GAIN_MAX_DB)
    fun clampGateThresholdDb(v: Float): Float = v.coerceIn(GATE_THRESH_MIN_DB, GATE_THRESH_MAX_DB)
    fun clampGateAttackMs(v: Float): Float = v.coerceIn(GATE_ATTACK_MIN_MS, GATE_ATTACK_MAX_MS)
    fun clampGateReleaseMs(v: Float): Float = v.coerceIn(GATE_RELEASE_MIN_MS, GATE_RELEASE_MAX_MS)
    fun clampPitchSemitones(v: Float): Float =
        ((v.coerceIn(PITCH_MIN_ST, PITCH_MAX_ST) * 10f).roundToInt() / 10f)
    fun clampFormantPct(v: Float): Float = v.coerceIn(FORMANT_MIN_PCT, FORMANT_MAX_PCT)
    fun clampEqDb(v: Float): Float = v.coerceIn(EQ_MIN_DB, EQ_MAX_DB)
    fun clampUnitMix(v: Float): Float = v.coerceIn(0f, 1f)
    fun clampRingModHz(v: Float): Float = v.coerceIn(RING_MOD_MIN_HZ, RING_MOD_MAX_HZ)
    fun clampHpfCutoffHz(v: Int): Int = VALID_HPF_CUTOFFS_HZ.minBy { abs(it - v) }
    fun clampOverlayOpacity(v: Float): Float = v.coerceIn(OVERLAY_OPACITY_MIN, OVERLAY_OPACITY_MAX)

    /**
     * Snaps slider values near a neutral center (e.g., 0.0) inside `snapWindow`.
     */
    fun snapToDetent(value: Float, center: Float = 0f, snapWindow: Float = 0.25f): Float =
        if (abs(value - center) <= snapWindow) center else value

    fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)

    fun linearToDb(linear: Float): Float {
        val safe = linear.coerceAtLeast(1e-6f)
        return 20f * log10(safe)
    }

    /**
     * Maps dBFS in [-60, 0] to normalized UI bar progress [0, 1].
     */
    fun dbToMeterFraction(db: Float, floorDb: Float = -60f): Float =
        ((db - floorDb) / (0f - floorDb)).coerceIn(0f, 1f)
}
