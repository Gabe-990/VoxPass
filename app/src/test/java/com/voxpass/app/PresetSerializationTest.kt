package com.voxpass.app

import com.voxpass.app.core.data.PresetRepository
import com.voxpass.app.core.model.BuiltInPresets
import com.voxpass.app.core.model.PresetExportBundle
import com.voxpass.app.core.model.VoicePreset
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetSerializationTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun exportBundleRoundTripsCleanly() {
        val bundle = PresetExportBundle(
            schemaVersion = 1,
            presets = listOf(
                BuiltInPresets.DeepBass.copy(id = "custom_1", isBuiltIn = false),
                BuiltInPresets.TacticalRadio.copy(id = "custom_2", isBuiltIn = false)
            )
        )
        val encoded = json.encodeToString(bundle)
        val decoded = PresetRepository.parseImportBundle(encoded, json)
        assertEquals(2, decoded.size)
        assertEquals("Deep Bass", decoded[0].name)
        assertEquals(-3.5f, decoded[0].dsp.pitchSemitones, 0.001f)
        assertEquals("Tactical Radio", decoded[1].name)
    }

    @Test
    fun rawArrayImportFallbackWorks() {
        val list = listOf(BuiltInPresets.CyberMech.copy(id = "custom_x", isBuiltIn = false))
        val encoded = json.encodeToString<List<VoicePreset>>(list)
        val decoded = PresetRepository.parseImportBundle(encoded, json)
        assertEquals(1, decoded.size)
        assertEquals(0.36f, decoded[0].dsp.ringModMix, 0.001f)
    }

    @Test
    fun emptyJsonFailsCleanly() {
        val result = runCatching { PresetRepository.parseImportBundle("   ", json) }
        assertTrue(result.isFailure)
    }
}
