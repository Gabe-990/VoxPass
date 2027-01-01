#include "RnnoiseStage.h"
#include "DspParams.h"

extern "C" {
#include "rnnoise.h"
}

#include <algorithm>
#include <cmath>
#include <cstring>

namespace voxpass {

RnnoiseStage::~RnnoiseStage() {
    if (st_) {
        rnnoise_destroy(st_);
        st_ = nullptr;
    }
}

void RnnoiseStage::prepare(float sampleRate, int maxBlockFrames) {
    sampleRate_ = std::max(sampleRate, 8000.0f);
    needsResample_ = std::fabs(sampleRate_ - static_cast<float>(kRnnoiseRate)) > 1.0f;
    latencySamples_ = static_cast<int>(std::lround(
        static_cast<double>(kFrameSize) * sampleRate_ / static_cast<double>(kRnnoiseRate)));

    if (!st_) {
        st_ = rnnoise_create(nullptr);
    } else {
        rnnoise_destroy(st_);
        st_ = rnnoise_create(nullptr);
    }

    const size_t cap = static_cast<size_t>(std::max(maxBlockFrames, 1024));
    dryCopy_.assign(cap, 0.0f);
    resampleIn_.assign(cap * 2 + 64, 0.0f);
    resampleOut_.assign(cap * 2 + 64, 0.0f);
    reset();
}

void RnnoiseStage::reset() noexcept {
    inFifo48_.reset();
    outFifo48_.reset();
    rnnoiseIn_.fill(0.0f);
    rnnoiseOut_.fill(0.0f);
    // Prime output FIFO with one 480-sample frame so first reads never starve
    outFifo48_.pushBulk(rnnoiseOut_.data(), kFrameSize);
    upPhase_ = 0.0;
    upPrevSample_ = 0.0f;
    downPhase_ = 0.0;
    downPrevSample_ = 0.0f;
    vadProb_ = 0.0f;
    vadActive_ = false;
    gainReductionDb_ = 0.0f;
    smoothedGrDb_ = 0.0f;
}

void RnnoiseStage::process48kBlock(const float* in48, float* out48, int count) noexcept {
    if (!st_) {
        std::memcpy(out48, in48, static_cast<size_t>(count) * sizeof(float));
        return;
    }

    inFifo48_.pushBulk(in48, static_cast<size_t>(count));

    while (inFifo48_.availableToRead() >= static_cast<size_t>(kFrameSize)) {
        inFifo48_.popBulk(rnnoiseIn_.data(), kFrameSize);

        float inEnergy = 0.0f;
        for (int i = 0; i < kFrameSize; ++i) {
            const float s = sanitizeSample(rnnoiseIn_[i]);
            inEnergy += s * s;
            rnnoiseIn_[i] = s * kScaleToInt16;
        }

        const float vad = rnnoise_process_frame(st_, rnnoiseOut_.data(), rnnoiseIn_.data());
        vadProb_ = std::clamp(vad, 0.0f, 1.0f);
        vadActive_ = vadProb_ >= 0.45f;

        float outEnergy = 0.0f;
        for (int i = 0; i < kFrameSize; ++i) {
            const float s = sanitizeSample(rnnoiseOut_[i] * kScaleToFloat);
            outEnergy += s * s;
            rnnoiseOut_[i] = s;
        }

        const float inRms = std::sqrt(inEnergy / kFrameSize);
        const float outRms = std::sqrt(outEnergy / kFrameSize);
        float instGr = 0.0f;
        if (inRms > 1e-4f) {
            instGr = std::clamp(linearToDb(inRms) - linearToDb(std::max(outRms, 1e-6f)), 0.0f, 36.0f);
        }
        smoothedGrDb_ = smoothedGrDb_ * 0.72f + instGr * 0.28f;
        gainReductionDb_ = smoothedGrDb_;

        outFifo48_.pushBulk(rnnoiseOut_.data(), kFrameSize);
    }

    const size_t popped = outFifo48_.popBulk(out48, static_cast<size_t>(count));
    if (popped < static_cast<size_t>(count)) {
        std::memset(out48 + popped, 0, (static_cast<size_t>(count) - popped) * sizeof(float));
    }
}

void RnnoiseStage::process(float* buffer, int numFrames, bool enabled, int mode) noexcept {
    if (numFrames <= 0) return;

    float targetMix = 0.0f;
    if (enabled) {
        switch (mode) {
            case 1: targetMix = 0.45f; break; // Subtle (Ambient Hum)
            case 2: targetMix = 0.78f; break; // Balanced (Fan/AC)
            case 3: targetMix = 1.00f; break; // Aggressive (Traffic/Keyboard/Crowd)
            default: targetMix = 0.0f; break;
        }
    }

    // Fast path: fully bypassed (zero RNNoise framing latency!)
    if (targetMix <= 0.001f && wetCrossfade_ <= 0.001f) {
        currentlyActive_ = false;
        wetCrossfade_ = 0.0f;
        gainReductionDb_ = 0.0f;
        smoothedGrDb_ *= 0.85f;
        // Estimate lightweight energy-based VAD while NR is off
        float energy = 0.0f;
        for (int i = 0; i < numFrames; ++i) energy += buffer[i] * buffer[i];
        const float rms = std::sqrt(energy / numFrames);
        vadProb_ = std::clamp((linearToDb(rms) + 52.0f) / 30.0f, 0.0f, 1.0f);
        vadActive_ = vadProb_ >= 0.45f;
        return;
    }

    currentlyActive_ = true;
    const int safeFrames = std::min(numFrames, static_cast<int>(dryCopy_.size()));
    std::memcpy(dryCopy_.data(), buffer, static_cast<size_t>(safeFrames) * sizeof(float));

    if (!needsResample_) {
        process48kBlock(dryCopy_.data(), buffer, safeFrames);
    } else {
        // Upsample deviceRate -> 48 kHz
        const double upRatio = static_cast<double>(sampleRate_) / static_cast<double>(kRnnoiseRate);
        const int maxResamp = static_cast<int>(resampleIn_.size());
        int produced48 = 0;
        while (produced48 < maxResamp) {
            const int idx = static_cast<int>(upPhase_);
            if (idx >= safeFrames) break;
            const float frac = static_cast<float>(upPhase_ - idx);
            const float s0 = (idx == 0) ? upPrevSample_ : dryCopy_[idx - 1];
            const float s1 = dryCopy_[idx];
            resampleIn_[produced48++] = s0 + (s1 - s0) * frac;
            upPhase_ += upRatio;
        }
        upPhase_ -= safeFrames;
        if (upPhase_ < 0.0) upPhase_ = 0.0;
        upPrevSample_ = dryCopy_[safeFrames - 1];

        process48kBlock(resampleIn_.data(), resampleOut_.data(), produced48);

        // Downsample 48 kHz -> deviceRate
        const double downRatio = static_cast<double>(kRnnoiseRate) / static_cast<double>(sampleRate_);
        for (int i = 0; i < safeFrames; ++i) {
            if (produced48 <= 0) {
                buffer[i] = 0.0f;
                continue;
            }
            const int idx = std::min(static_cast<int>(downPhase_), produced48 - 1);
            const float frac = static_cast<float>(downPhase_ - idx);
            const float s0 = (idx == 0) ? downPrevSample_ : resampleOut_[idx - 1];
            const float s1 = resampleOut_[idx];
            buffer[i] = s0 + (s1 - s0) * frac;
            downPhase_ += downRatio;
        }
        downPhase_ -= produced48;
        if (downPhase_ < 0.0) downPhase_ = 0.0;
        if (produced48 > 0) downPrevSample_ = resampleOut_[produced48 - 1];
    }

    // Smooth 5 ms crossfade for click-free toggling and strength adjustment
    const float rampStep = 1.0f / std::max(1.0f, sampleRate_ * 0.005f);
    for (int i = 0; i < safeFrames; ++i) {
        if (wetCrossfade_ < targetMix) {
            wetCrossfade_ = std::min(targetMix, wetCrossfade_ + rampStep);
        } else if (wetCrossfade_ > targetMix) {
            wetCrossfade_ = std::max(targetMix, wetCrossfade_ - rampStep);
        }
        const float w = wetCrossfade_;
        buffer[i] = sanitizeSample(dryCopy_[i] * (1.0f - w) + buffer[i] * w);
    }
}

} // namespace voxpass
