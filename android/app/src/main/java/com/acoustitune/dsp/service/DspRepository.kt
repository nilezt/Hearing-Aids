package com.acoustitune.dsp.service

import com.acoustitune.dsp.audiology.AudiogramData
import com.acoustitune.dsp.audiology.AudiogramFitter
import com.acoustitune.dsp.audiology.EarSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AudioRoutingMode(val label: String) {
    STANDARD_MEDIA("Wired / BLE / Default"),
    BLUETOOTH_COMM("Bluetooth Comm / ASHA")
}

data class DspUiState(
    val isStreaming: Boolean = false,
    val statusMessage: String = "Ready — connect headphones before starting",
    val activeOutputDevice: String = "Default Output",
    val sampleRateHz: Int = 48000,
    val estimatedLatencyMs: Double = 0.0,
    val inputLevel: Float = 0f,
    val outputLevel: Float = 0f,
    val activeEar: EarSelection = EarSelection.BOTH,
    val routingMode: AudioRoutingMode = AudioRoutingMode.STANDARD_MEDIA,
    val highPassEnabled: Boolean = true,
    val noiseGateThresholdDb: Float = -42f,
    val limiterEnabled: Boolean = true,
    val masterVolume: Float = 1.0f,
    val audiogram: AudiogramData = AudiogramFitter.INITIAL_AUDIOGRAM,
    val leftBandGainsDb: List<Float> = AudiogramFitter.calculateTargetGains(AudiogramFitter.INITIAL_AUDIOGRAM.leftEar),
    val rightBandGainsDb: List<Float> = AudiogramFitter.calculateTargetGains(AudiogramFitter.INITIAL_AUDIOGRAM.rightEar)
)

/**
 * Shared process-wide state holder bridging MainActivity (Jetpack Compose) and AudioService.
 */
object DspRepository {
    private val _state = MutableStateFlow(DspUiState())
    val state: StateFlow<DspUiState> = _state.asStateFlow()

    @Volatile
    var parameterListener: ((DspUiState) -> Unit)? = null

    private fun notifyListener() {
        parameterListener?.invoke(_state.value)
    }

    fun setStreamingStatus(
        running: Boolean,
        message: String,
        sampleRateHz: Int = _state.value.sampleRateHz,
        latencyMs: Double = _state.value.estimatedLatencyMs,
        outputDevice: String = _state.value.activeOutputDevice
    ) {
        _state.update {
            it.copy(
                isStreaming = running,
                statusMessage = message,
                sampleRateHz = sampleRateHz,
                estimatedLatencyMs = latencyMs,
                activeOutputDevice = outputDevice,
                inputLevel = if (running) it.inputLevel else 0f,
                outputLevel = if (running) it.outputLevel else 0f
            )
        }
    }

    fun updateMeters(inputRms: Float, outputRms: Float, outputDevice: String) {
        _state.update {
            it.copy(
                inputLevel = inputRms,
                outputLevel = outputRms,
                activeOutputDevice = outputDevice
            )
        }
    }

    fun setActiveEar(ear: EarSelection) {
        _state.update { it.copy(activeEar = ear) }
        notifyListener()
    }

    fun setRoutingMode(mode: AudioRoutingMode) {
        _state.update { it.copy(routingMode = mode) }
        notifyListener()
    }

    fun setHighPassEnabled(enabled: Boolean) {
        _state.update { it.copy(highPassEnabled = enabled) }
        notifyListener()
    }

    fun setNoiseGateThresholdDb(thresholdDb: Float) {
        _state.update { it.copy(noiseGateThresholdDb = thresholdDb.coerceIn(-60f, -20f)) }
        notifyListener()
    }

    fun setLimiterEnabled(enabled: Boolean) {
        _state.update { it.copy(limiterEnabled = enabled) }
        notifyListener()
    }

    fun setMasterVolume(volume: Float) {
        _state.update { it.copy(masterVolume = volume.coerceIn(0f, 1.5f)) }
        notifyListener()
    }

    fun updateBandGain(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until 6) return
        val clamped = gainDb.coerceIn(-12f, 24f)
        _state.update { current ->
            val newLeft = if (current.activeEar == EarSelection.LEFT || current.activeEar == EarSelection.BOTH) {
                current.leftBandGainsDb.toMutableList().also { it[bandIndex] = clamped }
            } else current.leftBandGainsDb
            val newRight = if (current.activeEar == EarSelection.RIGHT || current.activeEar == EarSelection.BOTH) {
                current.rightBandGainsDb.toMutableList().also { it[bandIndex] = clamped }
            } else current.rightBandGainsDb
            current.copy(leftBandGainsDb = newLeft, rightBandGainsDb = newRight)
        }
        notifyListener()
    }

    fun updateAudiogram(audiogram: AudiogramData, syncToEq: Boolean = false) {
        _state.update { current ->
            if (syncToEq) {
                current.copy(
                    audiogram = audiogram,
                    leftBandGainsDb = AudiogramFitter.calculateTargetGains(audiogram.leftEar),
                    rightBandGainsDb = AudiogramFitter.calculateTargetGains(audiogram.rightEar)
                )
            } else {
                current.copy(audiogram = audiogram)
            }
        }
        if (syncToEq) {
            notifyListener()
        }
    }

    fun syncEqFromAudiogram() {
        _state.update { current ->
            current.copy(
                leftBandGainsDb = AudiogramFitter.calculateTargetGains(current.audiogram.leftEar),
                rightBandGainsDb = AudiogramFitter.calculateTargetGains(current.audiogram.rightEar)
            )
        }
        notifyListener()
    }
}
