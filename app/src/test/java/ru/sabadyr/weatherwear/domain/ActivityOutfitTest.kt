package ru.sabadyr.weatherwear.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityOutfitTest {
    private val advisor = ClothingAdvisor()
    private val trainingBottom = setOf("sport_shorts", "tights", "training_joggers", "winter_tights", "winter_joggers",
        "wind_tights", "wind_joggers", "training_rain_pants")
    private val cyclingBottom = setOf("cycling_shorts", "cycling_tights", "winter_cycling_tights", "cycling_rain_pants")
    private val shoes = mapOf(
        Activity.RUN to setOf("running_shoes", "wet_running_shoes", "winter_running_shoes"),
        Activity.WORKOUT to setOf("training_shoes", "wet_training_shoes", "winter_training_shoes"),
        Activity.BIKE to setOf("cycling_shoes", "winter_cycling_shoes"),
    )

    @Test fun `the reported freezing run suggests thermal top and a choice of two sports bottoms`() {
        val weather = point(-3.0, 4.0, 80, 0).copy(apparent = -8.0)
        val result = advisor.recommend(listOf(weather), Outing(Activity.RUN, Intensity.HIGH))
        val base = result.garments.single { it.category == "Базовый слой" }
        assertEquals(listOf("thermal_top_light"), base.itemIds)
        val bottom = result.garments.single { it.category == "Низ" }
        assertEquals(listOf("wind_tights"), bottom.itemIds)
        assertEquals(listOf("wind_joggers"), bottom.alternatives.getValue("wind_tights"))
        assertTrue(bottom.description.contains(" или "))
        assertEquals(listOf("running_shoes"), result.garments.single { it.category == "Обувь" }.itemIds)
        assertNotNull(result.calculation?.requiredClo)
    }

    @Test fun `every cold template and warm rule combination uses items suitable for its activity`() {
        var tested = 0
        for (activity in Activity.entries) for (wind in listOf(false, true)) {
            for ((rain, prolonged) in listOf(false to false, true to false, true to true)) {
                for (sun in listOf(false, true)) for (snow in listOf(false, true)) {
                    val weather = ProtectionNeeds(wind, rain, prolonged, sun, snow)
                    val outing = Outing(activity)
                    for (freezing in listOf(false, true)) {
                        val candidates = ClothingCatalog.candidates(outing, weather, freezing)
                        assertEquals(candidates.size, candidates.map { candidate -> candidate.items.map { it.id } }.toSet().size)
                        for (outfit in candidates) {
                            validate(outfit.garments(), activity, freezing, outfit.id)
                            tested++
                        }
                    }
                    for (warmth in 0..3) for (shorts in if (warmth == 0) listOf(false, true) else listOf(false)) {
                        for (windLayer in listOf(false, true)) for (hands in listOf(false, true)) {
                            for (headband in listOf(false, true)) {
                                val plan = WarmClothingPlan(warmth, shorts, windLayer, hands, headband)
                                val outfit = ClothingCatalog.warmOutfit(outing, weather, plan)
                                validate(outfit.garments(), activity, false, outfit.id)
                                tested++
                            }
                        }
                    }
                }
            }
        }
        assertEquals(9_192, tested)
    }

    @Test fun `weather matrix preserves activity constraints across both models and all intensities`() {
        var tested = 0
        for (activity in Activity.entries) {
            val intensities = if (activity.adjustable) Intensity.entries else listOf(Intensity.MODERATE)
            for (intensity in intensities) for (temp in listOf(-52.0, -25.0, -14.0, -8.0, -3.0, 0.0, 5.0, 9.9, 10.0, 10.1, 12.0, 15.0, 23.0, 28.0, 36.0)) {
                for (wind in listOf(0.0, 3.9, 4.0, 8.0, 19.0)) for (humidity in listOf(40, 85)) {
                    for (condition in 0..4) for (duration in listOf(30, 60, 240, 241)) for (stops in listOf(false, true)) {
                        val scenario = "$activity $intensity $temp $wind $humidity $condition $duration $stops"
                        val weather = point(temp, wind, humidity, condition)
                        val outing = Outing(activity, intensity, durationMinutes = duration, longStops = stops)
                        val result = advisor.recommend(listOf(weather), outing)
                        validate(result.garments, activity, temp <= 0, scenario)
                        assertTrue(scenario, result.explanation.isNotEmpty() && result.explanation.all {
                            it.formulas.isEmpty() && it.paragraphs.isNotEmpty() && it.paragraphs.none(String::isBlank)
                        })
                        if (result.explanation.any { it.title == "Защита от ветра" })
                            assertTrue(scenario, result.garments.any { it.category == "Внешний слой" })
                        assertEquals(scenario, duration > 240, result.breakAdvice != null)
                        tested++
                    }
                }
            }
        }
        assertEquals(90_000, tested)
    }

    @Test fun `minute based outings cover the intended forecast intervals and retain the break boundary`() {
        val current = point(15.0, 1.0, 70, 0).copy(time = 900)
        val forecast = Forecast(current, (0..7).map { hour -> current.copy(time = hour * 3600L) }, 900, "UTC")
        val outing = Outing(startsInMinutes = 45, durationMinutes = 95)
        assertEquals(3600L, outing.startsAt(900L))
        assertEquals(listOf(3600L, 7200L), weatherForOuting(forecast, outing, 900L).map { it.time })
        assertEquals(900L, weatherForOuting(forecast, Outing(durationMinutes = 10), 900L).single().time)
        assertNull(breakAdviceFor(Outing(durationMinutes = 240), listOf(current)))
        assertNotNull(breakAdviceFor(Outing(durationMinutes = 241), emptyList()))
        assertTrue(breakAdviceFor(Outing(durationMinutes = 241), listOf(current.copy(temperature = -3.0)))!!.contains("согреться"))
    }

    @Test fun `wet snow within a mixed temperature outing keeps a coherent running outfit`() {
        val weather = listOf(point(11.5, 2.0, 80, 0), point(0.0, 7.0, 95, 3).copy(time = 3600L))
        val result = advisor.recommend(weather, Outing(Activity.RUN, Intensity.MODERATE, durationMinutes = 110))
        validate(result.garments, Activity.RUN, true, "wet snow transition")
        assertEquals(listOf("winter_running_shoes"), result.garments.single { it.category == "Обувь" }.itemIds)
        assertTrue(result.garments.single { it.category == "Низ" }.itemIds.contains("training_rain_pants"))
    }

    private fun validate(garments: List<Garment>, activity: Activity, freezing: Boolean, context: String) {
        val ids = garments.flatMap { it.itemIds }
        assertEquals(context, ids.toSet().size, ids.size)
        val bottom = garments.single { it.category == "Низ" }
        assertTrue(context, bottom.itemIds.size in 1..2)
        assertTrue(context, garments.count { it.category == "Базовый слой" } == 1)
        assertTrue(context, garments.count { it.category == "Внешний слой" } <= 1)
        assertTrue(context, garments.count { it.category == "Обувь" } == 1)
        for (garment in garments) for ((primary, alternatives) in garment.alternatives) {
            assertTrue(context, primary in garment.itemIds)
            assertFalse(context, alternatives.any { it in garment.itemIds })
            assertTrue(context, alternatives.all { ClothingCatalog.item(it).category == garment.category })
        }
        if (activity.isTraining) {
            val allowedBottom = if (activity == Activity.BIKE) cyclingBottom else trainingBottom
            assertTrue(context, (bottom.itemIds + bottom.alternatives.values.flatten()).all { it in allowedBottom })
            assertTrue(context, garments.single { it.category == "Обувь" }.itemIds.single() in shoes.getValue(activity))
            assertFalse(context, ids.any { it in setOf("parka", "rain_parka", "poncho", "demi", "rain_demi") })
            if (freezing) assertTrue(context, ids.any { it.startsWith("thermal_top_") })
        }
    }

    private fun point(temp: Double, wind: Double, humidity: Int, condition: Int): WeatherPoint = WeatherPoint(
        time = 0, temperature = temp, apparent = temp - 4, humidity = humidity, wind = wind, gusts = wind + 3,
        precipitation = when (condition) { 2 -> 2.0; 3 -> 0.4; else -> 0.0 },
        rainProbability = when (condition) { 1 -> 70; 2, 3 -> 90; else -> 0 },
        cloudCover = if (condition == 4) 0 else 90,
        code = when (condition) { 2 -> 63; 3 -> 73; 4 -> 0; else -> 3 },
        solarRadiation = if (condition == 4) 550.0 else null,
        isDay = condition == 4,
    )
}
