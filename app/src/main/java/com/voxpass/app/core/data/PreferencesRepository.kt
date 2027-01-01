package com.voxpass.app.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.voxpass.app.core.model.BuiltInPresets
import com.voxpass.app.core.model.DspConfig
import com.voxpass.app.core.model.EngineSettings
import com.voxpass.app.core.model.OverlayConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json
) {
    private object Keys {
        val ENGINE_SETTINGS = stringPreferencesKey("engine_settings_json")
        val ACTIVE_DSP = stringPreferencesKey("active_dsp_json")
        val OVERLAY_CONFIG = stringPreferencesKey("overlay_config_json")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        val CUSTOM_PRESETS = stringPreferencesKey("custom_presets_json")
    }

    val engineSettings: Flow<EngineSettings> = dataStore.data.map { prefs ->
        prefs[Keys.ENGINE_SETTINGS]?.let { raw ->
            runCatching { json.decodeFromString<EngineSettings>(raw) }.getOrNull()
        } ?: EngineSettings()
    }

    val activeDspConfig: Flow<DspConfig> = dataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_DSP]?.let { raw ->
            runCatching { json.decodeFromString<DspConfig>(raw).clamped() }.getOrNull()
        } ?: BuiltInPresets.CleanStudio.dsp
    }

    val overlayConfig: Flow<OverlayConfig> = dataStore.data.map { prefs ->
        prefs[Keys.OVERLAY_CONFIG]?.let { raw ->
            runCatching { json.decodeFromString<OverlayConfig>(raw).clamped() }.getOrNull()
        } ?: OverlayConfig()
    }

    val activePresetId: Flow<String> = dataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_PRESET_ID] ?: BuiltInPresets.CleanStudio.id
    }

    val customPresetsJson: Flow<String?> = dataStore.data.map { prefs ->
        prefs[Keys.CUSTOM_PRESETS]
    }

    suspend fun saveEngineSettings(settings: EngineSettings) {
        dataStore.edit { it[Keys.ENGINE_SETTINGS] = json.encodeToString(settings) }
    }

    suspend fun saveActiveDspConfig(config: DspConfig) {
        dataStore.edit { it[Keys.ACTIVE_DSP] = json.encodeToString(config.clamped()) }
    }

    suspend fun saveOverlayConfig(config: OverlayConfig) {
        dataStore.edit { it[Keys.OVERLAY_CONFIG] = json.encodeToString(config.clamped()) }
    }

    suspend fun saveActivePresetId(id: String) {
        dataStore.edit { it[Keys.ACTIVE_PRESET_ID] = id }
    }

    suspend fun saveCustomPresetsJson(encoded: String) {
        dataStore.edit { it[Keys.CUSTOM_PRESETS] = encoded }
    }
}
