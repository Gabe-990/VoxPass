#pragma once

#include "BiquadFilter.h"
#include "DspParams.h"
#include "Dynamics.h"
#include "NoiseGate.h"
#include "PitchFormantStage.h"
#include "RnnoiseStage.h"
#include "TextureEffects.h"

#include <vector>

namespace voxpass {

/**
 * Master lock-free real-time DSP signal chain:
 *
 * Mic -> Input Gain -> HPF (Bypass/60/80/120 Hz) -> Noise Gate -> RNNoise (NR + VAD)
 *     -> [5ms Crossfade Bypass] Pitch/Formant -> 3-Band EQ -> Texture -> De-Esser
 *     -> Output Limiter (-1 dB) -> Dry/Wet Mixer -> [5ms Crossfade Mute]
 */
class DspPipeline {
public:
    void prepare(float sampleRate, int maxBlockFrames);
    void reset() noexcept;

    void processBlock(const float* input, float* output, int numFrames,
                      const AtomicDspParams& params, AtomicTelemetry& telemetry) noexcept;

private:
    float sampleRate_ = 48000.0f;

    // Pre-allocated scratch buffers (zero allocations in processBlock)
    std::vector<float> rawPostGainBuf_;
    std::vector<float> cleanPostNrBuf_;
    std::vector<float> wetBuf_;

    BiquadFilter hpf_;
    BiquadFilter eqBass_;
    BiquadFilter eqMid_;
    BiquadFilter eqTreble_;
    NoiseGate gate_;
    RnnoiseStage rnnoise_;
    PitchFormantStage pitchFormant_;
    TextureEffects texture_;
    DynamicsStage dynamics_;

    // Smoothed states (eliminate zipper noise & clicks)
    float smoothedInputGain_ = 1.0f;
    float smoothedDryWet_ = 1.0f;
    float filterBypassFade_ = 1.0f; // 1 = active, 0 = bypassed
    float muteFade_ = 1.0f;         // 1 = unmuted, 0 = muted

    float lastHpfHz_ = -1.0f;
    float lastBassDb_ = 999.0f;
    float lastMidDb_ = 999.0f;
    float lastTrebleDb_ = 999.0f;
    float peakInHold_ = 0.0f;
    float peakOutHold_ = 0.0f;
};

} // namespace voxpass
