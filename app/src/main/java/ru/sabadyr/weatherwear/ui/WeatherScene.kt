package ru.sabadyr.weatherwear.ui

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import ru.sabadyr.weatherwear.R
import ru.sabadyr.weatherwear.domain.Forecast
import ru.sabadyr.weatherwear.domain.WeatherPoint

internal enum class SceneLight { DAY, TWILIGHT, NIGHT, UNKNOWN }

internal data class WeatherScene(val condition: SkyCondition, val light: SceneLight) {
    val image: Int? get() = when (condition) {
        SkyCondition.SNOW -> R.drawable.planetarium_snow
        SkyCondition.RAIN -> R.drawable.planetarium_rain
        SkyCondition.THUNDER -> R.drawable.planetarium_storm
        SkyCondition.CLOUDS, SkyCondition.FOG, SkyCondition.WIND -> R.drawable.planetarium_cloud
        SkyCondition.CLEAR -> when (light) {
            SceneLight.DAY -> R.drawable.planetarium_sun
            SceneLight.NIGHT -> R.drawable.planetarium_moon
            else -> null
        }
        SkyCondition.UNKNOWN -> null
    }
}

internal fun weatherScene(forecast: Forecast, points: List<WeatherPoint>, startsAt: Long): WeatherScene {
    val point = points.firstOrNull() ?: forecast.current
    val time = if (points.isEmpty()) point.time else startsAt
    val zone = ZoneId.of(forecast.timezone)
    val date = Instant.ofEpochSecond(time).atZone(zone).toLocalDate()
    val daylight = forecast.daylight.firstOrNull {
        Instant.ofEpochSecond(it.sunrise).atZone(zone).toLocalDate() == date
    }
    // A half-hour on either side is a visual transition, not a twilight forecast.
    val light = when {
        daylight == null -> when (point.isDay) {
            true -> SceneLight.DAY
            false -> SceneLight.NIGHT
            null -> SceneLight.UNKNOWN
        }
        abs(time - daylight.sunrise) <= 1800 || abs(time - daylight.sunset) <= 1800 -> SceneLight.TWILIGHT
        time in daylight.sunrise..daylight.sunset -> SceneLight.DAY
        else -> SceneLight.NIGHT
    }
    return WeatherScene(weatherAppearance(point).condition, light)
}

internal fun observedWeatherScene(forecast: Forecast): WeatherScene {
    val point = forecast.current
    val scene = weatherScene(forecast, emptyList(), point.time)
    val condition = when {
        point.code in 0..3 && point.humidity >= 94 && (point.visibilityMeters ?: Double.POSITIVE_INFINITY) < 1000 ->
            SkyCondition.FOG
        scene.condition in listOf(SkyCondition.CLEAR, SkyCondition.WIND) && point.cloudCover >= 75 -> SkyCondition.CLOUDS
        else -> scene.condition
    }
    return scene.copy(condition = condition)
}
