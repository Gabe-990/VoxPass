#include "PitchFormantStage.h"
#include "DspParams.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace voxpass {

void PitchFormantStage::prepare(float sampleRate, int maxBlockFrames) {
    sampleRate_ = std::max(sampleRate, 8000.0f);
    // Low-latency STFT configuration (~10.7 ms window @ 48 kHz, split CPU evenly across bursts)
    stretchLowLat_.configure(1, 512, 128, /*splitComputation=*/true);
    // High-quality formant-preserving preset
    stretchHq_.presetCheaper(1, sampleRate_, /*splitComputation=*/true);

    const size_t cap = static_cast<size_t>(std::max(maxBlockFrames, 1024));
    wetBuf_.assign(cap, 0.0f);
    dryBuf_.assign(cap, 0.0f);
    reset();
}

void PitchFormantStage::reset() noexcept {
    stretchLowLat_.reset();
    stretchHq_.reset();
    active_ = false;
    fade_ = 0.0f;
    currentLatencySamples_ = 0;
}

void PitchFormantStage::process(float* buffer, int numFrames,
                                float pitchSemitones, float formantPct, int qualityMode) noexcept {
    if (numFrames <= 0) return;

    const float p = std::clamp(pitchSemitones, -12.0f, 12.0f);
    const float f = std::clamp(formantPct, -100.0f, 100.0f);
    const bool needsProcessing = (std::fabs(p) >= 0.05f) || (std::fabs(f) >= 1.0f);

    if (!needsProcessing && fade_ <= 0.001f) {
        active_ = false;
        fade_ = 0.0f;
        currentLatencySamples_ = 0;
        return;
    }

    const int qMode = (qualityMode == 1) ? 1 : 0;
    auto& stretcher = (qMode == 1) ? stretchHq_ : stretchLowLat_;

    // Reset stretcher cleanly on wake-up or quality mode switch to avoid stale transients
    if (!active_ || qMode != lastQualityMode_) {
        stretcher.reset();
        lastQualityMode_ = qMode;
        active_ = true;
    }

    stretcher.setTransposeSemitones(p, 0.0f);
    // Map -100%..+100% formant to -6..+6 semitones with pitch compensation for independent timbre
    const float formantSemitones = (f / 100.0f) * 6.0f;
    stretcher.setFormantFactor(std::pow(2.0f, formantSemitones / 12.0f), /*compensatePitch=*/true);

    const int safeFrames = std::min(numFrames, static_cast<int>(dryBuf_.size()));
    std::memcpy(dryBuf_.data(), buffer, static_cast<size_t>(safeFrames) * sizeof(float));

    float* inPtrs[1] = { dryBuf_.data() };
    float* outPtrs[1] = { wetBuf_.data() };
    stretcher.process(inPtrs, safeFrames, outPtrs, safeFrames);

    currentLatencySamples_ = stretcher.inputLatency() + stretcher.outputLatency();

    const float targetFade = needsProcessing ? 1.0f : 0.0f;
    const float rampStep = 1.0f / std::max(1.0f, sampleRate_ * 0.005f);
    for (int i = 0; i < safeFrames; ++i) {
        if (fade_ < targetFade) {
            fade_ = std::min(targetFade, fade_ + rampStep);
        } else if (fade_ > targetFade) {
            fade_ = std::max(targetFade, fade_ - rampStep);
        }
        buffer[i] = sanitizeSample(dryBuf_[i] * (1.0f - fade_) + wetBuf_[i] * fade_);
    }

    if (!needsProcessing && fade_ <= 0.001f) {
        active_ = false;
        currentLatencySamples_ = 0;
    }
}

} // namespace voxpass
