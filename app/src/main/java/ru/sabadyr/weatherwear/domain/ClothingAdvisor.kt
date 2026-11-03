package ru.sabadyr.weatherwear.domain

/** Prototype rules, not a validated thermal balance or physiological model. */
class ClothingAdvisor {
    fun recommend(weather: List<WeatherPoint>, outing: Outing): Recommendation {
        require(weather.isNotEmpty()) { "Нет прогноза на выбранное время" }
        val coldest = weather.minOf { it.apparent }
        val windy = weather.any { it.wind >= 6 || it.gusts >= 10 }
        val rain = weather.any { it.precipitation >= 0.1 || it.rainProbability >= 50 }
        val reasons = mutableListOf<String>()
        val take = mutableListOf<String>()
        val garments = mutableListOf<Garment>()

        // Apparent temperature already includes wind and humidity: do not subtract them again.
        var warmth = when {
            coldest < -10 -> 5
            coldest < 0 -> 4
            coldest < 10 -> 3
            coldest < 17 -> 2
            coldest < 23 -> 1
            else -> 0
        }
        reasons += "Комплект ориентирован на самый прохладный час выбранного выхода."
        val active = when (outing.activity) {
            Activity.REST, Activity.WALK -> false
            Activity.BRISK_WALK -> true
            else -> outing.intensity != Intensity.LIGHT
        }
        if (active) {
            warmth = (warmth - 1).coerceAtLeast(0)
            reasons += "Для движения выбран более лёгкий вариант утепления. Это предварительное правило."
        }
        if (outing.activity == Activity.REST && outing.durationMinutes >= 60) {
            warmth = (warmth + 1).coerceAtMost(5)
            reasons += "Для длительного пребывания без движения добавлен запас утепления."
        }
        garments += Garment("Базовый слой", when (warmth) {
            0, 1 -> "Лёгкая футболка"
            2, 3 -> "Лонгслив"
            else -> "Термобельё с длинным рукавом"
        })
        if (warmth >= 2) garments += Garment("Утепляющий слой", when (warmth) {
            2 -> "Лёгкая кофта, которую можно снять"
            3 -> "Флисовая кофта или свитер"
            else -> "Тёплый флисовый слой"
        })
        val outer = when {
            warmth >= 5 -> "Зимняя куртка с хорошим утеплением"
            warmth >= 4 -> "Утеплённая куртка"
            warmth >= 3 -> "Демисезонная куртка"
            windy || rain -> "Лёгкий защитный внешний слой"
            else -> null
        }
        if (outer != null) {
            val protection = listOfNotNull(
                if (windy) "защита от продувания" else null,
                if (rain) "защита от дождя и мокрого снега" else null,
            ).joinToString(", ")
            garments += Garment("Внешний слой", outer + if (protection.isNotBlank()) "; $protection" else "")
        }
        garments += Garment("Низ", when {
            warmth >= 4 -> "Тёплые брюки с термобельём"
            warmth >= 2 -> "Брюки"
            else -> "Лёгкие брюки или шорты по комфорту"
        })
        garments += Garment("Обувь", when {
            warmth >= 4 && rain -> "Утеплённая обувь с защитой от намокания"
            warmth >= 4 -> "Утеплённая закрытая обувь"
            rain -> "Закрытая обувь с защитой от намокания"
            else -> "Удобная обувь для выбранного занятия"
        })
        if (coldest < 5) garments += Garment("Аксессуары", "Шапка; при необходимости перчатки и защита шеи")
        if (windy) reasons += "Ветер учтён в ощущаемой температуре; внешний слой должен сохранять утепление от продувания."
        if (rain) {
            reasons += "Осадки требуют защиты слоёв и обуви от намокания."
            if (!windy && outing.activity !in listOf(Activity.RUN, Activity.BIKE, Activity.WORKOUT, Activity.GARDEN)) {
                take += "Зонт или дождевик"
            }
        }
        if ((active && coldest < 17) || (outing.longStops && outing.activity != Activity.REST)) {
            take += "Дополнительный сухой тёплый слой для остановок и после нагрузки"
        }
        if (outing.activity.adjustable && outing.intensity == Intensity.HIGH) {
            take += "Сухой базовый слой на смену после интенсивной нагрузки"
        }
        if (active) reasons += "Выбирай слои, которые можно снять или расстегнуть при нагрузке."
        if (coldest < -15 || weather.any { it.temperature >= 32 || it.gusts >= 20 }) {
            reasons += "Условия выходят за обычный повседневный сценарий: этот прототип не оценивает безопасность выхода."
        }
        return Recommendation(garments, reasons, take)
    }
}
