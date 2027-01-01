#pragma once

#include <cstdint>

namespace voxpass {

enum class RoutingMode : int {
    HardwareLoopback = 0,
    RootVirtualMicIpc = 1,
    SidetoneMonitor = 2
};

/**
 * Native real-time output routing abstraction.
 * Implementations MUST be lock-free and allocation-free inside writeFrames().
 */
class AudioRoutingBackend {
public:
    virtual ~AudioRoutingBackend() = default;

    virtual RoutingMode mode() const noexcept = 0;
    virtual bool prepare(int sampleRate, int outputChannels) noexcept = 0;
    virtual void stop() noexcept = 0;

    /**
     * Writes mono float PCM processed by DspPipeline.
     * `deviceOut` may be null for non-Oboe-output sinks (e.g., Mode 2 IPC).
     */
    virtual void writeFrames(const float* monoIn, float* deviceOut,
                             int numFrames, int outputChannels) noexcept = 0;

    virtual bool isClientConnected() const noexcept { return false; }
};

} // namespace voxpass
