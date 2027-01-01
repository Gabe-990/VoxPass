#include "RootIpcRingSink.h"

#include <android/log.h>
#include <android/sharedmem.h>
#include <cerrno>
#include <chrono>
#include <cstddef>
#include <cstring>
#include <linux/memfd.h>
#include <poll.h>
#include <sys/mman.h>
#include <sys/socket.h>
#include <sys/syscall.h>
#include <sys/un.h>
#include <unistd.h>

#define VP_TAG "VoxPassIPC"
#define VP_LOGI(...) __android_log_print(ANDROID_LOG_INFO, VP_TAG, __VA_ARGS__)
#define VP_LOGW(...) __android_log_print(ANDROID_LOG_WARN, VP_TAG, __VA_ARGS__)

namespace voxpass {

RootIpcRingSink::~RootIpcRingSink() {
    stop();
}

bool RootIpcRingSink::createSharedMemory(int sampleRate) noexcept {
    const size_t size = sizeof(VoxPassShmRegion);
    shmFd_ = ASharedMemory_create("voxpass_vmic_ring", size);
    if (shmFd_ < 0) {
        // Fallback to memfd_create on kernels where ashmem is restricted
        shmFd_ = static_cast<int>(::syscall(SYS_memfd_create, "voxpass_vmic_ring", MFD_CLOEXEC));
        if (shmFd_ >= 0) {
            if (::ftruncate(shmFd_, static_cast<off_t>(size)) != 0) {
                ::close(shmFd_);
                shmFd_ = -1;
            }
        }
    }
    if (shmFd_ < 0) {
        VP_LOGW("Failed to create shared memory region (errno=%d)", errno);
        return false;
    }

    void* mapped = ::mmap(nullptr, size, PROT_READ | PROT_WRITE, MAP_SHARED, shmFd_, 0);
    if (mapped == MAP_FAILED) {
        VP_LOGW("Failed to mmap shared memory (errno=%d)", errno);
        ::close(shmFd_);
        shmFd_ = -1;
        return false;
    }

    std::memset(mapped, 0, size);
    region_ = static_cast<VoxPassShmRegion*>(mapped);
    region_->header.magic = VOXPASS_SHM_MAGIC;
    region_->header.version = VOXPASS_SHM_VERSION;
    region_->header.sample_rate = static_cast<uint32_t>(sampleRate);
    region_->header.channels = 1u;
    region_->header.ring_capacity = VOXPASS_SHM_RING_SAMPLES;
    region_->header.write_index = 0;
    region_->header.read_index = 0;
    region_->header.dropped_frames = 0;
    __atomic_store_n(&region_->header.producer_alive, 1u, __ATOMIC_RELEASE);
    writeCursor_ = 0;
    return true;
}

void RootIpcRingSink::destroySharedMemory() noexcept {
    if (region_) {
        __atomic_store_n(&region_->header.producer_alive, 0u, __ATOMIC_RELEASE);
        ::munmap(region_, sizeof(VoxPassShmRegion));
        region_ = nullptr;
    }
    if (shmFd_ >= 0) {
        ::close(shmFd_);
        shmFd_ = -1;
    }
}

bool RootIpcRingSink::openListenSocket() noexcept {
    listenFd_ = ::socket(AF_UNIX, SOCK_STREAM | SOCK_NONBLOCK | SOCK_CLOEXEC, 0);
    if (listenFd_ < 0) {
        VP_LOGW("Failed to create Unix socket (errno=%d)", errno);
        return false;
    }

    struct sockaddr_un addr {};
    addr.sun_family = AF_UNIX;
    addr.sun_path[0] = '\0'; // abstract namespace
    const size_t nameLen = std::strlen(VOXPASS_IPC_SOCKET_NAME);
    std::memcpy(addr.sun_path + 1, VOXPASS_IPC_SOCKET_NAME, nameLen);
    const auto addrLen = static_cast<socklen_t>(offsetof(struct sockaddr_un, sun_path) + 1 + nameLen);

    if (::bind(listenFd_, reinterpret_cast<struct sockaddr*>(&addr), addrLen) < 0) {
        VP_LOGW("Failed to bind abstract socket @%s (errno=%d)", VOXPASS_IPC_SOCKET_NAME, errno);
        closeListenSocket();
        return false;
    }
    if (::listen(listenFd_, 4) < 0) {
        VP_LOGW("Failed to listen on socket @%s (errno=%d)", VOXPASS_IPC_SOCKET_NAME, errno);
        closeListenSocket();
        return false;
    }
    VP_LOGI("Listening for Root Audio HAL consumers on @%s", VOXPASS_IPC_SOCKET_NAME);
    return true;
}

void RootIpcRingSink::closeListenSocket() noexcept {
    if (listenFd_ >= 0) {
        ::close(listenFd_);
        listenFd_ = -1;
    }
}

void RootIpcRingSink::sendShmFd(int clientFd) noexcept {
    if (shmFd_ < 0) return;

    char tag = 'V';
    struct iovec iov {};
    iov.iov_base = &tag;
    iov.iov_len = 1;

    char ctrlBuf[CMSG_SPACE(sizeof(int))] {};
    struct msghdr msg {};
    msg.msg_iov = &iov;
    msg.msg_iovlen = 1;
    msg.msg_control = ctrlBuf;
    msg.msg_controllen = sizeof(ctrlBuf);

    struct cmsghdr* cmsg = CMSG_FIRSTHDR(&msg);
    cmsg->cmsg_level = SOL_SOCKET;
    cmsg->cmsg_type = SCM_RIGHTS;
    cmsg->cmsg_len = CMSG_LEN(sizeof(int));
    std::memcpy(CMSG_DATA(cmsg), &shmFd_, sizeof(int));

    const ssize_t sent = ::sendmsg(clientFd, &msg, MSG_NOSIGNAL);
    if (sent > 0) {
        clientConnected_.store(true, std::memory_order_relaxed);
        VP_LOGI("Passed shared-memory FD to HAL bridge consumer");
    }
}

bool RootIpcRingSink::prepare(int sampleRate, int /*outputChannels*/) noexcept {
    stop();
    rtQueue_.reset();
    clientConnected_.store(false, std::memory_order_relaxed);

    if (!createSharedMemory(sampleRate)) {
        return false;
    }
    // Socket bind failure is logged; shared memory stays ready for diagnostics
    openListenSocket();

    running_.store(true, std::memory_order_release);
    pumpThread_ = std::thread(&RootIpcRingSink::pumpLoop, this);
    return true;
}

void RootIpcRingSink::stop() noexcept {
    const bool wasRunning = running_.exchange(false, std::memory_order_acq_rel);
    if (wasRunning && pumpThread_.joinable()) {
        pumpThread_.join();
    }
    closeListenSocket();
    destroySharedMemory();
    clientConnected_.store(false, std::memory_order_relaxed);
}

void RootIpcRingSink::writeFrames(const float* monoIn, float* /*deviceOut*/,
                                  int numFrames, int /*outputChannels*/) noexcept {
    if (!monoIn || numFrames <= 0) return;
    // Wait-free SPSC write on the real-time audio callback thread
    rtQueue_.pushBulk(monoIn, static_cast<size_t>(numFrames));
}

void RootIpcRingSink::pumpLoop() noexcept {
    constexpr size_t kChunk = 512;
    float tmp[kChunk]{};

    while (running_.load(std::memory_order_acquire)) {
        // 1. Drain wait-free SPSC queue into shared memory ring
        if (region_) {
            size_t popped = 0;
            while ((popped = rtQueue_.popBulk(tmp, kChunk)) > 0) {
                const uint64_t readIdx = __atomic_load_n(&region_->header.read_index, __ATOMIC_ACQUIRE);
                if ((writeCursor_ - readIdx) + popped > VOXPASS_SHM_RING_SAMPLES) {
                    __atomic_fetch_add(&region_->header.dropped_frames, popped, __ATOMIC_RELAXED);
                }
                for (size_t i = 0; i < popped; ++i) {
                    region_->samples[(writeCursor_ + i) & VOXPASS_SHM_RING_MASK] = tmp[i];
                }
                writeCursor_ += popped;
                __atomic_store_n(&region_->header.write_index, writeCursor_, __ATOMIC_RELEASE);
            }
        }

        // 2. Accept waiting HAL bridge clients without blocking audio
        if (listenFd_ >= 0) {
            struct pollfd pfd {};
            pfd.fd = listenFd_;
            pfd.events = POLLIN;
            const int pr = ::poll(&pfd, 1, 8);
            if (pr > 0 && (pfd.revents & POLLIN)) {
                const int clientFd = ::accept4(listenFd_, nullptr, nullptr, SOCK_CLOEXEC);
                if (clientFd >= 0) {
                    sendShmFd(clientFd);
                    ::close(clientFd);
                }
            }
        } else {
            std::this_thread::sleep_for(std::chrono::milliseconds(5));
        }
    }
}

} // namespace voxpass
