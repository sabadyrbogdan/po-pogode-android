package ru.sabadyr.weatherwear.domain

/** Approximate activity categories in W/m², not individual measurements or PA MET × 58.2.
 * ISO 8996 categories / ClimApp (2021), table 2; mappings are product assumptions.
 * See docs/research/IMPLEMENTED_MODEL.md for exact choices and limitations.
 */
data class ActivityHeat(val wattsPerSquareMeter: Double, val cyclingSpeed: Double = 0.0)

fun activityHeat(outing: Outing): ActivityHeat {
    val tier = outing.intensity.ordinal
    return when (outing.activity) {
        Activity.REST -> ActivityHeat(70.0)
        Activity.WALK -> ActivityHeat(115.0)
        Activity.BRISK_WALK -> ActivityHeat(175.0)
        Activity.OUTDOOR_WORK -> ActivityHeat(listOf(100.0, 165.0, 230.0)[tier])
        Activity.RUN -> ActivityHeat(listOf(230.0, 300.0, 400.0)[tier])
        Activity.WORKOUT -> ActivityHeat(listOf(115.0, 200.0, 300.0)[tier])
        Activity.BIKE -> ActivityHeat(listOf(150.0, 230.0, 300.0)[tier], cyclingSpeed = listOf(3.0, 5.0, 7.0)[tier])
    }
}
