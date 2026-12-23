/**
 * jni_bridge.cpp
 * JNI bridge exposing C++ AudioEngine methods to Kotlin NativeAudioEngine.
 */

#include <jni.h>
#include "AudioEngine.h"

namespace {
inline AudioEngine *fromHandle(jlong handle) {
    return reinterpret_cast<AudioEngine *>(handle);
}
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeCreateEngine(JNIEnv *, jobject) {
    auto *engine = new AudioEngine();
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeDestroyEngine(JNIEnv *, jobject, jlong handle) {
    auto *engine = fromHandle(handle);
    if (engine) {
        engine->stop();
        delete engine;
    }
}

JNIEXPORT jboolean JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeStartEngine(JNIEnv *, jobject, jlong handle) {
    auto *engine = fromHandle(handle);
    return engine ? static_cast<jboolean>(engine->start()) : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeStopEngine(JNIEnv *, jobject, jlong handle) {
    auto *engine = fromHandle(handle);
    if (engine) {
        engine->stop();
    }
}

JNIEXPORT void JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeUpdateBandGain(
    JNIEnv *, jobject, jlong handle, jint ear, jint bandIndex, jfloat gainDb) {
    auto *engine = fromHandle(handle);
    if (engine) {
        engine->updateBandGain(ear, bandIndex, gainDb);
    }
}

JNIEXPORT void JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeSetHighPassEnabled(
    JNIEnv *, jobject, jlong handle, jboolean enabled) {
    auto *engine = fromHandle(handle);
    if (engine) {
        engine->setHighPassEnabled(enabled == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeSetNoiseGateThresholdDb(
    JNIEnv *, jobject, jlong handle, jfloat thresholdDb) {
    auto *engine = fromHandle(handle);
    if (engine) {
        engine->setNoiseGateThresholdDb(thresholdDb);
    }
}

JNIEXPORT void JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeSetLimiterEnabled(
    JNIEnv *, jobject, jlong handle, jboolean enabled) {
    auto *engine = fromHandle(handle);
    if (engine) {
        engine->setLimiterEnabled(enabled == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeSetMasterVolume(
    JNIEnv *, jobject, jlong handle, jfloat volume) {
    auto *engine = fromHandle(handle);
    if (engine) {
        engine->setMasterVolume(volume);
    }
}

JNIEXPORT void JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeSetActiveEar(
    JNIEnv *, jobject, jlong handle, jint ear) {
    auto *engine = fromHandle(handle);
    if (engine) {
        engine->setActiveEar(ear);
    }
}

JNIEXPORT jfloat JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeGetInputLevel(
    JNIEnv *, jobject, jlong handle) {
    auto *engine = fromHandle(handle);
    return engine ? engine->getInputLevel() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeGetOutputLevel(
    JNIEnv *, jobject, jlong handle) {
    auto *engine = fromHandle(handle);
    return engine ? engine->getOutputLevel() : 0.0f;
}

JNIEXPORT jint JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeGetSampleRate(
    JNIEnv *, jobject, jlong handle) {
    auto *engine = fromHandle(handle);
    return engine ? engine->getSampleRate() : 48000;
}

JNIEXPORT jdouble JNICALL
Java_com_acoustitune_dsp_dsp_NativeAudioEngine_nativeGetLatencyMs(
    JNIEnv *, jobject, jlong handle) {
    auto *engine = fromHandle(handle);
    return engine ? engine->getEstimatedLatencyMs() : 0.0;
}

} // extern "C"
