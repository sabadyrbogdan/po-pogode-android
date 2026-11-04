package ru.sabadyr.weatherwear.domain

import java.time.ZoneId
import kotlin.math.abs

data class City(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String = "Europe/Moscow",
    val region: String = "",
    val country: String = "",
) {
    val locationDetail get() = listOf(region, country).filter { it.isNotBlank() && it != name }.distinct().joinToString(", ")
    val displayName get() = if (locationDetail.isBlank()) name else "$name, $locationDetail"

    fun isValid(): Boolean = id.isNotBlank() && name.isNotBlank() &&
        latitude.isFinite() && latitude in -90.0..90.0 && longitude.isFinite() && longitude in -180.0..180.0 &&
        runCatching { ZoneId.of(timezone) }.isSuccess
}

val cities = listOf(
    City("taganrog", "Таганрог", 47.2362, 38.8969),
    City("rostov", "Ростов-на-Дону", 47.2357, 39.7015),
    City("moscow", "Москва", 55.7558, 37.6173),
    City("petersburg", "Санкт-Петербург", 59.9386, 30.3141),
)

/** Keep existing cache/preferences keys when a search finds one of the original cities.
 * Names alone are not identifiers: also require matching nearby coordinates.
 */
fun canonicalCity(city: City): City {
    val original = cities.firstOrNull { it.name.equals(city.name, ignoreCase = true) &&
        abs(it.latitude - city.latitude) < 0.02 && abs(it.longitude - city.longitude) < 0.02 }
    return if (original == null) city else city.copy(id = original.id)
}

enum class Activity(val label: String, val detail: String, val adjustable: Boolean = false) {
    REST("Сижу или стою", "Остановка, скамейка, отдых"),
    WALK("Спокойно гуляю", "Неспешная прогулка"),
    BRISK_WALK("Быстро иду", "На учёбу или на работу"),
    GARDEN("Работаю в огороде", "От ухода за растениями до перекопки", true),
    RUN("Бегаю", "Пробежка на улице", true),
    WORKOUT("Тренируюсь", "Упражнения на свежем воздухе", true),
    BIKE("Еду на велосипеде", "Поездка на улице", true),
}

enum class Intensity(val label: String) { LIGHT("Лёгкая"), MODERATE("Умеренная"), HIGH("Высокая") }

data class Outing(
    val activity: Activity = Activity.WALK,
    val intensity: Intensity = Intensity.MODERATE,
    val startsInHours: Int = 0,
    val durationMinutes: Int = 60,
    val longStops: Boolean = false,
)

data class WeatherPoint(
    val time: Long,
    val temperature: Double,
    val apparent: Double,
    val humidity: Int,
    val wind: Double,
    val gusts: Double,
    val precipitation: Double,
    val rainProbability: Int,
    val cloudCover: Int,
    val code: Int,
    val solarRadiation: Double? = null,
    val isDay: Boolean? = null,
)

data class Forecast(
    val current: WeatherPoint,
    val hourly: List<WeatherPoint>,
    val fetchedAt: Long,
    val timezone: String,
)

data class Garment(val category: String, val description: String)
data class CalculationDetails(
    val label: String,
    val details: List<String>,
    val ensembleId: String? = null,
    val requiredClo: Double? = null,
    val effectiveClo: Double? = null,
    val stopRequiredClo: Double? = null,
)

data class Recommendation(
    val garments: List<Garment>,
    val reasons: List<String>,
    val takeAlong: List<String>,
    val calculation: CalculationDetails? = null,
    val canSave: Boolean = true,
    val algorithmVersion: String = "rules-0.1",
)

/** Map API instants and backward-looking rain data to forward one-hour intervals.
 * A missing/end interval is unknown, never a fabricated dry hour.
 */
fun hourlyWeatherIntervals(instants: List<WeatherPoint>): List<WeatherPoint> = instants.zipWithNext()
    .filter { (start, end) -> end.time - start.time == 3600L }
    .map { (start, end) -> start.copy(precipitation = end.precipitation, rainProbability = end.rainProbability) }

/** Require hourly coverage of the entire outing, not just its final hour. */
fun weatherForOuting(forecast: Forecast, outing: Outing, now: Long): List<WeatherPoint> {
    require(outing.startsInHours >= 0 && outing.durationMinutes > 0)
    val start = now + outing.startsInHours * 3600L
    val end = start + outing.durationMinutes * 60L
    val points = forecast.hourly.filter { it.time < end && it.time + 3600 > start }
        .distinctBy { it.time }.sortedBy { it.time }
    var coveredUntil = start
    for (point in points) {
        if (point.time > coveredUntil) return emptyList()
        coveredUntil = maxOf(coveredUntil, point.time + 3600)
    }
    if (coveredUntil < end) return emptyList()

    val currentRelevant = outing.startsInHours == 0 &&
        forecast.current.time <= now && now - forecast.current.time < 3600
    val firstHour = points.firstOrNull() ?: return emptyList()
    val current = forecast.current.copy(
        rainProbability = firstHour.rainProbability,
        // Protection must consider both recent rain and the remaining hour's forecast.
        // This is a conservative rain signal, not a calculated rain intensity or moisture mass.
        precipitation = maxOf(forecast.current.precipitation, firstHour.precipitation),
        solarRadiation = forecast.current.solarRadiation ?: firstHour.solarRadiation,
        isDay = forecast.current.isDay ?: firstHour.isDay,
    )
    // A fresh current reading replaces the already elapsed part of this hour.
    val useCurrent = currentRelevant && current.time >= firstHour.time && current.time < firstHour.time + 3600
    return if (useCurrent) listOf(current) + points.drop(1) else points
}
