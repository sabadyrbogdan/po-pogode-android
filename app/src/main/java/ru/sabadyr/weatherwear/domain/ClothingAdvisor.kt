package ru.sabadyr.weatherwear.domain

import java.util.Locale

/** Published cold-balance equations + explicitly estimated ensembles + practical protection rules.
 * No body-fat coefficient, no wet-clothing temperature penalty, no safety-time prediction.
 */
class ClothingAdvisor(private val calculator: IreqCalculator = IreqCalculator()) {
    fun recommend(weather: List<WeatherPoint>, outing: Outing): Recommendation {
        require(weather.isNotEmpty()) { "Нет прогноза на выбранное время" }
        if (weather.any { !usable(it) }) return Recommendation(
            emptyList(), listOf(ExplanationSection("Нужен новый прогноз",
                listOf("В прогнозе есть ошибка. Обнови погоду, чтобы подобрать одежду."))), emptyList(),
            canSave = false,
        )
        val heat = activityHeat(outing)
        val windy = weather.any { it.wind >= 4 || it.gusts >= 8 } || outing.activity == Activity.BIKE
        val wetHours = weather.filter { point ->
            val snowBelowFreezing = (point.code in 71..77 || point.code in 85..86) && point.temperature < 0.0
            !snowBelowFreezing && (point.precipitation >= 0.1 || point.rainProbability >= 50)
        }
        val rain = wetHours.isNotEmpty()
        val protection = ProtectionNeeds(
            wind = windy,
            rain = rain,
            // Product protection policy, not a moisture saturation model.
            prolongedRain = rain && (outing.durationMinutes >= 60 || wetHours.any { it.precipitation >= 1 }),
            sun = weather.any { it.isDay == true && (it.solarRadiation ?: 0.0) >= 200 } &&
                weather.minOf { it.temperature } >= 15,
            snow = weather.any { it.code in 71..77 || it.code in 85..86 },
        )
        val cold = weather.filter { it.temperature <= 10 }
        val freezing = cold.any { it.temperature <= 0 }
        val candidates = if (cold.isEmpty()) emptyList() else ClothingCatalog.candidates(outing, protection, freezing)
        val activeChoice = choose(candidates, cold, heat)
        val warmPlan = WarmWeatherRules.plan(weather, outing)
        val fallbackIndex = if (cold.isNotEmpty() && activeChoice == null)
            practicalLevel(weather, heat).coerceAtMost(candidates.lastIndex) else null
        val selected = activeChoice?.ensemble?.asOutfit() ?: if (fallbackIndex == null)
            ClothingCatalog.warmOutfit(outing, protection, warmPlan)
        else candidates[fallbackIndex].asOutfit()
        val garments = selected.garments()
        val reasons = linkedMapOf<String, MutableList<String>>()
        fun explain(title: String, text: String) {
            reasons.getOrPut(title) { mutableListOf() }.add(text)
        }
        val take = mutableListOf<PackingAdvice>()
        val technicalNotes = mutableListOf<String>()
        val sections = mutableListOf<ExplanationSection>()
        var canSave = true
        val air = weather.minOf { it.temperature }
        val apparent = weather.minOf { it.apparent }
        val baseLayer = selected.items.first { it.category == "Базовый слой" }
        val insulation = selected.items.firstOrNull { it.category == "Утепляющий слой" }
        val outer = selected.items.firstOrNull { it.category == "Внешний слой" }

        if (activeChoice != null && activeChoice.deficit > FIT_TOLERANCE) {
            explain("Может не хватить тепла",
                "Для этой погоды и занятия приложение не нашло достаточно тёплого комплекта. Показало ближайший вариант, но в нём может быть холодно.")
            canSave = false
        } else if (fallbackIndex != null) {
            explain("Подбор приблизительный",
                "Для этих условий не удалось посчитать, сколько нужно утепления. Этот комплект подобран примерно по температуре «ощущается как» и выбранному занятию.")
            canSave = false
        }

        val layerReason = when (baseLayer.id) {
            "thermal_top_light", "thermal_top_warm" -> "${baseLayer.name} закрывает руки и помогает не мёрзнуть при ${one(air)}\u00A0°C."
            "sport_long" -> "Лонгслив прикрывает руки, когда в футболке было бы прохладно."
            "shirt" -> "Рубашка с длинным рукавом прикрывает руки, когда на улице прохладно."
            "sport_tee" -> "Спортивная футболка отводит пот, когда двигаешься."
            else -> "В лёгкой футболке легче не перегреться."
        }
        explain("Почему эти слои", layerReason)
        if (insulation != null) {
            explain("Почему эти слои", when (insulation.id) {
                "thin_mid" -> "Тонкая кофта добавит немного тепла. Её легко снять, если разогреешься."
                "wool_mid" -> "В шерстяном свитере теплее, чем в одной рубашке. Его можно снять, если станет жарко."
                else -> "Флис добавляет тепла. Если разогреешься, кофту можно снять."
            })
        }
        if (selected.items.any { it.id.endsWith("_shorts") } && !outing.activity.isTraining) {
            explain("Почему эти слои", "В шортах не так жарко, потому что ноги открыты.")
        }
        if (activeChoice != null) {
            sections += coldCalculationSections(activeChoice, cold, heat)
        } else if (fallbackIndex != null) {
            sections += ExplanationSection("Приближённый выбор слоя", listOf(
                "Для этих условий IREQ не вернул численный результат. Выбран индекс каталога $fallbackIndex из диапазона 0…${candidates.lastIndex}. Минимум «ощущается как» — ${one(apparent)} °C.",
                "Индексы возрастают с похолоданием. Пороги для индекса 0–5 — 26, 20, 15, 10, 0 и −10 °C; ниже −10 °C индекс 6. Из индекса вычитается поправка на нагрузку.",
            ), listOf("k = min(clamp(k₀ − Δₘ, 0, 7), kₘₐₓ)", activityAdjustmentFormula))
        } else {
            sections += ExplanationSection("Уровень утепления по правилам", listOf(
                "T — минимум температуры воздуха (${one(air)} °C), A — минимум «ощущается как» (${one(apparent)} °C). Итоговый уровень для этого выхода — ${warmPlan.warmth} из 3.",
                "L₀ равен 0 при T ≥ 24 °C, 1 при 19 ≤ T < 24 °C, 2 при 15 ≤ T < 19 °C и 3 при T < 15 °C. Уровень задаёт съёмные слои и не выражается в clo.",
                "Шорты допускаются при L = 0, если T ≥ 25 °C или T ≥ 22 °C и M ≥ 175 Вт/м². В прохладе ветрозащитный слой допускается при T < 20 °C или L ≥ 2.",
            ), listOf("L = clamp(L₀ + δ − Δₘ, 0, 3)",
                "δ = +1 при A < T − 4 и A < 15\nδ = −1 при A ≥ 24 и T ≥ 18\nδ = 0 в прочих случаях",
                activityAdjustmentFormula))
        }
        if (activeChoice == null) technicalNotes += "Ветер и влажность не вычитаются повторно из индекса «ощущается как». Правила уровней являются эвристикой."

        var stopRequired: Double? = null
        if (outing.longStops && outing.activity != Activity.REST) {
            val resting = outing.copy(activity = Activity.REST, longStops = false)
            val restingPlan = WarmWeatherRules.plan(weather, resting)
            val stopChoice = choose(ClothingCatalog.candidates(resting, protection, freezing), cold, activityHeat(resting))
            stopRequired = stopChoice?.required
            val currentIds = selected.items.map { it.id }.toSet()
            val extra = when {
                cold.isNotEmpty() -> ClothingCatalog.item("spare_jacket")
                restingPlan.warmth > warmPlan.warmth -> {
                    val restingItems = ClothingCatalog.warmOutfit(resting, protection, restingPlan).items
                    restingItems.firstOrNull { it.category == "Утепляющий слой" && it.id !in currentIds }
                        ?: ClothingCatalog.item("thin_mid")
                }
                else -> null
            }
            if (extra != null) {
                take += PackingAdvice("Для остановок", listOf(extra))
                explain("На остановке", "Пока двигаешься, тебе теплее. Возьми дополнительный слой, чтобы надеть его, если придётся долго стоять.")
            }
            if (stopChoice != null) {
                sections += ExplanationSection("Длительные остановки", listOf(
                    "Расчёт для остановок выполняется при M = 70 Вт/м². Потребность без движения — до ${one(stopChoice.required)} clo. Нехватка утепления — ${two(stopChoice.deficit)} clo.",
                ), listOf("Dₒ = maxₜ(max(0, IREQₙ(t) − Iₑфф(t)))\nM = 70 Вт/м²"))
                if (stopChoice.deficit > FIT_TOLERANCE) {
                    explain("На остановке", "Если долго стоять на месте, можно замёрзнуть даже с запасным слоем. Для остановок приложение не нашло достаточно тёплого варианта.")
                    canSave = false
                }
            }
        } else if (heat.wattsPerSquareMeter >= 175 && weather.minOf { it.temperature } < 17) {
            val layer = ClothingCatalog.item(if (cold.isNotEmpty()) "spare_jacket" else "thin_mid")
            take += PackingAdvice("На случай остановки после нагрузки", listOf(layer))
            explain("После движения", "Запасной слой пригодится, когда перестанешь двигаться и начнёшь остывать.")
        }
        if (outing.activity.adjustable && outing.intensity == Intensity.HIGH) {
            take += PackingAdvice("Сухая смена после нагрузки",
                selected.items.filter { it.category == "Базовый слой" || it.category == "Носки" })
            explain("Сухие вещи на смену", if (cold.isNotEmpty())
                "Если вспотеешь, после нагрузки переоденься в сухое. На холоде в мокрой одежде быстрее остываешь."
            else "После нагрузки можно сменить пропотевшую одежду на сухую.")
        }
        if (windy && outer != null) {
            val protectionReason = when (outer.id) {
                "parka", "rain_parka" -> "Парка защищает от ветра и помогает сохранить тепло."
                "wind_shell", "sport_wind" -> "Ветровка помогает меньше мёрзнуть, когда дует."
                else -> "Ветрозащитная куртка помогает сохранить тепло, когда дует."
            }
            explain("Защита от ветра", if (outing.activity == Activity.BIKE)
                "Даже в тихую погоду на велосипеде дует навстречу. $protectionReason" else protectionReason)
        } else if (!rain && outer?.id in setOf("parka", "insulated_outer", "training_insulated_shell")) {
            explain("Почему эти слои", if (outer?.id == "parka")
                "Парка утепляет и прикрывает бёдра."
            else "Утеплённая куртка помогает сохранить тепло поверх остальных слоёв.")
        }
        if (rain) {
            explain("Чтобы не промокнуть", if (outer?.id == "poncho")
                "По прогнозу можно промокнуть. Дождевик прикроет одежду."
            else "По прогнозу можно промокнуть. Куртка с защитой от дождя прикроет одежду под ней.")
            if (protection.prolongedRain) {
                if (outing.activity.isTraining) {
                    explain("Чтобы не промокнуть", "Если осадки затянутся, надень брюки от дождя поверх тех, в которых тренируешься.")
                } else if (selected.items.any { it.id.startsWith("thermal_legs_") }) {
                    explain("Чтобы не промокнуть", "Дождевые брюки можно надеть прямо на термобельё. Они защищают ноги от намокания.")
                } else {
                    explain("Чтобы не промокнуть", "Когда пойдут осадки, надень дождевые брюки поверх обычных.")
                }
            }
            if (!windy && weather.none { it.code in 95..99 } &&
                outing.activity in listOf(Activity.REST, Activity.WALK, Activity.BRISK_WALK)) {
                take += PackingAdvice("Дополнительная защита в слабый ветер", listOf(ClothingCatalog.item("umbrella")))
            }
        }
        if (selected.items.any { it.id == "socks_warm" || it.id == "socks_winter_sport" })
            explain("Тёплые носки", "В таких носках ноги меньше мёрзнут. Важно, чтобы обувь в них не давила.")
        if (outing.activity.isTraining) {
            explain("Удобно двигаться", when (outing.activity) {
                Activity.RUN -> if (selected.items.any { it.id == "sport_shorts" })
                    "В шортах удобно бежать в тёплую погоду. Кроссовки в комплекте рассчитаны на бег."
                else "В тайтсах удобно бегать, а если предпочитаешь более свободную посадку, подойдут спортивные брюки из списка. Кроссовки в комплекте рассчитаны на бег."
                Activity.BIKE -> "Облегающая одежда не болтается у педалей, а в велообуви удобнее на них опираться."
                else -> "В спортивной одежде удобно сгибать колени во время упражнений. У кроссовок для тренировок устойчивая подошва."
            })
        } else if (selected.items.any { it.id == "work_pants" }) {
            explain("Для работы на улице", "У рабочих брюк усилены колени. Это пригодится, если нужно часто приседать или вставать на колени.")
        }
        if ((heat.wattsPerSquareMeter >= 175 || (activeChoice?.excess ?: 0.0) > 0.6 || cold.isNotEmpty() && weather.any { it.temperature > 10 })
            && (outer != null || insulation != null)) {
            explain("Если станет жарко", when {
                outer?.id == "poncho" -> "Когда осадки закончатся, можно снять дождевик, чтобы меньше потеть."
                outer != null -> "Когда разогреешься или на улице потеплеет, расстегни куртку, чтобы меньше потеть."
                else -> "Когда разогреешься или на улице потеплеет, сними дополнительный слой, чтобы меньше потеть."
            })
        }
        if (weather.any { (it.solarRadiation ?: 0.0) >= 200 && it.isDay == true }) {
            explain("Если выйдешь на солнце", if (protection.sun)
                "Кепка или панама прикроет голову, если часть пути пройдёт на солнце."
            else "На солнце может быть теплее, чем в тени.")
        }
        val temperatures = displayRange(one(air), one(weather.maxOf { it.temperature }))
        val humidity = displayRange(weather.minOf { it.humidity }.toString(), weather.maxOf { it.humidity }.toString())
        sections.add(0, ExplanationSection("Входные данные", listOf(
            "Температура $temperatures\u00A0°C, ветер до ${one(weather.maxOf { it.wind })}\u00A0м/с, относительная влажность $humidity%.",
            "M — метаболическая мощность, принятая для выбранной нагрузки.",
        ), listOf("M = ${heat.wattsPerSquareMeter.toInt()} Вт/м²")))
        sections += ExplanationSection("Защита от ветра и осадков", listOf(
            "Ветрозащита учитывается при ветре ≥ 4 м/с, порывах ≥ 8 м/с или выборе велосипеда.",
            "Сигнал намокания — ≥ 0,1 мм осадков за час или вероятность ≥ 50%. Для снега при T < 0 °C этот сигнал исключается. При наличии сигнала усиленная защита рассматривается, если выход длится от 60 минут или ожидается ≥ 1 мм осадков за час.",
        ))
        technicalNotes += ClothingCatalog.ESTIMATE_NOTE
        technicalNotes += "Теплообмен кистей и стоп, теплоизоляция промокшей одежды, динамика охлаждения и безопасное время пребывания отдельно не рассчитываются."
        sections += ExplanationSection("Допущения и границы", technicalNotes)
        return Recommendation(
            garments, reasons.map { (title, paragraphs) -> ExplanationSection(title, paragraphs.distinct()) }, take.distinct(),
            CalculationDetails(
                sections = sections,
                ensembleId = selected.id,
                requiredClo = activeChoice?.required,
                effectiveClo = activeChoice?.effectiveLow,
                stopRequiredClo = stopRequired,
            ), canSave, breakAdviceFor(outing, weather),
        )
    }

    private data class Choice(
        val ensemble: ClothingEnsemble,
        val required: Double,
        val minimum: Double,
        val effectiveLow: Double,
        val effectiveHigh: Double,
        val deficit: Double,
        val excess: Double,
    )

    private fun coldCalculationSections(choice: Choice, cold: List<WeatherPoint>, heat: ActivityHeat): List<ExplanationSection> {
        val airflow = (cold.maxOf { it.wind } + heat.cyclingSpeed).coerceAtLeast(0.4)
        val effectiveClo = displayRange(one(choice.effectiveLow), one(choice.effectiveHigh))
        val deficitComparison = if (choice.deficit > FIT_TOLERANCE) "D > 0,15 clo" else "D ≤ 0,15 clo"
        return listOf(
            ExplanationSection("Тепловой баланс IREQ", listOf(
                "Модель применяется к интервалам с Tₐ ≤ 10 °C. Температура излучения Tᵣ принята равной Tₐ, без солнечного нагрева. Индекс «ощущается как» не входит в уравнение.",
                "M — метаболическая мощность, Eᵣ и Cᵣ — потери при дыхании, E — испарение, R — излучение, C — конвекция. При отрицательном балансе без одежды метод бисекции ищет изоляцию I, при которой баланс равен нулю. При неотрицательном балансе IREQ равен 0.",
                "Для нейтрального и минимального критериев используются разные температура и влажность кожи. Максимумы по интервалам — ${one(choice.required)} и ${one(choice.minimum)} clo соответственно.",
            ), listOf("M − (Eᵣ + Cᵣ) − E − R − C = 0", "1 clo = 0,155 м²·К/Вт")),
            ExplanationSection("Поправка на ветер и движение", listOf(
                "Iₐ — изоляция пограничного слоя воздуха, vₐ — скорость потока из прогноза, vᵥ — поправка на движение по нагрузке. Для IREQ верхний предел vᵥ равен 0,7 м/с, для изоляции комплекта — 1,2 м/с.",
                if (heat.cyclingSpeed > 0)
                    "Встречный поток для велосипеда — ветер плюс ${one(heat.cyclingSpeed)} м/с, без учёта направления маршрута. Для этого выхода vₐ достигает ${one(airflow)} м/с."
                else "Ветер прогноза на высоте 10 м используется без поправки на укрытия. Применяется нижний предел 0,4 м/с. Для холодных интервалов vₐ достигает ${one(airflow)} м/с.",
            ), listOf("vᵥ = clamp(0,0052 · (M − 58), 0, vₘₐₓ)", "Iₐ = 0,092 · exp(−0,15·vₐ − 0,22·vᵥ) − 0,0045")),
            ExplanationSection("Сопоставление с каталогом", listOf(
                "Статическая оценка комплекта — ${one(choice.ensemble.staticCloEstimate)} clo. После поправки на воздухопроницаемость, ветер и движение эффективная изоляция Iₑфф составляет $effectiveClo clo.",
                "Разность оценивается для каждого холодного интервала t. IREQₙ — потребность по нейтральному критерию. Допуск нехватки — 0,15 clo. Среди подходящих вариантов выбирается комплект с наименьшим избытком теплоизоляции. Если такого нет, выбирается вариант с наименьшей нехваткой. При равенстве предпочтительно меньше вещей.",
                "Для этого выхода D ≈ ${two(choice.deficit)} clo. До округления $deficitComparison. ${choice.ensemble.insulationBasis}",
            ), listOf("D = maxₜ(max(0, IREQₙ(t) − Iₑфф(t)))")),
        )
    }

    private fun choose(candidates: List<ClothingEnsemble>, cold: List<WeatherPoint>, heat: ActivityHeat): Choice? {
        if (cold.isEmpty()) return null
        // Only two permeability categories; avoid solving the same needs for every ensemble.
        val environments = candidates.map { it.moisturePermeabilityEstimate }.distinct().associateWith { im ->
            cold.map { point ->
                ColdEnvironment(point.temperature, point.temperature,
                    (point.wind + heat.cyclingSpeed).coerceAtLeast(0.4), point.humidity.toDouble(), heat.wattsPerSquareMeter, im)
            }
        }
        if (environments.values.flatten().any { !calculator.supports(it) }) return null
        val needs = environments.mapValues { (_, data) -> data.map { calculator.calculate(it) ?: return null } }
        return candidates.mapNotNull { ensemble ->
            val env = environments.getValue(ensemble.moisturePermeabilityEstimate)
            val need = needs.getValue(ensemble.moisturePermeabilityEstimate)
            val available = env.map {
                calculator.resultantClo(ensemble.staticCloEstimate, ensemble.airPermeabilityEstimate, it) ?: return@mapNotNull null
            }
            val deficit = need.indices.maxOf { (need[it].neutralClo - available[it]).coerceAtLeast(0.0) }
            val excess = need.indices.maxOf { (available[it] - need[it].neutralClo).coerceAtLeast(0.0) }
            Choice(ensemble, need.maxOf { it.neutralClo }, need.maxOf { it.minimumClo },
                available.min(), available.max(), deficit, excess)
        }.minWithOrNull(
            // Selection priorities, not invented physical weights. Always prefer a covered
            // requirement to a lighter outfit that would be marked insufficient afterwards.
            compareBy<Choice> { if (it.deficit <= FIT_TOLERANCE) 0 else 1 }
                .thenBy { if (it.deficit <= FIT_TOLERANCE) it.excess else it.deficit }
                .thenBy { it.ensemble.items.size },
        )
    }

    private fun practicalLevel(weather: List<WeatherPoint>, heat: ActivityHeat): Int {
        val apparent = weather.minOf { it.apparent }
        val base = when {
            apparent >= 26 -> 0
            apparent >= 20 -> 1
            apparent >= 15 -> 2
            apparent >= 10 -> 3
            apparent >= 0 -> 4
            apparent >= -10 -> 5
            else -> 6
        }
        val lighter = when { heat.wattsPerSquareMeter >= 230 -> 2; heat.wattsPerSquareMeter >= 175 -> 1; else -> 0 }
        return (base - lighter).coerceIn(0, 7)
    }

    private fun usable(p: WeatherPoint) = p.temperature.isFinite() && p.apparent.isFinite() &&
        p.wind.isFinite() && p.wind >= 0 && p.gusts.isFinite() && p.gusts >= 0 &&
        p.precipitation.isFinite() && p.precipitation >= 0 && p.humidity in 0..100 && p.rainProbability in 0..100

    private fun one(value: Double) = String.format(Locale.forLanguageTag("ru"), "%.1f", value)
    private fun two(value: Double) = String.format(Locale.forLanguageTag("ru"), "%.2f", value)
    private fun displayRange(low: String, high: String) = if (low == high) low else "$low…$high"

    companion object {
        private const val activityAdjustmentFormula = "Δₘ = 2 при M ≥ 230\nΔₘ = 1 при 175 ≤ M < 230\nΔₘ = 0 при M < 175"
        // Ensemble quantization tolerance, not a physiological safety limit.
        private const val FIT_TOLERANCE = 0.15
    }
}

internal fun breakAdviceFor(outing: Outing, weather: List<WeatherPoint>): String? = when {
    !outing.suggestBreak -> null
    weather.any { it.temperature <= 10 } ->
        "Выход дольше 4 часов. Запланируй перерыв в помещении, где можно согреться и выпить тёплый напиток."
    else -> "Выход дольше 4 часов. Запланируй перерыв, чтобы отдохнуть и попить воды."
}
