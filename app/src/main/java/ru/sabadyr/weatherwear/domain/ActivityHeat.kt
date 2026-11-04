package ru.sabadyr.weatherwear.domain

/** Approximate activity categories in W/m², not individual measurements or PA MET × 58.2.
 * ISO 8996 categories / ClimApp (2021), table 2; mappings are product assumptions.
 * See docs/research/IMPLEMENTED_MODEL.md for exact choices and limitations.
 */
data class ActivityHeat(val wattsPerSquareMeter: Double, val description: String, val cyclingSpeed: Double = 0.0)

fun activityHeat(outing: Outing): ActivityHeat {
    val tier = outing.intensity.ordinal
    return when (outing.activity) {
        Activity.REST -> ActivityHeat(70.0, "Пребывание без движения: условно 70 Вт/м².")
        Activity.WALK -> ActivityHeat(115.0, "Неспешная ходьба: условно около 3 км/ч, 115 Вт/м².")
        Activity.BRISK_WALK -> ActivityHeat(175.0, "Быстрая ходьба: условно около 5 км/ч, 175 Вт/м².")
        Activity.GARDEN -> ActivityHeat(listOf(100.0, 165.0, 230.0)[tier],
            "Работа в огороде: расчётная категория нагрузки, а не измерение энергозатрат.")
        Activity.RUN -> ActivityHeat(listOf(230.0, 300.0, 400.0)[tier],
            "Бег: приблизительная категория нагрузки; реальная потребность зависит от темпа.")
        Activity.WORKOUT -> ActivityHeat(listOf(115.0, 200.0, 300.0)[tier],
            "Тренировка: приблизительная категория нагрузки, отдельные упражнения могут отличаться.")
        Activity.BIKE -> ActivityHeat(listOf(150.0, 230.0, 300.0)[tier],
            "Велосипед: приблизительная нагрузка; для встречного потока принят запас по скорости.",
            listOf(3.0, 5.0, 7.0)[tier])
    }
}
