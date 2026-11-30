package ru.sabadyr.weatherwear.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.sabadyr.weatherwear.domain.ClothingCatalog

class GarmentIllustrationsTest {
    @Test fun `all clothes and accessories have an offline illustration`() {
        val missing = ClothingCatalog.items.filter { garmentPhoto(it.id) == null }.map { it.id }
        assertEquals(emptyList<String>(), missing)
    }
}
