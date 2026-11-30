package ru.sabadyr.weatherwear.ui

internal enum class WeatherStyle(val label: String, val description: String) {
    MATTE("Матовое", "Привычный экран с объёмными иконками"),
    ILLUSTRATED("Мультяшное", "Рисованный город у моря"),
    ATMOSPHERIC("Планетарий", "Глубокий фон и свет по погоде"),
}
