# Keep JNI bridge methods called from native code
-keep class com.acoustitune.dsp.dsp.NativeAudioEngine {
    native <methods>;
}
