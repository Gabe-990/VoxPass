#pragma once

#include "BiquadFilter.h"
#include "DspParams.h"
#include <algorithm>
#include <cmath>

namespace voxpass {

/**
 * Automatic split-band De-Esser (tames harsh 5.5 - 9 kHz sibilance)
 * and soft-knee Output Limiter (-1.0 dB ceiling). Zero allocations.
 */
class DynamicsStage {
public:
    static constexpr float kCeilingLin = 0.89125094f; // -1.0 dBFS

    void prepare(float sampleRate) noexcept {
        sampleRate_ = std::max(sampleRate, 8000.0f);
        sibDetector_.setBandPass(sampleRate_, 7000.0, 2.0);
        sibEnv_ = 0.0f;
        limGain_ = 1.0f;
        sibAttack_ = std::exp(-1.0f / (sampleRate_ * 0.002f));
        sibRelease_ = std::exp(-1.0f / (sampleRate_ * 0.045f));
        limRelease_ = std::exp(-1.0f / (sampleRate_ * 0.040f));
    }

    void reset() noexcept {
        sibDetector_.reset();
        sibEnv_ = 0.0f;
        limGain_ = 1.0f;
    }

    void processDeEsser(float* buffer, int numFrames) noexcept {
        constexpr float kThreshold = 0.11f;
        for (int i = 0; i < numFrames; ++i) {
            const float x = buffer[i];
            const float sib = sibDetector_.process(x);
            const float absSib = std::fabs(sib);
            if (absSib > sibEnv_) {
                sibEnv_ = sibAttack_ * sibEnv_ + (1.0f - sibAttack_) * absSib;
            } else {
                sibEnv_ = sibRelease_ * sibEnv_ + (1.0f - sibRelease_) * absSib;
            }

            if (sibEnv_ > kThreshold) {
                const float excess = std::min((sibEnv_ - kThreshold) / kThreshold, 1.5f);
                const float reduction = std::min(excess * 0.48f, 0.72f);
                buffer[i] = sanitizeSample(x - sib * reduction);
            }
        }
    }

    void processLimiter(float* buffer, int numFrames) noexcept {
        for (int i = 0; i < numFrames; ++i) {
            float x = sanitizeSample(buffer[i]);
            const float absX = std::fabs(x);
            float targetGain = 1.0f;
            if (absX > kCeilingLin) {
                targetGain = kCeilingLin / absX;
            }
            if (targetGain < limGain_) {
                limGain_ = targetGain; // instant attack catches transients
            } else {
                limGain_ = limRelease_ * limGain_ + (1.0f - limRelease_) * targetGain;
            }
            x *= limGain_;
            // Soft safety clamp at -1 dB ceiling
            if (x > kCeilingLin) {
                x = kCeilingLin;
            } else if (x < -kCeilingLin) {
                x = -kCeilingLin;
            }
            buffer[i] = x;
        }
    }

private:
    float sampleRate_ = 48000.0f;
    BiquadFilter sibDetector_;
    float sibEnv_ = 0.0f;
    float limGain_ = 1.0f;
    float sibAttack_ = 0.99f;
    float sibRelease_ = 0.999f;
    float limRelease_ = 0.999f;
};

} // namespace voxpass
