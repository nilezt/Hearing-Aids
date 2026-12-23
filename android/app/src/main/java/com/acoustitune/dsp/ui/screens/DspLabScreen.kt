package com.acoustitune.dsp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acoustitune.dsp.audiology.AudiogramFitter
import com.acoustitune.dsp.audiology.EarSelection
import com.acoustitune.dsp.service.AudioRoutingMode
import com.acoustitune.dsp.service.DspRepository
import com.acoustitune.dsp.service.DspUiState
import com.acoustitune.dsp.ui.theme.Amber400
import com.acoustitune.dsp.ui.theme.Cyan400
import com.acoustitune.dsp.ui.theme.Emerald400
import com.acoustitune.dsp.ui.theme.Rose400
import com.acoustitune.dsp.ui.theme.Slate200
import com.acoustitune.dsp.ui.theme.Slate400
import com.acoustitune.dsp.ui.theme.Slate700
import com.acoustitune.dsp.ui.theme.Slate800
import com.acoustitune.dsp.ui.theme.Slate900
import com.acoustitune.dsp.ui.theme.Slate950
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt

@Composable
fun DspLabScreen(
    state: DspUiState,
    onToggleStream: () -> Unit
) {
    val activeBandGains = when (state.activeEar) {
        EarSelection.LEFT -> state.leftBandGainsDb
        EarSelection.RIGHT -> state.rightBandGainsDb
        EarSelection.BOTH -> state.rightBandGainsDb
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Live Stream Card
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = BorderStroke(1.dp, if (state.isStreaming) Cyan400.copy(alpha = 0.6f) else Slate800),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isStreaming) Emerald400 else Slate400)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.isStreaming) "OBOE DSP LIVE" else "ENGINE STANDBY",
                                color = if (state.isStreaming) Emerald400 else Slate400,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = state.statusMessage,
                            color = Slate200,
                            fontSize = 13.sp
                        )
                    }
                }

                Button(
                    onClick = onToggleStream,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isStreaming) Rose400 else Cyan400,
                        contentColor = Slate950
                    )
                ) {
                    Icon(
                        imageVector = if (state.isStreaming) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (state.isStreaming) "Stop Live Hearing DSP" else "Start Live Hearing DSP",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                // Output device & telemetry pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Headphones,
                            contentDescription = null,
                            tint = Cyan400,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = state.activeOutputDevice,
                            color = Slate200,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    if (state.isStreaming) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "%d Hz · %.1f ms",
                                state.sampleRateHz,
                                state.estimatedLatencyMs
                            ),
                            color = Cyan400,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Live Input / Output Meters
                LevelMeterRow(label = "MIC IN", rms = state.inputLevel, barColor = Cyan400)
                LevelMeterRow(label = "DSP OUT", rms = state.outputLevel, barColor = Emerald400)
            }
        }

        // 2. Acoustic Feedback Safety Banner
        Card(
            colors = CardDefaults.cardColors(containerColor = Amber400.copy(alpha = 0.1f)),
            border = BorderStroke(1.dp, Amber400.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Amber400,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Always wear wired or Bluetooth headphones/earbuds before starting to avoid loud acoustic feedback.",
                    color = Amber400,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // 3. Ear Selection & Audio Routing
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
                    text = "Target Ear Output",
                    color = Slate200,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EarSelection.entries.forEach { ear ->
                        FilterChip(
                            selected = state.activeEar == ear,
                            onClick = { DspRepository.setActiveEar(ear) },
                            label = { Text(ear.label) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Cyan400,
                                selectedLabelColor = Slate950,
                                containerColor = Slate800,
                                labelColor = Slate200
                            )
                        )
                    }
                }

                Text(
                    text = "Audio Routing Mode",
                    color = Slate200,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioRoutingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.routingMode == mode,
                            onClick = { DspRepository.setRoutingMode(mode) },
                            label = { Text(mode.label, fontSize = 11.sp, maxLines = 1) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Cyan400,
                                selectedLabelColor = Slate950,
                                containerColor = Slate800,
                                labelColor = Slate200
                            )
                        )
                    }
                }
            }
        }

        // 4. 6-Band Audiometric Equalizer
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate900),
            border = BorderStroke(1.dp, Slate800),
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
                    Column {
                        Text(
                            text = "6-Band Audiometric EQ",
                            color = Slate200,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Biquad filter bank (${state.activeEar.label})",
                            color = Slate400,
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { DspRepository.syncEqFromAudiogram() },
                        border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Cyan400,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Sync NAL-R", color = Cyan400, fontSize = 12.sp)
                    }
                }

                AudiogramFitter.STANDARD_FREQUENCIES.forEachIndexed { idx, freq ->
                    val gain = activeBandGains.getOrElse(idx) { 0f }
                    val label = if (freq >= 1000) "${freq / 1000} kHz" else "$freq Hz"
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                color = Slate200,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f dB", gain),
                                color = if (gain > 0.1f) Cyan400 else Slate400,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = gain,
                            onValueChange = { DspRepository.updateBandGain(idx, it) },
                            valueRange = -12f..24f,
                            colors = SliderDefaults.colors(
                                thumbColor = Cyan400,
                                activeTrackColor = Cyan400,
                                inactiveTrackColor = Slate700
                            )
                        )
                    }
                }
            }
        }

        // 5. Noise Reduction, High-Pass, Limiter, and Master Volume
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
                    text = "DSP Dynamics & Protection",
                    color = Slate200,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )

                ToggleRow(
                    title = "High-Pass Rumble Filter (130 Hz)",
                    subtitle = "Cuts wind, fan, and low-frequency AC hum",
                    checked = state.highPassEnabled,
                    onCheckedChange = { DspRepository.setHighPassEnabled(it) }
                )

                ToggleRow(
                    title = "Soft-Knee Safety Peak Limiter",
                    subtitle = "Prevents sudden loud sounds from harming ears",
                    checked = state.limiterEnabled,
                    onCheckedChange = { DspRepository.setLimiterEnabled(it) }
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Noise Gate Threshold", color = Slate200, fontSize = 13.sp)
                        Text(
                            text = if (state.noiseGateThresholdDb <= -60f) "OFF"
                            else "${state.noiseGateThresholdDb.roundToInt()} dB",
                            color = Cyan400,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                    Slider(
                        value = state.noiseGateThresholdDb,
                        onValueChange = { DspRepository.setNoiseGateThresholdDb(it) },
                        valueRange = -60f..-20f,
                        colors = SliderDefaults.colors(
                            thumbColor = Cyan400,
                            activeTrackColor = Cyan400,
                            inactiveTrackColor = Slate700
                        )
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Master Output Volume", color = Slate200, fontSize = 13.sp)
                        Text(
                            text = "${(state.masterVolume * 100f).roundToInt()}%",
                            color = Emerald400,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                    Slider(
                        value = state.masterVolume,
                        onValueChange = { DspRepository.setMasterVolume(it) },
                        valueRange = 0f..1.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = Emerald400,
                            activeTrackColor = Emerald400,
                            inactiveTrackColor = Slate700
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LevelMeterRow(label: String, rms: Float, barColor: Color) {
    val db = if (rms > 1e-5f) 20f * log10(rms) else -60f
    val normalized = ((db + 60f) / 60f).coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            color = Slate400,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(56.dp)
        )
        LinearProgressIndicator(
            progress = { normalized },
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = Slate800
        )
        Text(
            text = String.format(Locale.US, "%3.0f dB", db.coerceIn(-60f, 0f)),
            color = Slate400,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(44.dp)
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Slate200, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Slate400, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Slate950,
                checkedTrackColor = Cyan400,
                uncheckedThumbColor = Slate400,
                uncheckedTrackColor = Slate800
            )
        )
    }
}
