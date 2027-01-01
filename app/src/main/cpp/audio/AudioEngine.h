#pragma once

#include "AudioRoutingBackend.h"
#include "HardwareLoopbackSink.h"
#include "RootIpcRingSink.h"
#include "SidetoneMonitorSink.h"
#include "dsp/DspParams.h"
#include "dsp/DspPipeline.h"

#include <oboe/Oboe.h>
#include <atomic>
#include <chrono>
#include <memory>
#include <mutex>
#include <vector>

namespace voxpass {

struct StreamConfig {
    RoutingMode routingMode = RoutingMode::HardwareLoopback;
    int inputDeviceId = 0;
    int outputDeviceId = 0;
    int sampleRateHz = 48000;
    int framesPerBurst = 0; // 0 = Auto
    bool exclusiveMode = true;
    int audioApiOverride = 0; // 0 = Auto, 1 = AAudio, 2 = OpenSL ES
};

/**
 * Full-duplex Google Oboe audio engine hosting the lock-free C++ DSP pipeline.
 * Zero allocations / locks inside onAudioReady().
 */
class AudioEngine final : public oboe::AudioStreamDataCallback,
                          public oboe::AudioStreamErrorCallback {
public:
    AudioEngine() = default;
    ~AudioEngine() override;

    AudioEngine(const AudioEngine&) = delete;
    AudioEngine& operator=(const AudioEngine&) = delete;

    int start(const StreamConfig& config);
    void stop();
    bool isRunning() const noexcept { return running_.load(std::memory_order_acquire); }

    void setPackedParams(const float* params, int count) noexcept {
        params_.applyPacked(params, count);
    }
    void setFilterEnabled(bool enabled) noexcept {
        params_.filterEnabled.store(enabled, std::memory_order_relaxed);
    }
    void setNoiseReductionEnabled(bool enabled) noexcept {
        params_.nrEnabled.store(enabled, std::memory_order_relaxed);
    }
    void setMuted(bool muted) noexcept {
        params_.muted.store(muted, std::memory_order_relaxed);
    }
    void setMonitorMix(bool enabled) noexcept {
        params_.monitorMix.store(enabled, std::memory_order_relaxed);
    }

    int readTelemetry(float* outFloats, int maxCount) noexcept;
    int readStatusFlags() const noexcept;
    void resetXRunCount() noexcept;

    // oboe::AudioStreamDataCallback
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* oboeStream,
                                          void* audioData,
                                          int32_t numFrames) override;

    // oboe::AudioStreamErrorCallback
    void onErrorAfterClose(oboe::AudioStream* oboeStream, oboe::Result error) override;

private:
    oboe::Result openInputStream(const StreamConfig& cfg, bool withCallback);
    oboe::Result openOutputStream(const StreamConfig& cfg);
    void closeStreamsLocked();
    void updateStreamTelemetry(oboe::AudioStream* activeStream) noexcept;

    mutable std::mutex lifecycleMutex_;
    std::shared_ptr<oboe::AudioStream> inputStream_;
    std::shared_ptr<oboe::AudioStream> outputStream_;

    AtomicDspParams params_;
    AtomicTelemetry telemetry_;
    DspPipeline dsp_;

    HardwareLoopbackSink loopbackSink_;
    SidetoneMonitorSink monitorSink_;
    RootIpcRingSink rootIpcSink_;
    AudioRoutingBackend* activeSink_ = &loopbackSink_;

    // Pre-allocated RT scratch buffers (sized before streams start)
    std::vector<float> inScratch_;
    std::vector<float> outScratch_;

    std::atomic<bool> running_{false};
    std::atomic<int32_t> xRunBaseline_{0};
    // Updated only while lifecycleMutex_ is held, from non-real-time code.
    std::chrono::steady_clock::time_point lastStreamTelemetryRefresh_{};
    RoutingMode currentMode_ = RoutingMode::HardwareLoopback;
    int negotiatedSampleRate_ = 48000;
    int outputChannels_ = 1;
};

} // namespace voxpass
