#pragma once

#include "AudioRoutingBackend.h"
#include "dsp/LockFreeSpsc.h"
#include "voxpass_ipc_protocol.h"

#include <atomic>
#include <thread>

namespace voxpass {

/**
 * Mode 2: Root / Magisk / Audio HAL Bridge IPC sink.
 *
 * - Real-time audio thread ONLY calls writeFrames() -> wait-free SPSC ring push.
 * - Background pump thread owns shared memory (ASharedMemory_create / memfd_create)
 *   and abstract Unix domain socket (\0voxpass_vmic_ipc) FD passing via SCM_RIGHTS.
 */
class RootIpcRingSink final : public AudioRoutingBackend {
public:
    RootIpcRingSink() = default;
    ~RootIpcRingSink() override;

    RoutingMode mode() const noexcept override { return RoutingMode::RootVirtualMicIpc; }
    bool prepare(int sampleRate, int outputChannels) noexcept override;
    void stop() noexcept override;

    void writeFrames(const float* monoIn, float* deviceOut,
                     int numFrames, int outputChannels) noexcept override;

    bool isClientConnected() const noexcept override {
        return clientConnected_.load(std::memory_order_relaxed);
    }

private:
    bool createSharedMemory(int sampleRate) noexcept;
    void destroySharedMemory() noexcept;
    bool openListenSocket() noexcept;
    void closeListenSocket() noexcept;
    void sendShmFd(int clientFd) noexcept;
    void pumpLoop() noexcept;

    LockFreeSpsc<float, 32768> rtQueue_;
    std::thread pumpThread_;
    std::atomic<bool> running_{false};
    std::atomic<bool> clientConnected_{false};

    int shmFd_ = -1;
    int listenFd_ = -1;
    VoxPassShmRegion* region_ = nullptr;
    uint64_t writeCursor_ = 0;
};

} // namespace voxpass
