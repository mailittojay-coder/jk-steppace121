package com.steppace.core

import java.time.LocalDate

data class DayPoint(
    val date: LocalDate,
    val steps: Int,
    val goal: Int,
    val distanceM: Double,
)

data class RangeSummary(
    val avgSteps: Int,
    val bestSteps: Int,
    val totalSteps: Long,
    val goalsHit: Int,
    val activeDays: Int,
)

object Stats {

    /** One point per day for the last [days] days ending today; missing days are zero. */
    fun series(
        records: Map<LocalDate, DayPoint>,
        today: LocalDate,
        days: Int,
        defaultGoal: Int,
    ): List<DayPoint> =
        (days - 1 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            records[d] ?: DayPoint(d, 0, defaultGoal, 0.0)
        }

    /** Longest run of consecutive days on which the goal was met. */
    fun longestStreak(metGoal: Map<LocalDate, Boolean>): Int {
        val dates = metGoal.filterValues { it }.keys.sorted()
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in dates) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            if (run > best) best = run
            prev = d
        }
        return best
    }

    /** Monday of the week containing [date]. */
    fun weekStart(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

    /** Steps from Monday of this week up to and including [today]. */
    fun weekSteps(records: Map<LocalDate, DayPoint>, today: LocalDate): Int {
        var sum = 0L
        var d = weekStart(today)
        while (!d.isAfter(today)) {
            sum += records[d]?.steps ?: 0
            d = d.plusDays(1)
        }
        return sum.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /** Average cadence over a stretch of walking. Needs at least a minute of activity to mean anything. */
    fun avgCadenceSpm(steps: Long, activeSeconds: Long): Double? =
        if (steps <= 0L || activeSeconds < 60L) null else steps * 60.0 / activeSeconds

    fun summarize(points: List<DayPoint>): RangeSummary {
        val active = points.filter { it.steps > 0 }
        return RangeSummary(
            avgSteps = if (active.isEmpty()) 0 else (active.sumOf { it.steps.toLong() } / active.size).toInt(),
            bestSteps = active.maxOfOrNull { it.steps } ?: 0,
            totalSteps = points.sumOf { it.steps.toLong() },
            goalsHit = points.count { it.steps > 0 && it.steps >= it.goal },
            activeDays = active.size,
        )
    }

    /**
     * Consecutive days on which the goal was met. If today's goal is not met yet the streak
     * is counted back from yesterday, so it does not reset to zero every morning.
     */
    fun currentStreak(metGoal: Map<LocalDate, Boolean>, today: LocalDate): Int {
        var day = if (metGoal[today] == true) today else today.minusDays(1)
        var count = 0
        while (metGoal[day] == true) {
            count++
            day = day.minusDays(1)
        }
        return count
    }
}

/** Hourly step buckets are stored as 24 comma-separated integers. */
object Hourly {
    fun encode(values: List<Int>): String = values.joinToString(",")

    fun encode(values: IntArray): String = values.joinToString(",")

    fun decode(text: String): IntArray {
        val out = IntArray(24)
        text.split(",").forEachIndexed { i, s ->
            if (i < 24) out[i] = s.trim().toIntOrNull() ?: 0
        }
        return out
    }
}
