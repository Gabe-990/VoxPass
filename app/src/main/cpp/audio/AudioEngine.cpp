#include "AudioEngine.h"

#include <android/log.h>
#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstring>

#define VP_TAG "VoxPassEngine"
#define VP_LOGI(...) __android_log_print(ANDROID_LOG_INFO, VP_TAG, __VA_ARGS__)
#define VP_LOGW(...) __android_log_print(ANDROID_LOG_WARN, VP_TAG, __VA_ARGS__)
#define VP_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, VP_TAG, __VA_ARGS__)

namespace voxpass {

namespace {
oboe::AudioApi resolveAudioApi(int overrideCode) {
    switch (overrideCode) {
        case 1: return oboe::AudioApi::AAudio;
        case 2: return oboe::AudioApi::OpenSLES;
        default: return oboe::AudioApi::Unspecified; // Prefers AAudio on API 27+
    }
}
} // namespace

AudioEngine::~AudioEngine() {
    stop();
}

oboe::Result AudioEngine::openInputStream(const StreamConfig& cfg, bool withCallback) {
    auto tryOpen = [&](oboe::SharingMode sharing, oboe::AudioApi api, oboe::InputPreset preset) {
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Input)
         ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
         ->setSharingMode(sharing)
         ->setFormat(oboe::AudioFormat::Float)
         ->setChannelCount(1)
         ->setSampleRate(cfg.sampleRateHz)
         ->setInputPreset(preset)
         ->setAudioApi(api);
        if (cfg.inputDeviceId > 0) {
            b.setDeviceId(cfg.inputDeviceId);
        }
        if (cfg.framesPerBurst > 0) {
            b.setFramesPerDataCallback(cfg.framesPerBurst);
        }
        if (withCallback) {
            b.setDataCallback(this)->setErrorCallback(this);
        }
        return b.openStream(inputStream_);
    };

    const oboe::AudioApi api = resolveAudioApi(cfg.audioApiOverride);
    const oboe::SharingMode primarySharing =
        cfg.exclusiveMode ? oboe::SharingMode::Exclusive : oboe::SharingMode::Shared;

    oboe::Result r = tryOpen(primarySharing, api, oboe::InputPreset::VoiceRecognition);
    if (r != oboe::Result::OK && cfg.exclusiveMode) {
        VP_LOGW("Input Exclusive failed (%s), falling back to Shared", oboe::convertToText(r));
        r = tryOpen(oboe::SharingMode::Shared, api, oboe::InputPreset::VoiceRecognition);
    }
    if (r != oboe::Result::OK && cfg.audioApiOverride == 0) {
        VP_LOGW("Input AAudio failed (%s), falling back to OpenSL ES", oboe::convertToText(r));
        r = tryOpen(oboe::SharingMode::Shared, oboe::AudioApi::OpenSLES, oboe::InputPreset::Generic);
    }
    return r;
}

oboe::Result AudioEngine::openOutputStream(const StreamConfig& cfg) {
    auto tryOpen = [&](oboe::SharingMode sharing, oboe::AudioApi api, int sampleRate) {
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Output)
         ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
         ->setSharingMode(sharing)
         ->setFormat(oboe::AudioFormat::Float)
         ->setChannelCount(1)
         ->setSampleRate(sampleRate)
         ->setUsage(oboe::Usage::Media)
         ->setAudioApi(api)
         ->setDataCallback(this)
         ->setErrorCallback(this);
        if (cfg.outputDeviceId > 0) {
            b.setDeviceId(cfg.outputDeviceId);
        }
        if (cfg.framesPerBurst > 0) {
            b.setFramesPerDataCallback(cfg.framesPerBurst);
        }
        return b.openStream(outputStream_);
    };

    const oboe::AudioApi api = resolveAudioApi(cfg.audioApiOverride);
    const oboe::SharingMode primarySharing =
        cfg.exclusiveMode ? oboe::SharingMode::Exclusive : oboe::SharingMode::Shared;

    oboe::Result r = tryOpen(primarySharing, api, negotiatedSampleRate_);
    if (r != oboe::Result::OK && cfg.exclusiveMode) {
        VP_LOGW("Output Exclusive failed (%s), falling back to Shared", oboe::convertToText(r));
        r = tryOpen(oboe::SharingMode::Shared, api, negotiatedSampleRate_);
    }
    if (r != oboe::Result::OK && cfg.audioApiOverride == 0) {
        VP_LOGW("Output AAudio failed (%s), falling back to OpenSL ES", oboe::convertToText(r));
        r = tryOpen(oboe::SharingMode::Shared, oboe::AudioApi::OpenSLES, negotiatedSampleRate_);
    }
    return r;
}

void AudioEngine::closeStreamsLocked() {
    running_.store(false, std::memory_order_release);
    if (outputStream_) {
        outputStream_->requestStop();
        outputStream_->close();
        outputStream_.reset();
    }
    if (inputStream_) {
        inputStream_->requestStop();
        inputStream_->close();
        inputStream_.reset();
    }
    if (activeSink_) {
        activeSink_->stop();
    }
    telemetry_.running.store(false, std::memory_order_relaxed);
    telemetry_.ipcClientConnected.store(false, std::memory_order_relaxed);
}

int AudioEngine::start(const StreamConfig& config) {
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    closeStreamsLocked();

    currentMode_ = config.routingMode;
    const bool ipcOnly = (currentMode_ == RoutingMode::RootVirtualMicIpc);

    // 1. Open input capture stream
    oboe::Result res = openInputStream(config, /*withCallback=*/ipcOnly);
    if (res != oboe::Result::OK || !inputStream_) {
        VP_LOGE("Failed to open input stream: %s", oboe::convertToText(res));
        closeStreamsLocked();
        return -static_cast<int>(res);
    }

    negotiatedSampleRate_ = inputStream_->getSampleRate() > 0
        ? inputStream_->getSampleRate()
        : config.sampleRateHz;

    // 2. Open output playback stream for Mode 1 (Hardware/Loopback) or Mode 3 (Monitor)
    if (!ipcOnly) {
        res = openOutputStream(config);
        if (res != oboe::Result::OK || !outputStream_) {
            VP_LOGE("Failed to open output stream: %s", oboe::convertToText(res));
            closeStreamsLocked();
            return -static_cast<int>(res);
        }
        outputChannels_ = std::max(1, outputStream_->getChannelCount());
        if (outputStream_->getSampleRate() > 0) {
            negotiatedSampleRate_ = outputStream_->getSampleRate();
        }
    } else {
        outputChannels_ = 1;
    }

    // 3. Pre-allocate DSP pipeline and scratch buffers BEFORE starting streams
    constexpr int kMaxScratchFrames = 4096;
    inScratch_.assign(kMaxScratchFrames, 0.0f);
    outScratch_.assign(kMaxScratchFrames, 0.0f);
    dsp_.prepare(static_cast<float>(negotiatedSampleRate_), kMaxScratchFrames);

    // 4. Configure routing sink
    switch (currentMode_) {
        case RoutingMode::RootVirtualMicIpc: activeSink_ = &rootIpcSink_; break;
        case RoutingMode::SidetoneMonitor:   activeSink_ = &monitorSink_; break;
        case RoutingMode::HardwareLoopback:
        default:                             activeSink_ = &loopbackSink_; break;
    }
    if (!activeSink_->prepare(negotiatedSampleRate_, outputChannels_)) {
        VP_LOGE("Failed to prepare routing sink for mode %d", static_cast<int>(currentMode_));
        closeStreamsLocked();
        return -1001;
    }

    // 5. Tune buffer sizes for minimum glitch-free latency
    if (outputStream_) {
        const int32_t burst = config.framesPerBurst > 0
            ? config.framesPerBurst
            : std::max(64, outputStream_->getFramesPerBurst());
        outputStream_->setBufferSizeInFrames(burst * 2);
    }

    // 6. Start streams (input first, drain stale buffer before output starts)
    xRunBaseline_.store(0, std::memory_order_relaxed);
    callbackCounter_.store(0, std::memory_order_relaxed);
    telemetry_.actualSampleRateHz.store(static_cast<float>(negotiatedSampleRate_), std::memory_order_relaxed);
    telemetry_.xRunCount.store(0, std::memory_order_relaxed);

    res = inputStream_->requestStart();
    if (res != oboe::Result::OK) {
        VP_LOGE("Failed to start input stream: %s", oboe::convertToText(res));
        closeStreamsLocked();
        return -static_cast<int>(res);
    }

    if (outputStream_) {
        res = outputStream_->requestStart();
        if (res != oboe::Result::OK) {
            VP_LOGE("Failed to start output stream: %s", oboe::convertToText(res));
            closeStreamsLocked();
            return -static_cast<int>(res);
        }
    }

    oboe::AudioStream* refStream = outputStream_ ? outputStream_.get() : inputStream_.get();
    updateStreamTelemetry(refStream);
    lastStreamTelemetryRefresh_ = std::chrono::steady_clock::now();
    running_.store(true, std::memory_order_release);
    telemetry_.running.store(true, std::memory_order_relaxed);

    VP_LOGI("Engine started: mode=%d sr=%d ch=%d api=%s sharing=%s",
            static_cast<int>(currentMode_),
            negotiatedSampleRate_,
            outputChannels_,
            refStream->getAudioApi() == oboe::AudioApi::AAudio ? "AAudio" : "OpenSLES",
            refStream->getSharingMode() == oboe::SharingMode::Exclusive ? "Exclusive" : "Shared");
    return 0;
}

void AudioEngine::stop() {
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    closeStreamsLocked();
    VP_LOGI("Engine stopped");
}

void AudioEngine::updateStreamTelemetry(oboe::AudioStream* activeStream) noexcept {
    if (!activeStream) return;
    const bool isAAudio = (activeStream->getAudioApi() == oboe::AudioApi::AAudio);
    const bool isExclusive = (activeStream->getSharingMode() == oboe::SharingMode::Exclusive);
    const int32_t burst = activeStream->getFramesPerBurst();
    const int32_t bufSize = activeStream->getBufferSizeInFrames();

    telemetry_.isAAudio.store(isAAudio, std::memory_order_relaxed);
    telemetry_.isExclusive.store(isExclusive, std::memory_order_relaxed);
    telemetry_.framesPerBurst.store(burst, std::memory_order_relaxed);
    telemetry_.bufferSizeFrames.store(bufSize, std::memory_order_relaxed);
    telemetry_.ipcClientConnected.store(activeSink_ && activeSink_->isClientConnected(),
                                        std::memory_order_relaxed);

    const auto xRuns = activeStream->getXRunCount();
    if (xRuns) {
        const int32_t delta = std::max(0, xRuns.value() - xRunBaseline_.load(std::memory_order_relaxed));
        telemetry_.xRunCount.store(delta, std::memory_order_relaxed);
    }

    // Honest hardware round-trip latency estimation from Oboe stream telemetry
    double streamMs = 0.0;
    if (outputStream_) {
        const auto outLat = outputStream_->calculateLatencyMillis();
        if (outLat && outLat.value() > 0.0) {
            streamMs += outLat.value();
        } else {
            streamMs += static_cast<double>(bufSize) * 1000.0 / negotiatedSampleRate_;
        }
    }
    if (inputStream_) {
        const auto inLat = inputStream_->calculateLatencyMillis();
        if (inLat && inLat.value() > 0.0) {
            streamMs += inLat.value();
        } else {
            const int32_t inBurst = std::max(64, inputStream_->getFramesPerBurst());
            streamMs += static_cast<double>(inBurst * 2) * 1000.0 / negotiatedSampleRate_;
        }
    }
    telemetry_.streamLatencyMs.store(static_cast<float>(std::max(0.0, streamMs)), std::memory_order_relaxed);
}

oboe::DataCallbackResult AudioEngine::onAudioReady(oboe::AudioStream* /*oboeStream*/,
                                                   void* audioData,
                                                   int32_t numFrames) {
    if (!audioData || numFrames <= 0) {
        return oboe::DataCallbackResult::Continue;
    }

    const int32_t safeFrames = std::min(numFrames, static_cast<int32_t>(inScratch_.size()));
    float* floatData = static_cast<float*>(audioData);

    if (currentMode_ == RoutingMode::RootVirtualMicIpc) {
        // Driven by inputStream_ callback: process mic directly -> lock-free IPC queue
        dsp_.processBlock(floatData, outScratch_.data(), safeFrames, params_, telemetry_);
        activeSink_->writeFrames(outScratch_.data(), nullptr, safeFrames, 1);
    } else {
        // Driven by outputStream_ callback: non-blocking read from inputStream_
        int32_t framesRead = 0;
        if (inputStream_) {
            const auto r = inputStream_->read(inScratch_.data(), safeFrames, /*timeoutNanoseconds=*/0);
            if (r && r.value() > 0) {
                framesRead = r.value();
            }
        }
        if (framesRead < safeFrames) {
            std::memset(inScratch_.data() + framesRead, 0,
                        static_cast<size_t>(safeFrames - framesRead) * sizeof(float));
        }

        dsp_.processBlock(inScratch_.data(), outScratch_.data(), safeFrames, params_, telemetry_);
        activeSink_->writeFrames(outScratch_.data(), floatData, safeFrames, outputChannels_);

        // Zero any trailing frames beyond pre-allocated scratch limit
        if (numFrames > safeFrames) {
            std::memset(floatData + safeFrames * outputChannels_, 0,
                        static_cast<size_t>(numFrames - safeFrames) * outputChannels_ * sizeof(float));
        }
    }

    // Stream/latency telemetry is sampled by readTelemetry() off this real-time thread.
    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream* /*oboeStream*/, oboe::Result error) {
    VP_LOGW("Oboe stream error after close: %s", oboe::convertToText(error));
    running_.store(false, std::memory_order_release);
    telemetry_.running.store(false, std::memory_order_relaxed);
}

int AudioEngine::readTelemetry(float* outFloats, int maxCount) noexcept {
    if (!outFloats || maxCount < kTelemetryFloatCount) return 0;

    // This JNI method is polled by the foreground service, not by Oboe's
    // data callback. Oboe specifically advises against calculateLatencyMillis()
    // from a data callback, so sample stream telemetry here at a modest rate.
    {
        std::lock_guard<std::mutex> lock(lifecycleMutex_);
        const auto now = std::chrono::steady_clock::now();
        if (running_.load(std::memory_order_acquire) &&
            now - lastStreamTelemetryRefresh_ >= std::chrono::milliseconds(250)) {
            oboe::AudioStream* refStream =
                outputStream_ ? outputStream_.get() : inputStream_.get();
            if (refStream) {
                updateStreamTelemetry(refStream);
            }
            lastStreamTelemetryRefresh_ = now;
        }
    }

    const float streamMs = telemetry_.streamLatencyMs.load(std::memory_order_relaxed);
    const float dspMs = telemetry_.dspLatencyMs.load(std::memory_order_relaxed);

    outFloats[0] = telemetry_.inputPeakDb.load(std::memory_order_relaxed);
    outFloats[1] = telemetry_.outputPeakDb.load(std::memory_order_relaxed);
    outFloats[2] = telemetry_.inputRmsDb.load(std::memory_order_relaxed);
    outFloats[3] = telemetry_.outputRmsDb.load(std::memory_order_relaxed);
    outFloats[4] = telemetry_.nrGainReductionDb.load(std::memory_order_relaxed);
    outFloats[5] = telemetry_.vadProbability.load(std::memory_order_relaxed);
    outFloats[6] = telemetry_.vadActive.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
    outFloats[7] = streamMs + dspMs;
    outFloats[8] = streamMs;
    outFloats[9] = dspMs;
    outFloats[10] = telemetry_.actualSampleRateHz.load(std::memory_order_relaxed);
    outFloats[11] = static_cast<float>(telemetry_.framesPerBurst.load(std::memory_order_relaxed));
    outFloats[12] = static_cast<float>(telemetry_.bufferSizeFrames.load(std::memory_order_relaxed));
    outFloats[13] = static_cast<float>(telemetry_.xRunCount.load(std::memory_order_relaxed));
    return kTelemetryFloatCount;
}

int AudioEngine::readStatusFlags() const noexcept {
    int flags = 0;
    if (telemetry_.isAAudio.load(std::memory_order_relaxed)) flags |= kFlagAAudio;
    if (telemetry_.isExclusive.load(std::memory_order_relaxed)) flags |= kFlagExclusive;
    if (telemetry_.isResampling.load(std::memory_order_relaxed)) flags |= kFlagResampling;
    if (telemetry_.ipcClientConnected.load(std::memory_order_relaxed)) flags |= kFlagIpcClient;
    if (telemetry_.running.load(std::memory_order_relaxed)) flags |= kFlagRunning;
    return flags;
}

void AudioEngine::resetXRunCount() noexcept {
    std::lock_guard<std::mutex> lock(lifecycleMutex_);
    oboe::AudioStream* ref = outputStream_ ? outputStream_.get() : inputStream_.get();
    if (ref) {
        const auto xRuns = ref->getXRunCount();
        if (xRuns) {
            xRunBaseline_.store(xRuns.value(), std::memory_order_relaxed);
        }
    }
    telemetry_.xRunCount.store(0, std::memory_order_relaxed);
}

} // namespace voxpass
