#pragma once

#include "BiquadFilter.h"
#include "DspParams.h"
#include <algorithm>
#include <cmath>
#include <vector>

namespace voxpass {

/**
 * Lightweight voice texture & modulation effects:
 * - Ring Modulator / Robotize
 * - Radio / Walkie-Talkie Bandpass (300 Hz - 3.4 kHz + grit)
 * - Megaphone / Intercom asymmetric saturation
 * - Subtle room/slap echo (pre-allocated 500ms circular buffer, default 0%)
 */
class TextureEffects {
public:
    static constexpr double kTwoPi = 6.28318530717958647692;

    void prepare(float sampleRate) noexcept {
        sampleRate_ = std::max(sampleRate, 8000.0f);
        radioHpf_.setHighPass(sampleRate_, 300.0, 0.75);
        radioLpf_.setLowPass(sampleRate_, 3400.0, 0.85);
        megaHpf_.setHighPass(sampleRate_, 520.0, 0.9);
        megaLpf_.setLowPass(sampleRate_, 2800.0, 1.2);
        echoDamp_.setLowPass(sampleRate_, 2600.0, 0.707);

        // Pre-allocate max 500ms delay line during setup (never on audio thread)
        const size_t maxDelaySamples = static_cast<size_t>(std::ceil(sampleRate_ * 0.5f)) + 8;
        echoBuffer_.assign(maxDelaySamples, 0.0f);
        echoDelaySamples_ = std::min(static_cast<size_t>(sampleRate_ * 0.16f), maxDelaySamples - 1);
        echoWriteIdx_ = 0;
        ringPhase_ = 0.0;
    }

    void reset() noexcept {
        radioHpf_.reset();
        radioLpf_.reset();
        megaHpf_.reset();
        megaLpf_.reset();
        echoDamp_.reset();
        std::fill(echoBuffer_.begin(), echoBuffer_.end(), 0.0f);
        echoWriteIdx_ = 0;
        ringPhase_ = 0.0;
    }

    void process(float* buffer, int numFrames,
                 float ringModMix, float ringModHz,
                 float radioMix, float megaphoneMix, float echoMix) noexcept {
        const bool doRing = ringModMix > 0.001f;
        const bool doRadio = radioMix > 0.001f;
        const bool doMega = megaphoneMix > 0.001f;
        const bool doEcho = echoMix > 0.001f && !echoBuffer_.empty();
        if (!doRing && !doRadio && !doMega && !doEcho) return;

        const double phaseInc = kTwoPi * static_cast<double>(std::clamp(ringModHz, 30.0f, 800.0f)) /
                                static_cast<double>(sampleRate_);
        const size_t echoCap = echoBuffer_.size();

        for (int i = 0; i < numFrames; ++i) {
            float s = buffer[i];

            if (doRing) {
                const float carrier = static_cast<float>(std::sin(ringPhase_));
                ringPhase_ += phaseInc;
                if (ringPhase_ >= kTwoPi) ringPhase_ -= kTwoPi;
                const float mod = s * carrier;
                s = s * (1.0f - ringModMix) + mod * ringModMix;
            }

            if (doRadio) {
                float r = radioLpf_.process(radioHpf_.process(s));
                // Gentle tactical radio grit + subtle squelch gating
                r = std::tanh(r * 2.6f) * 0.85f;
                if (std::fabs(r) < 0.008f) r *= 0.25f;
                s = s * (1.0f - radioMix) + r * radioMix;
            }

            if (doMega) {
                float m = megaLpf_.process(megaHpf_.process(s));
                // Asymmetric intercom saturation
                const float driven = m * 3.8f + (m > 0.0f ? 0.08f * m : -0.04f * m);
                m = std::tanh(driven) * 0.8f;
                s = s * (1.0f - megaphoneMix) + m * megaphoneMix;
            }

            if (doEcho) {
                const size_t readIdx = (echoWriteIdx_ + echoCap - echoDelaySamples_) % echoCap;
                const float delayed = echoDamp_.process(echoBuffer_[readIdx]);
                echoBuffer_[echoWriteIdx_] = sanitizeSample(s + delayed * 0.28f);
                echoWriteIdx_ = (echoWriteIdx_ + 1) % echoCap;
                s = sanitizeSample(s + delayed * (echoMix * 0.45f));
            }

            buffer[i] = sanitizeSample(s);
        }
    }

private:
    float sampleRate_ = 48000.0f;
    double ringPhase_ = 0.0;
    BiquadFilter radioHpf_;
    BiquadFilter radioLpf_;
    BiquadFilter megaHpf_;
    BiquadFilter megaLpf_;
    BiquadFilter echoDamp_;
    std::vector<float> echoBuffer_;
    size_t echoDelaySamples_ = 7680;
    size_t echoWriteIdx_ = 0;
};

} // namespace voxpass
