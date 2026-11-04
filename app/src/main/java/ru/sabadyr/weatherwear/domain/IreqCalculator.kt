package ru.sabadyr.weatherwear.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

data class ColdEnvironment(
    val airC: Double,
    val radiantC: Double,
    val airSpeed: Double,
    val humidity: Double,
    val metabolic: Double,
    val moisturePermeability: Double = 0.38,
)

data class InsulationNeed(val minimumClo: Double, val neutralClo: Double)

/**
 * Dry, steady-state IREQ equations, not the educational fixed-temperature example.
 * Equations and reference: d'Ambrosio Alfano et al. (2025), Appendix B.1/B.2,
 * https://doi.org/10.3390/ijerph22081188 (CC BY 4.0).
 * Independent bounded bisection replaces the reference's unbounded step search.
 * Does not calculate rain penetration, solar geometry, body temperatures or safe exposure time.
 */
class IreqCalculator {
    fun calculate(environment: ColdEnvironment): InsulationNeed? {
        require(supports(environment)) { "Условия вне области расчёта IREQ" }
        val minimum = solve(environment, minimal = true) ?: return null
        val neutral = solve(environment, minimal = false) ?: return null
        return InsulationNeed(minimum, neutral)
    }

    fun supports(e: ColdEnvironment): Boolean =
        e.airC.isFinite() && e.airC in -50.0..10.0 &&
            e.radiantC.isFinite() && e.radiantC in -50.0..50.0 &&
            e.airSpeed.isFinite() && e.airSpeed in 0.4..18.0 &&
            e.humidity.isFinite() && e.humidity in 0.0..100.0 &&
            e.metabolic.isFinite() && e.metabolic in 58.0..400.0 &&
            e.moisturePermeability.isFinite() && e.moisturePermeability in 0.1..1.0

    private fun solve(e: ColdEnvironment, minimal: Boolean): Double? {
        val skin = if (minimal) 33.34 - 0.0354 * e.metabolic else 35.7 - 0.0285 * e.metabolic
        val wetness = if (minimal) 0.06 else 0.001 * e.metabolic
        val movement = (0.0052 * (e.metabolic - 58)).coerceIn(0.0, 0.7)
        val airInsulation = boundaryInsulation(e.airSpeed, movement)
        val vapor = e.humidity / 100 * saturation(e.airC, ice = e.airC < 0)
        val exhaled = 29 + 0.2 * e.airC
        val breathing = 0.0173 * e.metabolic * (saturation(exhaled) - vapor) +
            0.0014 * e.metabolic * (exhaled - e.airC)

        fun residual(insulation: Double): Double {
            val area = 1 + 1.97 * insulation
            val evaporationResistance = 0.06 / e.moisturePermeability * (airInsulation / area + insulation)
            val evaporation = wetness * (saturation(skin) - vapor) / evaporationResistance
            val dry = e.metabolic - breathing - evaporation
            val surface = skin - insulation * dry
            val a = surface + 273
            val b = e.radiantC + 273
            // Factored fourth-power difference: finite even when surface == radiantC.
            val hr = 5.67e-8 * 0.97 * 0.77 * (a + b) * (a * a + b * b)
            val radiative = area * hr * (surface - e.radiantC)
            val convective = area * (1 / airInsulation - hr) * (surface - e.airC)
            return dry - radiative - convective
        }

        val atZero = residual(0.0)
        if (!atZero.isFinite()) return null
        if (atZero >= 0) return 0.0 // No positive insulation requirement under this criterion.
        var low = 0.0
        var high = 10 * CLO
        val atHigh = residual(high)
        if (!atHigh.isFinite() || atHigh < 0) return null
        repeat(80) {
            val middle = (low + high) / 2
            val balance = residual(middle)
            if (!balance.isFinite()) return null
            if (abs(balance) <= 1e-6) return middle / CLO
            if (balance > 0) high = middle else low = middle
        }
        return ((low + high) / 2 / CLO).takeIf { it.isFinite() }
    }

    /** Resultant intrinsic insulation; never compare static clo directly to IREQ.
     * Same reference, equations 7–10 / B.3, with a bounded solution for the area factor.
     * The model's activity-derived movement is an approximation for non-walking activity.
     */
    fun resultantClo(staticClo: Double, airPermeability: Double, e: ColdEnvironment): Double? {
        require(supports(e))
        require(staticClo.isFinite() && staticClo in 0.0..6.0)
        require(airPermeability.isFinite() && airPermeability in 1.0..200.0)
        val movement = (0.0052 * (e.metabolic - 58)).coerceIn(0.0, 1.2)
        val air = boundaryInsulation(e.airSpeed, movement)
        val correction = 0.54 * exp(0.075 * ln(airPermeability) - 0.15 * e.airSpeed - 0.22 * movement) -
            0.06 * ln(airPermeability) + 0.5
        fun residual(resultant: Double): Double {
            val area = 1 + 1.97 * resultant
            return resultant - ((staticClo * CLO + 0.085 / area) * correction - air / area)
        }
        if (residual(0.0) >= 0) return 0.0
        var low = 0.0
        var high = 6 * CLO
        if (residual(high) < 0) return null
        repeat(60) {
            val middle = (low + high) / 2
            if (residual(middle) > 0) high = middle else low = middle
        }
        return ((low + high) / 2 / CLO).takeIf { it.isFinite() }
    }

    private fun saturation(t: Double, ice: Boolean = false): Double =
        if (ice) 0.6105 * exp(21.875 * t / (265.5 + t))
        else 0.1333 * exp(18.6686 - 4030.183 / (t + 235))

    private fun boundaryInsulation(speed: Double, movement: Double) =
        0.092 * exp(-0.15 * speed - 0.22 * movement) - 0.0045

    companion object { const val CLO = 0.155 }
}
