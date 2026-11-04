package ru.sabadyr.weatherwear.domain

import org.junit.Assert.*
import org.junit.Test

class ColdRecommendationTest {
    private val advisor = ClothingAdvisor()
    private fun weather(temperature: Double = 5.0, wind: Double = 1.0) = WeatherPoint(
        0, temperature, temperature - 2, 60, wind, wind, 0.0, 0, 50, 3,
    )

    @Test fun `cold calculation uses raw temperature and never subtracts apparent factors twice`() {
        val point = weather()
        val a = advisor.recommend(listOf(point), Outing())
        val b = advisor.recommend(listOf(point.copy(apparent = -20.0)), Outing())
        assertNotNull(a.calculation?.requiredClo)
        assertEquals(a.calculation?.requiredClo, b.calculation?.requiredClo)
        assertEquals(a.garments, b.garments)
    }

    @Test fun `brisk walking has lower heat need than rest in the same weather`() {
        val resting = advisor.recommend(listOf(weather()), Outing(activity = Activity.REST))
        val walking = advisor.recommend(listOf(weather()), Outing(activity = Activity.BRISK_WALK))
        assertTrue(resting.calculation!!.requiredClo!! > walking.calculation!!.requiredClo!!)
    }

    @Test fun `stops have a separate demand and extra clothes rather than warming active outfit`() {
        val outing = Outing(activity = Activity.BRISK_WALK)
        val active = advisor.recommend(listOf(weather()), outing)
        val withStops = advisor.recommend(listOf(weather()), outing.copy(longStops = true))
        assertEquals(active.garments, withStops.garments)
        assertTrue(withStops.calculation!!.stopRequiredClo!! > withStops.calculation.requiredClo!!)
        assertTrue(withStops.takeAlong.any { it.contains("остановок") })
    }

    @Test fun `rain requires protection without pretending to be a measured wet garment penalty`() {
        val dry = weather(temperature = 0.0)
        val a = advisor.recommend(listOf(dry), Outing())
        val b = advisor.recommend(listOf(dry.copy(rainProbability = 80)), Outing())
        assertEquals(a.calculation!!.requiredClo!!, b.calculation!!.requiredClo!!, 0.00001)
        assertTrue(b.garments.any { it.category == "Внешний слой" && it.description.contains("дождя") })
        assertTrue(b.garments.any { it.category == "Низ" && it.description.contains("Дождевые брюки") })
        assertTrue(b.garments.any { it.category == "Обувь" && it.description.contains("намокания") })
    }

    @Test fun `cloud percentage alone does not create a made up temperature correction`() {
        val point = weather()
        val clear = advisor.recommend(listOf(point.copy(cloudCover = 0)), Outing())
        val cloudy = advisor.recommend(listOf(point.copy(cloudCover = 100)), Outing())
        assertEquals(clear.garments, cloudy.garments)
        assertEquals(clear.calculation!!.requiredClo, cloudy.calculation!!.requiredClo)
    }

    @Test fun `solar forecast does not silently turn shade calculation into a sun model`() {
        val dark = advisor.recommend(listOf(weather().copy(isDay = false, solarRadiation = 0.0)), Outing())
        val sun = advisor.recommend(listOf(weather().copy(isDay = true, solarRadiation = 500.0)), Outing())
        assertEquals(dark.calculation!!.requiredClo, sun.calculation!!.requiredClo)
        assertTrue(sun.reasons.any { it.contains("солнечное излучение") })
    }

    @Test fun `uncovered extreme need cannot be saved as a finished ensemble`() {
        val result = advisor.recommend(listOf(weather(-40.0, 8.0)), Outing(activity = Activity.REST))
        assertFalse(result.canSave)
        assertTrue(result.reasons.any { it.contains("не покрывает") })
    }

    @Test fun `outside cold model is explicit and has no fabricated numerical result`() {
        val result = advisor.recommend(listOf(weather(-60.0)), Outing())
        assertFalse(result.canSave)
        assertNull(result.calculation!!.requiredClo)
        assertTrue(result.reasons.any { it.contains("выходят за область") })
    }

    @Test fun `invalid weather blocks clothes and saving`() {
        val result = advisor.recommend(listOf(weather().copy(wind = Double.NaN)), Outing())
        assertTrue(result.garments.isEmpty())
        assertFalse(result.canSave)
    }

    @Test fun `warm weather keeps an explicitly preliminary recommendation`() {
        val result = advisor.recommend(listOf(weather(24.0)), Outing())
        assertTrue(result.canSave)
        assertNull(result.calculation!!.requiredClo)
        assertEquals("Предварительный подбор", result.calculation.label)
    }

    @Test fun `catalog has unique functional types and compatible complete candidates`() {
        assertEquals(48, ClothingCatalog.items.size)
        assertEquals(48, ClothingCatalog.items.map { it.id }.toSet().size)
        for (activity in Activity.entries) {
            val candidates = ClothingCatalog.candidates(Outing(activity = activity),
                ProtectionNeeds(wind = true, rain = true, prolongedRain = true, sun = false), hot = false)
            // Distinct thermal estimates must not silently describe the same functional outfit.
            assertEquals(candidates.size, candidates.map { it.items.map { piece -> piece.id } }.toSet().size)
            candidates.forEach { ensemble ->
                assertEquals(ensemble.items.size, ensemble.items.map { it.id }.toSet().size)
                assertEquals(1, ensemble.items.count { it.category == "Базовый слой" })
                assertEquals(1, ensemble.items.count { it.category == "Обувь" })
                assertEquals(1, ensemble.items.count { it.category == "Носки" })
                assertTrue(ensemble.items.any { it.id == "rain_shell" })
                assertTrue(ensemble.items.any { it.id == "rain_pants" })
            }
        }
    }
}
