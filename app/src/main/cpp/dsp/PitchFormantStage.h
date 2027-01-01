#pragma once

#include "signalsmith-stretch.h"
#include <vector>

namespace voxpass {

/**
 * Real-time Pitch & Independent Formant Shifter using Signalsmith Stretch (MIT).
 *
 * - Bypassed cleanly (0 STFT delay, 0 CPU) when pitch ~ 0 st & formant ~ 0%.
 * - Mode 0 (Low Latency): block=512 (~10.7 ms @ 48 kHz), interval=128, splitComputation=true.
 * - Mode 1 (High Quality): presetCheaper() (~100 ms window, crystal-clear formant tracking).
 *
 * ZERO heap allocations inside process().
 */
class PitchFormantStage {
public:
    void prepare(float sampleRate, int maxBlockFrames);
    void reset() noexcept;

    void process(float* buffer, int numFrames,
                 float pitchSemitones, float formantPct, int qualityMode) noexcept;

    int latencySamples() const noexcept { return active_ ? currentLatencySamples_ : 0; }

private:
    signalsmith::stretch::SignalsmithStretch<float> stretchLowLat_{0x56504153L};
    signalsmith::stretch::SignalsmithStretch<float> stretchHq_{0x56504153L};

    float sampleRate_ = 48000.0f;
    bool active_ = false;
    int lastQualityMode_ = 0;
    int currentLatencySamples_ = 0;
    float fade_ = 0.0f;

    std::vector<float> wetBuf_;
    std::vector<float> dryBuf_;
};

} // namespace voxpass
