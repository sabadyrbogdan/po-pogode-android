package ru.sabadyr.weatherwear.domain

/** Product rules, not a physiological model. Air temperature sets the main range;
 * the API's apparent index adjusts it by at most one level. No extra wind/RH degrees.
 * Levels describe removable layers, never measured clo.
 */
data class WarmClothingPlan(
    val warmth: Int,
    val shorts: Boolean,
    val wearWindLayer: Boolean,
    val lightHands: Boolean,
    val headband: Boolean,
)

object WarmWeatherRules {
    fun plan(weather: List<WeatherPoint>, outing: Outing): WarmClothingPlan {
        val air = weather.minOf { it.temperature }
        val apparent = weather.minOf { it.apparent }
        val heat = activityHeat(outing).wattsPerSquareMeter
        var warmth = when { air >= 24 -> 0; air >= 19 -> 1; air >= 15 -> 2; else -> 3 }
        if (apparent < air - 4 && apparent < 15) warmth++
        if (apparent >= 24 && air >= 18) warmth--
        warmth -= when { heat >= 230 -> 2; heat >= 175 -> 1; else -> 0 }
        warmth = warmth.coerceIn(0, 3)
        val coldFlow = air < 13 && apparent < 7 &&
            (weather.any { it.wind >= 4 || it.gusts >= 8 } || outing.activity == Activity.BIKE)
        return WarmClothingPlan(
            warmth = warmth,
            shorts = warmth == 0 && (air >= 25 || air >= 22 && heat >= 175),
            wearWindLayer = air < 20 || warmth >= 2,
            lightHands = coldFlow && heat < 230,
            headband = coldFlow && outing.activity in listOf(Activity.BRISK_WALK, Activity.RUN, Activity.BIKE, Activity.WORKOUT),
        )
    }
}
