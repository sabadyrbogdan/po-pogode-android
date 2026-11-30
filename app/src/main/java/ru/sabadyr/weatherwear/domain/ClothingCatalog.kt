package ru.sabadyr.weatherwear.domain

data class ClothingItem(val id: String, val category: String, val name: String)

data class ProtectionNeeds(
    val wind: Boolean,
    val rain: Boolean,
    val prolongedRain: Boolean,
    val sun: Boolean,
    val snow: Boolean = false,
)

data class ClothingOutfit(val id: String, val items: List<ClothingItem>) {
    fun garments(): List<Garment> = items.groupBy { it.category }.map { (category, pieces) ->
        val alternatives = pieces.mapNotNull { piece ->
            ClothingCatalog.alternatives(piece.id).takeIf { it.isNotEmpty() }?.let { piece.id to it }
        }.toMap()
        val description = pieces.joinToString("; ") { piece ->
            val choices = listOf(piece.id) + alternatives[piece.id].orEmpty()
            choices.joinToString(" или ") { ClothingCatalog.item(it).name }
        }
        Garment(category, description, pieces.map { it.id }, alternatives)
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
        ClothingItem("training_insulated_shell", "Внешний слой", "Утеплённая спортивная куртка с защитой от ветра"),
        ClothingItem("training_wet_shell", "Внешний слой", "Утеплённая спортивная куртка с защитой от дождя и ветра"),
        ClothingItem("softshell", "Внешний слой", "Ветрозащитная куртка софтшелл"),
        ClothingItem("rain_shell", "Внешний слой", "Дождевая оболочка с капюшоном для защиты от дождя и ветра"),
        ClothingItem("poncho", "Внешний слой", "Дождевик-пончо с защитой от дождя"),
        ClothingItem("demi", "Внешний слой", "Демисезонная куртка с защитой от продувания"),
        ClothingItem("insulated_outer", "Внешний слой", "Утеплённая куртка с защитой от продувания"),
        ClothingItem("parka", "Внешний слой", "Зимняя парка с хорошим утеплением и защитой от продувания"),
        ClothingItem("rain_demi", "Внешний слой", "Демисезонная куртка с капюшоном и защитой от дождя и ветра"),
        ClothingItem("rain_insulated_outer", "Внешний слой", "Утеплённая куртка с капюшоном и защитой от дождя и ветра"),
        ClothingItem("rain_parka", "Внешний слой", "Зимняя парка с капюшоном и защитой от дождя и ветра"),
        ClothingItem("light_pants", "Низ", "Лёгкие повседневные брюки"),
        ClothingItem("sport_shorts", "Низ", "Спортивные шорты"),
        ClothingItem("casual_shorts", "Низ", "Повседневные шорты"),
        ClothingItem("tights", "Низ", "Спортивные тайтсы"),
        ClothingItem("training_joggers", "Низ", "Лёгкие спортивные брюки из ткани, отводящей влагу"),
        ClothingItem("winter_tights", "Низ", "Утеплённые спортивные тайтсы"),
        ClothingItem("winter_joggers", "Низ", "Утеплённые спортивные брюки для тренировок"),
        ClothingItem("wind_tights", "Низ", "Утеплённые спортивные тайтсы с ветрозащитой спереди"),
        ClothingItem("wind_joggers", "Низ", "Утеплённые спортивные брюки с ветрозащитой спереди"),
        ClothingItem("cycling_tights", "Низ", "Облегающие велотайтсы"),
        ClothingItem("cycling_shorts", "Низ", "Облегающие велошорты"),
        ClothingItem("winter_cycling_tights", "Низ", "Утеплённые велотайтсы с ветрозащитой спереди"),
        ClothingItem("training_rain_pants", "Низ", "Лёгкие влагозащитные спортивные брюки для верхнего слоя"),
        ClothingItem("cycling_rain_pants", "Низ", "Влагозащитные велобрюки с узкими манжетами для верхнего слоя"),
        ClothingItem("work_pants", "Низ", "Рабочие брюки с усилением на коленях, в которых удобно двигаться"),
        ClothingItem("thermal_legs_light", "Низ", "Тонкое термобельё для ног"),
        ClothingItem("thermal_legs_warm", "Низ", "Тёплое термобельё для ног"),
        ClothingItem("dense_pants", "Низ", "Плотные брюки"),
        ClothingItem("softshell_pants", "Низ", "Брюки софтшелл с защитой от продувания"),
        ClothingItem("rain_pants", "Низ", "Дождевые брюки"),
        ClothingItem("winter_pants", "Низ", "Утеплённые зимние брюки"),
        ClothingItem("rain_winter_pants", "Низ", "Утеплённые зимние брюки с защитой от намокания"),
        ClothingItem("socks_light", "Носки", "Лёгкие повседневные носки"),
        ClothingItem("socks_sport", "Носки", "Спортивные носки с отводом влаги"),
        ClothingItem("socks_winter_sport", "Носки", "Тёплые спортивные носки с отводом влаги"),
        ClothingItem("socks_warm", "Носки", "Тёплые носки"),
        ClothingItem("shoes_light", "Обувь", "Лёгкая закрытая обувь для выбранного занятия"),
        ClothingItem("running_shoes", "Обувь", "Беговые кроссовки"),
        ClothingItem("wet_running_shoes", "Обувь", "Беговые кроссовки с цепкой подошвой и защитой от намокания"),
        ClothingItem("winter_running_shoes", "Обувь", "Зимние беговые кроссовки с цепкой подошвой и защитой от намокания"),
        ClothingItem("training_shoes", "Обувь", "Кроссовки для тренировок с устойчивой подошвой"),
        ClothingItem("wet_training_shoes", "Обувь", "Тренировочные кроссовки с цепкой подошвой и защитой от намокания"),
        ClothingItem("winter_training_shoes", "Обувь", "Утеплённые тренировочные кроссовки с цепкой подошвой и защитой от намокания"),
        ClothingItem("cycling_shoes", "Обувь", "Велообувь с подошвой, подходящей для педалей"),
        ClothingItem("winter_cycling_shoes", "Обувь", "Велообувь с защитой от ветра и намокания"),
        ClothingItem("shoes_rain", "Обувь", "Закрытая обувь с защитой от намокания и цепкой подошвой"),
        ClothingItem("shoes_warm", "Обувь", "Утеплённая закрытая обувь"),
        ClothingItem("shoes_warm_rain", "Обувь", "Утеплённая обувь с защитой от намокания"),
        ClothingItem("sun_hat", "Голова", "Кепка или панама от солнца"),
        ClothingItem("headband", "Голова", "Лёгкая спортивная повязка на уши"),
        ClothingItem("hat_light", "Голова", "Тонкая шапка"),
        ClothingItem("hat_warm", "Голова", "Тёплая шапка"),
        ClothingItem("neck", "Шея", "Шарф-труба"),
        ClothingItem("gloves_light", "Кисти", "Лёгкие перчатки"),
        ClothingItem("gloves_warm", "Кисти", "Утеплённые ветрозащитные перчатки"),
        ClothingItem("mittens", "Кисти", "Тёплые ветрозащитные варежки"),
        ClothingItem("rain_gloves", "Кисти", "Утеплённые перчатки с защитой от намокания"),
        ClothingItem("rain_mittens", "Кисти", "Тёплые варежки с защитой от намокания"),
        ClothingItem("spare_jacket", "Утепляющий слой", "Запасная утеплённая куртка, которую можно надеть поверх слоёв"),
        ClothingItem("umbrella", "Аксессуары", "Зонт"),
    )
    private val byId = items.associateBy { it.id }
    internal fun item(id: String): ClothingItem = byId.getValue(id)
    internal fun alternatives(id: String): List<String> = when (id) {
        "tights" -> listOf("training_joggers")
        "winter_tights" -> listOf("winter_joggers")
        "wind_tights" -> listOf("wind_joggers")
        else -> emptyList()
    }

    /** Baselines anchored in ClimApp table 3 (0.5–2.5 clo); 3.1 clo is a heavy
     * winter reference (https://pmc.ncbi.nlm.nih.gov/articles/PMC9467527/).
     * Our compositions/substitutions are estimates, NOT the measured reference ensembles.
     */
    private val levels = listOf(0.35, 0.5, 0.8, 1.0, 1.5, 2.0, 2.5, 3.1)
    const val ESTIMATE_NOTE = "Свойства типовых комплектов оценочные: конкретные вещи и их сочетания не измерялись."

    /** Mild-weather rules choose actual removable layers; no invented insulation values. */
    fun warmOutfit(outing: Outing, protection: ProtectionNeeds, plan: WarmClothingPlan): ClothingOutfit {
        val training = outing.activity.isTraining
        val sport = training || outing.activity == Activity.BRISK_WALK
        val ids = mutableListOf<String>()
        ids += if (plan.warmth == 0) { if (sport) "sport_tee" else "casual_tee" }
            else if (sport) "sport_long" else "shirt"
        if (plan.warmth == 2) ids += "thin_mid"
        if (plan.warmth == 3) ids += if (sport) "fleece_light" else "fleece_warm"
        when {
            protection.rain -> ids += if (!sport && !protection.wind && plan.warmth == 0) "poncho" else "rain_shell"
            plan.warmth == 3 || protection.wind && plan.wearWindLayer -> ids += if (sport) "sport_wind" else "wind_shell"
        }
        ids += when {
            outing.activity == Activity.BIKE -> if (plan.shorts) "cycling_shorts" else "cycling_tights"
            outing.activity == Activity.OUTDOOR_WORK -> "work_pants"
            plan.shorts -> if (sport) "sport_shorts" else "casual_shorts"
            training || sport && plan.warmth >= 2 -> "tights"
            else -> "light_pants"
        }
        if (protection.prolongedRain) ids += if (training) trainingRainPants(outing.activity) else "rain_pants"
        ids += if (sport) "socks_sport" else "socks_light"
        ids += if (training) trainingShoes(outing.activity, protection, insulated = false)
            else if (protection.rain) "shoes_rain" else "shoes_light"
        if (protection.sun) ids += "sun_hat" else if (plan.headband) ids += "headband"
        if (plan.lightHands) ids += "gloves_light"
        return ClothingOutfit("warm-${outing.activity.name.lowercase()}-${plan.warmth}-${protection.rain}-${protection.wind}-${plan.shorts}",
            ids.distinct().map { byId.getValue(it) })
    }

    fun candidates(outing: Outing, protection: ProtectionNeeds, freezing: Boolean): List<ClothingEnsemble> {
        if (outing.activity.isTraining) return trainingCandidates(outing.activity, protection, freezing)
        return levels.mapIndexed { level, clo ->
            val sport = outing.activity == Activity.BRISK_WALK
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
            val outer = if (protection.rain) {
                // At higher levels the protective jacket must also supply the intended insulation.
                when {
                    level >= 6 -> "rain_parka"
                    level == 5 -> "rain_insulated_outer"
                    level >= 3 && !sport -> "rain_demi"
                    level < 2 && !sport && !protection.wind -> "poncho"
                    else -> "rain_shell"
                }
            } else when {
                level >= 6 -> "parka"
                level == 5 -> "insulated_outer"
                level == 4 && sport -> "softshell"
                level == 3 && sport -> "sport_wind"
                level >= 3 -> "demi"
                protection.wind -> if (sport) "sport_wind" else "wind_shell"
                else -> null
            }
            outer?.let(ids::add)

            if (level >= 5) ids += "thermal_legs_warm" else if (level == 4) ids += "thermal_legs_light"
            ids += when {
                protection.prolongedRain && level >= 5 -> "rain_winter_pants"
                protection.prolongedRain && level == 4 -> "rain_pants"
                level >= 5 -> "winter_pants"
                level >= 3 && protection.wind -> "softshell_pants"
                outing.activity == Activity.OUTDOOR_WORK -> "work_pants"
                level >= 2 -> if (sport && level == 2) "tights" else "dense_pants"
                else -> "light_pants"
            }
            if (protection.prolongedRain && level < 4) ids += "rain_pants"
            ids += if (level >= 5) "socks_warm" else if (sport) "socks_sport" else "socks_light"
            ids += when {
                level >= 5 -> if (protection.rain) "shoes_warm_rain" else "shoes_warm"
                protection.rain -> "shoes_rain"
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
                ids += when {
                    level >= 6 -> if (protection.rain) "rain_mittens" else "mittens"
                    level >= 4 -> if (protection.rain) "rain_gloves" else "gloves_warm"
                    else -> "gloves_light"
                }
            }
            ClothingEnsemble(
                id = "${if (sport) "sport" else "daily"}-$level-${protection.rain}-${protection.wind}",
                items = ids.distinct().map { byId.getValue(it) },
                staticCloEstimate = clo,
                airPermeabilityEstimate = when {
                    (outer != null && outer != "poncho") && (protection.rain || outer in listOf("wind_shell", "sport_wind") || level >= 5) -> 5.0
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

    private fun trainingCandidates(
        activity: Activity,
        protection: ProtectionNeeds,
        freezing: Boolean,
    ): List<ClothingEnsemble> {
        // Start at the long-sleeve tier in freezing weather. The heavy street tier is excluded.
        val firstLevel = if (freezing) 1 else 0
        return (firstLevel until levels.lastIndex).map { level ->
            val insulated = freezing || level >= 4
            val items = buildList {
                add(when {
                    level >= 5 -> "thermal_top_warm"
                    insulated -> "thermal_top_light"
                    level >= 1 -> "sport_long"
                    else -> "sport_tee"
                })
                when (level) {
                    2 -> add("thin_mid")
                    3 -> add("fleece_light")
                    4, 5 -> add("fleece_warm")
                    6 -> addAll(listOf("fleece_warm", "insulated_mid"))
                }
                val outer = when {
                    level >= 5 && protection.rain -> "training_wet_shell"
                    level >= 5 -> "training_insulated_shell"
                    protection.rain -> "rain_shell"
                    level == 4 -> "softshell"
                    protection.wind || level >= 3 -> "sport_wind"
                    else -> null
                }
                outer?.let(::add)
                add(trainingBottom(activity, protection, insulated))
                if (protection.prolongedRain) add(trainingRainPants(activity))
                add(if (insulated) "socks_winter_sport" else "socks_sport")
                add(trainingShoes(activity, protection, insulated))
                when {
                    level >= 4 -> add("hat_light")
                    freezing || level >= 3 -> add("headband")
                }
                when {
                    level >= 4 && protection.rain -> add("rain_gloves")
                    level >= 4 -> add("gloves_warm")
                    freezing || level >= 3 -> add("gloves_light")
                }
            }
            ClothingEnsemble(
                "${activity.name.lowercase()}-$level-${protection.rain}-${protection.wind}",
                items.map(::item),
                levels[level],
                if (protection.rain || protection.wind || level >= 3) 5.0 else 100.0,
                if (level <= 1) 0.45 else 0.38,
                "Утепление спортивного комплекта оценено по уровню каталога. Замену подбирай с указанным утеплением и защитой.",
            )
        }
    }

    private fun trainingBottom(activity: Activity, protection: ProtectionNeeds, insulated: Boolean): String =
        when {
            activity == Activity.BIKE -> if (insulated) "winter_cycling_tights" else "cycling_tights"
            insulated && protection.wind -> "wind_tights"
            insulated -> "winter_tights"
            else -> "tights"
        }

    private fun trainingRainPants(activity: Activity): String =
        if (activity == Activity.BIKE) "cycling_rain_pants" else "training_rain_pants"

    private fun trainingShoes(activity: Activity, protection: ProtectionNeeds, insulated: Boolean): String {
        val wetOrSnow = protection.rain || protection.snow
        return when (activity) {
            Activity.RUN -> when {
                insulated && wetOrSnow -> "winter_running_shoes"
                wetOrSnow -> "wet_running_shoes"
                else -> "running_shoes"
            }
            Activity.BIKE -> if (insulated || wetOrSnow) "winter_cycling_shoes" else "cycling_shoes"
            Activity.WORKOUT -> when {
                insulated -> "winter_training_shoes"
                wetOrSnow -> "wet_training_shoes"
                else -> "training_shoes"
            }
            else -> error("Обувь для тренировки запрошена для другой активности")
        }
    }
}
