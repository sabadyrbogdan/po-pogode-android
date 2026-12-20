package ru.sabadyr.weatherwear.ui

internal enum class WeatherStyle(val label: String, val description: String) {
    MATTE("Матовое", "Привычный экран с объёмными иконками"),
    ILLUSTRATED("Мультяшное", "Рисованный город у моря"),
    ATMOSPHERIC("Планетарий", "Объёмные изображения, свет и осадки по текущей погоде"),
}

private val retiredStyles = setOf(
    "ATLAS", "OBSERVATORY", "HORIZON", "BAROGRAPH", "ORIGAMI",
    "RELIEF", "SPECTRUM", "FIELD_NOTES", "CINEMA", "CURRENT",
)

internal fun restoreWeatherStyle(stored: String?, legacyAtmosphere: Boolean): WeatherStyle =
    WeatherStyle.entries.firstOrNull { it.name == stored }
        ?: if (stored == null || stored in retiredStyles || legacyAtmosphere) WeatherStyle.ATMOSPHERIC else WeatherStyle.MATTE
