# VoxPass Root Virtual-Mic HAL Bridge (Mode 2 Companion Stub)

Standard unrooted Android does not allow apps to inject a virtual microphone into arbitrary third-party apps. This directory provides the **IPC protocol contract and reference HAL consumer stub** for rooted devices running a custom Audio HAL wrapper, Magisk module, or LSPosed/audio-server hook.

## How It Works

1. Enable **Mode 2 — System-Wide Virtual Mic Bridge** in VoxPass Settings.
2. VoxPass allocates a shared-memory ring buffer (`ASharedMemory_create`, falling back to `memfd_create`) using the layout defined in `include/voxpass_ipc_protocol.h`.
3. VoxPass opens an abstract Unix domain socket server at `@voxpass_vmic_ipc` (`\0voxpass_vmic_ipc`).
4. A companion Audio HAL hook (see `native/voxpass_hal_consumer.cpp`) connects to `@voxpass_vmic_ipc`, receives the shared-memory file descriptor via `SCM_RIGHTS`, maps it `MAP_SHARED`, and reads mono 32-bit float PCM directly in its capture path — zero socket copies per audio frame.
5. VoxPass's real-time Oboe audio thread only writes to a lock-free SPSC ring buffer; a separate non-RT pump thread transfers samples into shared memory and handles socket connections.

## Integration & SELinux Notes

Because SELinux policies, Audio HAL paths (`audio.primary.<soc>.so` or AIDL Audio HAL), and ABI layouts vary across OEM ROMs, this stub does **not** ship a device-specific binary patch:

- Grant your HAL domain `connectto` permission to the app socket or run a privileged relay daemon under `audioserver` / root policy.
- Always fall back transparently to the real hardware microphone if `readSamples()` returns `0` or `producer_alive == 0` so phone calls never go silent when VoxPass is stopped.
- Package `module.prop`, `service.sh`, and your compiled HAL shim into a flashable Magisk zip when deploying to your test device.
