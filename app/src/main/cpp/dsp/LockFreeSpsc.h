#pragma once

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <algorithm>

namespace voxpass {

/**
 * Wait-free single-producer single-consumer ring buffer.
 * Capacity MUST be a power of two. Zero allocations, zero locks.
 */
template <typename T, size_t Capacity>
class LockFreeSpsc {
    static_assert(Capacity >= 2 && ((Capacity & (Capacity - 1)) == 0),
                  "LockFreeSpsc capacity must be a power of two >= 2");

public:
    static constexpr size_t kMask = Capacity - 1;

    void reset() noexcept {
        writePos_.store(0, std::memory_order_relaxed);
        readPos_.store(0, std::memory_order_relaxed);
    }

    size_t availableToRead() const noexcept {
        const size_t w = writePos_.load(std::memory_order_acquire);
        const size_t r = readPos_.load(std::memory_order_relaxed);
        return w - r;
    }

    size_t availableToWrite() const noexcept {
        const size_t w = writePos_.load(std::memory_order_relaxed);
        const size_t r = readPos_.load(std::memory_order_acquire);
        return Capacity - (w - r);
    }

    size_t pushBulk(const T* src, size_t count) noexcept {
        const size_t w = writePos_.load(std::memory_order_relaxed);
        const size_t r = readPos_.load(std::memory_order_acquire);
        const size_t freeSpace = Capacity - (w - r);
        const size_t toWrite = std::min(count, freeSpace);
        if (toWrite == 0) return 0;

        const size_t idx = w & kMask;
        const size_t first = std::min(toWrite, Capacity - idx);
        std::memcpy(&buffer_[idx], src, first * sizeof(T));
        const size_t second = toWrite - first;
        if (second > 0) {
            std::memcpy(&buffer_[0], src + first, second * sizeof(T));
        }

        writePos_.store(w + toWrite, std::memory_order_release);
        return toWrite;
    }

    size_t popBulk(T* dst, size_t count) noexcept {
        const size_t r = readPos_.load(std::memory_order_relaxed);
        const size_t w = writePos_.load(std::memory_order_acquire);
        const size_t avail = w - r;
        const size_t toRead = std::min(count, avail);
        if (toRead == 0) return 0;

        const size_t idx = r & kMask;
        const size_t first = std::min(toRead, Capacity - idx);
        std::memcpy(dst, &buffer_[idx], first * sizeof(T));
        const size_t second = toRead - first;
        if (second > 0) {
            std::memcpy(dst + first, &buffer_[0], second * sizeof(T));
        }

        readPos_.store(r + toRead, std::memory_order_release);
        return toRead;
    }

private:
    alignas(64) std::atomic<size_t> writePos_{0};
    alignas(64) std::atomic<size_t> readPos_{0};
    T buffer_[Capacity]{};
};

} // namespace voxpass
