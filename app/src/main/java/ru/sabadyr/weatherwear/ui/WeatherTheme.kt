package ru.sabadyr.weatherwear.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

private val WeatherColors = darkColorScheme(
    primary = Color(0xFFF1C484),
    onPrimary = Color(0xFF261B0F),
    primaryContainer = Color(0xFF49361F),
    onPrimaryContainer = Color(0xFFF8D5A4),
    secondary = Color(0xFFC9B6A5),
    secondaryContainer = Color(0xFF342A22),
    onSecondaryContainer = Color(0xFFF4D8B7),
    background = Color(0xFF111218),
    onBackground = Color(0xFFF5F0E9),
    surface = Color(0xFF191B23),
    onSurface = Color(0xFFF5F0E9),
    surfaceVariant = Color(0xFF272A34),
    onSurfaceVariant = Color(0xFFB8BBC8),
    surfaceContainerLow = Color(0xFF161820),
    surfaceContainer = Color(0xFF1E202A),
    surfaceContainerHigh = Color(0xFF252732),
    surfaceContainerHighest = Color(0xFF2E303D),
    outline = Color(0xFF777B8A),
    outlineVariant = Color(0xFF353844),
)

private val BaseTypography = Typography()
private val WeatherTypography = BaseTypography.copy(
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = FontFamily.Serif),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = FontFamily.Serif),
)

@Composable
internal fun WeatherTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WeatherColors, typography = WeatherTypography, content = content)
}
