package com.voxpass.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class VoicePreset(
    val id: String,
    val name: String,
    val description: String,
    val iconKey: String,
    val colorTagHex: Long,
    val isBuiltIn: Boolean = false,
    val dsp: DspConfig
)

@Serializable
data class PresetExportBundle(
    val schemaVersion: Int = 1,
    val presets: List<VoicePreset>
)

object BuiltInPresets {
    val CleanStudio = VoicePreset(
        id = "builtin_clean_studio",
        name = "Clean Studio",
        description = "Noise reduction & gentle clarity EQ",
        iconKey = "mic",
        colorTagHex = 0xFF00A896,
        isBuiltIn = true,
        dsp = DspConfig(
            inputGainDb = 1.5f,
            nrEnabled = true,
            nrMode = NoiseReductionMode.BALANCED,
            gateEnabled = true,
            gateThresholdDb = -44f,
            hpfCutoffHz = 80,
            eqBassDb = -1.0f,
            eqMidDb = 1.5f,
            eqTrebleDb = 2.0f,
            dryWetMix = 1f
        )
    )

    val DeepBass = VoicePreset(
        id = "builtin_deep_bass",
        name = "Deep Bass",
        description = "Pitch -3.5 st, Formant -20%, warm low end",
        iconKey = "bass",
        colorTagHex = 0xFF5B6CFA,
        isBuiltIn = true,
        dsp = DspConfig(
            inputGainDb = 1.0f,
            nrEnabled = true,
            nrMode = NoiseReductionMode.BALANCED,
            gateEnabled = true,
            gateThresholdDb = -42f,
            hpfCutoffHz = 60,
            pitchSemitones = -3.5f,
            formantPct = -20f,
            eqBassDb = 4.5f,
            eqMidDb = -0.5f,
            eqTrebleDb = 1.0f,
            dryWetMix = 1f
        )
    )

    val HigherBright = VoicePreset(
        id = "builtin_higher_bright",
        name = "Higher / Bright",
        description = "Pitch +3.5 st, Formant +20%, airy top",
        iconKey = "spark",
        colorTagHex = 0xFFE86EA5,
        isBuiltIn = true,
        dsp = DspConfig(
            inputGainDb = 0.5f,
            nrEnabled = true,
            nrMode = NoiseReductionMode.BALANCED,
            gateEnabled = true,
            gateThresholdDb = -42f,
            hpfCutoffHz = 120,
            pitchSemitones = 3.5f,
            formantPct = 20f,
            eqBassDb = -2.0f,
            eqMidDb = 1.5f,
            eqTrebleDb = 3.5f,
            dryWetMix = 1f
        )
    )

    val WarmBroadcast = VoicePreset(
        id = "builtin_warm_broadcast",
        name = "Warm Broadcast",
        description = "Proximity bass boost, presence & NR",
        iconKey = "broadcast",
        colorTagHex = 0xFFF2994A,
        isBuiltIn = true,
        dsp = DspConfig(
            inputGainDb = 3.0f,
            nrEnabled = true,
            nrMode = NoiseReductionMode.BALANCED,
            gateEnabled = true,
            gateThresholdDb = -40f,
            gateAttackMs = 5f,
            gateReleaseMs = 180f,
            hpfCutoffHz = 60,
            eqBassDb = 5.0f,
            eqMidDb = 2.0f,
            eqTrebleDb = 2.5f,
            dryWetMix = 1f
        )
    )

    val TacticalRadio = VoicePreset(
        id = "builtin_tactical_radio",
        name = "Tactical Radio",
        description = "300Hz–3.4kHz bandpass, grit & squelch",
        iconKey = "radio",
        colorTagHex = 0xFF6BCB77,
        isBuiltIn = true,
        dsp = DspConfig(
            inputGainDb = 2.0f,
            nrEnabled = true,
            nrMode = NoiseReductionMode.AGGRESSIVE,
            gateEnabled = true,
            gateThresholdDb = -34f,
            hpfCutoffHz = 120,
            eqMidDb = 3.5f,
            radioMix = 0.92f,
            megaphoneMix = 0.18f,
            dryWetMix = 1f
        )
    )

    val CyberMech = VoicePreset(
        id = "builtin_cyber_mech",
        name = "Cyber / Mech",
        description = "Formant shift & subtle metallic ring mod",
        iconKey = "cyber",
        colorTagHex = 0xFF00C2FF,
        isBuiltIn = true,
        dsp = DspConfig(
            inputGainDb = 1.0f,
            nrEnabled = true,
            nrMode = NoiseReductionMode.AGGRESSIVE,
            gateEnabled = true,
            gateThresholdDb = -40f,
            hpfCutoffHz = 80,
            pitchSemitones = -1.8f,
            formantPct = -28f,
            eqBassDb = 2.0f,
            eqTrebleDb = 3.0f,
            ringModMix = 0.36f,
            ringModHz = 95f,
            dryWetMix = 1f
        )
    )

    val AnonymousMasked = VoicePreset(
        id = "builtin_anonymous_masked",
        name = "Anonymous / Masked",
        description = "Pitch & formant obfuscation for privacy",
        iconKey = "mask",
        colorTagHex = 0xFF9B51E0,
        isBuiltIn = true,
        dsp = DspConfig(
            inputGainDb = 1.5f,
            nrEnabled = true,
            nrMode = NoiseReductionMode.AGGRESSIVE,
            gateEnabled = true,
            gateThresholdDb = -38f,
            hpfCutoffHz = 80,
            pitchSemitones = -5.2f,
            formantPct = -45f,
            eqBassDb = 2.5f,
            eqMidDb = -2.0f,
            eqTrebleDb = -1.5f,
            dryWetMix = 1f
        )
    )

    val all: List<VoicePreset> = listOf(
        CleanStudio,
        DeepBass,
        HigherBright,
        WarmBroadcast,
        TacticalRadio,
        CyberMech,
        AnonymousMasked
    )
}
