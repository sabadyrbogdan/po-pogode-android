package ru.sabadyr.weatherwear.data

import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.sabadyr.weatherwear.domain.City
import ru.sabadyr.weatherwear.domain.DailyWeather
import ru.sabadyr.weatherwear.domain.DaylightWindow
import ru.sabadyr.weatherwear.domain.Forecast
import ru.sabadyr.weatherwear.domain.WeatherPoint
import ru.sabadyr.weatherwear.domain.hourlyWeatherIntervals

class WeatherRepository(private val dao: AppDao) {
    suspend fun cached(city: City): Forecast? = withContext(Dispatchers.IO) {
        dao.cachedWeather(city.id)?.let { decode(it.payload, it.fetchedAt) }
    }

    suspend fun refresh(city: City): Forecast = withContext(Dispatchers.IO) {
        val variables = "temperature_2m,relative_humidity_2m,apparent_temperature,precipitation," +
            "weather_code,cloud_cover,wind_speed_10m,wind_gusts_10m,is_day"
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${city.latitude}&longitude=${city.longitude}" +
            "&current=$variables&hourly=$variables,precipitation_probability,shortwave_radiation_instant" +
            "&minutely_15=visibility&forecast_minutely_15=4&past_minutely_15=1" +
            "&daily=sunrise,sunset,temperature_2m_min,temperature_2m_max,wind_speed_10m_max,weather_code" +
            "&forecast_days=7&timezone=auto&timeformat=unixtime&wind_speed_unit=ms"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 12000
        connection.setRequestProperty("Accept", "application/json")
        val payload = try {
            check(connection.responseCode == 200) { "Сервис погоды временно недоступен" }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val fetchedAt = System.currentTimeMillis() / 1000
        val forecast = decode(payload, fetchedAt)
        dao.cacheWeather(WeatherCache(city.id, payload, fetchedAt))
        forecast
    }

    private fun decode(payload: String, fetchedAt: Long): Forecast {
        val json = JSONObject(payload)
        val current = json.getJSONObject("current")
        val hourly = json.getJSONObject("hourly")
        val observedAt = current.getLong("time")
        val quarterHours = json.optJSONObject("minutely_15")
        val visibilityTimes = quarterHours?.optJSONArray("time")
        val observationIndex = visibilityTimes?.let { times ->
            (0 until times.length()).firstOrNull { times.optLong(it, -1) == observedAt }
        }
        val visibility = observationIndex?.let { quarterHours.optJSONArray("visibility")?.optDouble(it, Double.NaN) }
            ?.takeIf { it.isFinite() && it >= 0 }
        fun currentNumber(key: String) = current.getDouble(key).also { require(it.isFinite()) }
        fun hourlyNumber(key: String, index: Int) = hourly.getJSONArray(key).getDouble(index).also { require(it.isFinite()) }
        // Optional fields keep weather cached by older versions readable; unknown is not zero.
        fun solar(index: Int): Double? = hourly.optJSONArray("shortwave_radiation_instant")
            ?.optDouble(index, Double.NaN)?.takeIf { it.isFinite() && it >= 0 }
        fun daylight(value: Int): Boolean? = when (value) { 0 -> false; 1 -> true; else -> null }
        val now = WeatherPoint(
            time = observedAt,
            temperature = currentNumber("temperature_2m"),
            apparent = currentNumber("apparent_temperature"),
            humidity = currentNumber("relative_humidity_2m").toInt(),
            wind = currentNumber("wind_speed_10m"),
            gusts = currentNumber("wind_gusts_10m"),
            precipitation = currentNumber("precipitation"),
            rainProbability = 0, // Probability comes from the overlapping hourly forecast.
            cloudCover = currentNumber("cloud_cover").toInt(),
            code = currentNumber("weather_code").toInt(),
            isDay = daylight(current.optInt("is_day", -1)),
            visibilityMeters = visibility,
        )
        // Temperature/wind describe the indicated instant; precipitation/probability describe
        // the PRECEDING hour. Shift those two values to our [time, time + 1 h) intervals.
        // Drop the final instant because its following precipitation interval is unknown.
        val instants = (0 until hourly.getJSONArray("time").length()).map { i ->
            WeatherPoint(
                time = hourly.getJSONArray("time").getLong(i),
                temperature = hourlyNumber("temperature_2m", i),
                apparent = hourlyNumber("apparent_temperature", i),
                humidity = hourlyNumber("relative_humidity_2m", i).toInt(),
                wind = hourlyNumber("wind_speed_10m", i),
                gusts = hourlyNumber("wind_gusts_10m", i),
                precipitation = hourlyNumber("precipitation", i),
                rainProbability = hourlyNumber("precipitation_probability", i).toInt(),
                cloudCover = hourlyNumber("cloud_cover", i).toInt(),
                code = hourlyNumber("weather_code", i).toInt(),
                solarRadiation = solar(i),
                isDay = daylight(hourly.optJSONArray("is_day")?.optInt(i, -1) ?: -1),
            )
        }
        val points = hourlyWeatherIntervals(instants)
        require(points.isNotEmpty())
        val zone = ZoneId.of(json.getString("timezone"))
        val daily = json.optJSONObject("daily")
        val sunrises = daily?.optJSONArray("sunrise")
        val sunsets = daily?.optJSONArray("sunset")
        val daylight = buildList {
            if (sunrises != null && sunsets != null) {
                for (index in 0 until minOf(sunrises.length(), sunsets.length())) {
                    val rise = sunrises.optLong(index, 0)
                    val set = sunsets.optLong(index, 0)
                    if (rise > 0 && set > rise) add(DaylightWindow(rise, set))
                }
            }
        }
        // The API groups daily values by the fixed offset of the request, even across a DST change.
        val offsetSeconds = json.optInt("utc_offset_seconds", Int.MIN_VALUE)
        val dailyOffset = if (offsetSeconds in -64_800..64_800) ZoneOffset.ofTotalSeconds(offsetSeconds)
            else zone.rules.getOffset(Instant.ofEpochSecond(observedAt))
        val days = daily?.let { decodeDays(it, dailyOffset) }.orEmpty()
        return Forecast(now, points, fetchedAt, zone.id, daylight, days)
    }

    private fun decodeDays(daily: JSONObject, offset: ZoneOffset): List<DailyWeather> {
        val times = daily.optJSONArray("time") ?: return emptyList()
        val minimums = daily.optJSONArray("temperature_2m_min") ?: return emptyList()
        val maximums = daily.optJSONArray("temperature_2m_max") ?: return emptyList()
        val wind = daily.optJSONArray("wind_speed_10m_max")
        val codes = daily.optJSONArray("weather_code")
        return (0 until times.length()).mapNotNull { index ->
            val midnight = times.optLong(index, 0)
            val minimum = minimums.optDouble(index, Double.NaN)
            val maximum = maximums.optDouble(index, Double.NaN)
            if (midnight <= 0 || !minimum.isFinite() || !maximum.isFinite() || minimum > maximum) {
                return@mapNotNull null
            }
            DailyWeather(
                date = Instant.ofEpochSecond(midnight).atOffset(offset).toLocalDate(),
                minimum = minimum,
                maximum = maximum,
                maxWind = wind?.optDouble(index, Double.NaN)?.takeIf { it.isFinite() && it >= 0 },
                code = codes?.optInt(index, -1)?.takeIf { it >= 0 },
            )
        }
    }
}
