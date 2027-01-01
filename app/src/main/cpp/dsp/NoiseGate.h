#pragma once

#include "DspParams.h"
#include <algorithm>
#include <cmath>

namespace voxpass {

/**
 * Hysteresis-stabilized real-time noise gate with smooth attack/release envelope.
 */
class NoiseGate {
public:
    void prepare(float sampleRate) noexcept {
        sampleRate_ = std::max(sampleRate, 8000.0f);
        env_ = 0.0f;
        gain_ = 1.0f;
        gateOpen_ = true;
        updateCoeffs(6.0f, 140.0f);
    }

    void reset() noexcept {
        env_ = 0.0f;
        gain_ = 1.0f;
        gateOpen_ = true;
    }

    void process(float* buffer, int numFrames, bool enabled,
                 float thresholdDb, float attackMs, float releaseMs) noexcept {
        if (!enabled) {
            const float step = 1.0f / std::max(1.0f, sampleRate_ * 0.005f);
            for (int i = 0; i < numFrames; ++i) {
                gain_ = std::min(1.0f, gain_ + step);
                buffer[i] *= gain_;
            }
            return;
        }

        updateCoeffs(attackMs, releaseMs);
        const float openThresh = dbToLinear(std::clamp(thresholdDb, -60.0f, -10.0f));
        const float closeThresh = dbToLinear(std::clamp(thresholdDb - 4.0f, -66.0f, -14.0f));

        for (int i = 0; i < numFrames; ++i) {
            const float s = buffer[i];
            const float absS = std::fabs(s);
            if (absS > env_) {
                env_ = envAttack_ * env_ + (1.0f - envAttack_) * absS;
            } else {
                env_ = envRelease_ * env_ + (1.0f - envRelease_) * absS;
            }

            if (gateOpen_) {
                if (env_ < closeThresh) gateOpen_ = false;
            } else {
                if (env_ >= openThresh) gateOpen_ = true;
            }

            const float targetGain = gateOpen_ ? 1.0f : 0.0f;
            if (targetGain > gain_) {
                gain_ = gainAttack_ * gain_ + (1.0f - gainAttack_) * targetGain;
            } else {
                gain_ = gainRelease_ * gain_ + (1.0f - gainRelease_) * targetGain;
            }
            buffer[i] = sanitizeSample(s * gain_);
        }
    }

private:
    void updateCoeffs(float attackMs, float releaseMs) noexcept {
        const float aMs = std::clamp(attackMs, 1.0f, 50.0f);
        const float rMs = std::clamp(releaseMs, 20.0f, 500.0f);
        if (std::fabs(aMs - lastAttackMs_) < 0.05f && std::fabs(rMs - lastReleaseMs_) < 0.2f) {
            return;
        }
        lastAttackMs_ = aMs;
        lastReleaseMs_ = rMs;
        gainAttack_ = std::exp(-1.0f / (sampleRate_ * (aMs * 0.001f)));
        gainRelease_ = std::exp(-1.0f / (sampleRate_ * (rMs * 0.001f)));
        envAttack_ = std::exp(-1.0f / (sampleRate_ * 0.002f));
        envRelease_ = std::exp(-1.0f / (sampleRate_ * 0.035f));
    }

    float sampleRate_ = 48000.0f;
    float env_ = 0.0f;
    float gain_ = 1.0f;
    bool gateOpen_ = true;
    float lastAttackMs_ = -1.0f;
    float lastReleaseMs_ = -1.0f;
    float envAttack_ = 0.99f;
    float envRelease_ = 0.999f;
    float gainAttack_ = 0.99f;
    float gainRelease_ = 0.999f;
};

} // namespace voxpass
