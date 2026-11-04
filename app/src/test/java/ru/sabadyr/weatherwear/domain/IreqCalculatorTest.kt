package ru.sabadyr.weatherwear.domain

import org.junit.Assert.*
import org.junit.Test

class IreqCalculatorTest {
    private val calculator = IreqCalculator()
    private fun environment(temperature: Double = 5.0, wind: Double = 1.0, metabolic: Double = 90.0,
        humidity: Double = 50.0) = ColdEnvironment(temperature, temperature, wind, humidity, metabolic)

    @Test fun `matches the independent reference step search from published appendix B`() {
        // Recomputed with the authors' step algorithm, not this implementation's bisection.
        // d'Ambrosio Alfano et al. (2025), doi:10.3390/ijerph22081188, B.1/B.2.
        val fixtures = listOf(
            doubleArrayOf(5.0, 1.0, 50.0, 90.0, 2.17513967, 1.82415313),
            doubleArrayOf(0.0, 0.5, 50.0, 175.0, 1.11458602, 0.80591495),
            doubleArrayOf(-10.0, 3.0, 80.0, 115.0, 2.70963215, 2.37885816),
            doubleArrayOf(-20.0, 5.0, 50.0, 90.0, 4.44284839, 4.09487326),
            doubleArrayOf(5.0, 1.0, 50.0, 300.0, 0.29866717, 0.04109903),
        )
        fixtures.forEach { row ->
            val need = calculator.calculate(environment(row[0], row[1], row[3], row[2]))!!
            assertEquals(row[4], need.neutralClo, 0.001)
            assertEquals(row[5], need.minimumClo, 0.001)
        }
    }

    @Test fun `cold and reduced activity increase required insulation`() {
        val baseline = calculator.calculate(environment())!!.neutralClo
        assertTrue(calculator.calculate(environment(temperature = -10.0))!!.neutralClo > baseline)
        assertTrue(calculator.calculate(environment(metabolic = 70.0))!!.neutralClo > baseline)
        assertTrue(calculator.calculate(environment(metabolic = 175.0))!!.neutralClo < baseline)
    }

    @Test fun `wind reduces available insulation and protection preserves more of it`() {
        val calm = calculator.resultantClo(1.5, 100.0, environment(wind = 0.4))!!
        val windy = calculator.resultantClo(1.5, 100.0, environment(wind = 6.0))!!
        val protected = calculator.resultantClo(1.5, 5.0, environment(wind = 6.0))!!
        assertTrue(windy < calm)
        assertTrue(protected > windy)
    }

    @Test fun `valid input grid stays finite and minimum never exceeds neutral`() {
        for (temperature in listOf(-40.0, -10.0, 0.0, 10.0)) {
            for (wind in listOf(0.4, 3.0, 18.0)) {
                for (metabolic in listOf(70.0, 115.0, 230.0, 400.0)) {
                    val need = calculator.calculate(environment(temperature, wind, metabolic))
                    if (need != null) {
                        assertTrue(need.neutralClo.isFinite())
                        assertTrue(need.minimumClo.isFinite())
                        assertTrue(need.minimumClo >= 0)
                        assertTrue(need.neutralClo >= need.minimumClo)
                    }
                }
            }
        }
    }

    @Test fun `warm high activity can have zero minimum need without negative clo`() {
        val need = calculator.calculate(environment(metabolic = 400.0))!!
        assertEquals(0.0, need.minimumClo, 0.0)
        assertTrue(need.neutralClo > 0)
    }

    @Test fun `out of domain and nonfinite inputs are rejected rather than extrapolated`() {
        listOf(
            environment(temperature = 20.0), environment(temperature = -60.0),
            environment(wind = 0.0), environment(wind = 19.0),
            environment(metabolic = 450.0), environment(humidity = 120.0),
            environment(temperature = Double.NaN), environment(wind = Double.POSITIVE_INFINITY),
        ).forEach { bad ->
            assertFalse(calculator.supports(bad))
            assertThrows(IllegalArgumentException::class.java) { calculator.calculate(bad) }
        }
    }
}
