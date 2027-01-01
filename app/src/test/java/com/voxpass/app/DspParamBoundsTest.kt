package com.voxpass.app

import com.voxpass.app.core.util.DspParamBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DspParamBoundsTest {

    @Test
    fun pitchClampsAndRoundsToTenthSemitone() {
        assertEquals(-12f, DspParamBounds.clampPitchSemitones(-18.4f), 0.001f)
        assertEquals(12f, DspParamBounds.clampPitchSemitones(19.9f), 0.001f)
        assertEquals(-3.5f, DspParamBounds.clampPitchSemitones(-3.54f), 0.001f)
        assertEquals(3.6f, DspParamBounds.clampPitchSemitones(3.56f), 0.001f)
    }

    @Test
    fun detentSnapsOnlyInsideWindow() {
        assertEquals(0f, DspParamBounds.snapToDetent(0.18f, 0f, 0.25f), 0.0001f)
        assertEquals(0f, DspParamBounds.snapToDetent(-0.25f, 0f, 0.25f), 0.0001f)
        assertEquals(0.4f, DspParamBounds.snapToDetent(0.4f, 0f, 0.25f), 0.0001f)
    }

    @Test
    fun hpfCutoffSnapsToValidSteps() {
        assertEquals(0, DspParamBounds.clampHpfCutoffHz(10))
        assertEquals(60, DspParamBounds.clampHpfCutoffHz(55))
        assertEquals(80, DspParamBounds.clampHpfCutoffHz(88))
        assertEquals(120, DspParamBounds.clampHpfCutoffHz(140))
    }

    @Test
    fun dbAndLinearConversionsRoundTrip() {
        val db = -6f
        val lin = DspParamBounds.dbToLinear(db)
        assertEquals(0.5011f, lin, 0.001f)
        assertEquals(db, DspParamBounds.linearToDb(lin), 0.01f)
        assertTrue(DspParamBounds.linearToDb(0f) <= -100f)
    }

    @Test
    fun meterFractionIsNormalized() {
        assertEquals(0f, DspParamBounds.dbToMeterFraction(-90f), 0.0001f)
        assertEquals(0.5f, DspParamBounds.dbToMeterFraction(-30f, -60f), 0.0001f)
        assertEquals(1f, DspParamBounds.dbToMeterFraction(3f), 0.0001f)
    }
}
