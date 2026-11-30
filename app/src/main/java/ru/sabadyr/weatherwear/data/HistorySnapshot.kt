package ru.sabadyr.weatherwear.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import ru.sabadyr.weatherwear.domain.ExplanationSection
import ru.sabadyr.weatherwear.domain.Recommendation

internal data class HistoryLine(val label: String, val text: String)

internal data class HistorySnapshot(
    val outfit: List<HistoryLine> = emptyList(),
    val packing: List<HistoryLine> = emptyList(),
    val breakAdvice: String? = null,
    val explanation: List<ExplanationSection> = emptyList(),
    val calculation: List<ExplanationSection> = emptyList(),
) {
    companion object {
        fun encode(result: Recommendation): String = JSONObject().apply {
            put("format", 1)
            put("break", result.breakAdvice)
            put("outfit", JSONArray(result.garments.map { line(it.category, it.description) }))
            put("packing", JSONArray(result.packing.map { advice ->
                line(advice.label, advice.items.joinToString("\n") { it.name })
            }))
            put("explanation", encodeSections(result.explanation))
            put("calculation", encodeSections(result.calculation?.sections.orEmpty()))
        }.toString()

        fun decode(text: String): HistorySnapshot {
            if (text.startsWith("{")) {
                try {
                    val json = JSONObject(text)
                    if (json.getInt("format") == 1) return HistorySnapshot(
                        outfit = decodeLines(json.getJSONArray("outfit")),
                        packing = decodeLines(json.getJSONArray("packing")),
                        breakAdvice = json.optString("break").ifBlank { null },
                        explanation = decodeSections(json.getJSONArray("explanation")) { it.mapNotNull(::savedReason) },
                        calculation = decodeSections(json.getJSONArray("calculation")) { it.filterNot(::isVersionLine) },
                    )
                } catch (_: JSONException) {
                    // Preserve the stored value in Room if a structured snapshot cannot be read.
                }
                return HistorySnapshot()
            }
            return decodeLegacy(text)
        }

        private fun decodeLegacy(text: String): HistorySnapshot {
            val outfit = mutableListOf<HistoryLine>()
            val packing = mutableListOf<HistoryLine>()
            val reasons = mutableListOf<String>()
            val calculation = mutableListOf<String>()
            var breakAdvice: String? = null
            var reachedCalculation = false
            // Earlier versions persisted outfit text, reasons and calculation lines in that order.
            for (paragraph in text.lineSequence().filter { it.isNotBlank() }) {
                val key = paragraph.substringBefore(": ")
                val value = paragraph.substringAfter(": ", "")
                when {
                    key == "Подбор" || isVersionLine(paragraph) -> Unit
                    key == "С собой" && value.isNotBlank() -> packing.add(HistoryLine("", value))
                    key in garmentCategories && value.isNotBlank() -> outfit.add(HistoryLine(key, value))
                    paragraph.startsWith("Выход дольше 4 часов.") -> breakAdvice = paragraph
                    else -> {
                        reachedCalculation = reachedCalculation || calculationStarts.any(paragraph::startsWith)
                        if (reachedCalculation) calculation.add(paragraph)
                        else savedReason(paragraph)?.let(reasons::add)
                    }
                }
            }
            return HistorySnapshot(
                outfit = outfit,
                packing = packing,
                breakAdvice = breakAdvice,
                explanation = if (reasons.isEmpty()) emptyList() else listOf(ExplanationSection("Что повлияло на выбор", reasons)),
                calculation = if (calculation.isEmpty()) emptyList() else listOf(ExplanationSection("Данные расчёта", calculation)),
            )
        }

        private fun savedReason(paragraph: String): String? = when {
            paragraph.endsWith(" — верхний слой для этих условий.") -> {
                val wind = if (paragraph.contains("парка", ignoreCase = true))
                    "Парка защищает от ветра и помогает сохранить тепло."
                else "Ветрозащитный верх помогает сохранить тепло, когда дует."
                if (paragraph.startsWith("На велосипеде")) "На велосипеде дует навстречу. $wind" else wind
            }
            paragraph.endsWith(" пригодится в качестве верхнего слоя.") -> null
            paragraph.startsWith("Весь выход теплее +10 °C:") -> null
            paragraph.startsWith("Осадки требуют защиты") -> "Если пойдут осадки, защитная одежда и обувь помогут не промокнуть."
            else -> paragraph
        }

        private fun isVersionLine(paragraph: String) =
            paragraph.startsWith("Версия расчёта:") ||
                paragraph.startsWith("Версия правил —") ||
                paragraph.startsWith("Модель: weather-rules-")

        private fun line(label: String, text: String) = JSONObject().put("label", label).put("text", text)

        private fun decodeLines(array: JSONArray) = List(array.length()) { index ->
            val line = array.getJSONObject(index)
            HistoryLine(line.getString("label"), line.getString("text"))
        }

        private fun encodeSections(sections: List<ExplanationSection>) = JSONArray(sections.map { section ->
            JSONObject().put("title", section.title).put("paragraphs", JSONArray(section.paragraphs))
                .put("formulas", JSONArray(section.formulas))
        })

        private fun decodeSections(array: JSONArray, paragraphs: (List<String>) -> List<String>) = List(array.length()) { index ->
            val section = array.getJSONObject(index)
            ExplanationSection(section.getString("title"), paragraphs(section.getJSONArray("paragraphs").strings()),
                section.getJSONArray("formulas").strings())
        }.filter { it.paragraphs.isNotEmpty() || it.formulas.isNotEmpty() }

        private fun JSONArray.strings() = List(length()) { getString(it) }

        private val garmentCategories = setOf(
            "Базовый слой", "Утепляющий слой", "Внешний слой", "Низ", "Носки", "Обувь", "Голова", "Шея",
            "Кисти", "Аксессуары",
        )

        private val calculationStarts = listOf(
            "Пребывание без движения:", "Неспешная ходьба:", "Быстрая ходьба:", "Работа в огороде:",
            "Работа на улице:", "Бег:", "Тренировка:", "Велосипед:", "IREQ:", "По модели IREQ",
            "Доступная изоляция", "Оценка теплоизоляции", "Минимум воздуха:", "Самая низкая температура воздуха",
        )
    }
}
