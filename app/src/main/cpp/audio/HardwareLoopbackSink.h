#pragma once

#include "AudioRoutingBackend.h"

namespace voxpass {

/**
 * Mode 1: Non-root hardware / loopback passthrough sink.
 * Mirrors processed mono DSP output to the selected Oboe output stream
 * (USB-C interface, TRRS loopback adapter, wired headset, or Bluetooth route).
 */
class HardwareLoopbackSink final : public AudioRoutingBackend {
public:
    RoutingMode mode() const noexcept override { return RoutingMode::HardwareLoopback; }
    bool prepare(int sampleRate, int outputChannels) noexcept override;
    void stop() noexcept override;
    void writeFrames(const float* monoIn, float* deviceOut,
                     int numFrames, int outputChannels) noexcept override;
};

} // namespace voxpass
