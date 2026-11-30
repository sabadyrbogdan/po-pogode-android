package ru.sabadyr.weatherwear.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BreakTimerTest {
    @Test fun `clock receives countdown seconds including an optional departure delay`() {
        assertEquals(3_600, breakTimerSeconds(60, 0))
        assertEquals(6_000, breakTimerSeconds(60, 40))
        assertEquals(86_400, breakTimerSeconds(1_380, 60))
        assertNull(breakTimerSeconds(1_381, 60))
        assertNull(breakTimerSeconds(1, 1_440))
        assertNull(breakTimerSeconds(0, 40))
        assertNull(breakTimerSeconds(null, 40))
    }

    @Test fun `minute fields allow exact values and reject invalid minutes`() {
        assertEquals(95, minutesFromFields("1", "35"))
        assertNull(minutesFromFields("1", "60"))
        assertNull(minutesFromFields("", "15"))
    }
}
