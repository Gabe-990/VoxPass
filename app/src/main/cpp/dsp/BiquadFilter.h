#pragma once

#include "DspParams.h"
#include <algorithm>
#include <cmath>

namespace voxpass {

/**
 * Direct Form II Transposed biquad filter using RBJ Audio EQ Cookbook formulas.
 * Safe against extreme parameters and denormals. Zero allocations.
 */
class BiquadFilter {
public:
    static constexpr double kPi = 3.14159265358979323846;

    void reset() noexcept {
        z1_ = 0.0;
        z2_ = 0.0;
    }

    void setBypass() noexcept {
        b0_ = 1.0; b1_ = 0.0; b2_ = 0.0;
        a1_ = 0.0; a2_ = 0.0;
    }

    void setHighPass(double sampleRate, double cutoffHz, double q = 0.70710678) noexcept {
        const double sr = std::max(sampleRate, 8000.0);
        const double fc = std::clamp(cutoffHz, 10.0, sr * 0.45);
        const double qc = std::clamp(q, 0.25, 10.0);
        const double w0 = 2.0 * kPi * fc / sr;
        const double cosW = std::cos(w0);
        const double alpha = std::sin(w0) / (2.0 * qc);
        const double a0 = 1.0 + alpha;
        b0_ = ((1.0 + cosW) * 0.5) / a0;
        b1_ = (-(1.0 + cosW)) / a0;
        b2_ = ((1.0 + cosW) * 0.5) / a0;
        a1_ = (-2.0 * cosW) / a0;
        a2_ = (1.0 - alpha) / a0;
    }

    void setLowPass(double sampleRate, double cutoffHz, double q = 0.70710678) noexcept {
        const double sr = std::max(sampleRate, 8000.0);
        const double fc = std::clamp(cutoffHz, 20.0, sr * 0.45);
        const double qc = std::clamp(q, 0.25, 10.0);
        const double w0 = 2.0 * kPi * fc / sr;
        const double cosW = std::cos(w0);
        const double alpha = std::sin(w0) / (2.0 * qc);
        const double a0 = 1.0 + alpha;
        b0_ = ((1.0 - cosW) * 0.5) / a0;
        b1_ = (1.0 - cosW) / a0;
        b2_ = ((1.0 - cosW) * 0.5) / a0;
        a1_ = (-2.0 * cosW) / a0;
        a2_ = (1.0 - alpha) / a0;
    }

    void setBandPass(double sampleRate, double centerHz, double q = 1.0) noexcept {
        const double sr = std::max(sampleRate, 8000.0);
        const double fc = std::clamp(centerHz, 20.0, sr * 0.45);
        const double qc = std::clamp(q, 0.25, 12.0);
        const double w0 = 2.0 * kPi * fc / sr;
        const double cosW = std::cos(w0);
        const double alpha = std::sin(w0) / (2.0 * qc);
        const double a0 = 1.0 + alpha;
        b0_ = alpha / a0;
        b1_ = 0.0;
        b2_ = -alpha / a0;
        a1_ = (-2.0 * cosW) / a0;
        a2_ = (1.0 - alpha) / a0;
    }

    void setLowShelf(double sampleRate, double freqHz, double gainDb, double slope = 0.8) noexcept {
        const double sr = std::max(sampleRate, 8000.0);
        const double fc = std::clamp(freqHz, 20.0, sr * 0.45);
        const double gdb = std::clamp(gainDb, -18.0, 18.0);
        if (std::fabs(gdb) < 0.01) { setBypass(); return; }
        const double A = std::pow(10.0, gdb / 40.0);
        const double w0 = 2.0 * kPi * fc / sr;
        const double cosW = std::cos(w0);
        const double sinW = std::sin(w0);
        const double alpha = sinW * 0.5 * std::sqrt((A + 1.0 / A) * (1.0 / slope - 1.0) + 2.0);
        const double sqrtA2Alpha = 2.0 * std::sqrt(A) * alpha;
        const double a0 = (A + 1.0) + (A - 1.0) * cosW + sqrtA2Alpha;
        b0_ = (A * ((A + 1.0) - (A - 1.0) * cosW + sqrtA2Alpha)) / a0;
        b1_ = (2.0 * A * ((A - 1.0) - (A + 1.0) * cosW)) / a0;
        b2_ = (A * ((A + 1.0) - (A - 1.0) * cosW - sqrtA2Alpha)) / a0;
        a1_ = (-2.0 * ((A - 1.0) + (A + 1.0) * cosW)) / a0;
        a2_ = ((A + 1.0) + (A - 1.0) * cosW - sqrtA2Alpha) / a0;
    }

    void setHighShelf(double sampleRate, double freqHz, double gainDb, double slope = 0.8) noexcept {
        const double sr = std::max(sampleRate, 8000.0);
        const double fc = std::clamp(freqHz, 20.0, sr * 0.45);
        const double gdb = std::clamp(gainDb, -18.0, 18.0);
        if (std::fabs(gdb) < 0.01) { setBypass(); return; }
        const double A = std::pow(10.0, gdb / 40.0);
        const double w0 = 2.0 * kPi * fc / sr;
        const double cosW = std::cos(w0);
        const double sinW = std::sin(w0);
        const double alpha = sinW * 0.5 * std::sqrt((A + 1.0 / A) * (1.0 / slope - 1.0) + 2.0);
        const double sqrtA2Alpha = 2.0 * std::sqrt(A) * alpha;
        const double a0 = (A + 1.0) - (A - 1.0) * cosW + sqrtA2Alpha;
        b0_ = (A * ((A + 1.0) + (A - 1.0) * cosW + sqrtA2Alpha)) / a0;
        b1_ = (-2.0 * A * ((A - 1.0) + (A + 1.0) * cosW)) / a0;
        b2_ = (A * ((A + 1.0) + (A - 1.0) * cosW - sqrtA2Alpha)) / a0;
        a1_ = (2.0 * ((A - 1.0) - (A + 1.0) * cosW)) / a0;
        a2_ = ((A + 1.0) - (A - 1.0) * cosW - sqrtA2Alpha) / a0;
    }

    void setPeakingEQ(double sampleRate, double freqHz, double gainDb, double q = 1.0) noexcept {
        const double sr = std::max(sampleRate, 8000.0);
        const double fc = std::clamp(freqHz, 20.0, sr * 0.45);
        const double gdb = std::clamp(gainDb, -18.0, 18.0);
        if (std::fabs(gdb) < 0.01) { setBypass(); return; }
        const double A = std::pow(10.0, gdb / 40.0);
        const double qc = std::clamp(q, 0.25, 10.0);
        const double w0 = 2.0 * kPi * fc / sr;
        const double cosW = std::cos(w0);
        const double alpha = std::sin(w0) / (2.0 * qc);
        const double a0 = 1.0 + alpha / A;
        b0_ = (1.0 + alpha * A) / a0;
        b1_ = (-2.0 * cosW) / a0;
        b2_ = (1.0 - alpha * A) / a0;
        a1_ = (-2.0 * cosW) / a0;
        a2_ = (1.0 - alpha / A) / a0;
    }

    float process(float in) noexcept {
        const double x = static_cast<double>(sanitizeSample(in));
        const double y = b0_ * x + z1_;
        z1_ = b1_ * x - a1_ * y + z2_;
        z2_ = b2_ * x - a2_ * y;
        return sanitizeSample(static_cast<float>(y));
    }

private:
    double b0_ = 1.0, b1_ = 0.0, b2_ = 0.0;
    double a1_ = 0.0, a2_ = 0.0;
    double z1_ = 0.0, z2_ = 0.0;
};

} // namespace voxpass
