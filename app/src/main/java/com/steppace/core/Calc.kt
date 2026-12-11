package com.steppace.core

import kotlin.math.max

enum class UnitSystem { METRIC, IMPERIAL }

/**
 * Pure maths for turning step events into distance, speed, pace and calories.
 * No Android dependencies, so it is unit-testable on the JVM.
 */
object Calc {
    const val METERS_PER_MILE = 1609.344
    const val MIN_SPEED_MPS = 0.3
    const val MAX_SPEED_MPS = 7.0
    const val DEFAULT_CADENCE_SPM = 100.0

    /**
     * Step length in metres.
     *
     * - A manual (calibrated) stride always wins.
     * - Otherwise stride = height x factor. With [autoAdjust] the factor grows with cadence
     *   (people take longer steps when they walk faster); without it a flat 0.415 is used.
     */
    fun strideLengthM(
        heightCm: Int,
        cadenceSpm: Double?,
        manualM: Double?,
        autoAdjust: Boolean,
    ): Double {
        if (manualM != null && manualM > 0.0) return manualM
        val heightM = heightCm / 100.0
        val factor = if (autoAdjust && cadenceSpm != null) {
            (0.30 + 0.0012 * cadenceSpm).coerceIn(0.38, 0.62)
        } else {
            0.415
        }
        return heightM * factor
    }

    fun speedMps(cadenceSpm: Double, strideM: Double): Double = cadenceSpm / 60.0 * strideM

    /** Seconds per kilometre, or null when the speed is outside a believable walking/running range. */
    fun paceSecPerKm(speedMps: Double): Double? =
        if (speedMps < MIN_SPEED_MPS || speedMps > MAX_SPEED_MPS) null else 1000.0 / speedMps

    /** Approximate MET values (Compendium of Physical Activities) bucketed by speed. */
    fun met(speedMps: Double): Double {
        val kmh = speedMps * 3.6
        return when {
            kmh < 2.0 -> 2.0
            kmh < 3.2 -> 2.5
            kmh < 4.0 -> 2.8
            kmh < 4.8 -> 3.0
            kmh < 5.6 -> 3.5
            kmh < 6.4 -> 4.3
            kmh < 7.2 -> 5.0
            kmh < 8.0 -> 7.0
            kmh < 9.7 -> 8.3
            kmh < 11.3 -> 9.8
            else -> 11.0
        }
    }

    /** Net (above resting) kilocalories for [seconds] of movement at [speedMps]. */
    fun netKcal(speedMps: Double, weightKg: Int, seconds: Double): Double =
        max(0.0, met(speedMps) - 1.0) * weightKg * (seconds / 3600.0)
}
