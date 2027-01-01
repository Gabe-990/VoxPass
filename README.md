# VoxPass

**VoxPass** is a 100% offline, ultra-low-latency Android real-time voice filter and noise-reduction passthrough utility with a Material 3 Expressive floating overlay controller.

Microphone audio flows directly through a lock-free native **C++20 DSP chain** powered by **Google Oboe** (`AAudio` / `OpenSL ES`), **RNNoise v0.2** (neural noise reduction compiled statically), and **Signalsmith Stretch** (pitch & independent formant shifting). Zero cloud calls, zero accounts, zero telemetry, zero recording overhead.

---

## Audio Routing Modes (Honest Platform Boundaries)

Unrooted Android does **not** expose a public API to inject a virtual microphone into arbitrary third-party apps. VoxPass implements three honest, selectable backends via `AudioRoutingBackend`:

1. **Mode 1 — Hardware / Loopback Passthrough (Non-Root):** Captures your mic via Oboe Low-Latency Exclusive mode (fallback to Shared), runs the C++ DSP chain, and outputs processed PCM directly to a selected output device (USB-C audio interface, TRRS loopback adapter, Bluetooth SCO/A2DP device, or wired headset).
2. **Mode 2 — System-Wide Virtual Mic Bridge (Root / Magisk / Audio HAL Hook Ready):** Writes processed PCM lock-free into a shared-memory ring buffer (`ashmem` / `memfd_create`) served over an abstract Unix domain socket (`\0voxpass_vmic_ipc`) using `SCM_RIGHTS` FD passing. Includes the companion module stub in [`root-hal-bridge/`](root-hal-bridge/README.md).
3. **Mode 3 — Live Sidetone / Monitor Mode:** Instant local playback to headphones so you can audition filters and noise reduction before going live.

---

## Signal Chain (Lock-Free Audio Thread)

```text
Mic -> Input Gain -> HPF (Bypass/60/80/120 Hz) -> Noise Gate -> RNNoise v0.2 (48 kHz / 480-sample + VAD)
    -> [5 ms Crossfade Bypass] Pitch & Formant (Signalsmith Stretch) -> 3-Band EQ (100 Hz / 1.5 kHz / 6 kHz)
    -> Texture (Ring Mod -> Radio Bandpass + Grit -> Megaphone Sat -> Echo)
    -> Split-Band De-Esser -> Soft-Knee Limiter (-1 dB ceiling)
    -> Dry/Wet Mixer -> [5 ms Crossfade Mute] -> Output Router
```

- Zero heap allocations (`new`/`malloc`), zero mutex locks, zero JNI callbacks, and zero disk I/O inside `onAudioReady()`.
- Neutral Pitch/Formant and NR=Off cleanly bypass their framing/STFT buffers for minimal hardware round-trip latency.

---

## Permissions

| Permission | Purpose |
| :--- | :--- |
| `RECORD_AUDIO` | Real-time microphone capture |
| `FOREGROUND_SERVICE_MICROPHONE` / `SPECIAL_USE` | Keeps DSP engine & floating overlay alive while using other apps (Android 14–16 compliant) |
| `SYSTEM_ALERT_WINDOW` | Floating "Display Over Other Apps" quick-control pill & card |
| `POST_NOTIFICATIONS` | Persistent engine controls & quick restore shortcut |
| `BLUETOOTH_CONNECT` | Selecting Bluetooth SCO/headset input & output routes |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevents Doze from throttling background audio |
| `PACKAGE_USAGE_STATS` *(Optional)* | Opt-in per-app overlay auto-show trigger |

---

## Downloading the APK (Cloud-Built via GitHub Actions)

All Android, Kotlin, C++ NDK, CMake, Lint, and unit test builds run remotely on GitHub Actions (`ubuntu-latest`) using `gradle/actions/setup-gradle@v4` (no local Gradle wrapper required).

1. Open the repository's **Releases** page and select **`latest-debug`** (Pre-Release).
2. Tap **`VoxPass-debug.apk`** on your phone to download and install.
3. Or open **Actions → VoxPass Android CI** to download the `VoxPass-debug` workflow artifact (retained 14 days).

---

## Building Locally (Optional)

Requires JDK 17, Gradle 8.13, Android SDK 37, NDK `28.2.13676358`, and CMake `3.22.1`.

```bash
gradle testDebugUnitTest lintDebug assembleDebug
```

ABIs built: `arm64-v8a`, `armeabi-v7a` (16 KB page-size aligned).
Min SDK: API 29 (Android 10) | Target SDK: API 36 (Android 16) | Compile SDK: API 37 (for stable Material 3 Expressive `1.5.0`).
