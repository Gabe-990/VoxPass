#include <jni.h>
#include "audio/AudioEngine.h"

#include <algorithm>
#include <cstdint>

using voxpass::AudioEngine;
using voxpass::RoutingMode;
using voxpass::StreamConfig;

namespace {
inline AudioEngine* asEngine(jlong handle) noexcept {
    return reinterpret_cast<AudioEngine*>(static_cast<intptr_t>(handle));
}
} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeCreate(JNIEnv* /*env*/, jobject /*thiz*/) {
    auto* engine = new AudioEngine();
    return static_cast<jlong>(reinterpret_cast<intptr_t>(engine));
}

JNIEXPORT void JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeDestroy(JNIEnv* /*env*/, jobject /*thiz*/,
                                                                jlong handle) {
    auto* engine = asEngine(handle);
    if (engine) {
        engine->stop();
        delete engine;
    }
}

JNIEXPORT jint JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeStart(
        JNIEnv* /*env*/, jobject /*thiz*/,
        jlong handle,
        jint routingMode,
        jint inputDeviceId,
        jint outputDeviceId,
        jint sampleRateHz,
        jint framesPerBurst,
        jboolean exclusiveMode,
        jint audioApiOverride) {
    auto* engine = asEngine(handle);
    if (!engine) return -1;

    StreamConfig cfg{};
    cfg.routingMode = static_cast<RoutingMode>(std::clamp(static_cast<int>(routingMode), 0, 2));
    cfg.inputDeviceId = static_cast<int>(inputDeviceId);
    cfg.outputDeviceId = static_cast<int>(outputDeviceId);
    cfg.sampleRateHz = static_cast<int>(sampleRateHz > 0 ? sampleRateHz : 48000);
    cfg.framesPerBurst = static_cast<int>(std::max(0, framesPerBurst));
    cfg.exclusiveMode = (exclusiveMode == JNI_TRUE);
    cfg.audioApiOverride = static_cast<int>(audioApiOverride);

    return static_cast<jint>(engine->start(cfg));
}

JNIEXPORT void JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeStop(JNIEnv* /*env*/, jobject /*thiz*/,
                                                             jlong handle) {
    auto* engine = asEngine(handle);
    if (engine) engine->stop();
}

JNIEXPORT jboolean JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeIsRunning(JNIEnv* /*env*/, jobject /*thiz*/,
                                                                  jlong handle) {
    auto* engine = asEngine(handle);
    return (engine && engine->isRunning()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeSetParams(JNIEnv* env, jobject /*thiz*/,
                                                                  jlong handle, jfloatArray params) {
    auto* engine = asEngine(handle);
    if (!engine || !params) return;
    const jsize len = env->GetArrayLength(params);
    if (len < voxpass::kParamCount) return;

    jfloat localBuf[voxpass::kParamCount]{};
    env->GetFloatArrayRegion(params, 0, voxpass::kParamCount, localBuf);
    engine->setPackedParams(localBuf, voxpass::kParamCount);
}

JNIEXPORT void JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeSetFilterEnabled(JNIEnv* /*env*/, jobject /*thiz*/,
                                                                         jlong handle, jboolean enabled) {
    auto* engine = asEngine(handle);
    if (engine) engine->setFilterEnabled(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeSetNoiseReductionEnabled(JNIEnv* /*env*/, jobject /*thiz*/,
                                                                                 jlong handle, jboolean enabled) {
    auto* engine = asEngine(handle);
    if (engine) engine->setNoiseReductionEnabled(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeSetMuted(JNIEnv* /*env*/, jobject /*thiz*/,
                                                                 jlong handle, jboolean muted) {
    auto* engine = asEngine(handle);
    if (engine) engine->setMuted(muted == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeSetMonitorMix(JNIEnv* /*env*/, jobject /*thiz*/,
                                                                      jlong handle, jboolean enabled) {
    auto* engine = asEngine(handle);
    if (engine) engine->setMonitorMix(enabled == JNI_TRUE);
}

JNIEXPORT jint JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeReadTelemetry(JNIEnv* env, jobject /*thiz*/,
                                                                      jlong handle, jfloatArray outTelemetry) {
    auto* engine = asEngine(handle);
    if (!engine || !outTelemetry) return 0;
    const jsize len = env->GetArrayLength(outTelemetry);
    if (len < voxpass::kTelemetryFloatCount) return 0;

    jfloat localBuf[voxpass::kTelemetryFloatCount]{};
    const int written = engine->readTelemetry(localBuf, voxpass::kTelemetryFloatCount);
    if (written > 0) {
        env->SetFloatArrayRegion(outTelemetry, 0, written, localBuf);
    }
    return static_cast<jint>(written);
}

JNIEXPORT jint JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeReadStatusFlags(JNIEnv* /*env*/, jobject /*thiz*/,
                                                                        jlong handle) {
    auto* engine = asEngine(handle);
    return engine ? static_cast<jint>(engine->readStatusFlags()) : 0;
}

JNIEXPORT void JNICALL
Java_com_voxpass_app_core_audio_NativeAudioBridge_nativeResetXRunCount(JNIEnv* /*env*/, jobject /*thiz*/,
                                                                       jlong handle) {
    auto* engine = asEngine(handle);
    if (engine) engine->resetXRunCount();
}

} // extern "C"
