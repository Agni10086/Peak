package com.peak.fitness.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PeakBg = Color(0xFF0B0F14)
val PeakSurface = Color(0xFF141A21)
val PeakSurfaceHigh = Color(0xFF1D2630)
val PeakAccent = Color(0xFF3DDC97)
val PeakText = Color(0xFFE8EEF5)
val PeakTextDim = Color(0xFF8A97A6)
val PeakDanger = Color(0xFFE5534B)

@Composable
fun PeakTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = PeakAccent,
            onPrimary = Color(0xFF04140D),
            secondary = PeakAccent,
            background = PeakBg,
            onBackground = PeakText,
            surface = PeakSurface,
            onSurface = PeakText,
            surfaceVariant = PeakSurfaceHigh,
            onSurfaceVariant = PeakTextDim,
            error = PeakDanger
        ),
        content = content
    )
}