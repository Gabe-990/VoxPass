#ifndef VOXPASS_IPC_PROTOCOL_H
#define VOXPASS_IPC_PROTOCOL_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/**
 * Abstract Linux Unix domain socket name (prefixed with '\0' at bind/connect time).
 * VoxPass acts as the server in Mode 2 (System-Wide Virtual Mic Bridge).
 */
#define VOXPASS_IPC_SOCKET_NAME "voxpass_vmic_ipc"

#define VOXPASS_SHM_MAGIC   0x56504153u /* 'VPAS' */
#define VOXPASS_SHM_VERSION 1u

/* Power-of-two mono float sample capacity (~0.68s @ 48 kHz) */
#define VOXPASS_SHM_RING_SAMPLES 32768u
#define VOXPASS_SHM_RING_MASK    (VOXPASS_SHM_RING_SAMPLES - 1u)

/**
 * Shared-memory header mapped by both VoxPass (producer) and the companion
 * Magisk / Audio HAL hook (consumer). Passed over the Unix socket via SCM_RIGHTS.
 */
struct VoxPassShmHeader {
    uint32_t magic;
    uint32_t version;
    uint32_t sample_rate;
    uint32_t channels;          /* Always 1 (mono float32 PCM) */
    uint32_t ring_capacity;     /* VOXPASS_SHM_RING_SAMPLES */
    uint32_t producer_alive;    /* 1 while VoxPass stream is actively running */
    uint64_t write_index;       /* Monotonic sample count written (release-store) */
    uint64_t read_index;        /* Monotonic sample count read by HAL consumer */
    uint64_t dropped_frames;    /* Overflow count if consumer stalls */
};

struct VoxPassShmRegion {
    struct VoxPassShmHeader header;
    float samples[VOXPASS_SHM_RING_SAMPLES];
};

#ifdef __cplusplus
}
#endif

#endif /* VOXPASS_IPC_PROTOCOL_H */
