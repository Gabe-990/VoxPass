#include "DspPipeline.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace voxpass {

void DspPipeline::prepare(float sampleRate, int maxBlockFrames) {
    sampleRate_ = std::max(sampleRate, 8000.0f);
    const size_t cap = static_cast<size_t>(std::max(maxBlockFrames, 1024));
    rawPostGainBuf_.assign(cap, 0.0f);
    cleanPostNrBuf_.assign(cap, 0.0f);
    wetBuf_.assign(cap, 0.0f);

    hpf_.reset();
    eqBass_.reset();
    eqMid_.reset();
    eqTreble_.reset();
    gate_.prepare(sampleRate_);
    rnnoise_.prepare(sampleRate_, static_cast<int>(cap));
    pitchFormant_.prepare(sampleRate_, static_cast<int>(cap));
    texture_.prepare(sampleRate_);
    dynamics_.prepare(sampleRate_);

    lastHpfHz_ = -1.0f;
    lastBassDb_ = 999.0f;
    lastMidDb_ = 999.0f;
    lastTrebleDb_ = 999.0f;
    peakInHold_ = 0.0f;
    peakOutHold_ = 0.0f;
    smoothedInputGain_ = 1.0f;
    smoothedDryWet_ = 1.0f;
    filterBypassFade_ = 1.0f;
    muteFade_ = 1.0f;
}

void DspPipeline::reset() noexcept {
    hpf_.reset();
    eqBass_.reset();
    eqMid_.reset();
    eqTreble_.reset();
    gate_.reset();
    rnnoise_.reset();
    pitchFormant_.reset();
    texture_.reset();
    dynamics_.reset();
    peakInHold_ = 0.0f;
    peakOutHold_ = 0.0f;
}

void DspPipeline::processBlock(const float* input, float* output, int numFrames,
                               const AtomicDspParams& params, AtomicTelemetry& telemetry) noexcept {
    if (!input || !output || numFrames <= 0) return;

    const DspParamSnapshot p = params.readSnapshot();
    const int maxChunk = static_cast<int>(rawPostGainBuf_.size());
    const float ramp5ms = 1.0f / std::max(1.0f, sampleRate_ * 0.005f);
    const float smoothCoeff = 1.0f - std::exp(-1.0f / (sampleRate_ * 0.004f));

    // Update biquad coefficients only when changed
    if (std::fabs(p.hpfCutoffHz - lastHpfHz_) > 0.5f) {
        lastHpfHz_ = p.hpfCutoffHz;
        if (p.hpfCutoffHz < 20.0f) hpf_.setBypass();
        else hpf_.setHighPass(sampleRate_, p.hpfCutoffHz, 0.70710678);
    }
    if (std::fabs(p.eqBassDb - lastBassDb_) > 0.05f) {
        lastBassDb_ = p.eqBassDb;
        eqBass_.setLowShelf(sampleRate_, 100.0, p.eqBassDb, 0.8);
    }
    if (std::fabs(p.eqMidDb - lastMidDb_) > 0.05f) {
        lastMidDb_ = p.eqMidDb;
        eqMid_.setPeakingEQ(sampleRate_, 1500.0, p.eqMidDb, 1.0);
    }
    if (std::fabs(p.eqTrebleDb - lastTrebleDb_) > 0.05f) {
        lastTrebleDb_ = p.eqTrebleDb;
        eqTreble_.setHighShelf(sampleRate_, 6000.0, p.eqTrebleDb, 0.8);
    }

    const float targetGain = dbToLinear(p.inputGainDb);
    const float targetFilter = p.filterEnabled ? 1.0f : 0.0f;
    const float targetMute = p.muted ? 0.0f : 1.0f;

    float inPeak = 0.0f;
    float outPeak = 0.0f;
    float inSqSum = 0.0f;
    float outSqSum = 0.0f;

    int processed = 0;
    while (processed < numFrames) {
        const int n = std::min(numFrames - processed, maxChunk);
        const float* inPtr = input + processed;
        float* outPtr = output + processed;

        // 1. Input Gain + Raw Capture Metering
        for (int i = 0; i < n; ++i) {
            const float raw = sanitizeSample(inPtr[i]);
            inPeak = std::max(inPeak, std::fabs(raw));
            inSqSum += raw * raw;
            smoothedInputGain_ += (targetGain - smoothedInputGain_) * smoothCoeff;
            const float gained = sanitizeSample(raw * smoothedInputGain_);
            rawPostGainBuf_[i] = gained;
            cleanPostNrBuf_[i] = gained;
        }

        // 2. High-Pass Rumble Filter
        if (p.hpfCutoffHz >= 20.0f) {
            for (int i = 0; i < n; ++i) {
                cleanPostNrBuf_[i] = hpf_.process(cleanPostNrBuf_[i]);
            }
        }

        // 3. Noise Gate
        gate_.process(cleanPostNrBuf_.data(), n, p.gateEnabled,
                      p.gateThresholdDb, p.gateAttackMs, p.gateReleaseMs);

        // 4. RNNoise Background Noise Reduction + VAD
        rnnoise_.process(cleanPostNrBuf_.data(), n, p.nrEnabled, p.nrMode);

        // Copy denoised signal into wet voice-filter buffer
        std::memcpy(wetBuf_.data(), cleanPostNrBuf_.data(), static_cast<size_t>(n) * sizeof(float));

        // 5. Voice Filter Chain: Pitch/Formant -> 3-Band EQ -> Texture -> De-Esser
        pitchFormant_.process(wetBuf_.data(), n,
                              p.pitchSemitones, p.formantPct, p.pitchQualityMode);

        if (std::fabs(p.eqBassDb) > 0.05f || std::fabs(p.eqMidDb) > 0.05f || std::fabs(p.eqTrebleDb) > 0.05f) {
            for (int i = 0; i < n; ++i) {
                float s = wetBuf_[i];
                s = eqBass_.process(s);
                s = eqMid_.process(s);
                s = eqTreble_.process(s);
                wetBuf_[i] = s;
            }
        }

        texture_.process(wetBuf_.data(), n,
                         p.ringModMix, p.ringModHz,
                         p.radioMix, p.megaphoneMix, p.echoMix);

        dynamics_.processDeEsser(wetBuf_.data(), n);

        // 6. Dry/Wet Mixer (blends clean denoised voice <-> filtered voice)
        for (int i = 0; i < n; ++i) {
            smoothedDryWet_ += (p.dryWetMix - smoothedDryWet_) * smoothCoeff;
            const float w = smoothedDryWet_;
            wetBuf_[i] = sanitizeSample(cleanPostNrBuf_[i] * (1.0f - w) + wetBuf_[i] * w);
        }

        // 7. Output Limiter (-1.0 dB ceiling)
        dynamics_.processLimiter(wetBuf_.data(), n);

        // 8. Instant Filter Bypass (5 ms crossfade raw mic <-> processed) + Mute Crossfade
        for (int i = 0; i < n; ++i) {
            if (filterBypassFade_ < targetFilter) {
                filterBypassFade_ = std::min(targetFilter, filterBypassFade_ + ramp5ms);
            } else if (filterBypassFade_ > targetFilter) {
                filterBypassFade_ = std::max(targetFilter, filterBypassFade_ - ramp5ms);
            }
            if (muteFade_ < targetMute) {
                muteFade_ = std::min(targetMute, muteFade_ + ramp5ms);
            } else if (muteFade_ > targetMute) {
                muteFade_ = std::max(targetMute, muteFade_ - ramp5ms);
            }

            const float fMix = filterBypassFade_;
            const float outSample = sanitizeSample(
                (rawPostGainBuf_[i] * (1.0f - fMix) + wetBuf_[i] * fMix) * muteFade_);
            outPtr[i] = outSample;
            outPeak = std::max(outPeak, std::fabs(outSample));
            outSqSum += outSample * outSample;
        }

        processed += n;
    }

    // Smooth peak meters and publish wait-free telemetry
    peakInHold_ = std::max(inPeak, peakInHold_ * 0.88f);
    peakOutHold_ = std::max(outPeak, peakOutHold_ * 0.88f);
    const float inRms = std::sqrt(inSqSum / numFrames);
    const float outRms = std::sqrt(outSqSum / numFrames);

    telemetry.inputPeakDb.store(linearToDb(peakInHold_), std::memory_order_relaxed);
    telemetry.outputPeakDb.store(linearToDb(peakOutHold_), std::memory_order_relaxed);
    telemetry.inputRmsDb.store(linearToDb(inRms), std::memory_order_relaxed);
    telemetry.outputRmsDb.store(linearToDb(outRms), std::memory_order_relaxed);
    telemetry.nrGainReductionDb.store(rnnoise_.gainReductionDb(), std::memory_order_relaxed);
    telemetry.vadProbability.store(rnnoise_.vadProbability(), std::memory_order_relaxed);
    telemetry.vadActive.store(rnnoise_.vadActive(), std::memory_order_relaxed);
    telemetry.isResampling.store(rnnoise_.isResampling(), std::memory_order_relaxed);

    const float dspLatMs =
        static_cast<float>(rnnoise_.latencySamples() + pitchFormant_.latencySamples()) * 1000.0f /
        sampleRate_;
    telemetry.dspLatencyMs.store(dspLatMs, std::memory_order_relaxed);
}

} // namespace voxpass
