package ru.sabadyr.weatherwear.domain

import org.junit.Assert.*
import org.junit.Test

class ClothingAdvisorTest {
    private fun point(time: Long = 0, apparent: Double = 12.0, wind: Double = 1.0,
        precipitation: Double = 0.0, probability: Int = 0) = WeatherPoint(
        time, apparent, apparent, 60, wind, wind, precipitation, probability, 60, 3,
    )
    private val advisor = ClothingAdvisor()

    @Test fun `partial hour at departure is included and ending hour is excluded`() {
        val forecast = Forecast(point(900), listOf(point(0), point(3600), point(7200)), 900, "UTC")
        val selected = weatherForOuting(forecast, Outing(startsInMinutes = 60, durationMinutes = 15), 1800)
        assertEquals(listOf(3600L), selected.map { it.time })
    }

    @Test fun `future outing does not use current weather`() {
        val forecast = Forecast(point(900, apparent = -20.0), listOf(point(0), point(3600)), 900, "UTC")
        assertFalse(weatherForOuting(forecast, Outing(startsInMinutes = 60), 900).any { it.time == 900L })
    }

    @Test fun `current point at exact hour preserves hourly rain probability`() {
        val forecast = Forecast(point(3600), listOf(point(3600, probability = 80)), 3600, "UTC")
        val selected = weatherForOuting(forecast, Outing(durationMinutes = 15), 3600)
        assertEquals(80, selected.maxOf { it.rainProbability })
        assertTrue(advisor.recommend(selected, Outing()).garments.any {
            it.category == "Внешний слой" && it.description.contains("дождя")
        })
    }

    @Test fun `expired forecast produces no weather for a new outing`() {
        val forecast = Forecast(point(0), listOf(point(0), point(3600)), 0, "UTC")
        assertTrue(weatherForOuting(forecast, Outing(), 10000).isEmpty())
    }

    @Test fun `forecast must cover the last minutes of the outing`() {
        val forecast = Forecast(point(0), listOf(point(0)), 0, "UTC")
        assertTrue(weatherForOuting(forecast, Outing(durationMinutes = 60), 1800).isEmpty())
    }

    @Test fun `forecast must cover departure even if its final hour exists`() {
        val forecast = Forecast(point(0), listOf(point(3600), point(7200)), 0, "UTC")
        assertTrue(weatherForOuting(forecast, Outing(durationMinutes = 120), 1800).isEmpty())
    }

    @Test fun `gap inside a forecast blocks the recommendation`() {
        val forecast = Forecast(point(0), listOf(point(0), point(7200)), 0, "UTC")
        assertTrue(weatherForOuting(forecast, Outing(durationMinutes = 120), 1800).isEmpty())
    }

    @Test fun `unordered forecast points are sorted before selecting an outing`() {
        val forecast = Forecast(point(0), listOf(point(7200), point(0), point(3600)), 0, "UTC")
        val selected = weatherForOuting(forecast, Outing(startsInMinutes = 60, durationMinutes = 120), 0)
        assertEquals(listOf(3600L, 7200L), selected.map { it.time })
    }

    @Test fun `current reading replaces elapsed part of the first hour`() {
        val forecast = Forecast(point(1800, apparent = 12.0),
            listOf(point(0, apparent = -5.0), point(3600, apparent = 13.0)), 1800, "UTC")
        val selected = weatherForOuting(forecast, Outing(durationMinutes = 60), 1800)
        assertEquals(listOf(1800L, 3600L), selected.map { it.time })
        assertEquals(12.0, selected.minOf { it.apparent }, 0.01)
    }

    @Test fun `duplicate hours do not create duplicate recommendations`() {
        val forecast = Forecast(point(0), listOf(point(3600), point(3600)), 0, "UTC")
        val selected = weatherForOuting(forecast, Outing(startsInMinutes = 60), 0)
        assertEquals(1, selected.size)
    }

    @Test fun `wind and rain protection apply to insulated outer layer together`() {
        val result = advisor.recommend(listOf(point(apparent = -5.0, wind = 8.0, precipitation = 1.0)), Outing())
        val outer = result.garments.single { it.category == "Внешний слой" }.description
        assertTrue(outer.contains("Утеплённая") || outer.contains("Зимняя парка"))
        assertTrue(outer.contains("ветра"))
        assertTrue(outer.contains("дождя"))
    }

    @Test fun `rain probability can require protection before rainfall starts`() {
        val result = advisor.recommend(listOf(point(apparent = 24.0, probability = 70)), Outing())
        assertTrue(result.garments.any { it.category == "Внешний слой" && it.description.contains("дождя") })
    }

    @Test fun `active outing with stops includes spare warm layer`() {
        val result = advisor.recommend(listOf(point(apparent = 20.0)), Outing(activity = Activity.RUN, longStops = true))
        assertTrue(result.takeAlong.any { it.contains("остановок") })
    }

    @Test fun `stationary demand has no invented duration multiplier in steady state model`() {
        val short = advisor.recommend(listOf(point(apparent = 5.0)), Outing(activity = Activity.REST, durationMinutes = 15))
        val long = advisor.recommend(listOf(point(apparent = 5.0)), Outing(activity = Activity.REST, durationMinutes = 120))
        assertEquals(short.calculation!!.requiredClo, long.calculation!!.requiredClo)
        assertEquals(short.garments, long.garments)
    }

    @Test fun `cannot recommend without forecast`() {
        assertThrows(IllegalArgumentException::class.java) { advisor.recommend(emptyList(), Outing()) }
    }
}
