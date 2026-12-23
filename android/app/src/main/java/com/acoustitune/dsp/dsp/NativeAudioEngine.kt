package com.acoustitune.dsp.dsp

/**
 * Kotlin JNI bridge to the native C++ Oboe AudioEngine (libacoustitune_dsp.so).
 */
class NativeAudioEngine {

    private var handle: Long = 0L

    companion object {
        init {
            System.loadLibrary("acoustitune_dsp")
        }
    }

    private external fun nativeCreateEngine(): Long
    private external fun nativeDestroyEngine(handle: Long)
    private external fun nativeStartEngine(handle: Long): Boolean
    private external fun nativeStopEngine(handle: Long)
    private external fun nativeUpdateBandGain(handle: Long, ear: Int, bandIndex: Int, gainDb: Float)
    private external fun nativeSetHighPassEnabled(handle: Long, enabled: Boolean)
    private external fun nativeSetNoiseGateThresholdDb(handle: Long, thresholdDb: Float)
    private external fun nativeSetLimiterEnabled(handle: Long, enabled: Boolean)
    private external fun nativeSetMasterVolume(handle: Long, volume: Float)
    private external fun nativeSetActiveEar(handle: Long, ear: Int)
    private external fun nativeGetInputLevel(handle: Long): Float
    private external fun nativeGetOutputLevel(handle: Long): Float
    private external fun nativeGetSampleRate(handle: Long): Int
    private external fun nativeGetLatencyMs(handle: Long): Double

    fun create() {
        if (handle == 0L) {
            handle = nativeCreateEngine()
        }
    }

    fun destroy() {
        if (handle != 0L) {
            nativeDestroyEngine(handle)
            handle = 0L
        }
    }

    fun start(): Boolean {
        if (handle == 0L) create()
        return nativeStartEngine(handle)
    }

    fun stop() {
        if (handle != 0L) {
            nativeStopEngine(handle)
        }
    }

    fun updateBandGain(ear: Int, bandIndex: Int, gainDb: Float) {
        if (handle != 0L) {
            nativeUpdateBandGain(handle, ear, bandIndex, gainDb)
        }
    }

    fun setHighPassEnabled(enabled: Boolean) {
        if (handle != 0L) nativeSetHighPassEnabled(handle, enabled)
    }

    fun setNoiseGateThresholdDb(thresholdDb: Float) {
        if (handle != 0L) nativeSetNoiseGateThresholdDb(handle, thresholdDb)
    }

    fun setLimiterEnabled(enabled: Boolean) {
        if (handle != 0L) nativeSetLimiterEnabled(handle, enabled)
    }

    fun setMasterVolume(volume: Float) {
        if (handle != 0L) nativeSetMasterVolume(handle, volume)
    }

    fun setActiveEar(ear: Int) {
        if (handle != 0L) nativeSetActiveEar(handle, ear)
    }

    fun getInputLevel(): Float = if (handle != 0L) nativeGetInputLevel(handle) else 0f

    fun getOutputLevel(): Float = if (handle != 0L) nativeGetOutputLevel(handle) else 0f

    fun getSampleRate(): Int = if (handle != 0L) nativeGetSampleRate(handle) else 48000

    fun getLatencyMs(): Double = if (handle != 0L) nativeGetLatencyMs(handle) else 0.0
}
