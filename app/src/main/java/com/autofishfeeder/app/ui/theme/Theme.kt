package com.autofishfeeder.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = OceanBlue,
    onPrimary = Color.White,
    primaryContainer = LightAqua,
    onPrimaryContainer = DeepBlue,
    secondary = SeaTeal,
    onSecondary = Color.White,
    secondaryContainer = Aqua.copy(alpha = 0.55f),
    onSecondaryContainer = DeepBlue,
    tertiary = DeepBlue,
    onTertiary = Color.White,
    background = SurfaceLight,
    onBackground = DeepBlue,
    surface = WaveLight,
    onSurface = DeepBlue,
    surfaceVariant = Color(0xFFD6EEF8),
    onSurfaceVariant = Color(0xFF01579B),
    outline = Aqua,
    error = Coral
)

@Composable
fun AutoFishFeederTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
