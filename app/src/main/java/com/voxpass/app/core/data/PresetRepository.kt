package com.voxpass.app.core.data

import com.voxpass.app.core.model.BuiltInPresets
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.PresetExportBundle
import com.voxpass.app.core.model.VoicePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PresetRepository @Inject constructor(
    private val preferences: PreferencesRepository,
    private val json: Json
) {
    val customPresets: Flow<List<VoicePreset>> = preferences.customPresetsJson.map { raw ->
        decodePresetList(raw)
    }

    val allPresets: Flow<List<VoicePreset>> = customPresets.map { custom ->
        BuiltInPresets.all + custom
    }

    suspend fun createCustomPreset(
        name: String,
        description: String,
        colorTagHex: Long,
        dsp: DspConfig
    ): VoicePreset {
        val cleanName = name.trim().ifEmpty { "Custom Preset" }
        val preset = VoicePreset(
            id = "custom_${UUID.randomUUID()}",
            name = cleanName,
            description = description.trim().ifEmpty { "User-tuned filter preset" },
            iconKey = "tune",
            colorTagHex = colorTagHex,
            isBuiltIn = false,
            dsp = dsp.clamped()
        )
        val updated = customPresets.first() + preset
        preferences.saveCustomPresetsJson(json.encodeToString(updated))
        return preset
    }

    suspend fun renameCustomPreset(id: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val updated = customPresets.first().map { if (it.id == id) it.copy(name = clean) else it }
        preferences.saveCustomPresetsJson(json.encodeToString(updated))
    }

    suspend fun recolorCustomPreset(id: String, colorTagHex: Long) {
        val updated = customPresets.first().map {
            if (it.id == id) it.copy(colorTagHex = colorTagHex) else it
        }
        preferences.saveCustomPresetsJson(json.encodeToString(updated))
    }

    suspend fun duplicatePreset(source: VoicePreset): VoicePreset {
        val copy = source.copy(
            id = "custom_${UUID.randomUUID()}",
            name = "${source.name} Copy",
            isBuiltIn = false,
            dsp = source.dsp.clamped()
        )
        val updated = customPresets.first() + copy
        preferences.saveCustomPresetsJson(json.encodeToString(updated))
        return copy
    }

    suspend fun deleteCustomPreset(id: String) {
        val updated = customPresets.first().filterNot { it.id == id }
        preferences.saveCustomPresetsJson(json.encodeToString(updated))
    }

    suspend fun exportCustomPresetsJson(): String {
        val bundle = PresetExportBundle(schemaVersion = 1, presets = customPresets.first())
        return json.encodeToString(bundle)
    }

    suspend fun importPresetsJson(rawJson: String): Result<Int> = runCatching {
        val decoded = parseImportBundle(rawJson, json)
        val existing = customPresets.first().toMutableList()
        var added = 0
        for (p in decoded) {
            val sanitized = p.copy(
                id = "custom_${UUID.randomUUID()}",
                name = p.name.trim().ifEmpty { "Imported Preset" },
                isBuiltIn = false,
                dsp = p.dsp.clamped()
            )
            existing.add(sanitized)
            added++
        }
        preferences.saveCustomPresetsJson(json.encodeToString(existing))
        added
    }

    private fun decodePresetList(raw: String?): List<VoicePreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<VoicePreset>>(raw) }.getOrDefault(emptyList())
    }

    companion object {
        fun parseImportBundle(rawJson: String, json: Json): List<VoicePreset> {
            val trimmed = rawJson.trim()
            require(trimmed.isNotEmpty()) { "Preset JSON is empty" }
            val bundle = runCatching { json.decodeFromString<PresetExportBundle>(trimmed) }.getOrNull()
            if (bundle != null) return bundle.presets
            return json.decodeFromString<List<VoicePreset>>(trimmed)
        }
    }
}
