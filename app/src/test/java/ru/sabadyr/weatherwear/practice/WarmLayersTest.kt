package ru.sabadyr.weatherwear.practice

import org.junit.Assert.*
import org.junit.Test
import ru.sabadyr.weatherwear.domain.*

class WarmLayersTest {
    private fun plan(t: Double, feels: Double = t,
        act: Activity = Activity.WALK, wind: Double = 0.0,
        gust: Double = 0.0, next: WeatherPoint? = null
    ): WarmClothingPlan {
        val p = WeatherPoint(0, t, feels, 60, wind, gust,
            0.0, 0, 30, 2)
        return WarmWeatherRules.plan(listOfNotNull(p, next),
            Outing(act, Intensity.LIGHT))
    }
    private fun expect(level: Int, result: WarmClothingPlan,
        shorts: Boolean = false, shell: Boolean = true,
        hands: Boolean = false, band: Boolean = false
    ) = assertEquals(WarmClothingPlan(level, shorts, shell,
        hands, band), result)

    @Test fun E01_cool() {
        expect(3, plan(14.9))
    }

    @Test fun E02_mild() {
        expect(2, plan(15.0))
    }

    @Test fun E03_longSleeve() {
        expect(1, plan(19.0))
    }

    @Test fun E04_noShell() {
        expect(1, plan(20.0), shell = false)
    }

    @Test fun E05_tee() {
        expect(0, plan(24.0), shell = false)
    }

    @Test fun E06_shorts() {
        expect(0, plan(25.0), shorts = true, shell = false)
    }

    @Test fun E07_deltaFour() {
        expect(2, plan(18.0, 14.0))
    }

    @Test fun E08_chill() {
        expect(3, plan(18.0, 13.9))
    }

    @Test fun E09_feelsLimit() {
        expect(1, plan(20.0, 15.0), shell = false)
    }

    @Test fun E10_warmLimit() {
        expect(1, plan(18.0, 24.0))
    }

    @Test fun E11_belowLimit() {
        expect(2, plan(17.9, 24.0))
    }

    @Test fun E12_fastWalk() {
        expect(0, plan(22.0, act = Activity.BRISK_WALK),
            shorts = true, shell = false)
    }

    @Test fun E13_noShorts() {
        expect(0, plan(21.9, act = Activity.BRISK_WALK),
            shell = false)
    }

    @Test fun E14_run() {
        expect(0, plan(16.0, act = Activity.RUN))
    }

    @Test fun E15_floor() {
        expect(0, plan(26.0, act = Activity.RUN),
            shorts = true, shell = false)
    }

    @Test fun E16_wind() {
        expect(3, plan(12.0, 6.0, wind = 4.0), hands = true)
    }

    @Test fun E17_gust() {
        expect(2, plan(12.0, 6.0, Activity.RUN, gust = 8.0),
            band = true)
    }

    @Test fun E18_bike() {
        expect(3, plan(12.0, 6.0, Activity.BIKE),
            hands = true, band = true)
    }

    @Test fun E19_calm() {
        expect(3, plan(12.0, 6.0, wind = 3.9, gust = 7.9))
    }

    @Test fun E20_airLimit() {
        expect(3, plan(13.0, 6.0, wind = 4.0))
    }

    @Test fun E21_indexLimit() {
        expect(3, plan(12.0, 7.0, wind = 4.0))
    }

    @Test fun E22_training() {
        expect(3, plan(12.0, 6.0, Activity.WORKOUT, 4.0),
            hands = true, band = true)
    }

    @Test fun E23_laterWind() {
        expect(3, plan(12.0, 9.0, Activity.BRISK_WALK,
            next = WeatherPoint(3600, 16.0, 6.0, 60, 4.0,
                5.0, 0.0, 0, 30, 2)), hands = true, band = true)
    }

    @Test fun E24_warmShell() {
        expect(2, plan(20.0, 14.0))
    }
}
