# VoxPass — Roblox audio-routing preparation

VoxPass is an offline Android voice-processing and audio-monitoring app. It uses a native C++20 DSP pipeline with Google Oboe, RNNoise, Signalsmith Stretch, and a Material 3 Expressive floating controller.

**Current public release:** [VoxPass 1.0.2 APK](https://github.com/Gabe-990/VoxPass/releases/latest/download/VoxPass-debug.apk). The 1.0.2 changes are prepared for release; see the GitHub release page for build status.

> **Build type:** The public APK is an installable Android **debug build**, signed with the standard Android debug signing configuration. It is not a production-key-signed or Google Play release.

## Audio routing and real platform limits

Unrooted Android does not provide a public API for an ordinary app to replace the microphone input of arbitrary third-party apps. The three VoxPass modes therefore have different scopes:

1. **Mode 1 — External audio output:** Captures the device microphone through Oboe, processes it, and writes the result to the selected physical output device. To feed another app, compatible external audio hardware with a loopback/mixer path is required; Android and the receiving app must also select that hardware as the input. This is not guaranteed on every phone or interface.
2. **Mode 2 — Root virtual-mic IPC (developer prototype):** Publishes processed PCM through a shared-memory ring buffer and the `@voxpass_vmic_ipc` Unix socket using `SCM_RIGHTS`. The companion in `root-hal-bridge/` is a protocol/reference stub, not a working system-wide microphone, ready-made Magisk module, or tested Roblox integration. Device-specific privileged Audio HAL work and physical-device testing are still required.
3. **Mode 3 — Sidetone / monitor:** Plays the processed signal to a selected output so it can be monitored, preferably with headphones. It does not feed Roblox or another app.

## DSP pipeline

```text
Mic -> Input Gain -> HPF -> Noise Gate -> RNNoise (48 kHz / 480-sample frames + VAD)
    -> Pitch & Formant -> 3-Band EQ -> Texture Effects -> De-Esser
    -> Limiter -> Dry/Wet Mix -> Mute / Bypass Crossfades -> Output
```

The DSP stages and preallocated audio buffers are prepared outside the Oboe callback. Stream latency and xRun telemetry are sampled from the foreground-service polling path, not from the real-time audio callback.

## Offline operation and permissions

The Android manifest does not request `INTERNET`; microphone processing is on-device and the app does not require a cloud account or cloud AI service.

| Permission | Purpose |
| :--- | :--- |
| `RECORD_AUDIO` | Local microphone capture |
| `FOREGROUND_SERVICE_MICROPHONE` / `SPECIAL_USE` | Keeps the audio engine and overlay service running where Android permits |
| `SYSTEM_ALERT_WINDOW` | Optional floating quick-control overlay |
| `POST_NOTIFICATIONS` | Foreground-service notification and controls |
| `BLUETOOTH_CONNECT` | Bluetooth audio-device discovery and routing |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional exemption to reduce background throttling |
| `PACKAGE_USAGE_STATS` | Optional per-app overlay auto-show trigger |

Grant only the permissions needed for the features you use. Android may restrict microphone foreground services when started from the background, and device manufacturers can apply additional battery or audio-routing restrictions.

## Install

1. Open the [latest public GitHub release](https://github.com/Gabe-990/VoxPass/releases/latest).
2. Download `VoxPass-debug.apk` on the Android device.
3. Open the APK and follow Android's install prompt. Android may ask you to allow installs from the app used to open the file.
4. Grant microphone permission when using audio processing. Grant overlay permission only when enabling the floating controller.

## CI verification

The GitHub Actions workflow runs:

- `testDebugUnitTest` — four JVM test classes covering DSP parameter bounds/packing, preset serialization, and overlay/config models.
- `lintDebug` — Android lint with errors configured to fail CI.
- `assembleDebug` — CMake/NDK compilation and APK packaging for `arm64-v8a` and `armeabi-v7a`, with the native linker configured for 16 KB page-size compatibility.

CI verifies compilation, JVM tests, lint, and APK packaging. It does **not** replace testing on physical Android devices, USB/TRRS loopback hardware, Bluetooth devices, or OEM-specific rooted Audio HALs.

## Build environment

The cloud workflow uses JDK 17, Gradle 9.3.1, Android SDK Platform 37, NDK `28.2.13676358`, and CMake `3.22.1`. No Gradle wrapper JAR is required by the cloud workflow.

For a locally provisioned environment with those tools installed:

```bash
gradle testDebugUnitTest lintDebug assembleDebug -Pandroid.ndkVersion=28.2.13676358
```

- Application ID: `com.voxpass.app`
- Public release: `1.0.2` (versionCode `2`)
- Minimum SDK: API 29 (Android 10)
- Target SDK: API 36 (Android 16)
- Compile SDK: API 37

## Source licensing

There is currently no top-level project `LICENSE` file. The repository is publicly viewable, but that alone does not grant permission to copy, modify, or redistribute the VoxPass source. A project license should be added by the maintainers before third parties reuse the source code.


## Roblox compatibility status

VoxPass does not currently provide verified direct microphone injection into Roblox Mobile. For an external-hardware experiment, use a compatible interface or mixer that can return the processed playback signal as a capture input (often called loopback), connect it according to that hardware's instructions, select that input in Android/Roblox if the device exposes it, and test with headphones at low monitoring volume. If Roblox continues to use the phone's built-in microphone, the route is not active. Do not assume a USB-C adapter or ordinary headset cable provides loopback by itself.

The Realme C21 (RMX3201) has not yet been validated for this routing path. No release should be described as Roblox-compatible until a real voice-chat test confirms that Roblox receives the processed signal.
