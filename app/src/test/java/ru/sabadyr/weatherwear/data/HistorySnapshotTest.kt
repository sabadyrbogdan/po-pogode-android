package ru.sabadyr.weatherwear.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistorySnapshotTest {
    @Test fun `legacy snapshot separates saved reasons and calculation and hides the version`() {
        val snapshot = HistorySnapshot.decode(
            "Подбор: Расчёт для холодной погоды\nВерсия расчёта: weather-rules-0.4\n" +
                "Базовый слой: Лёгкое термобельё\nС собой: Запас на остановку: куртка\n" +
                "Ветер быстрее уносит тепло. Зимняя парка с защитой от продувания — верхний слой для этих условий.\n" +
                "Неспешная ходьба: условно около 3 км/ч, 115 Вт/м².\n" +
                "IREQ: нейтральная потребность до 1,2 clo.\nМодель: weather-rules-0.4.",
        )
        assertEquals(listOf(HistoryLine("Базовый слой", "Лёгкое термобельё")), snapshot.outfit)
        assertEquals(listOf(HistoryLine("", "Запас на остановку: куртка")), snapshot.packing)
        assertEquals(listOf("Парка защищает от ветра и помогает сохранить тепло."), snapshot.explanation.single().paragraphs)
        assertEquals(
            listOf("Неспешная ходьба: условно около 3 км/ч, 115 Вт/м².", "IREQ: нейтральная потребность до 1,2 clo."),
            snapshot.calculation.single().paragraphs,
        )
    }

    @Test fun `old record without numbers keeps its reason without inventing a calculation`() {
        val reason = "Комплект ориентирован на самый прохладный час выбранного выхода."
        val snapshot = HistorySnapshot.decode("Базовый слой: Рубашка\n$reason")
        assertEquals(listOf(reason), snapshot.explanation.single().paragraphs)
        assertTrue(snapshot.calculation.isEmpty())
    }
}
