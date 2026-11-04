package ru.sabadyr.weatherwear.domain

import org.junit.Assert.*
import org.junit.Test

class CityTest {
    private val tokyo = City("geonames:1850147", "Токио", 35.68, 139.69, "Asia/Tokyo", "Токио", "Япония")

    @Test fun `searched city carries its own valid coordinates timezone and disambiguation`() {
        assertTrue(tokyo.isValid())
        assertEquals("Япония", tokyo.locationDetail)
        assertEquals("Токио, Япония", tokyo.displayName)
    }

    @Test fun `invalid location data is rejected instead of becoming a zero coordinate or Moscow timezone`() {
        listOf(tokyo.copy(latitude = Double.NaN), tokyo.copy(longitude = Double.POSITIVE_INFINITY),
            tokyo.copy(latitude = 91.0), tokyo.copy(longitude = -181.0), tokyo.copy(timezone = ""),
            tokyo.copy(timezone = "Unknown/City"), tokyo.copy(name = " "), tokyo.copy(id = ""))
            .forEach { assertFalse(it.isValid()) }
    }

    @Test fun `same name in different countries keeps distinct identifiers`() {
        val other = tokyo.copy(id = "geonames:123", country = "Другая страна", timezone = "Europe/London")
        assertTrue(other.isValid())
        assertNotEquals(tokyo.id, other.id)
        assertNotEquals(tokyo.displayName, other.displayName)
    }

    @Test fun `legacy built in cities remain valid and keep stable cache keys`() {
        assertEquals(listOf("taganrog", "rostov", "moscow", "petersburg"), cities.map { it.id })
        assertTrue(cities.all { it.isValid() && it.displayName == it.name })
    }

    @Test fun `searching a built in city reuses its cache key but not a distant namesake`() {
        val searched = City("geonames:524901", "Москва", 55.75222, 37.61556, "Europe/Moscow", "Москва", "Россия")
        assertEquals("moscow", canonicalCity(searched).id)
        assertEquals("Россия", canonicalCity(searched).country)
        val namesake = searched.copy(id = "geonames:other", latitude = 10.0, longitude = 20.0)
        assertEquals(namesake, canonicalCity(namesake))
    }
}
