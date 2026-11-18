package ru.sabadyr.weatherwear.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.sabadyr.weatherwear.domain.WeatherPoint

class WeatherAppearanceTest {
    @Test fun `same rain uses warm or cool light according to the forecast point`() {
        assertEquals(WeatherAppearance(SkyLight.DAY, SkyCondition.RAIN), weatherAppearance(point(61, true)))
        assertEquals(WeatherAppearance(SkyLight.NIGHT, SkyCondition.RAIN), weatherAppearance(point(61, false)))
    }

    @Test fun `missing daylight flag has an explicit unknown state`() {
        assertEquals(WeatherAppearance(SkyLight.UNKNOWN, SkyCondition.CLEAR), weatherAppearance(point(0, null)))
    }

    @Test fun `wind takes over the clear scene only at the visual threshold`() {
        assertEquals(SkyCondition.CLEAR, weatherAppearance(point(0, true, wind = 7.9, gusts = 11.9)).condition)
        assertEquals(SkyCondition.WIND, weatherAppearance(point(0, true, wind = 8.0)).condition)
        assertEquals(SkyCondition.WIND, weatherAppearance(point(0, false, gusts = 12.0)).condition)
    }

    @Test fun `snow showers and thunderstorms keep their condition in high wind`() {
        assertEquals(SkyCondition.SNOW, weatherAppearance(point(86, false, wind = 12.0)).condition)
        assertEquals(SkyCondition.THUNDER, weatherAppearance(point(95, true, wind = 12.0)).condition)
        assertEquals(SkyCondition.FOG, weatherAppearance(point(48, false)).condition)
        assertEquals(SkyCondition.CLOUDS, weatherAppearance(point(3, false)).condition)
    }

    private fun point(code: Int, isDay: Boolean?, wind: Double = 1.0, gusts: Double = 2.0) =
        WeatherPoint(
            time = 0, temperature = 5.0, apparent = 3.0, humidity = 80,
            wind = wind, gusts = gusts, precipitation = 0.0, rainProbability = 10,
            cloudCover = 25, code = code, isDay = isDay,
        )
}
