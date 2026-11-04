package ru.sabadyr.weatherwear.domain

import org.junit.Assert.*
import org.junit.Test

class WeatherIntervalsTest {
    private fun point(time: Long, rain: Double = 0.0, probability: Int = 0) =
        WeatherPoint(time, 5.0, 4.0, 70, 2.0, 3.0, rain, probability, 50, 3)

    @Test fun `rain at 13 belongs to interval starting at 12 without shifting temperature or sunlight`() {
        val at12 = point(0).copy(temperature = 8.0, solarRadiation = 200.0, isDay = true)
        val at13 = point(3600, rain = 2.0, probability = 80).copy(temperature = 6.0)
        val interval = hourlyWeatherIntervals(listOf(at12, at13)).single()
        assertEquals(0L, interval.time)
        assertEquals(8.0, interval.temperature, 0.0)
        assertEquals(200.0, interval.solarRadiation!!, 0.0)
        assertEquals(2.0, interval.precipitation, 0.0)
        assertEquals(80, interval.rainProbability)
    }

    @Test fun `a last instant and a missing end interval are not invented coverage`() {
        assertTrue(hourlyWeatherIntervals(listOf(point(0))).isEmpty())
        assertTrue(hourlyWeatherIntervals(listOf(point(0), point(7200))).isEmpty())
    }

    @Test fun `fresh current dry weather does not erase the coming hour rain signal`() {
        val current = point(1800)
        val hourly = listOf(point(0, rain = 2.0, probability = 40), point(3600))
        val selected = weatherForOuting(Forecast(current, hourly, 1800, "UTC"), Outing(durationMinutes = 15), 1800)
        assertEquals(1800L, selected.single().time)
        assertEquals(2.0, selected.single().precipitation, 0.0)
        assertTrue(ClothingAdvisor().recommend(selected, Outing()).garments.any {
            it.category == "Внешний слой" && it.description.contains("дождя")
        })
    }

    @Test fun `current rain is preserved even when the rest of hour is dry`() {
        val selected = weatherForOuting(Forecast(point(1800, rain = 0.3), listOf(point(0)), 1800, "UTC"),
            Outing(durationMinutes = 15), 1800)
        assertEquals(0.3, selected.single().precipitation, 0.0)
    }

    @Test fun `old cached shape without optional solar values remains usable`() {
        val selected = weatherForOuting(Forecast(point(1800), listOf(point(0)), 1800, "UTC"),
            Outing(durationMinutes = 15), 1800)
        assertNull(selected.single().solarRadiation)
        assertNull(selected.single().isDay)
        assertNotNull(ClothingAdvisor().recommend(selected, Outing()).calculation?.requiredClo)
    }
}
