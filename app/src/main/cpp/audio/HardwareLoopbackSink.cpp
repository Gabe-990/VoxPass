#include "HardwareLoopbackSink.h"

#include <cstring>

namespace voxpass {

bool HardwareLoopbackSink::prepare(int /*sampleRate*/, int /*outputChannels*/) noexcept {
    return true;
}

void HardwareLoopbackSink::stop() noexcept {}

void HardwareLoopbackSink::writeFrames(const float* monoIn, float* deviceOut,
                                       int numFrames, int outputChannels) noexcept {
    if (!monoIn || !deviceOut || numFrames <= 0 || outputChannels <= 0) return;

    if (outputChannels == 1) {
        std::memcpy(deviceOut, monoIn, static_cast<size_t>(numFrames) * sizeof(float));
        return;
    }

    for (int i = 0; i < numFrames; ++i) {
        const float s = monoIn[i];
        const int base = i * outputChannels;
        for (int ch = 0; ch < outputChannels; ++ch) {
            deviceOut[base + ch] = s;
        }
    }
}

} // namespace voxpass
