package ru.sabadyr.weatherwear.practice

import org.junit.Assert.*
import org.junit.Test
import ru.sabadyr.weatherwear.domain.*

class OutingForecastTest {
    private fun p(t: Long) =
        WeatherPoint(t, 5.0, 4.0, 70, 2.0, 3.0, 0.0, 0, 50, 3)

    private val a = p(0)
    private val b = p(3600)
    private fun select(
        hours: List<WeatherPoint> = listOf(a, b),
        minutes: Int = 60, delay: Int = 0,
        now: Long = 0, current: WeatherPoint = p(-3600)
    ) = weatherForOuting(Forecast(current, hours, now, "UTC"),
        Outing(startsInMinutes = delay,
            durationMinutes = minutes), now)

    @Test fun C01_negativeStart() {
        assertThrows(IllegalArgumentException::class.java) {
            select(delay = -1)
        }
    }

    @Test fun C02_badLength() {
        for (n in listOf(0, -1)) {
            assertThrows(IllegalArgumentException::class.java) {
                select(minutes = n)
            }
        }
    }

    @Test fun C03_noHours() {
        assertTrue(select(emptyList()).isEmpty())
    }

    @Test fun C04_lateHead() {
        assertTrue(select(listOf(b), 120).isEmpty())
    }

    @Test fun C05_gap() {
        assertTrue(select(listOf(a, p(7200)), 180).isEmpty())
    }

    @Test fun C06_shortTail() {
        assertTrue(select(listOf(a), 61).isEmpty())
    }

    @Test fun C07_exactHour() {
        assertEquals(listOf(a), select())
    }

    @Test fun C08_later() {
        assertEquals(listOf(b), select(delay = 60, current = a))
    }

    @Test fun C09_partial() {
        assertEquals(listOf(a, b), select(minutes = 5, delay = 59,
            current = p(0).copy(temperature = 8.0)))
    }

    @Test fun C10_duplicates() {
        val dup = a.copy(temperature = 9.0)
        assertEquals(listOf(a, b), select(listOf(b, a, dup), 120))
    }

    @Test fun C11_future() {
        assertEquals(listOf(a), select(current = p(1)))
    }

    @Test fun C12_old() {
        assertEquals(listOf(a), select(current = p(-3600)))
    }

    @Test fun C13_previous() {
        assertEquals(listOf(a), select(current = p(-1)))
    }

    @Test fun C14_fresh() {
        val c = a.copy(temperature = 8.0)
        assertEquals(listOf(c, b),
            select(minutes = 5, now = 3599, current = c))
    }

    @Test fun C15_keepCurrent() {
        val c = a.copy(precipitation = 0.3,
            solarRadiation = 0.0, isDay = false)
        val h = a.copy(solarRadiation = 70.0, isDay = true)
        assertEquals(listOf(c), select(listOf(h), current = c))
    }

    @Test fun C16_rainToLayer() {
        val h = a.copy(solarRadiation = 70.0, isDay = true)
        val end = b.copy(precipitation = 2.0, rainProbability = 40)
        val row = hourlyWeatherIntervals(listOf(h, end))
        val data = select(row, 15, now = 1800, current = p(1800))
        assertEquals(h.copy(time = 1800, precipitation = 2.0,
            rainProbability = 40), data.single())
        val trip = Outing(durationMinutes = 15)
        val result = ClothingAdvisor().recommend(data, trip)
        assertTrue(result.garments.any {
            it.category == "Внешний слой" &&
                it.description.contains("дождя")
        })
    }
}
