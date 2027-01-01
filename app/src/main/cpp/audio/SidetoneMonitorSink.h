#pragma once

#include "AudioRoutingBackend.h"

namespace voxpass {

/**
 * Mode 3: Instant local headphone sidetone / monitor sink for tuning filters safely.
 */
class SidetoneMonitorSink final : public AudioRoutingBackend {
public:
    RoutingMode mode() const noexcept override { return RoutingMode::SidetoneMonitor; }
    bool prepare(int sampleRate, int outputChannels) noexcept override;
    void stop() noexcept override;
    void writeFrames(const float* monoIn, float* deviceOut,
                     int numFrames, int outputChannels) noexcept override;
};

} // namespace voxpass
