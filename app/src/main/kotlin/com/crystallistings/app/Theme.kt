package com.crystallistings.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Colours from docs/mockups.
private val Amethyst = Color(0xFF5B3FB0)
private val Ink = Color(0xFF1C1A24)
private val InkMuted = Color(0xFF6E6A7C)
private val Ground = Color(0xFFF7F6FA)
private val CardBorder = Color(0xFFECE9F2)

private val CrystalColors = lightColorScheme(
    primary = Amethyst,
    onPrimary = Color.White,
    background = Ground,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    onSurfaceVariant = InkMuted,
    outlineVariant = CardBorder,
)

@Composable
fun CrystalTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CrystalColors, content = content)
}
