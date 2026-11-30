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
        val bottoms = b.garments.single { it.category == "Низ" }.itemIds
        assertTrue(bottoms.any { it == "rain_pants" || it == "rain_winter_pants" })
        assertTrue(bottoms.size <= 2)
        assertTrue(b.garments.any { it.category == "Обувь" && it.description.contains("намокания") })
    }

    @Test fun `snow around freezing never recommends three layers and colder snow alone does not trigger rainwear`() {
        val snow = weather(temperature = 0.0, wind = 2.0)
            .copy(apparent = -3.0, humidity = 93, gusts = 5.0, code = 73, precipitation = 0.4, rainProbability = 93)
        val wet = advisor.recommend(listOf(snow), Outing())
        val wetBottoms = wet.garments.single { it.category == "Низ" }.itemIds
        assertTrue(wetBottoms.size <= 2)
        assertTrue(wetBottoms.any { it == "rain_pants" || it == "rain_winter_pants" })
        val dry = advisor.recommend(listOf(snow.copy(temperature = -7.0)), Outing())
        assertTrue(dry.garments.flatMap { it.itemIds }.none { it.startsWith("rain_") })
        assertTrue(dry.packing.flatMap { it.items }.none { it.id == "umbrella" })
    }

    @Test fun `cold stops pack one wearable extra layer and keep the moving outfit unchanged`() {
        val wetCold = weather(-2.0).copy(code = 61, precipitation = 2.0, rainProbability = 95)
        val outing = Outing(activity = Activity.BRISK_WALK)
        val walking = advisor.recommend(listOf(wetCold), outing)
        val stopping = advisor.recommend(listOf(wetCold), outing.copy(longStops = true))
        assertEquals(walking.garments, stopping.garments)
        val pack = stopping.packing.single { it.label == "Для остановок" }
        assertEquals(listOf("spare_jacket"), pack.items.map { it.id })
        assertTrue(stopping.calculation!!.stopRequiredClo!! >= stopping.calculation.requiredClo!!)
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
        assertTrue(sun.explanation.any { it.title == "Если выйдешь на солнце" })
    }

    @Test fun `uncovered extreme need cannot be saved as a finished ensemble`() {
        val result = advisor.recommend(listOf(weather(-40.0, 8.0)), Outing(activity = Activity.REST))
        assertFalse(result.canSave)
        assertTrue(result.explanation.any { it.title == "Может не хватить тепла" })
    }

    @Test fun `outside cold model is explicit and has no fabricated numerical result`() {
        val result = advisor.recommend(listOf(weather(-60.0)), Outing())
        assertFalse(result.canSave)
        assertNull(result.calculation!!.requiredClo)
        assertTrue(result.explanation.any { it.title == "Подбор приблизительный" })
        assertTrue(result.calculation.sections.any { section -> section.formulas.any { it.startsWith("k =") } })
    }

    @Test fun `invalid weather blocks clothes and saving`() {
        val result = advisor.recommend(listOf(weather().copy(wind = Double.NaN)), Outing())
        assertTrue(result.garments.isEmpty())
        assertFalse(result.canSave)
    }

    @Test fun `running explanation names the selected layer and math uses the selected load`() {
        val result = advisor.recommend(listOf(weather(-3.0, 4.0)), Outing(Activity.RUN, Intensity.HIGH))
        val base = result.garments.single { it.category == "Базовый слой" }
        assertTrue(result.explanation.any { it.paragraphs.any { paragraph -> base.description in paragraph } })
        assertTrue(result.explanation.all { it.formulas.isEmpty() })
        val calculation = result.calculation!!.sections
        assertEquals(listOf("M = 400 Вт/м²"), calculation.first().formulas)
        assertTrue(calculation.any { it.formulas.any { formula -> "− R − C = 0" in formula } })
    }

    @Test fun `a windy minus four point six can need more insulation at rest than during a run`() {
        val windy = listOf(weather(-4.6, 7.0))
        val resting = advisor.recommend(windy, Outing(Activity.REST))
        val running = advisor.recommend(windy, Outing(Activity.RUN, Intensity.HIGH))
        assertFalse(resting.canSave)
        assertTrue(resting.explanation.any { it.title == "Может не хватить тепла" })
        assertEquals(listOf("Парка защищает от ветра и помогает сохранить тепло."),
            resting.explanation.single { it.title == "Защита от ветра" }.paragraphs)
        assertTrue(running.canSave)
        assertFalse(running.explanation.any { it.title == "Может не хватить тепла" })
    }

    @Test fun `warm weather uses layer rules rather than an insulation result in clo`() {
        val result = advisor.recommend(listOf(weather(24.0)), Outing())
        assertTrue(result.canSave)
        assertNull(result.calculation!!.requiredClo)
        assertTrue(result.calculation.sections.any { it.title == "Уровень утепления по правилам" })
    }

    @Test fun `catalog has unique functional types and compatible complete candidates`() {
        assertEquals(ClothingCatalog.items.size, ClothingCatalog.items.map { it.id }.toSet().size)
        for (activity in Activity.entries) {
            val candidates = ClothingCatalog.candidates(Outing(activity = activity),
                ProtectionNeeds(wind = true, rain = true, prolongedRain = true, sun = false), freezing = false)
            // Distinct thermal estimates must not silently describe the same functional outfit.
            assertEquals(candidates.size, candidates.map { it.items.map { piece -> piece.id } }.toSet().size)
            candidates.forEach { ensemble ->
                assertEquals(ensemble.items.size, ensemble.items.map { it.id }.toSet().size)
                assertEquals(1, ensemble.items.count { it.category == "Базовый слой" })
                assertEquals(1, ensemble.items.count { it.category == "Обувь" })
                assertEquals(1, ensemble.items.count { it.category == "Носки" })
                val outer = ensemble.items.single { it.category == "Внешний слой" }
                assertTrue(outer.name.contains("от дождя"))
                val bottoms = ensemble.items.filter { it.category == "Низ" }
                assertTrue(bottoms.any { it.id in listOf("rain_pants", "rain_winter_pants", "training_rain_pants", "cycling_rain_pants") })
                assertTrue(bottoms.size <= 2)
            }
        }
    }
}
