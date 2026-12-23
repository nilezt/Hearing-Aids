package com.acoustitune.dsp.audiology

import kotlin.math.roundToInt

enum class EarSelection(val nativeValue: Int, val label: String) {
    LEFT(0, "Left"),
    RIGHT(1, "Right"),
    BOTH(2, "Both")
}

enum class HearingLossCategory(val label: String) {
    NORMAL("Normal"),
    MILD("Mild"),
    MODERATE("Moderate"),
    SEVERE("Severe"),
    PROFOUND("Profound")
}

data class FrequencyThreshold(
    val frequency: Int,
    val dBHL: Int
)

data class AudiogramData(
    val leftEar: List<FrequencyThreshold>,
    val rightEar: List<FrequencyThreshold>
)

data class HearingAssessment(
    val category: HearingLossCategory,
    val pta: Int,
    val description: String,
    val recommendedGainsDb: List<Float>
)

data class AudiogramPreset(
    val id: String,
    val name: String,
    val description: String,
    val data: AudiogramData
)

object AudiogramFitter {

    val STANDARD_FREQUENCIES = listOf(250, 500, 1000, 2000, 4000, 8000)

    val INITIAL_AUDIOGRAM = AudiogramData(
        leftEar = listOf(
            FrequencyThreshold(250, 10),
            FrequencyThreshold(500, 15),
            FrequencyThreshold(1000, 20),
            FrequencyThreshold(2000, 35),
            FrequencyThreshold(4000, 50),
            FrequencyThreshold(8000, 60)
        ),
        rightEar = listOf(
            FrequencyThreshold(250, 10),
            FrequencyThreshold(500, 15),
            FrequencyThreshold(1000, 25),
            FrequencyThreshold(2000, 40),
            FrequencyThreshold(4000, 55),
            FrequencyThreshold(8000, 65)
        )
    )

    val PRESETS = listOf(
        AudiogramPreset(
            id = "presbycusis",
            name = "Presbycusis (Age Loss)",
            description = "Normal lows with sloping high-frequency loss at 2–8 kHz.",
            data = AudiogramData(
                leftEar = listOf(
                    FrequencyThreshold(250, 10),
                    FrequencyThreshold(500, 15),
                    FrequencyThreshold(1000, 25),
                    FrequencyThreshold(2000, 40),
                    FrequencyThreshold(4000, 55),
                    FrequencyThreshold(8000, 65)
                ),
                rightEar = listOf(
                    FrequencyThreshold(250, 10),
                    FrequencyThreshold(500, 15),
                    FrequencyThreshold(1000, 25),
                    FrequencyThreshold(2000, 45),
                    FrequencyThreshold(4000, 60),
                    FrequencyThreshold(8000, 70)
                )
            )
        ),
        AudiogramPreset(
            id = "noise_notch",
            name = "4 kHz Noise Notch",
            description = "Characteristic dip at 4000 Hz from loud noise exposure.",
            data = AudiogramData(
                leftEar = listOf(
                    FrequencyThreshold(250, 15),
                    FrequencyThreshold(500, 15),
                    FrequencyThreshold(1000, 20),
                    FrequencyThreshold(2000, 30),
                    FrequencyThreshold(4000, 60),
                    FrequencyThreshold(8000, 35)
                ),
                rightEar = listOf(
                    FrequencyThreshold(250, 15),
                    FrequencyThreshold(500, 15),
                    FrequencyThreshold(1000, 20),
                    FrequencyThreshold(2000, 35),
                    FrequencyThreshold(4000, 65),
                    FrequencyThreshold(8000, 40)
                )
            )
        ),
        AudiogramPreset(
            id = "normal",
            name = "Normal Baseline",
            description = "All frequencies within 0–20 dB HL. Flat transparent EQ.",
            data = AudiogramData(
                leftEar = listOf(
                    FrequencyThreshold(250, 10),
                    FrequencyThreshold(500, 10),
                    FrequencyThreshold(1000, 10),
                    FrequencyThreshold(2000, 15),
                    FrequencyThreshold(4000, 15),
                    FrequencyThreshold(8000, 15)
                ),
                rightEar = listOf(
                    FrequencyThreshold(250, 10),
                    FrequencyThreshold(500, 10),
                    FrequencyThreshold(1000, 10),
                    FrequencyThreshold(2000, 15),
                    FrequencyThreshold(4000, 15),
                    FrequencyThreshold(8000, 15)
                )
            )
        ),
        AudiogramPreset(
            id = "moderate_flat",
            name = "Moderate Flat Loss",
            description = "Uniform 35–50 dB HL attenuation across all speech frequencies.",
            data = AudiogramData(
                leftEar = listOf(
                    FrequencyThreshold(250, 35),
                    FrequencyThreshold(500, 40),
                    FrequencyThreshold(1000, 40),
                    FrequencyThreshold(2000, 45),
                    FrequencyThreshold(4000, 45),
                    FrequencyThreshold(8000, 50)
                ),
                rightEar = listOf(
                    FrequencyThreshold(250, 35),
                    FrequencyThreshold(500, 40),
                    FrequencyThreshold(1000, 40),
                    FrequencyThreshold(2000, 45),
                    FrequencyThreshold(4000, 50),
                    FrequencyThreshold(8000, 50)
                )
            )
        )
    )

    /**
     * Pure Tone Average (PTA) across 500, 1000, 2000, and 4000 Hz.
     */
    fun calculatePta(thresholds: List<FrequencyThreshold>): Int {
        val ptaFreqs = setOf(500, 1000, 2000, 4000)
        val relevant = thresholds.filter { it.frequency in ptaFreqs }
        if (relevant.isEmpty()) return 0
        return (relevant.sumOf { it.dBHL }.toFloat() / relevant.size).roundToInt()
    }

    fun classifyHearingLoss(pta: Int): HearingLossCategory = when {
        pta <= 20 -> HearingLossCategory.NORMAL
        pta <= 40 -> HearingLossCategory.MILD
        pta <= 65 -> HearingLossCategory.MODERATE
        pta <= 90 -> HearingLossCategory.SEVERE
        else -> HearingLossCategory.PROFOUND
    }

    /**
     * Modified Half-Gain (NAL-R) prescription formula matching the AcoustiTune web engine.
     * Caps compensation gain at +24.0 dB for hearing protection and feedback prevention.
     */
    fun calculateTargetGains(thresholds: List<FrequencyThreshold>): List<Float> {
        return thresholds.map { item ->
            if (item.dBHL <= 20) {
                0.0f
            } else {
                var gain = (item.dBHL - 20) * 0.45f
                when (item.frequency) {
                    2000, 4000 -> gain += 2.0f
                    250 -> gain *= 0.6f
                }
                val rounded = (gain * 10f).roundToInt() / 10f
                rounded.coerceIn(0.0f, 24.0f)
            }
        }
    }

    fun assessAudiogram(thresholds: List<FrequencyThreshold>): HearingAssessment {
        val pta = calculatePta(thresholds)
        val category = classifyHearingLoss(pta)
        val gains = calculateTargetGains(thresholds)
        val description = when (category) {
            HearingLossCategory.NORMAL ->
                "Thresholds are within typical limits. Full speech spectrum is audible."
            HearingLossCategory.MILD ->
                "Soft speech and background noise can blur consonants (s, f, th). High-frequency boost restores clarity."
            HearingLossCategory.MODERATE ->
                "Conversational speech requires noticeable amplification. Multi-band EQ and noise gating are essential."
            HearingLossCategory.SEVERE ->
                "Speech is difficult without high-gain amplification. Safety peak limiting is mandatory."
            HearingLossCategory.PROFOUND ->
                "Clinical medical-grade hearing aid or audiologist consultation is recommended."
        }
        return HearingAssessment(category, pta, description, gains)
    }
}
