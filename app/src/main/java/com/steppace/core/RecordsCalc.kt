package com.steppace.core

import java.time.LocalDate

/** The parts of a saved walk that records are computed from. */
data class WalkLite(
    val startedAtMs: Long,
    val distanceM: Double,
    val durationSec: Long,
    val avgPaceSecPerKm: Double?,
    val splitsSec: List<Int>,
    val splitUnitM: Double,
)

data class Records(
    val walkCount: Int = 0,
    val fastestAvgPace: WalkLite? = null,
    val fastestSplitPaceSecPerKm: Double? = null,
    val fastestSplitWalk: WalkLite? = null,
    val longestWalk: WalkLite? = null,
    val bestDay: DayPoint? = null,
    val bestWeekStart: LocalDate? = null,
    val bestWeekSteps: Int = 0,
    val longestStreak: Int = 0,
)

object RecordsCalc {
    fun compute(walks: List<WalkLite>, days: Map<LocalDate, DayPoint>): Records {
        val fastest = walks
            .filter { it.distanceM >= 1000.0 && it.avgPaceSecPerKm != null }
            .minByOrNull { it.avgPaceSecPerKm!! }

        var splitPace: Double? = null
        var splitWalk: WalkLite? = null
        for (w in walks) {
            if (w.splitUnitM <= 0.0) continue
            for (s in w.splitsSec) {
                if (s <= 0) continue
                val p = s / (w.splitUnitM / 1000.0)
                if (splitPace == null || p < splitPace) {
                    splitPace = p
                    splitWalk = w
                }
            }
        }

        val bestWeek = days.values
            .groupBy { Stats.weekStart(it.date) }
            .mapValues { (_, list) -> list.sumOf { it.steps } }
            .maxByOrNull { it.value }
            ?.takeIf { it.value > 0 }

        return Records(
            walkCount = walks.size,
            fastestAvgPace = fastest,
            fastestSplitPaceSecPerKm = splitPace,
            fastestSplitWalk = splitWalk,
            longestWalk = walks.maxByOrNull { it.distanceM },
            bestDay = days.values.filter { it.steps > 0 }.maxByOrNull { it.steps },
            bestWeekStart = bestWeek?.key,
            bestWeekSteps = bestWeek?.value ?: 0,
            longestStreak = Stats.longestStreak(days.mapValues { (_, p) -> p.steps > 0 && p.steps >= p.goal }),
        )
    }

    /** Which records the walk starting at [startedAtMs] holds. Empty until there are two walks to compare. */
    fun badgesFor(records: Records, startedAtMs: Long): List<String> {
        if (records.walkCount < 2) return emptyList()
        return buildList {
            if (records.fastestAvgPace?.startedAtMs == startedAtMs) add("Fastest average pace")
            if (records.fastestSplitWalk?.startedAtMs == startedAtMs) add("Fastest split")
            if (records.longestWalk?.startedAtMs == startedAtMs) add("Longest walk")
        }
    }
}
