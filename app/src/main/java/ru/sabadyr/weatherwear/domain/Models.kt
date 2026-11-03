package ru.sabadyr.weatherwear.domain

data class City(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String = "Europe/Moscow",
)

val cities = listOf(
    City("taganrog", "Таганрог", 47.2362, 38.8969),
    City("rostov", "Ростов-на-Дону", 47.2357, 39.7015),
    City("moscow", "Москва", 55.7558, 37.6173),
    City("petersburg", "Санкт-Петербург", 59.9386, 30.3141),
)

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
)

data class Forecast(
    val current: WeatherPoint,
    val hourly: List<WeatherPoint>,
    val fetchedAt: Long,
    val timezone: String,
)

data class Garment(val category: String, val description: String)
data class Recommendation(val garments: List<Garment>, val reasons: List<String>, val takeAlong: List<String>)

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
    )
    // A fresh current reading replaces the already elapsed part of this hour.
    val useCurrent = currentRelevant && current.time >= firstHour.time && current.time < firstHour.time + 3600
    return if (useCurrent) listOf(current) + points.drop(1) else points
}
