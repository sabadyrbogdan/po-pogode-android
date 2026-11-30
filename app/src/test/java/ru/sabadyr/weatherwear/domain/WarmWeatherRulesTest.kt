package ru.sabadyr.weatherwear.domain

import org.junit.Assert.*
import org.junit.Test

class WarmWeatherRulesTest {
    private val advisor = ClothingAdvisor()
    private fun weather(air: Double, apparent: Double = air, wind: Double = 1.0) =
        WeatherPoint(0, air, apparent, 60, wind, wind, 0.0, 0, 30, 2)
    private val winterWords = listOf("термобель", "зимн", "вареж", "утеплённ", "верхонк", "плотные брюки")
    private fun clothing(result: Recommendation) = result.garments.joinToString(" ") { it.description }.lowercase()

    @Test fun `hot windy outing does not require a wind shell or insulation just because of wind`() {
        val result = advisor.recommend(listOf(weather(30.0, wind = 8.0)), Outing())
        assertTrue(result.canSave)
        assertTrue(result.garments.none { it.category in listOf("Утепляющий слой", "Внешний слой", "Кисти") })
        assertFalse(winterWords.any { it in clothing(result) })
    }

    @Test fun `cool apparent temperature above ten air does not select winter underwear and gloves`() {
        val result = advisor.recommend(listOf(weather(11.0, 0.0, 7.0)), Outing())
        assertTrue(result.canSave)
        assertFalse(winterWords.any { it in clothing(result) })
        assertTrue(result.garments.any { it.category == "Внешний слой" })
        assertNull(result.calculation!!.requiredClo)
        assertTrue(result.calculation.sections.any { section -> section.formulas.any { it.startsWith("L =") } })
    }

    @Test fun `summer rain protects torso legs and shoes without winter insulation`() {
        val point = weather(29.0).copy(precipitation = 2.0, rainProbability = 90)
        val result = advisor.recommend(listOf(point), Outing(durationMinutes = 120))
        assertTrue(result.garments.any { it.category == "Внешний слой" && "дожд" in it.description.lowercase() })
        assertTrue(result.garments.any { it.category == "Низ" && "Дождевые брюки" in it.description })
        assertTrue(result.garments.any { it.category == "Обувь" && "намокания" in it.description })
        assertTrue(result.garments.none { it.category == "Утепляющий слой" })
        assertFalse(winterWords.any { it in clothing(result) })
    }

    @Test fun `higher activity reduces removable insulation in mild weather`() {
        val data = listOf(weather(16.0))
        val rest = advisor.recommend(data, Outing(activity = Activity.REST))
        val run = advisor.recommend(data, Outing(activity = Activity.RUN))
        assertTrue(rest.garments.any { it.category == "Утепляющий слой" })
        assertTrue(run.garments.none { it.category == "Утепляющий слой" })
    }

    @Test fun `stops add a spare mid layer without changing clothes worn while running`() {
        val data = listOf(weather(16.0))
        val outing = Outing(activity = Activity.RUN)
        val active = advisor.recommend(data, outing)
        val stops = advisor.recommend(data, outing.copy(longStops = true))
        assertEquals(active.garments, stops.garments)
        assertTrue(stops.takeAlong.any { "Для остановок" in it && "кофта" in it })
    }

    @Test fun `hot stops do not invent an extra warm outfit`() {
        val result = advisor.recommend(listOf(weather(30.0)), Outing(activity = Activity.RUN, longStops = true))
        assertFalse(result.takeAlong.any { "тёпл" in it.lowercase() || "флис" in it.lowercase() })
    }

    @Test fun `mild outing with a cool evening uses layers and long bottoms`() {
        val result = advisor.recommend(listOf(weather(28.0), weather(12.0).copy(time = 3600)), Outing())
        assertTrue(result.garments.any { it.category == "Утепляющий слой" })
        assertFalse(clothing(result).contains("шорты"))
        assertTrue(result.reasons.any { "снять" in it })
    }

    @Test fun `summer sun adds a hat without changing rule selection into numerical clo`() {
        val result = advisor.recommend(listOf(weather(28.0).copy(isDay = true, solarRadiation = 600.0)), Outing())
        assertTrue(result.garments.any { it.category == "Голова" && "солнца" in it.description })
        assertNull(result.calculation!!.requiredClo)
        assertTrue(result.explanation.any { reason -> reason.paragraphs.any { "Кепка или панама" in it } })
    }

    @Test fun `warm work explains the actual clothes and shows the rule based level`() {
        val result = advisor.recommend(listOf(weather(26.0)), Outing(Activity.OUTDOOR_WORK, Intensity.HIGH))
        assertTrue(result.garments.single { it.category == "Низ" }.itemIds.contains("work_pants"))
        assertFalse(result.reasons.any { "шорты" in it.lowercase() })
        val rules = result.calculation!!.sections.single { it.title == "Уровень утепления по правилам" }
        assertTrue(rules.formulas.any { "L = clamp" in it })
        assertTrue(rules.paragraphs.any { "0 из 3" in it })
    }

    @Test fun `scenario matrix covers every activity intensity wind and rain without incompatible summer clothes`() {
        var scenarios = 0
        for (air in listOf(10.1, 12.0, 16.0, 20.0, 25.0, 32.0)) {
            for (activity in Activity.entries) for (intensity in Intensity.entries) {
                for (rain in listOf(false, true)) {
                    val point = weather(air, air - 5, 6.0).copy(rainProbability = if (rain) 80 else 0)
                    val result = advisor.recommend(listOf(point), Outing(activity, intensity, longStops = true))
                    assertTrue("$air $activity $intensity rain=$rain", result.canSave)
                    assertFalse("$air $activity", winterWords.any { it in clothing(result) })
                    assertEquals(1, result.garments.count { it.category == "Базовый слой" })
                    assertEquals(1, result.garments.count { it.category == "Обувь" })
                    assertEquals(1, result.garments.count { it.category == "Носки" })
                    val outer = result.garments.firstOrNull { it.category == "Внешний слой" }?.description.orEmpty()
                    if (rain) assertTrue(outer.contains("дождя"))
                    assertFalse(outer.contains("Дождевая оболочка") &&
                        (outer.contains("Лёгкая ветровка") || outer.contains("Спортивная ветровка")))
                    scenarios++
                }
            }
        }
        assertEquals(252, scenarios)
    }
}
