package ru.sabadyr.weatherwear.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import ru.sabadyr.weatherwear.R
import ru.sabadyr.weatherwear.domain.Forecast
import ru.sabadyr.weatherwear.domain.WeatherPoint

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ForecastCard(
    forecast: Forecast,
    points: List<WeatherPoint>,
    startsAt: Long,
    durationMinutes: Int,
    saved: Boolean,
    hasScene: Boolean = false,
) {
    val zone = forecast.timezone
    val intervalCovered = points.isNotEmpty()
    val shownPoints = points.ifEmpty { listOf(forecast.current) }
    val appearance = weatherAppearance(shownPoints.first())
    val end = startsAt + durationMinutes * 60L
    val context = if (intervalCovered) {
        "На выход · ${formatTime(startsAt, zone, "HH:mm")}–${formatTime(end, zone, "HH:mm")}"
    } else {
        "Данные на ${formatTime(forecast.current.time, zone, "dd.MM HH:mm")}"
    }
    val source = if (saved) "Сохранённый прогноз" else "Open‑Meteo"
    val colors = MaterialTheme.colorScheme
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }
    val glow by animateColorAsState(
        targetValue = when (appearance.light) {
            SkyLight.DAY -> Color(0x65CA8549)
            SkyLight.NIGHT -> Color(0x705A7DC5)
            SkyLight.UNKNOWN -> Color(0x3D8091A9)
        },
        animationSpec = tween(480),
        label = "Свет погодной сцены",
    )
    val conditionColor by animateColorAsState(
        targetValue = when (appearance.light) {
            SkyLight.DAY -> colors.primary
            SkyLight.NIGHT -> Color(0xFFC3D6FF)
            SkyLight.UNKNOWN -> colors.onSurfaceVariant
        },
        animationSpec = tween(480),
        label = "Оттенок подписи",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(29.dp),
        color = if (hasScene) Color.Transparent else colors.surface,
        contentColor = colors.onSurface,
        border = if (hasScene) null else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            (if (hasScene) Modifier else Modifier.drawWithCache {
                val light = Brush.radialGradient(
                    colors = listOf(glow, glow.copy(alpha = 0f)),
                    center = Offset(size.width * .78f, size.height * .33f),
                    radius = size.width * .56f,
                )
                onDrawBehind { drawRect(light) }
            }).padding(horizontal = if (hasScene) 8.dp else 19.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Text(context, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1.15f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        temperatureRange(shownPoints, WeatherPoint::temperature),
                        style = if (hasScene) MaterialTheme.typography.displayLarge.copy(fontFamily = FontFamily.Serif)
                            else MaterialTheme.typography.displayMedium,
                    )
                    val condition = appearance.condition.label
                    Text(
                        if (intervalCovered) "На старте · $condition" else condition,
                        color = if (hasScene) colors.primary else conditionColor,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        "Ощущается ${temperatureRange(shownPoints, WeatherPoint::apparent)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (!hasScene) WeatherArtwork(appearance, Modifier.weight(1f).aspectRatio(1f))
            }
            if (hasScene) {
                TextButton(onClick = { detailsExpanded = !detailsExpanded }) {
                    Text(if (detailsExpanded) "Скрыть подробности" else "Подробности прогноза")
                }
            }
            if (!hasScene || detailsExpanded) {
                HorizontalDivider(color = colors.outlineVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    val wind = shownPoints.maxOf { it.wind }.roundToInt()
                    val gusts = shownPoints.maxOf { it.gusts }.roundToInt()
                    ForecastMetric("Ветер", if (intervalCovered) "до $wind м/с" else "$wind м/с")
                    ForecastMetric("Порывы", "до $gusts м/с")
                    if (intervalCovered) ForecastMetric("Осадки", "до ${points.maxOf { it.rainProbability }}%")
                    val minHumidity = shownPoints.minOf { it.humidity }
                    val maxHumidity = shownPoints.maxOf { it.humidity }
                    val humidity = if (minHumidity == maxHumidity) "$minHumidity%" else "$minHumidity–$maxHumidity%"
                    ForecastMetric("Влажность", humidity)
                }
            }
            Text(
                "$source · загружен ${formatTime(forecast.fetchedAt, zone, "dd.MM HH:mm")}",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ForecastMetric(label: String, value: String) {
    Column(Modifier.widthIn(min = 55.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun WeatherArtwork(appearance: WeatherAppearance, modifier: Modifier) {
    Crossfade(
        targetState = appearance,
        modifier = modifier,
        animationSpec = tween(480),
        label = "Переход погодной иллюстрации",
    ) { scene ->
        val artwork = artworkId(scene)
        if (artwork != null) {
            Image(
                painter = painterResource(artwork),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            NeutralSkyArtwork(scene.condition)
        }
    }
}

private fun artworkId(scene: WeatherAppearance): Int? {
    if (scene.light == SkyLight.UNKNOWN) return null
    val day = scene.light == SkyLight.DAY
    return when (scene.condition) {
        SkyCondition.CLEAR -> if (day) R.drawable.weather_day_clear else R.drawable.weather_night_clear
        SkyCondition.CLOUDS -> if (day) R.drawable.weather_day_clouds else R.drawable.weather_night_clouds
        SkyCondition.RAIN, SkyCondition.THUNDER -> if (day) R.drawable.weather_day_rain else R.drawable.weather_night_rain
        SkyCondition.SNOW -> if (day) R.drawable.weather_day_snow else R.drawable.weather_night_snow
        SkyCondition.WIND -> if (day) R.drawable.weather_day_wind else R.drawable.weather_night_wind
        SkyCondition.FOG, SkyCondition.UNKNOWN -> null
    }
}

@Composable
internal fun ForecastIcon(appearance: WeatherAppearance, modifier: Modifier) {
    val labeled = modifier.semantics { contentDescription = appearance.condition.label }
    val art = artworkId(appearance)
    if (art != null) {
        Image(painterResource(art), null, modifier = labeled)
    } else {
        NeutralSkyArtwork(appearance.condition, labeled)
    }
}

@Composable
private fun NeutralSkyArtwork(condition: SkyCondition, modifier: Modifier = Modifier.fillMaxSize()) {
    val tone = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        when (condition) {
            SkyCondition.FOG, SkyCondition.WIND -> {
                listOf(.34f, .50f, .66f).forEach { height ->
                    drawLine(
                        color = tone.copy(alpha = .7f),
                        start = Offset(size.width * .24f, size.height * height),
                        end = Offset(size.width * .79f, size.height * height),
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            SkyCondition.CLOUDS, SkyCondition.RAIN, SkyCondition.SNOW, SkyCondition.THUNDER -> {
                drawCircle(tone, size.width * .17f, Offset(size.width * .35f, size.height * .47f))
                drawCircle(tone, size.width * .22f, Offset(size.width * .53f, size.height * .42f))
                drawCircle(tone, size.width * .15f, Offset(size.width * .71f, size.height * .49f))
                if (condition != SkyCondition.CLOUDS) {
                    listOf(.33f, .50f, .67f).forEach { x ->
                        if (condition == SkyCondition.SNOW) {
                            drawCircle(tone, 3.dp.toPx(), Offset(size.width * x, size.height * .77f))
                        } else {
                            drawLine(tone, Offset(size.width * x, size.height * .70f),
                                Offset(size.width * (x - .03f), size.height * .83f), 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }
            SkyCondition.CLEAR, SkyCondition.UNKNOWN -> Unit
        }
    }
}

internal fun temperatureRange(points: List<WeatherPoint>, value: (WeatherPoint) -> Double): String {
    val min = points.minOf(value).roundToInt()
    val max = points.maxOf(value).roundToInt()
    return if (min == max) "$min°" else "$min…$max°"
}

internal fun formatTime(epoch: Long, timezone: String, pattern: String): String =
    Instant.ofEpochSecond(epoch).atZone(ZoneId.of(timezone)).format(DateTimeFormatter.ofPattern(pattern))
