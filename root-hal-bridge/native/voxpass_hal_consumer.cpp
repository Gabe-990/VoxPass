#include "../include/voxpass_ipc_protocol.h"

#include <atomic>
#include <cerrno>
#include <cstddef>
#include <cstring>
#include <sys/mman.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>

/**
 * Reference Audio HAL consumer adapter for rooted devices.
 *
 * Usage inside a custom Android Audio HAL (audio.primary.<soc>.so) input stream `read()`:
 *   1. Instantiate `VoxPassHalConsumer`.
 *   2. Call `tryConnect()` lazily when an input stream opens.
 *   3. Call `readSamples(dstFloatBuffer, frameCount)`; if it returns false or fewer frames,
 *      fall back transparently to the real hardware microphone PCM.
 */
class VoxPassHalConsumer {
public:
    VoxPassHalConsumer() = default;
    ~VoxPassHalConsumer() { disconnect(); }

    VoxPassHalConsumer(const VoxPassHalConsumer&) = delete;
    VoxPassHalConsumer& operator=(const VoxPassHalConsumer&) = delete;

    bool tryConnect() {
        if (region_ != nullptr && region_->header.producer_alive != 0) {
            return true;
        }
        disconnect();

        int sock = ::socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
        if (sock < 0) return false;

        struct sockaddr_un addr {};
        addr.sun_family = AF_UNIX;
        addr.sun_path[0] = '\0'; // abstract namespace
        const size_t nameLen = std::strlen(VOXPASS_IPC_SOCKET_NAME);
        std::memcpy(addr.sun_path + 1, VOXPASS_IPC_SOCKET_NAME, nameLen);
        const auto addrLen = static_cast<socklen_t>(offsetof(struct sockaddr_un, sun_path) + 1 + nameLen);

        if (::connect(sock, reinterpret_cast<struct sockaddr*>(&addr), addrLen) < 0) {
            ::close(sock);
            return false;
        }

        char byteBuf = 0;
        struct iovec iov {};
        iov.iov_base = &byteBuf;
        iov.iov_len = 1;

        char ctrlBuf[CMSG_SPACE(sizeof(int))] {};
        struct msghdr msg {};
        msg.msg_iov = &iov;
        msg.msg_iovlen = 1;
        msg.msg_control = ctrlBuf;
        msg.msg_controllen = sizeof(ctrlBuf);

        const ssize_t received = ::recvmsg(sock, &msg, 0);
        ::close(sock);
        if (received <= 0) return false;

        int shmFd = -1;
        for (struct cmsghdr* cmsg = CMSG_FIRSTHDR(&msg); cmsg != nullptr; cmsg = CMSG_NXTHDR(&msg, cmsg)) {
            if (cmsg->cmsg_level == SOL_SOCKET && cmsg->cmsg_type == SCM_RIGHTS) {
                std::memcpy(&shmFd, CMSG_DATA(cmsg), sizeof(int));
                break;
            }
        }
        if (shmFd < 0) return false;

        void* ptr = ::mmap(nullptr, sizeof(VoxPassShmRegion), PROT_READ | PROT_WRITE, MAP_SHARED, shmFd, 0);
        ::close(shmFd);
        if (ptr == MAP_FAILED) return false;

        auto* reg = static_cast<VoxPassShmRegion*>(ptr);
        if (reg->header.magic != VOXPASS_SHM_MAGIC || reg->header.version != VOXPASS_SHM_VERSION) {
            ::munmap(ptr, sizeof(VoxPassShmRegion));
            return false;
        }

        region_ = reg;
        lastRead_ = __atomic_load_n(&region_->header.write_index, __ATOMIC_ACQUIRE);
        return true;
    }

    size_t readSamples(float* outMono, size_t count) {
        if (region_ == nullptr || __atomic_load_n(&region_->header.producer_alive, __ATOMIC_ACQUIRE) == 0) {
            return 0;
        }
        const uint64_t writeIdx = __atomic_load_n(&region_->header.write_index, __ATOMIC_ACQUIRE);
        const uint64_t available = (writeIdx >= lastRead_) ? (writeIdx - lastRead_) : 0;
        if (available == 0) return 0;

        // If HAL fell too far behind, snap forward to stay low-latency.
        if (available > VOXPASS_SHM_RING_SAMPLES / 2) {
            lastRead_ = writeIdx - count;
        }
        const uint64_t freshAvailable = (writeIdx >= lastRead_) ? (writeIdx - lastRead_) : 0;
        const size_t toRead = static_cast<size_t>(freshAvailable < count ? freshAvailable : count);
        for (size_t i = 0; i < toRead; ++i) {
            outMono[i] = region_->samples[(lastRead_ + i) & VOXPASS_SHM_RING_MASK];
        }
        lastRead_ += toRead;
        __atomic_store_n(&region_->header.read_index, lastRead_, __ATOMIC_RELEASE);
        return toRead;
    }

    void disconnect() {
        if (region_ != nullptr) {
            ::munmap(region_, sizeof(VoxPassShmRegion));
            region_ = nullptr;
        }
    }

private:
    VoxPassShmRegion* region_ = nullptr;
    uint64_t lastRead_ = 0;
};
