package ru.sabadyr.weatherwear.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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

internal fun sceneAccent(scene: WeatherScene?): Color? = when (scene?.condition) {
    SkyCondition.SNOW -> Color(0xFFBBDBEB)
    SkyCondition.RAIN -> Color(0xFF9BDDDC)
    SkyCondition.THUNDER -> Color(0xFFC9BAE6)
    SkyCondition.FOG, SkyCondition.CLOUDS -> Color(0xFFCED9D7)
    SkyCondition.WIND -> Color(0xFFB7DCCF)
    SkyCondition.CLEAR -> when (scene.light) {
        SceneLight.DAY -> WeatherColors.primary
        SceneLight.TWILIGHT -> Color(0xFFEAB294)
        else -> Color(0xFFC0CFEF)
    }
    else -> null
}

@Composable
internal fun WeatherTheme(scene: WeatherScene?, style: WeatherStyle, content: @Composable () -> Unit) {
    if (style == WeatherStyle.ATMOSPHERIC) {
        PlanetariumTheme(scene, content)
        return
    }
    val accent = sceneAccent(scene)
    val scheme = if (accent == null) WeatherColors else WeatherColors.copy(
        primary = accent, onPrimary = Color(0xFF151C24),
        secondary = accent,
        secondaryContainer = lerp(Color(0xFF15202A), accent, .15f),
        onSecondaryContainer = accent,
        background = lerp(Color(0xFF0B101B), accent, .035f),
        surface = lerp(Color(0xFF101820), accent, .055f),
        surfaceVariant = lerp(Color(0xFF15202A), accent, .10f),
        surfaceContainerLow = lerp(Color(0xFF101820), accent, .07f),
        surfaceContainer = lerp(Color(0xFF101820), accent, .11f),
        surfaceContainerHigh = lerp(Color(0xFF101820), accent, .15f),
        surfaceContainerHighest = lerp(Color(0xFF101820), accent, .20f),
        onSurfaceVariant = Color(0xFFDFE5E9),
        outlineVariant = lerp(Color(0xFF1B252B), accent, .22f),
    )
    val typography = if (style == WeatherStyle.ILLUSTRATED) BaseTypography else WeatherTypography
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
