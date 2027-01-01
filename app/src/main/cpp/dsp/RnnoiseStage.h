#pragma once

#include "LockFreeSpsc.h"
#include <array>
#include <cstdint>
#include <vector>

struct DenoiseState;

namespace voxpass {

/**
 * Real-time RNNoise v0.2 wrapper with:
 * - Strict 480-sample (10 ms @ 48 kHz) lock-free accumulator FIFO
 * - Pre-allocated linear fractional resampler when device runs at 44.1 kHz
 * - Click-free 5 ms crossfade when toggling NR ON/OFF
 * - Live VAD probability & estimated gain reduction telemetry
 *
 * ZERO allocations inside process().
 */
class RnnoiseStage {
public:
    static constexpr int kRnnoiseRate = 48000;
    static constexpr int kFrameSize = 480;
    static constexpr float kScaleToInt16 = 32768.0f;
    static constexpr float kScaleToFloat = 1.0f / 32768.0f;

    RnnoiseStage() = default;
    ~RnnoiseStage();

    RnnoiseStage(const RnnoiseStage&) = delete;
    RnnoiseStage& operator=(const RnnoiseStage&) = delete;

    void prepare(float sampleRate, int maxBlockFrames);
    void reset() noexcept;

    void process(float* buffer, int numFrames, bool enabled, int mode) noexcept;

    float vadProbability() const noexcept { return vadProb_; }
    bool vadActive() const noexcept { return vadActive_; }
    float gainReductionDb() const noexcept { return gainReductionDb_; }
    bool isResampling() const noexcept { return needsResample_; }
    int latencySamples() const noexcept { return currentlyActive_ ? latencySamples_ : 0; }

private:
    void process48kBlock(const float* in48, float* out48, int count) noexcept;

    DenoiseState* st_ = nullptr;
    float sampleRate_ = 48000.0f;
    bool needsResample_ = false;
    bool currentlyActive_ = false;
    int latencySamples_ = kFrameSize;

    // Pre-allocated FIFOs & scratch (power-of-two capacity)
    LockFreeSpsc<float, 4096> inFifo48_;
    LockFreeSpsc<float, 4096> outFifo48_;
    std::array<float, kFrameSize> rnnoiseIn_{};
    std::array<float, kFrameSize> rnnoiseOut_{};
    std::vector<float> dryCopy_;
    std::vector<float> resampleIn_;
    std::vector<float> resampleOut_;

    // Fractional linear resampler state
    double upPhase_ = 0.0;
    float upPrevSample_ = 0.0f;
    double downPhase_ = 0.0;
    float downPrevSample_ = 0.0f;

    // Smooth bypass & strength state
    float wetCrossfade_ = 1.0f;
    float vadProb_ = 0.0f;
    bool vadActive_ = false;
    float gainReductionDb_ = 0.0f;
    float smoothedGrDb_ = 0.0f;
};

} // namespace voxpass
