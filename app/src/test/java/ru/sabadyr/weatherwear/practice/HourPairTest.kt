package ru.sabadyr.weatherwear.practice

import org.junit.Assert.*
import org.junit.Test
import ru.sabadyr.weatherwear.domain.*

class HourPairTest {
    private fun p(t: Long) =
        WeatherPoint(t, 5.0, 4.0, 70, 2.0, 3.0, 0.0, 0, 50, 3)

    private fun hours(vararg times: Long) =
        hourlyWeatherIntervals(times.map(::p)).map { it.time }

    @Test fun B01_empty() {
        assertTrue(hours().isEmpty())
    }

    @Test fun B02_single() {
        assertTrue(hours(0).isEmpty())
    }

    @Test fun B03_shortStep() {
        assertTrue(hours(0, 3599).isEmpty())
    }

    @Test fun B04_longStep() {
        assertTrue(hours(0, 3601).isEmpty())
    }

    @Test fun B05_reverse() {
        assertTrue(hours(3600, 0).isEmpty())
    }

    @Test fun B06_equalTimes() {
        assertTrue(hours(0, 0).isEmpty())
    }

    @Test fun B07_twoHours() {
        assertEquals(listOf(0L, 3600L), hours(0, 3600, 7200))
    }

    @Test fun B08_afterGap() {
        assertEquals(listOf(7200L), hours(0, 7200, 10800))
    }

    @Test fun B09_rainShift() {
        val a = p(0).copy(isDay = true, solarRadiation = 20.0)
        val b = p(3600).copy(temperature = 9.0,
            precipitation = 2.0, rainProbability = 80)
        val expected = a.copy(precipitation = 2.0,
            rainProbability = 80)
        assertEquals(listOf(expected),
            hourlyWeatherIntervals(listOf(a, b)))
    }
}
