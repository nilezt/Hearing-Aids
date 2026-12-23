package com.acoustitune.dsp.audiology

import org.junit.Assert.assertEquals
import org.junit.Test

class AudiogramFitterTest {

    @Test
    fun normalThresholdsYieldZeroGain() {
        val normal = listOf(
            FrequencyThreshold(250, 10),
            FrequencyThreshold(500, 15),
            FrequencyThreshold(1000, 20),
            FrequencyThreshold(2000, 20),
            FrequencyThreshold(4000, 15),
            FrequencyThreshold(8000, 10)
        )
        val gains = AudiogramFitter.calculateTargetGains(normal)
        assertEquals(listOf(0f, 0f, 0f, 0f, 0f, 0f), gains)
        assertEquals(HearingLossCategory.NORMAL, AudiogramFitter.assessAudiogram(normal).category)
    }

    @Test
    fun halfGainAppliesSpeechWeightsAndSafetyCap() {
        val severe = listOf(
            FrequencyThreshold(250, 40),   // (40-20)*0.45*0.6 = 5.4
            FrequencyThreshold(500, 40),   // (40-20)*0.45 = 9.0
            FrequencyThreshold(1000, 40),  // 9.0
            FrequencyThreshold(2000, 40),  // 9.0 + 2.0 = 11.0
            FrequencyThreshold(4000, 90),  // 31.5 + 2.0 -> capped at 24.0
            FrequencyThreshold(8000, 60)   // (60-20)*0.45 = 18.0
        )
        val gains = AudiogramFitter.calculateTargetGains(severe)
        assertEquals(5.4f, gains[0], 0.05f)
        assertEquals(9.0f, gains[1], 0.05f)
        assertEquals(9.0f, gains[2], 0.05f)
        assertEquals(11.0f, gains[3], 0.05f)
        assertEquals(24.0f, gains[4], 0.05f)
        assertEquals(18.0f, gains[5], 0.05f)
    }

    @Test
    fun ptaCalculatesFourFrequencyAverage() {
        val sample = listOf(
            FrequencyThreshold(250, 10),
            FrequencyThreshold(500, 20),
            FrequencyThreshold(1000, 30),
            FrequencyThreshold(2000, 40),
            FrequencyThreshold(4000, 50),
            FrequencyThreshold(8000, 80)
        )
        assertEquals(35, AudiogramFitter.calculatePta(sample))
        assertEquals(HearingLossCategory.MILD, AudiogramFitter.classifyHearingLoss(35))
    }
}
