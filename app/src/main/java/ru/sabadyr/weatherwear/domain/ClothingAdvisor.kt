package ru.sabadyr.weatherwear.domain

import java.util.Locale

/** Published cold-balance equations + explicitly estimated ensembles + practical protection rules.
 * No body-fat coefficient, no wet-clothing temperature penalty, no safety-time prediction.
 */
class ClothingAdvisor(private val calculator: IreqCalculator = IreqCalculator()) {
    fun recommend(weather: List<WeatherPoint>, outing: Outing): Recommendation {
        require(weather.isNotEmpty()) { "Нет прогноза на выбранное время" }
        if (weather.any { !usable(it) }) return Recommendation(
            emptyList(), listOf("В прогнозе есть некорректные значения. Обнови погоду для подбора."), emptyList(),
            CalculationDetails("Недостаточно данных", emptyList()), canSave = false, algorithmVersion = VERSION,
        )
        val heat = activityHeat(outing)
        val windy = weather.any { it.wind >= 4 || it.gusts >= 8 } || outing.activity == Activity.BIKE
        val rain = weather.any { it.precipitation >= 0.1 || it.rainProbability >= 50 }
        val protection = ProtectionNeeds(
            wind = windy,
            rain = rain,
            // Product protection policy, not a moisture saturation model.
            prolongedRain = rain && (outing.durationMinutes >= 60 || weather.any { it.precipitation >= 1 }),
            sun = weather.any { it.isDay == true && (it.solarRadiation ?: 0.0) >= 200 } &&
                weather.minOf { it.temperature } >= 15,
        )
        val candidates = ClothingCatalog.candidates(outing, protection, hot = weather.minOf { it.temperature } >= 23)
        val cold = weather.filter { it.temperature <= 10 }
        val activeChoice = choose(candidates, cold, heat)
        val warmPlan = WarmWeatherRules.plan(weather, outing)
        val selected = activeChoice?.ensemble?.asOutfit() ?: if (cold.isEmpty())
            ClothingCatalog.warmOutfit(outing, protection, warmPlan)
        else candidates[practicalLevel(weather, heat)].asOutfit()
        val reasons = mutableListOf<String>()
        val take = mutableListOf<String>()
        val details = mutableListOf(heat.description)
        var canSave = true

        if (activeChoice != null) {
            reasons += "Утепление оценено по температуре воздуха, ветру, влажности и выбранной нагрузке для холодных часов выхода."
            reasons += "Солнце и окружающие поверхности могут менять ощущение: расчёт выполнен для тени, без дополнительного солнечного нагрева."
            details += "IREQ: нейтральная потребность до ${one(activeChoice.required)} clo; минимальная до ${one(activeChoice.minimum)} clo."
            details += "Доступная изоляция выбранного сочетания с учётом движения и ветра: ${one(activeChoice.effectiveLow)}–${one(activeChoice.effectiveHigh)} clo."
            details += "Температура из API «ощущается как» в этом расчёте не используется. Радиационная температура принята равной температуре воздуха."
            details += "Ветер прогноза на 10 м принят для открытого места без снижения за городские укрытия; слабый поток не ниже 0,4 м/с."
            if (heat.cyclingSpeed > 0) details += "Для велосипеда принят встречный поток: ветер + ${one(heat.cyclingSpeed)} м/с; направление движения неизвестно."
            if (activeChoice.deficit > FIT_TOLERANCE) {
                reasons += "Даже самый подходящий комплект каталога не покрывает расчётную потребность в утеплении. Готовый комплект для этих условий не подтверждён."
                canSave = false
            }
            if (activeChoice.excess > 0.6) reasons += "Во время выхода потребность в утеплении меняется: используй съёмные слои и вентиляцию, чтобы не перегреваться."
            if (weather.any { it.temperature > 10 }) reasons += "Холодные и тёплые часы различаются: в более тёплую часть выхода потребуется снять или расстегнуть слой."
        } else {
            if (cold.isNotEmpty()) {
                reasons += "Для этих холодных условий не удалось подтвердить численный подбор. Показан только предварительный вариант."
                reasons += "Температура, воздушный поток или нагрузка выходят за область доступного расчёта. Этот вариант нельзя считать готовым расчётным комплектом."
                canSave = false
            } else {
                reasons += "Весь выход теплее +10 °C: одежда подобрана по погодным правилам для выбранной активности. Холодная модель IREQ здесь не применяется."
                reasons += when (warmPlan.warmth) {
                    0 -> "Для тепла и нагрузки выбран лёгкий комплект без лишнего утепления."
                    1 -> "Длинный рукав защищает от прохлады; дополнительное утепление для движения не требуется по этим правилам."
                    2 -> "На прохладную часть выхода добавлена тонкая съёмная кофта."
                    else -> "В прохладе предусмотрены кофта и лёгкая защитная оболочка; слой можно снять при потеплении."
                }
                details += "Минимум воздуха: ${one(weather.minOf { it.temperature })} °C; индекса «ощущается как»: ${one(weather.minOf { it.apparent })} °C."
                details += "Основа — диапазон температуры воздуха; индекс ощущений меняет выбор не более чем на один уровень, затем учитывается категория нагрузки. Уровни обозначают съёмные слои, не измеренные clo."
            }
            details += "Ветер и влажность не вычитаются второй раз из индекса «ощущается как». Тёплые правила не являются физиологической моделью."
        }

        var stopRequired: Double? = null
        if (outing.longStops && outing.activity != Activity.REST) {
            val resting = outing.copy(activity = Activity.REST, longStops = false)
            val restingPlan = WarmWeatherRules.plan(weather, resting)
            val stopChoice = choose(ClothingCatalog.candidates(resting, protection, hot = false), cold, activityHeat(resting))
            stopRequired = stopChoice?.required
            val currentIds = selected.items.map { it.id }.toSet()
            val stopItems = stopChoice?.ensemble?.items ?: if (cold.isEmpty())
                ClothingCatalog.warmOutfit(resting, protection, restingPlan).items
                    .filter { it.category == "Утепляющий слой" || it.category == "Внешний слой" &&
                        selected.items.none { active -> active.category == "Внешний слой" } }
            else emptyList()
            val extra = stopItems.filter { it.id !in currentIds }
            if (extra.isNotEmpty()) take += "Для остановок: " + extra.joinToString("; ") { it.name }
            else if (cold.isNotEmpty()) take += "Дополнительный сухой тёплый слой для остановок и после нагрузки"
            else if (restingPlan.warmth > warmPlan.warmth) take += "Лёгкий съёмный слой для остановок и после нагрузки"
            if (extra.isNotEmpty() || cold.isNotEmpty() || restingPlan.warmth > warmPlan.warmth)
                reasons += "На остановке нагрузка уменьшается: запас одежды указан отдельно, его не нужно надевать целиком во время движения."
            if (stopChoice != null) {
                details += "Для пребывания без движения: потребность до ${one(stopChoice.required)} clo, отдельно от комплекта для движения. Динамика охлаждения и безопасное время не рассчитываются."
                if (stopChoice.deficit > FIT_TOLERANCE) {
                    reasons += "Для длительных остановок утепления из каталога может быть недостаточно; расчётный комплект целиком не подтверждён."
                    canSave = false
                }
            }
        } else if (heat.wattsPerSquareMeter >= 175 && weather.minOf { it.temperature } < 17) {
            take += "Сухой тёплый слой на случай остановки и после нагрузки"
        }
        if (outing.activity.adjustable && outing.intensity == Intensity.HIGH) take += "Сухой базовый слой и запасные носки на смену после нагрузки"
        if (windy && selected.items.any { it.category == "Внешний слой" && it.name.contains("продувания") }) reasons +=
            if (activeChoice != null) "Внешний слой должен защищать от продувания: его свойства учтены при оценке сочетания одежды."
            else "Для прохладного ветра предусмотрена лёгкая оболочка с защитой от продувания."
        if (rain) {
            reasons += "Осадки требуют защиты от дождя и мокрого снега. Вероятность дождя не означает, что одежда уже промокла."
            reasons += "Если внутренние слои уже мокрые, сухой расчёт неприменим: нужны сухая замена и защита от дальнейшего намокания."
            if (protection.prolongedRain) reasons += "Для продолжительного выхода предусмотрена защита не только верха, но и брюк и обуви."
            if (!windy && outing.activity in listOf(Activity.REST, Activity.WALK, Activity.BRISK_WALK)) take += "Зонт как дополнительная защита от осадков"
        }
        if (heat.wattsPerSquareMeter >= 175) reasons += "При нагрузке регулируй теплоотдачу: расстёгивай или снимай слой до сильного намокания от пота."
        if (weather.any { (it.solarRadiation ?: 0.0) >= 200 && it.isDay == true }) {
            reasons += "Прогнозируется солнечное излучение. На солнце может понадобиться более лёгкий вариант; тень на конкретном маршруте неизвестна."
        }
        if (weather.any { it.gusts >= 20 || it.temperature >= 32 || it.temperature < -15 }) reasons +=
            "Условия требуют особого внимания. Подбор одежды не оценивает безопасность выхода и время до переохлаждения или перегрева."
        reasons += ClothingCatalog.ESTIMATE_NOTE
        details += activeChoice?.ensemble?.insulationBasis ?: if (cold.isEmpty())
            "Тёплый комплект выбран по правилам слоёв; численная теплоизоляция ему в этом подборе не назначается."
        else "Ближайший типовой вариант не подтверждён численным расчётом для этих условий."
        details += "Индивидуальная теплопродукция, мокрые слои и локальная температура кистей/стоп не измеряются. Процент жира не используется."
        details += "Модель: $VERSION. Выбор допускает округление изоляции до ближайшего типового комплекта; точность комфорта не подтверждена."
        return Recommendation(
            selected.garments(), reasons.distinct(), take.distinct(),
            CalculationDetails(
                label = if (activeChoice != null) "Расчёт для холодной погоды" else "Предварительный подбор",
                details = details,
                ensembleId = selected.id,
                requiredClo = activeChoice?.required,
                effectiveClo = activeChoice?.effectiveLow,
                stopRequiredClo = stopRequired,
            ), canSave, VERSION,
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

    companion object {
        const val VERSION = "weather-rules-0.3"
        // Ensemble quantization tolerance, not a physiological safety limit.
        private const val FIT_TOLERANCE = 0.15
    }
}
