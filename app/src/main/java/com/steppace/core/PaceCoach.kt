package com.steppace.core

enum class PaceZone { ON_PACE, TOO_SLOW, TOO_FAST }

enum class PaceAlert { TOO_SLOW, TOO_FAST }

object Pace {
    /** Pace within this fraction of the target counts as on pace. */
    const val BAND = 0.10

    fun zone(paceSecPerKm: Double, targetSecPerKm: Int): PaceZone {
        val t = targetSecPerKm.toDouble()
        return when {
            paceSecPerKm > t * (1 + BAND) -> PaceZone.TOO_SLOW
            paceSecPerKm < t * (1 - BAND) -> PaceZone.TOO_FAST
            else -> PaceZone.ON_PACE
        }
    }
}

/**
 * Decides when to buzz the user during a walk. An alert fires only after the pace has stayed
 * outside the target band for [outsideMs], and at most once per [repeatMs].
 */
class PaceCoach(
    private val outsideMs: Long = 10_000L,
    private val repeatMs: Long = 30_000L,
) {
    private var outsideSince = -1L
    private var lastZone: PaceZone? = null
    private var lastAlert = Long.MIN_VALUE / 2

    fun reset() {
        outsideSince = -1L
        lastZone = null
    }

    fun check(nowMs: Long, paceSecPerKm: Double?, targetSecPerKm: Int, active: Boolean): PaceAlert? {
        if (!active || targetSecPerKm <= 0 || paceSecPerKm == null) {
            reset()
            return null
        }
        val zone = Pace.zone(paceSecPerKm, targetSecPerKm)
        if (zone == PaceZone.ON_PACE) {
            reset()
            return null
        }
        if (outsideSince < 0L || zone != lastZone) {
            outsideSince = nowMs
            lastZone = zone
            return null
        }
        if (nowMs - outsideSince >= outsideMs && nowMs - lastAlert >= repeatMs) {
            lastAlert = nowMs
            return if (zone == PaceZone.TOO_SLOW) PaceAlert.TOO_SLOW else PaceAlert.TOO_FAST
        }
        return null
    }
}
