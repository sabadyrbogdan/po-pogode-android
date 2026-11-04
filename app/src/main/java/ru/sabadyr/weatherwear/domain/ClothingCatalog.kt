package ru.sabadyr.weatherwear.domain

data class ClothingItem(val id: String, val category: String, val name: String)

data class ProtectionNeeds(val wind: Boolean, val rain: Boolean, val prolongedRain: Boolean, val sun: Boolean)

data class ClothingOutfit(val id: String, val items: List<ClothingItem>) {
    fun garments(): List<Garment> = items.groupBy { it.category }.map { (category, pieces) ->
        Garment(category, pieces.joinToString("; ") { it.name })
    }
}

/** Whole-ensemble estimates, not a sum of invented garment clo values. */
data class ClothingEnsemble(
    val id: String,
    val items: List<ClothingItem>,
    val staticCloEstimate: Double,
    val airPermeabilityEstimate: Double,
    val moisturePermeabilityEstimate: Double,
    val insulationBasis: String,
) {
    fun asOutfit() = ClothingOutfit(id, items)
    fun garments(): List<Garment> = asOutfit().garments()
}

object ClothingCatalog {
    // Labels specify required properties; these are functional types, not tested products.
    val items = listOf(
        ClothingItem("casual_tee", "Базовый слой", "Повседневная лёгкая футболка"),
        ClothingItem("sport_tee", "Базовый слой", "Спортивная футболка с отводом влаги"),
        ClothingItem("shirt", "Базовый слой", "Лёгкая рубашка с длинным рукавом"),
        ClothingItem("sport_long", "Базовый слой", "Спортивный лонгслив"),
        ClothingItem("thermal_top_light", "Базовый слой", "Лёгкое термобельё с длинным рукавом"),
        ClothingItem("thermal_top_warm", "Базовый слой", "Тёплое термобельё с длинным рукавом"),
        ClothingItem("thin_mid", "Утепляющий слой", "Тонкая кофта, которую можно снять"),
        ClothingItem("fleece_light", "Утепляющий слой", "Лёгкая флисовая кофта"),
        ClothingItem("fleece_warm", "Утепляющий слой", "Плотная флисовая кофта"),
        ClothingItem("wool_mid", "Утепляющий слой", "Шерстяной свитер"),
        ClothingItem("vest", "Утепляющий слой", "Утеплённый жилет"),
        ClothingItem("insulated_mid", "Утепляющий слой", "Лёгкая утеплённая куртка под внешний слой"),
        ClothingItem("wind_shell", "Внешний слой", "Лёгкая ветровка с защитой от продувания"),
        ClothingItem("sport_wind", "Внешний слой", "Спортивная ветровка с вентиляцией и защитой от продувания"),
        ClothingItem("softshell", "Внешний слой", "Софтшелл с защитой от продувания; не замена дождевой оболочке"),
        ClothingItem("rain_shell", "Внешний слой", "Дождевая оболочка с защитой от продувания и дождя, проклеенными швами и капюшоном; по размеру поверх остальных слоёв"),
        ClothingItem("poncho", "Внешний слой", "Дождевик-пончо с защитой от дождя"),
        ClothingItem("demi", "Внешний слой", "Демисезонная куртка с защитой от продувания"),
        ClothingItem("insulated_outer", "Внешний слой", "Утеплённая куртка с защитой от продувания"),
        ClothingItem("parka", "Внешний слой", "Зимняя парка с хорошим утеплением и защитой от продувания"),
        ClothingItem("light_pants", "Низ", "Лёгкие повседневные брюки"),
        ClothingItem("sport_shorts", "Низ", "Спортивные шорты"),
        ClothingItem("casual_shorts", "Низ", "Повседневные шорты"),
        ClothingItem("tights", "Низ", "Спортивные тайтсы"),
        ClothingItem("thermal_legs_light", "Низ", "Тонкое термобельё для ног"),
        ClothingItem("thermal_legs_warm", "Низ", "Тёплое термобельё для ног"),
        ClothingItem("dense_pants", "Низ", "Плотные брюки"),
        ClothingItem("softshell_pants", "Низ", "Брюки софтшелл с защитой от продувания"),
        ClothingItem("rain_pants", "Низ", "Дождевые брюки поверх основного слоя"),
        ClothingItem("winter_pants", "Низ", "Утеплённые зимние брюки"),
        ClothingItem("socks_light", "Носки", "Лёгкие повседневные носки"),
        ClothingItem("socks_sport", "Носки", "Спортивные носки с отводом влаги"),
        ClothingItem("socks_warm", "Носки", "Тёплые носки; обувь не должна сдавливать стопу"),
        ClothingItem("shoes_light", "Обувь", "Лёгкая закрытая обувь для выбранного занятия"),
        ClothingItem("running_shoes", "Обувь", "Беговые кроссовки"),
        ClothingItem("shoes_rain", "Обувь", "Закрытая обувь с защитой от намокания и подходящим для занятия протектором"),
        ClothingItem("shoes_warm", "Обувь", "Утеплённая закрытая обувь"),
        ClothingItem("shoes_warm_rain", "Обувь", "Утеплённая обувь с защитой от намокания"),
        ClothingItem("sun_hat", "Голова", "Кепка или панама от солнца"),
        ClothingItem("headband", "Голова", "Лёгкая спортивная повязка на уши"),
        ClothingItem("hat_light", "Голова", "Тонкая шапка"),
        ClothingItem("hat_warm", "Голова", "Тёплая шапка"),
        ClothingItem("neck", "Шея", "Бафф или защита шеи"),
        ClothingItem("gloves_light", "Кисти", "Лёгкие перчатки"),
        ClothingItem("gloves_warm", "Кисти", "Утеплённые перчатки"),
        ClothingItem("mittens", "Кисти", "Тёплые варежки"),
        ClothingItem("wind_mitts", "Кисти", "Ветрозащитные верхонки поверх перчаток"),
        ClothingItem("rain_mitts", "Кисти", "Дождевые верхонки поверх перчаток"),
    )
    private val byId = items.associateBy { it.id }

    /** Baselines anchored in ClimApp table 3 (0.5–2.5 clo); 3.1 clo is a heavy
     * winter reference (https://pmc.ncbi.nlm.nih.gov/articles/PMC9467527/).
     * Our compositions/substitutions are estimates, NOT the measured reference ensembles.
     */
    private val levels = listOf(0.35, 0.5, 0.8, 1.0, 1.5, 2.0, 2.5, 3.1)
    const val ESTIMATE_NOTE = "Свойства типовых комплектов оценочные: конкретные вещи и их сочетания не измерялись."

    /** Mild-weather rules choose actual removable layers; no invented insulation values. */
    fun warmOutfit(outing: Outing, protection: ProtectionNeeds, plan: WarmClothingPlan): ClothingOutfit {
        val sport = outing.activity in listOf(Activity.BRISK_WALK, Activity.RUN, Activity.BIKE, Activity.WORKOUT)
        val ids = mutableListOf<String>()
        ids += if (plan.warmth == 0) { if (sport) "sport_tee" else "casual_tee" }
            else if (sport) "sport_long" else "shirt"
        if (plan.warmth == 2) ids += "thin_mid"
        if (plan.warmth == 3) ids += if (sport) "fleece_light" else "fleece_warm"
        when {
            protection.rain -> ids += if (!sport && !protection.wind && plan.warmth == 0) "poncho" else "rain_shell"
            plan.warmth == 3 || protection.wind && plan.wearWindLayer -> ids += if (sport) "sport_wind" else "wind_shell"
        }
        ids += if (plan.shorts) { if (sport) "sport_shorts" else "casual_shorts" }
            else if (sport && plan.warmth >= 2) "tights" else "light_pants"
        if (protection.prolongedRain) ids += "rain_pants"
        ids += if (sport) "socks_sport" else "socks_light"
        ids += when { protection.rain -> "shoes_rain"; outing.activity == Activity.RUN -> "running_shoes"; else -> "shoes_light" }
        if (protection.sun) ids += "sun_hat" else if (plan.headband) ids += "headband"
        if (plan.lightHands) ids += "gloves_light"
        return ClothingOutfit("warm-${plan.warmth}-${protection.rain}-${protection.wind}-${plan.shorts}",
            ids.distinct().map { byId.getValue(it) })
    }

    fun candidates(outing: Outing, protection: ProtectionNeeds, hot: Boolean): List<ClothingEnsemble> =
        levels.mapIndexed { level, clo ->
            val sport = outing.activity in listOf(Activity.BRISK_WALK, Activity.RUN, Activity.BIKE, Activity.WORKOUT)
            val ids = mutableListOf<String>()
            ids += when {
                level >= 5 -> "thermal_top_warm"
                level >= 4 -> "thermal_top_light"
                level >= 1 -> if (sport) "sport_long" else "shirt"
                else -> if (sport) "sport_tee" else "casual_tee"
            }
            when (level) {
                2 -> ids += "thin_mid"
                3 -> ids += if (sport) "fleece_light" else "wool_mid"
                4, 6 -> ids += "fleece_warm"
                5 -> ids += listOf("fleece_warm", "vest")
                7 -> ids += listOf("fleece_warm", "insulated_mid")
            }
            when (level) {
                3 -> ids += if (sport) "sport_wind" else "demi"
                4 -> ids += if (sport) "softshell" else "demi"
                5 -> ids += "insulated_outer"
                6, 7 -> ids += "parka"
            }
            if (protection.rain) {
                // A shell protects the existing insulation; no invented additive shell clo.
                ids += if (!sport && !protection.wind && level < 2) "poncho" else "rain_shell"
            } else if (protection.wind && level < 3) ids += if (sport) "sport_wind" else "wind_shell"

            if (level >= 5) ids += "thermal_legs_warm" else if (level == 4) ids += "thermal_legs_light"
            ids += when {
                level >= 5 -> "winter_pants"
                level >= 3 && protection.wind -> "softshell_pants"
                level >= 2 -> if (sport && level == 2) "tights" else "dense_pants"
                level == 0 && hot -> if (sport) "sport_shorts" else "casual_shorts"
                else -> "light_pants"
            }
            if (protection.prolongedRain) ids += "rain_pants"
            ids += if (level >= 5) "socks_warm" else if (sport) "socks_sport" else "socks_light"
            ids += when {
                level >= 5 -> if (protection.rain) "shoes_warm_rain" else "shoes_warm"
                protection.rain -> "shoes_rain"
                outing.activity == Activity.RUN -> "running_shoes"
                else -> "shoes_light"
            }
            when {
                level >= 5 -> ids += "hat_warm"
                level >= 4 -> ids += "hat_light"
                sport && level >= 3 -> ids += "headband"
                protection.sun -> ids += "sun_hat"
            }
            if (level >= 4) ids += "neck"
            if (level >= 3) {
                ids += when { level >= 6 -> "mittens"; level >= 4 -> "gloves_warm"; else -> "gloves_light" }
                if (level >= 4 && protection.rain) ids += "rain_mitts"
                else if (level in 3..5 && protection.wind) ids += "wind_mitts"
            }
            ClothingEnsemble(
                id = "${if (sport) "sport" else "daily"}-$level-${protection.rain}-${protection.wind}",
                items = ids.distinct().map { byId.getValue(it) },
                staticCloEstimate = clo,
                airPermeabilityEstimate = when {
                    ids.any { it in listOf("rain_shell", "wind_shell", "sport_wind") } || level >= 5 -> 5.0
                    level >= 3 -> 10.0
                    // Poncho openings are not treated as a sealed windproof shell.
                    else -> 100.0
                },
                moisturePermeabilityEstimate = if (level <= 1) 0.45 else 0.38,
                insulationBasis = if (level == 7) "Ориентир: тяжёлый зимний комплект 3,1 clo; состав адаптирован."
                    else "Ориентир: категории одежды ClimApp; состав адаптирован.",
            )
        }
}
