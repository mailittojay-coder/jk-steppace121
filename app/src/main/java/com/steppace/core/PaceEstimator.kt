package com.steppace.core

/**
 * Estimates walking cadence (steps per minute) from a stream of step events.
 *
 * It keeps a sliding window of recent step samples and computes steps / time over that
 * window. The value is smoothed with an exponential moving average, and falls back to null
 * (stationary) when steps stop arriving. Feed it with [onSteps] and call [update] about once
 * a second so the estimate decays to null when the user stops.
 */
class PaceEstimator(
    private val windowMs: Long = 12_000L,
    private val staleMs: Long = 3_000L,
    private val minSpanMs: Long = 2_000L,
    private val minSteps: Int = 4,
    private val alpha: Double = 0.4,
) {
    private class Sample(val tMs: Long, val steps: Int)

    private val samples = ArrayDeque<Sample>()

    var cadenceSpm: Double? = null
        private set

    fun reset() {
        samples.clear()
        cadenceSpm = null
    }

    fun onSteps(count: Int, tMs: Long) {
        if (count <= 0) return
        // After a pause, start a fresh window so the idle gap does not drag cadence down.
        if (samples.isNotEmpty() && tMs - samples.last().tMs > staleMs) {
            samples.clear()
            cadenceSpm = null
        }
        samples.addLast(Sample(tMs, count))
        update(tMs)
    }

    fun update(nowMs: Long): Double? {
        while (samples.isNotEmpty() && nowMs - samples.first().tMs > windowMs) {
            samples.removeFirst()
        }
        val raw = rawCadence(nowMs)
        val previous = cadenceSpm
        cadenceSpm = when {
            raw == null -> null
            previous == null -> raw
            else -> previous + alpha * (raw - previous)
        }
        return cadenceSpm
    }

    private fun rawCadence(nowMs: Long): Double? {
        if (samples.size < 2) return null
        val first = samples.first()
        val last = samples.last()
        if (nowMs - last.tMs > staleMs) return null
        val span = last.tMs - first.tMs
        if (span < minSpanMs) return null

        var steps = 0
        var isFirst = true
        for (s in samples) {
            if (isFirst) {
                isFirst = false
                continue
            }
            steps += s.steps
        }
        if (steps < minSteps) return null

        val cadence = steps * 60_000.0 / span
        return if (cadence in 30.0..220.0) cadence else null
    }
}
