package ru.sabadyr.weatherwear.domain

import java.time.LocalDate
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
    REST("Стою или сижу", "Ожидание или отдых"),
    WALK("Гуляю медленно", "Неспешная прогулка"),
    BRISK_WALK("Иду быстро", "В дороге или когда спешу"),
    OUTDOOR_WORK("Работаю на улице", "Продолжительная работа в ровном темпе", true),
    RUN("Бег", "Пробежка на улице", true),
    WORKOUT("Упражнения на месте", "Разминка или тренировка на площадке", true),
    BIKE("Велосипед", "Поездка на улице", true),
    ;

    val isTraining get() = this == RUN || this == WORKOUT || this == BIKE
}

enum class Intensity(val label: String) { LIGHT("Лёгкая"), MODERATE("Умеренная"), HIGH("Высокая") }

data class Outing(
    val activity: Activity = Activity.WALK,
    val intensity: Intensity = Intensity.MODERATE,
    val startsInMinutes: Int = 0,
    val durationMinutes: Int = 60,
    val longStops: Boolean = false,
) {
    fun startsAt(now: Long): Long = now + startsInMinutes * 60L
    val suggestBreak get() = durationMinutes > 4 * 60

    companion object {
        val startRange = 0..(24 * 60)
        val durationRange = 5..(12 * 60)
    }
}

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
    val visibilityMeters: Double? = null,
)

data class Forecast(
    val current: WeatherPoint,
    val hourly: List<WeatherPoint>,
    val fetchedAt: Long,
    val timezone: String,
    val daylight: List<DaylightWindow> = emptyList(),
    val daily: List<DailyWeather> = emptyList(),
)

data class DaylightWindow(val sunrise: Long, val sunset: Long)

data class DailyWeather(
    val date: LocalDate,
    val minimum: Double,
    val maximum: Double,
    val maxWind: Double?,
    val code: Int?,
)

data class Garment(
    val category: String,
    val description: String,
    val itemIds: List<String> = emptyList(),
    val alternatives: Map<String, List<String>> = emptyMap(),
)

data class PackingAdvice(val label: String, val items: List<ClothingItem>) {
    val description get() = "$label: ${items.joinToString(", ") { it.name.replaceFirstChar { char -> char.lowercaseChar() } }}"
}

data class ExplanationSection(
    val title: String,
    val paragraphs: List<String>,
    val formulas: List<String> = emptyList(),
)

data class CalculationDetails(
    val sections: List<ExplanationSection>,
    val ensembleId: String? = null,
    val requiredClo: Double? = null,
    val effectiveClo: Double? = null,
    val stopRequiredClo: Double? = null,
)

data class Recommendation(
    val garments: List<Garment>,
    val explanation: List<ExplanationSection>,
    val packing: List<PackingAdvice>,
    val calculation: CalculationDetails? = null,
    val canSave: Boolean = true,
    val breakAdvice: String? = null,
) {
    val reasons get() = explanation.flatMap { it.paragraphs }
    val takeAlong get() = packing.map { it.description }
}

/** Map API instants and backward-looking rain data to forward one-hour intervals.
 * A missing/end interval is unknown, never a fabricated dry hour.
 */
fun hourlyWeatherIntervals(instants: List<WeatherPoint>): List<WeatherPoint> = instants.zipWithNext()
    .filter { (start, end) -> end.time - start.time == 3600L }
    .map { (start, end) -> start.copy(precipitation = end.precipitation, rainProbability = end.rainProbability) }

/** Require hourly coverage of the entire outing, not just its final hour. */
fun weatherForOuting(forecast: Forecast, outing: Outing, now: Long): List<WeatherPoint> {
    require(outing.startsInMinutes >= 0 && outing.durationMinutes > 0)
    val start = outing.startsAt(now)
    val end = start + outing.durationMinutes * 60L
    val points = forecast.hourly.filter { it.time < end && it.time + 3600 > start }
        .distinctBy { it.time }.sortedBy { it.time }
    var coveredUntil = start
    for (point in points) {
        if (point.time > coveredUntil) return emptyList()
        coveredUntil = maxOf(coveredUntil, point.time + 3600)
    }
    if (coveredUntil < end) return emptyList()

    val currentRelevant = outing.startsInMinutes == 0 &&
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
