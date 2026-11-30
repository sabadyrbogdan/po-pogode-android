package ru.sabadyr.weatherwear.ui

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.sabadyr.weatherwear.R
import ru.sabadyr.weatherwear.domain.DaylightWindow
import ru.sabadyr.weatherwear.domain.Forecast
import ru.sabadyr.weatherwear.domain.WeatherPoint

class WeatherSceneTest {
    private fun onFriday(time: String): Long = Instant.parse("2026-11-27T${time}:00+03:00").epochSecond

    private val snow = WeatherPoint(onFriday("16:15"), 0.0, -3.0, 93, 2.0, 5.0, 0.3, 93, 100, 73, isDay = true)
    private val forecast = Forecast(snow, listOf(snow), snow.time, "Europe/Moscow",
        listOf(DaylightWindow(onFriday("07:45"), onFriday("16:39"))))

    @Test fun `snow eight minutes before sunset uses the snowy scene in twilight`() {
        val scene = weatherScene(forecast, listOf(snow), onFriday("16:31"))
        assertEquals(SceneLight.TWILIGHT, scene.light)
        assertEquals(R.drawable.planetarium_snow, scene.image)
    }

    @Test fun `light follows the selected time even when the hourly reading is still daylight`() {
        val rain = snow.copy(code = 63)
        assertEquals(SceneLight.DAY, weatherScene(forecast, listOf(rain), onFriday("12:00")).light)
        val night = weatherScene(forecast, listOf(rain), onFriday("18:00"))
        assertEquals(SceneLight.NIGHT, night.light)
        assertEquals(R.drawable.planetarium_rain, night.image)
    }

    @Test fun `saved forecast without coverage shows the light of the dated snapshot`() {
        val scene = weatherScene(forecast, emptyList(), onFriday("20:00"))
        assertEquals(SceneLight.TWILIGHT, scene.light)
    }

    @Test fun `old cache uses the available daylight flag and never invents a sun for missing data`() {
        val old = forecast.copy(daylight = emptyList())
        val night = snow.copy(code = 0, isDay = false)
        assertEquals(R.drawable.planetarium_moon, weatherScene(old, listOf(night), snow.time).image)
        val unknown = weatherScene(old, listOf(night.copy(isDay = null)), snow.time)
        assertEquals(SceneLight.UNKNOWN, unknown.light)
        assertNull(unknown.image)
    }

    @Test fun `clear scenes use the sun or moon and neither object at sunset`() {
        val clear = snow.copy(code = 0)
        assertEquals(R.drawable.planetarium_sun, weatherScene(forecast, listOf(clear), onFriday("14:00")).image)
        assertNull(weatherScene(forecast, listOf(clear), onFriday("16:31")).image)
        assertEquals(R.drawable.planetarium_moon, weatherScene(forecast, listOf(clear), onFriday("18:00")).image)
    }
}
