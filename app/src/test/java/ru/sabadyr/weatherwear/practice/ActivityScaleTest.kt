package ru.sabadyr.weatherwear.practice

import org.junit.Assert.*
import org.junit.Test
import ru.sabadyr.weatherwear.domain.*

class ActivityScaleTest {
    private fun check(a: Activity, vararg watts: Int) {
        val levels = Intensity.entries
        assertEquals(levels.size, watts.size)
        levels.forEachIndexed { i, level ->
            val speed = if (a == Activity.BIKE)
                listOf(3.0, 5.0, 7.0)[i] else 0.0
            val expected = ActivityHeat(watts[i].toDouble(), speed)
            assertEquals(level.name, expected,
                activityHeat(Outing(a, level)))
        }
    }

    @Test fun D01_rest() {
        check(Activity.REST, 70, 70, 70)
    }

    @Test fun D02_walk() {
        check(Activity.WALK, 115, 115, 115)
    }

    @Test fun D03_brisk_walk() {
        check(Activity.BRISK_WALK, 175, 175, 175)
    }

    @Test fun D04_outdoor_work() {
        check(Activity.OUTDOOR_WORK, 100, 165, 230)
    }

    @Test fun D05_run() {
        check(Activity.RUN, 230, 300, 400)
    }

    @Test fun D06_workout() {
        check(Activity.WORKOUT, 115, 200, 300)
    }

    @Test fun D07_bike() {
        check(Activity.BIKE, 150, 230, 300)
    }
}
