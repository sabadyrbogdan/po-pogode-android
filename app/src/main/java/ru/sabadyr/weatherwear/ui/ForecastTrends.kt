package ru.sabadyr.weatherwear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import ru.sabadyr.weatherwear.domain.Forecast

private data class ChartReading(
    val label: String,
    val date: String,
    val high: Double,
    val low: Double?,
    val appearance: WeatherAppearance,
    val wind: Double?,
    val followsPrevious: Boolean,
)

@Composable
internal fun ForecastTrends(forecast: Forecast, now: Long) {
    var weekly by rememberSaveable { mutableStateOf(false) }
    val hourlyScroll = rememberScrollState()
    val dailyScroll = rememberScrollState()
    val readings = remember(forecast, now, weekly) { chartReadings(forecast, now, weekly) }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !weekly, onClick = { weekly = false },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) { Text("24 часа") }
            SegmentedButton(
                selected = weekly, onClick = { weekly = true },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) { Text("7 дней") }
        }
        if (readings.isEmpty()) {
            Text(
                "Прогноз появится после обновления погоды.",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            ForecastPlot(readings, weekly, if (weekly) dailyScroll else hourlyScroll)
            if (readings.size < if (weekly) 7 else 24) {
                Text("Показаны доступные данные", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun chartReadings(forecast: Forecast, now: Long, weekly: Boolean): List<ChartReading> {
    val zone = ZoneId.of(forecast.timezone)
    val dateFormat = DateTimeFormatter.ofPattern("dd.MM")
    if (weekly) {
        val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
        val weekDay = DateTimeFormatter.ofPattern("EEE", Locale.forLanguageTag("ru"))
        val days = forecast.daily.filter { it.date >= today && it.date < today.plusDays(7) }
        return days.mapIndexed { index, day ->
            ChartReading(
                label = if (day.date == today) "Сегодня" else weekDay.format(day.date),
                date = dateFormat.format(day.date),
                high = day.maximum,
                low = day.minimum,
                appearance = WeatherAppearance(SkyLight.DAY, weatherCondition(day.code ?: -1)),
                wind = day.maxWind,
                followsPrevious = days.getOrNull(index - 1)?.date?.plusDays(1) == day.date,
            )
        }
    }
    val hourFormat = DateTimeFormatter.ofPattern("HH:mm")
    val hours = forecast.hourly.filter { it.time in now until now + 86_400L }
    return hours.mapIndexed { index, point ->
        val time = Instant.ofEpochSecond(point.time).atZone(zone)
        val previous = hours.getOrNull(index - 1)
        ChartReading(
            label = hourFormat.format(time),
            date = dateFormat.format(time),
            high = point.temperature,
            low = null,
            appearance = weatherAppearance(point),
            wind = point.wind,
            followsPrevious = previous?.time?.plus(3600) == point.time,
        )
    }
}

@Composable
private fun ForecastPlot(readings: List<ChartReading>, weekly: Boolean, scroll: ScrollState) {
    val colors = MaterialTheme.colorScheme
    val highColor = colors.primary
    val lowColor = colors.onSurfaceVariant
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val column = (if (weekly) 76.dp else 62.dp) * fontScale
    val highMark = 23.dp * fontScale
    val plotHeight = if (weekly) 51.dp else 43.dp
    val lowMark = if (weekly) 24.dp * fontScale else 8.dp
    val min = readings.minOf { it.low ?: it.high }
    val max = readings.maxOf { it.high }
    val middle = (min + max) / 2
    val range = (max - min).coerceAtLeast(4.0)
    fun fraction(value: Double) = (.5 - (value - middle) / range).toFloat()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        color = colors.surfaceContainerHigh.copy(alpha = .80f),
    ) {
        Column {
            if (weekly) {
                Text(
                    "Максимум и минимум за день",
                    Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                )
            }
            Column(Modifier.horizontalScroll(scroll).width(column * readings.size).padding(vertical = 8.dp)) {
                Box(Modifier.fillMaxWidth().height(highMark + plotHeight + lowMark)) {
                    Canvas(Modifier.matchParentSize()) {
                        val dx = column.toPx()
                        val top = highMark.toPx()
                        val dy = plotHeight.toPx()
                        fun drawSeries(values: List<Double>, color: androidx.compose.ui.graphics.Color) {
                            val line = Path()
                            values.forEachIndexed { index, value ->
                                val point = Offset((index + .5f) * dx, top + fraction(value) * dy)
                                if (readings[index].followsPrevious) line.lineTo(point.x, point.y)
                                else line.moveTo(point.x, point.y)
                                drawCircle(color, radius = 2.7.dp.toPx(), center = point)
                            }
                            drawPath(line, color, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
                        }
                        readings.indices.forEach { index ->
                            val x = (index + .5f) * dx
                            drawLine(colors.outlineVariant.copy(alpha = .35f), Offset(x, top),
                                Offset(x, top + dy), strokeWidth = 1.dp.toPx())
                        }
                        drawSeries(readings.map { it.high }, highColor)
                        if (weekly) drawSeries(readings.map { checkNotNull(it.low) }, lowColor)
                    }
                    Row {
                        readings.forEach { reading ->
                            Box(Modifier.width(column).height(highMark + plotHeight + lowMark)) {
                                Text(
                                    "${reading.high.roundToInt()}°",
                                    Modifier.align(Alignment.TopCenter).offset(y = plotHeight * fraction(reading.high)),
                                    color = highColor, style = MaterialTheme.typography.labelLarge,
                                )
                                reading.low?.let { low ->
                                    Text(
                                        "${low.roundToInt()}°",
                                        Modifier.align(Alignment.TopCenter)
                                            .offset(y = highMark + plotHeight * fraction(low) + 4.dp),
                                        color = lowColor, style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }
                Row {
                    readings.forEach { reading ->
                        Column(
                            Modifier.width(column), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            ForecastIcon(reading.appearance, Modifier.size(29.dp))
                            Text(
                                reading.wind?.let { "${if (weekly) "до " else ""}${it.roundToInt()} м/с" } ?: "—",
                                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Text(reading.label, style = MaterialTheme.typography.labelLarge)
                            Text(reading.date, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
