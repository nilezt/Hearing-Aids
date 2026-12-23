package com.acoustitune.dsp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acoustitune.dsp.audiology.AudiogramData
import com.acoustitune.dsp.audiology.AudiogramFitter
import com.acoustitune.dsp.audiology.PureToneGenerator
import com.acoustitune.dsp.service.DspRepository
import com.acoustitune.dsp.service.DspUiState
import com.acoustitune.dsp.ui.theme.Blue400
import com.acoustitune.dsp.ui.theme.Cyan400
import com.acoustitune.dsp.ui.theme.Emerald400
import com.acoustitune.dsp.ui.theme.Rose400
import com.acoustitune.dsp.ui.theme.Slate200
import com.acoustitune.dsp.ui.theme.Slate400
import com.acoustitune.dsp.ui.theme.Slate700
import com.acoustitune.dsp.ui.theme.Slate800
import com.acoustitune.dsp.ui.theme.Slate900
import com.acoustitune.dsp.ui.theme.Slate950

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HearingTestScreen(
    state: DspUiState,
    onApplyToDsp: () -> Unit
) {
    val toneGenerator = remember { PureToneGenerator() }
    var isLeftEar by remember { mutableStateOf(false) }
    var selectedFreqIdx by remember { mutableIntStateOf(2) } // 1000 Hz clinical baseline
    var testVolumeDbHl by remember { mutableIntStateOf(30) }
    var isPlayingTone by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            toneGenerator.stop()
        }
    }

    val currentFreq = AudiogramFitter.STANDARD_FREQUENCIES[selectedFreqIdx]
    val activeEarThresholds = if (isLeftEar) state.audiogram.leftEar else state.audiogram.rightEar
    val assessment = AudiogramFitter.assessAudiogram(activeEarThresholds)

    fun updateThreshold(freq: Int, newDbHl: Int) {
        val clamped = newDbHl.coerceIn(0, 90)
        val updated = if (isLeftEar) {
            state.audiogram.copy(
                leftEar = state.audiogram.leftEar.map {
                    if (it.frequency == freq) it.copy(dBHL = clamped) else it
                }
            )
        } else {
            state.audiogram.copy(
                rightEar = state.audiogram.rightEar.map {
                    if (it.frequency == freq) it.copy(dBHL = clamped) else it
                }
            )
        }
        DspRepository.updateAudiogram(updated, syncToEq = false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Audiogram Graph Card
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = BorderStroke(1.dp, Slate800),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ISO Pure-Tone Audiogram",
                        color = Slate200,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("O Right", color = Rose400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("X Left", color = Blue400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                AudiogramCanvas(
                    audiogram = state.audiogram,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AudiogramFitter.STANDARD_FREQUENCIES.forEach { freq ->
                        val label = if (freq >= 1000) "${freq / 1000}k" else "$freq"
                        Text(label, color = Slate400, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // 2. Interactive Pure-Tone Tester Card
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = BorderStroke(1.dp, Slate800),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Hughson-Westlake Pure-Tone Test",
                    color = Slate200,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )

                // Ear Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isLeftEar,
                        onClick = { isLeftEar = false },
                        label = { Text("Right Ear (O)") },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Rose400,
                            selectedLabelColor = Slate950,
                            containerColor = Slate800,
                            labelColor = Slate200
                        )
                    )
                    FilterChip(
                        selected = isLeftEar,
                        onClick = { isLeftEar = true },
                        label = { Text("Left Ear (X)") },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Blue400,
                            selectedLabelColor = Slate950,
                            containerColor = Slate800,
                            labelColor = Slate200
                        )
                    )
                }

                // Frequency Selector Chips
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudiogramFitter.STANDARD_FREQUENCIES.forEachIndexed { idx, freq ->
                        val label = if (freq >= 1000) "${freq / 1000} kHz" else "$freq Hz"
                        FilterChip(
                            selected = selectedFreqIdx == idx,
                            onClick = { selectedFreqIdx = idx },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Cyan400,
                                selectedLabelColor = Slate950,
                                containerColor = Slate800,
                                labelColor = Slate200
                            )
                        )
                    }
                }

                // Volume Control + Play Triple Beep
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Test Tone Level: $testVolumeDbHl dB HL",
                        color = Cyan400,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$currentFreq Hz",
                        color = Slate400,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }

                Slider(
                    value = testVolumeDbHl.toFloat(),
                    onValueChange = { testVolumeDbHl = it.toInt() },
                    valueRange = 0f..85f,
                    colors = SliderDefaults.colors(
                        thumbColor = Cyan400,
                        activeTrackColor = Cyan400,
                        inactiveTrackColor = Slate700
                    )
                )

                Button(
                    onClick = {
                        if (isPlayingTone) {
                            toneGenerator.stop()
                            isPlayingTone = false
                        } else {
                            isPlayingTone = true
                            toneGenerator.playPulseTone(
                                frequencyHz = currentFreq,
                                dBHL = testVolumeDbHl,
                                isLeftEar = isLeftEar,
                                onComplete = { isPlayingTone = false }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlayingTone) Rose400 else Cyan400,
                        contentColor = Slate950
                    )
                ) {
                    Icon(
                        imageVector = if (isPlayingTone) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPlayingTone) "Stop Tone" else "Play Triple Pulse Tone (3x Beep)",
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            updateThreshold(currentFreq, testVolumeDbHl)
                            testVolumeDbHl = (testVolumeDbHl - 10).coerceAtLeast(0)
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, Emerald400),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("I Heard It (-10 dB)", color = Emerald400, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            testVolumeDbHl = (testVolumeDbHl + 5).coerceAtMost(85)
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, Slate700),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Can't Hear (+5 dB)", color = Slate200, fontSize = 12.sp)
                    }
                }
            }
        }

        // 3. Clinical Presets
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = BorderStroke(1.dp, Slate800),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Quick Audiogram Presets",
                    color = Slate200,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudiogramFitter.PRESETS.forEach { preset ->
                        OutlinedButton(
                            onClick = { DspRepository.updateAudiogram(preset.data, syncToEq = true) },
                            border = BorderStroke(1.dp, Slate700),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(preset.name, color = Slate200, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 4. WHO Assessment + Apply to DSP CTA
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${if (isLeftEar) "Left" else "Right"} Ear Assessment",
                        color = Slate200,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "${assessment.category.label} · PTA ${assessment.pta} dB HL",
                        color = Cyan400,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = assessment.description,
                    color = Slate400,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Button(
                    onClick = {
                        toneGenerator.stop()
                        DspRepository.syncEqFromAudiogram()
                        onApplyToDsp()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald400,
                        contentColor = Slate950
                    )
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apply NAL-R Gains to Live DSP", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AudiogramCanvas(
    audiogram: AudiogramData,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padX = 16f
        val padY = 12f
        val graphW = w - padX * 2
        val graphH = h - padY * 2

        val minDb = -10f
        val maxDb = 100f

        fun xFor(idx: Int): Float = padX + (idx / 5f) * graphW
        fun yFor(db: Int): Float = padY + ((db - minDb) / (maxDb - minDb)).coerceIn(0f, 1f) * graphH

        // Horizontal grid lines (0, 20, 40, 60, 80, 100 dB HL)
        for (db in listOf(0, 20, 40, 60, 80, 100)) {
            val y = yFor(db)
            drawLine(
                color = if (db == 20) Emerald400.copy(alpha = 0.35f) else Slate800,
                start = Offset(padX, y),
                end = Offset(w - padX, y),
                strokeWidth = if (db == 20) 2f else 1f
            )
        }

        // Vertical frequency lines
        for (idx in 0 until 6) {
            val x = xFor(idx)
            drawLine(
                color = Slate800,
                start = Offset(x, padY),
                end = Offset(x, h - padY),
                strokeWidth = 1f
            )
        }

        // Right Ear path (Red O)
        val rightPath = Path()
        audiogram.rightEar.forEachIndexed { idx, pt ->
            val x = xFor(idx)
            val y = yFor(pt.dBHL)
            if (idx == 0) rightPath.moveTo(x, y) else rightPath.lineTo(x, y)
        }
        drawPath(rightPath, color = Rose400, style = Stroke(width = 3.5f))
        audiogram.rightEar.forEachIndexed { idx, pt ->
            drawCircle(
                color = Rose400,
                radius = 7f,
                center = Offset(xFor(idx), yFor(pt.dBHL)),
                style = Stroke(width = 3f)
            )
        }

        // Left Ear path (Blue X)
        val leftPath = Path()
        audiogram.leftEar.forEachIndexed { idx, pt ->
            val x = xFor(idx)
            val y = yFor(pt.dBHL)
            if (idx == 0) leftPath.moveTo(x, y) else leftPath.lineTo(x, y)
        }
        drawPath(leftPath, color = Blue400, style = Stroke(width = 3.5f))
        audiogram.leftEar.forEachIndexed { idx, pt ->
            val cx = xFor(idx)
            val cy = yFor(pt.dBHL)
            val r = 6.5f
            drawLine(Blue400, Offset(cx - r, cy - r), Offset(cx + r, cy + r), strokeWidth = 3f)
            drawLine(Blue400, Offset(cx + r, cy - r), Offset(cx - r, cy + r), strokeWidth = 3f)
        }
    }
}
