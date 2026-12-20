package ru.sabadyr.weatherwear.practice

import org.junit.Assert.*
import org.junit.Test
import ru.sabadyr.weatherwear.domain.*

class CityInputTest {
    private val city = City("t", "Таганрог", 47.2, 38.9)

    @Test fun A01_normal() {
        assertTrue(city.copy().isValid())
    }

    @Test fun A02_southWest() {
        assertTrue(city.copy(latitude = -90.0, longitude = -180.0).isValid())
    }

    @Test fun A03_northEast() {
        assertTrue(city.copy(latitude = 90.0, longitude = 180.0).isValid())
    }

    @Test fun A04_blankId() {
        assertFalse(city.copy(id = " ").isValid())
    }

    @Test fun A05_emptyName() {
        assertFalse(city.copy(name = "").isValid())
    }

    @Test fun A06_belowSouth() {
        assertFalse(city.copy(latitude = -90.01).isValid())
    }

    @Test fun A07_aboveNorth() {
        assertFalse(city.copy(latitude = 90.01).isValid())
    }

    @Test fun A08_belowWest() {
        assertFalse(city.copy(longitude = -180.01).isValid())
    }

    @Test fun A09_aboveEast() {
        assertFalse(city.copy(longitude = 180.01).isValid())
    }

    @Test fun A10_undefined() {
        assertFalse(city.copy(latitude = Double.NaN).isValid())
    }

    @Test fun A11_infinite() {
        assertFalse(city.copy(longitude = Double.POSITIVE_INFINITY).isValid())
    }

    @Test fun A12_badZone() {
        assertFalse(city.copy(timezone = "No/Zone").isValid())
    }

    @Test fun A13_utc() {
        assertTrue(city.copy(timezone = "UTC").isValid())
    }
}
