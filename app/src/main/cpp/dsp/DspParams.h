#pragma once

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>

namespace voxpass {

inline float dbToLinear(float db) noexcept {
    return std::pow(10.0f, db * 0.05f);
}

inline float linearToDb(float lin) noexcept {
    const float safe = std::max(lin, 1e-6f);
    return 20.0f * std::log10(safe);
}

inline float sanitizeSample(float s) noexcept {
    if (!std::isfinite(s)) return 0.0f;
    if (std::fabs(s) < 1e-20f) return 0.0f;
    return s;
}

/**
 * Packed JNI parameter layout indices (22 floats).
 * Must match NativeAudioBridge.PARAM_* constants in Kotlin.
 */
enum ParamIndex : int {
    kInputGainDb = 0,
    kNrMode = 1,            // 0=Off, 1=Subtle, 2=Balanced, 3=Aggressive
    kNrEnabled = 2,         // 0 or 1
    kGateEnabled = 3,       // 0 or 1
    kGateThresholdDb = 4,   // -60..-10
    kGateAttackMs = 5,      // 1..50
    kGateReleaseMs = 6,     // 20..500
    kHpfCutoffHz = 7,       // 0, 60, 80, 120
    kFilterEnabled = 8,     // 0 or 1 (instant bypass toggle)
    kMuted = 9,             // 0 or 1
    kPitchSemitones = 10,   // -12..+12
    kFormantPct = 11,       // -100..+100
    kEqBassDb = 12,         // -12..+12 (100 Hz)
    kEqMidDb = 13,          // -12..+12 (1.5 kHz)
    kEqTrebleDb = 14,       // -12..+12 (6 kHz)
    kRingModMix = 15,       // 0..1
    kRingModHz = 16,        // 30..800
    kRadioMix = 17,         // 0..1
    kMegaphoneMix = 18,     // 0..1
    kEchoMix = 19,          // 0..1
    kDryWetMix = 20,        // 0..1
    kPitchQualityMode = 21, // 0=LowLatency, 1=HighQuality
    kParamCount = 22
};

struct DspParamSnapshot {
    float inputGainDb = 0.0f;
    int nrMode = 2;
    bool nrEnabled = true;
    bool gateEnabled = true;
    float gateThresholdDb = -42.0f;
    float gateAttackMs = 6.0f;
    float gateReleaseMs = 140.0f;
    float hpfCutoffHz = 80.0f;
    bool filterEnabled = true;
    bool muted = false;
    float pitchSemitones = 0.0f;
    float formantPct = 0.0f;
    float eqBassDb = 0.0f;
    float eqMidDb = 0.0f;
    float eqTrebleDb = 0.0f;
    float ringModMix = 0.0f;
    float ringModHz = 120.0f;
    float radioMix = 0.0f;
    float megaphoneMix = 0.0f;
    float echoMix = 0.0f;
    float dryWetMix = 1.0f;
    int pitchQualityMode = 0;
};

/**
 * Lock-free atomic parameter store shared between JNI/UI threads and audio thread.
 */
class AtomicDspParams {
public:
    AtomicDspParams() noexcept {
        applySnapshot(DspParamSnapshot{});
    }

    void applyPacked(const float* data, int count) noexcept {
        if (!data || count < kParamCount) return;
        inputGainDb.store(std::clamp(data[kInputGainDb], -24.0f, 24.0f), std::memory_order_relaxed);
        nrMode.store(std::clamp(static_cast<int>(std::lround(data[kNrMode])), 0, 3), std::memory_order_relaxed);
        nrEnabled.store(data[kNrEnabled] >= 0.5f, std::memory_order_relaxed);
        gateEnabled.store(data[kGateEnabled] >= 0.5f, std::memory_order_relaxed);
        gateThresholdDb.store(std::clamp(data[kGateThresholdDb], -60.0f, -10.0f), std::memory_order_relaxed);
        gateAttackMs.store(std::clamp(data[kGateAttackMs], 1.0f, 50.0f), std::memory_order_relaxed);
        gateReleaseMs.store(std::clamp(data[kGateReleaseMs], 20.0f, 500.0f), std::memory_order_relaxed);
        hpfCutoffHz.store(std::clamp(data[kHpfCutoffHz], 0.0f, 200.0f), std::memory_order_relaxed);
        filterEnabled.store(data[kFilterEnabled] >= 0.5f, std::memory_order_relaxed);
        muted.store(data[kMuted] >= 0.5f, std::memory_order_relaxed);
        pitchSemitones.store(std::clamp(data[kPitchSemitones], -12.0f, 12.0f), std::memory_order_relaxed);
        formantPct.store(std::clamp(data[kFormantPct], -100.0f, 100.0f), std::memory_order_relaxed);
        eqBassDb.store(std::clamp(data[kEqBassDb], -12.0f, 12.0f), std::memory_order_relaxed);
        eqMidDb.store(std::clamp(data[kEqMidDb], -12.0f, 12.0f), std::memory_order_relaxed);
        eqTrebleDb.store(std::clamp(data[kEqTrebleDb], -12.0f, 12.0f), std::memory_order_relaxed);
        ringModMix.store(std::clamp(data[kRingModMix], 0.0f, 1.0f), std::memory_order_relaxed);
        ringModHz.store(std::clamp(data[kRingModHz], 30.0f, 800.0f), std::memory_order_relaxed);
        radioMix.store(std::clamp(data[kRadioMix], 0.0f, 1.0f), std::memory_order_relaxed);
        megaphoneMix.store(std::clamp(data[kMegaphoneMix], 0.0f, 1.0f), std::memory_order_relaxed);
        echoMix.store(std::clamp(data[kEchoMix], 0.0f, 1.0f), std::memory_order_relaxed);
        dryWetMix.store(std::clamp(data[kDryWetMix], 0.0f, 1.0f), std::memory_order_relaxed);
        pitchQualityMode.store(std::clamp(static_cast<int>(std::lround(data[kPitchQualityMode])), 0, 1), std::memory_order_relaxed);
    }

    void applySnapshot(const DspParamSnapshot& s) noexcept {
        inputGainDb.store(s.inputGainDb, std::memory_order_relaxed);
        nrMode.store(s.nrMode, std::memory_order_relaxed);
        nrEnabled.store(s.nrEnabled, std::memory_order_relaxed);
        gateEnabled.store(s.gateEnabled, std::memory_order_relaxed);
        gateThresholdDb.store(s.gateThresholdDb, std::memory_order_relaxed);
        gateAttackMs.store(s.gateAttackMs, std::memory_order_relaxed);
        gateReleaseMs.store(s.gateReleaseMs, std::memory_order_relaxed);
        hpfCutoffHz.store(s.hpfCutoffHz, std::memory_order_relaxed);
        filterEnabled.store(s.filterEnabled, std::memory_order_relaxed);
        muted.store(s.muted, std::memory_order_relaxed);
        pitchSemitones.store(s.pitchSemitones, std::memory_order_relaxed);
        formantPct.store(s.formantPct, std::memory_order_relaxed);
        eqBassDb.store(s.eqBassDb, std::memory_order_relaxed);
        eqMidDb.store(s.eqMidDb, std::memory_order_relaxed);
        eqTrebleDb.store(s.eqTrebleDb, std::memory_order_relaxed);
        ringModMix.store(s.ringModMix, std::memory_order_relaxed);
        ringModHz.store(s.ringModHz, std::memory_order_relaxed);
        radioMix.store(s.radioMix, std::memory_order_relaxed);
        megaphoneMix.store(s.megaphoneMix, std::memory_order_relaxed);
        echoMix.store(s.echoMix, std::memory_order_relaxed);
        dryWetMix.store(s.dryWetMix, std::memory_order_relaxed);
        pitchQualityMode.store(s.pitchQualityMode, std::memory_order_relaxed);
    }

    DspParamSnapshot readSnapshot() const noexcept {
        DspParamSnapshot s{};
        s.inputGainDb = inputGainDb.load(std::memory_order_relaxed);
        s.nrMode = nrMode.load(std::memory_order_relaxed);
        s.nrEnabled = nrEnabled.load(std::memory_order_relaxed);
        s.gateEnabled = gateEnabled.load(std::memory_order_relaxed);
        s.gateThresholdDb = gateThresholdDb.load(std::memory_order_relaxed);
        s.gateAttackMs = gateAttackMs.load(std::memory_order_relaxed);
        s.gateReleaseMs = gateReleaseMs.load(std::memory_order_relaxed);
        s.hpfCutoffHz = hpfCutoffHz.load(std::memory_order_relaxed);
        s.filterEnabled = filterEnabled.load(std::memory_order_relaxed);
        s.muted = muted.load(std::memory_order_relaxed);
        s.pitchSemitones = pitchSemitones.load(std::memory_order_relaxed);
        s.formantPct = formantPct.load(std::memory_order_relaxed);
        s.eqBassDb = eqBassDb.load(std::memory_order_relaxed);
        s.eqMidDb = eqMidDb.load(std::memory_order_relaxed);
        s.eqTrebleDb = eqTrebleDb.load(std::memory_order_relaxed);
        s.ringModMix = ringModMix.load(std::memory_order_relaxed);
        s.ringModHz = ringModHz.load(std::memory_order_relaxed);
        s.radioMix = radioMix.load(std::memory_order_relaxed);
        s.megaphoneMix = megaphoneMix.load(std::memory_order_relaxed);
        s.echoMix = echoMix.load(std::memory_order_relaxed);
        s.dryWetMix = dryWetMix.load(std::memory_order_relaxed);
        s.pitchQualityMode = pitchQualityMode.load(std::memory_order_relaxed);
        return s;
    }

    std::atomic<float> inputGainDb{0.0f};
    std::atomic<int> nrMode{2};
    std::atomic<bool> nrEnabled{true};
    std::atomic<bool> gateEnabled{true};
    std::atomic<float> gateThresholdDb{-42.0f};
    std::atomic<float> gateAttackMs{6.0f};
    std::atomic<float> gateReleaseMs{140.0f};
    std::atomic<float> hpfCutoffHz{80.0f};
    std::atomic<bool> filterEnabled{true};
    std::atomic<bool> muted{false};
    std::atomic<bool> monitorMix{false};
    std::atomic<float> pitchSemitones{0.0f};
    std::atomic<float> formantPct{0.0f};
    std::atomic<float> eqBassDb{0.0f};
    std::atomic<float> eqMidDb{0.0f};
    std::atomic<float> eqTrebleDb{0.0f};
    std::atomic<float> ringModMix{0.0f};
    std::atomic<float> ringModHz{120.0f};
    std::atomic<float> radioMix{0.0f};
    std::atomic<float> megaphoneMix{0.0f};
    std::atomic<float> echoMix{0.0f};
    std::atomic<float> dryWetMix{1.0f};
    std::atomic<int> pitchQualityMode{0};
};

/**
 * Wait-free telemetry published from audio thread -> polled by UI service.
 */
struct AtomicTelemetry {
    std::atomic<float> inputPeakDb{-90.0f};
    std::atomic<float> outputPeakDb{-90.0f};
    std::atomic<float> inputRmsDb{-90.0f};
    std::atomic<float> outputRmsDb{-90.0f};
    std::atomic<float> nrGainReductionDb{0.0f};
    std::atomic<float> vadProbability{0.0f};
    std::atomic<bool> vadActive{false};
    std::atomic<float> dspLatencyMs{0.0f};
    std::atomic<float> streamLatencyMs{0.0f};
    std::atomic<float> actualSampleRateHz{48000.0f};
    std::atomic<int32_t> framesPerBurst{0};
    std::atomic<int32_t> bufferSizeFrames{0};
    std::atomic<int32_t> xRunCount{0};
    std::atomic<bool> isAAudio{false};
    std::atomic<bool> isExclusive{false};
    std::atomic<bool> isResampling{false};
    std::atomic<bool> ipcClientConnected{false};
    std::atomic<bool> running{false};
};

static constexpr int kTelemetryFloatCount = 14;
static constexpr int kFlagAAudio = 1 << 0;
static constexpr int kFlagExclusive = 1 << 1;
static constexpr int kFlagResampling = 1 << 2;
static constexpr int kFlagIpcClient = 1 << 3;
static constexpr int kFlagRunning = 1 << 4;

} // namespace voxpass
