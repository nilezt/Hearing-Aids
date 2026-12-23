package com.acoustitune.dsp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Slate950 = Color(0xFF020617)
val Slate900 = Color(0xFF0F172A)
val Slate800 = Color(0xFF1E293B)
val Slate700 = Color(0xFF334155)
val Slate400 = Color(0xFF94A3B8)
val Slate200 = Color(0xFFE2E8F0)
val Cyan400 = Color(0xFF22D3EE)
val Cyan500 = Color(0xFF06B6D4)
val Emerald400 = Color(0xFF34D399)
val Amber400 = Color(0xFFFBBF24)
val Rose400 = Color(0xFFFB7185)
val Blue400 = Color(0xFF60A5FA)

private val AcoustiTuneColorScheme = darkColorScheme(
    primary = Cyan400,
    onPrimary = Slate950,
    secondary = Emerald400,
    onSecondary = Slate950,
    background = Slate950,
    onBackground = Slate200,
    surface = Slate900,
    onSurface = Slate200,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate400,
    outline = Slate700,
    error = Rose400,
    onError = Slate950
)

@Composable
fun AcoustiTuneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AcoustiTuneColorScheme,
        content = content
    )
}
