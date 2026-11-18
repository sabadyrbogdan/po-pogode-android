package ru.sabadyr.weatherwear.ui

import ru.sabadyr.weatherwear.domain.WeatherPoint

internal enum class SkyLight { DAY, NIGHT, UNKNOWN }

internal enum class SkyCondition(val label: String) {
    CLEAR("Ясно"),
    CLOUDS("Облачно"),
    FOG("Туман"),
    RAIN("Дождь"),
    SNOW("Снег"),
    WIND("Ветрено"),
    THUNDER("Гроза"),
    UNKNOWN("Условия не уточнены"),
}

internal data class WeatherAppearance(
    val light: SkyLight,
    val condition: SkyCondition,
)

internal fun weatherAppearance(point: WeatherPoint): WeatherAppearance {
    val light = when (point.isDay) {
        true -> SkyLight.DAY
        false -> SkyLight.NIGHT
        null -> SkyLight.UNKNOWN
    }

    // Порог выбирает рисунок. Числа скорости остаются в карточке, а не в этой эвристике.
    val windy = point.wind >= 8 || point.gusts >= 12
    val condition = when (point.code) {
        in 0..2 -> when {
            windy -> SkyCondition.WIND
            point.code <= 1 -> SkyCondition.CLEAR
            else -> SkyCondition.CLOUDS
        }
        3 -> SkyCondition.CLOUDS
        45, 48 -> SkyCondition.FOG
        in 51..67, in 80..82 -> SkyCondition.RAIN
        in 71..77, 85, 86 -> SkyCondition.SNOW
        in 95..99 -> SkyCondition.THUNDER
        else -> SkyCondition.UNKNOWN
    }
    return WeatherAppearance(light, condition)
}
