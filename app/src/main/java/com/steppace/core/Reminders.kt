package com.steppace.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

data class WeeklySummary(
    val totalSteps: Long,
    val avgPerDay: Int,
    val bestDay: LocalDate?,
    val bestSteps: Int,
    val percentOfGoal: Int,
    val daysGoalMet: Int,
)

/** Pure rules for when a reminder should fire; the service does the posting. */
object Reminders {
    private val EVENING_START: LocalTime = LocalTime.of(19, 0)
    private val EVENING_END: LocalTime = LocalTime.of(22, 0)
    private val DAY_START: LocalTime = LocalTime.of(9, 0)
    private val DAY_END: LocalTime = LocalTime.of(21, 0)

    /** Once in the evening, if the user is well short of the daily goal. */
    fun shouldNudgeEvening(now: LocalTime, steps: Int, goal: Int, alreadySentToday: Boolean): Boolean =
        !alreadySentToday && goal > 0 &&
            !now.isBefore(EVENING_START) && now.isBefore(EVENING_END) &&
            steps < (goal * 0.7).toInt()

    /** After an hour without steps during waking hours; once per still period. */
    fun shouldNudgeInactivity(now: LocalTime, minutesStill: Long, alreadyNudged: Boolean): Boolean =
        !alreadyNudged && minutesStill >= 60L &&
            !now.isBefore(DAY_START) && now.isBefore(DAY_END)

    fun isWeeklySummaryTime(date: LocalDate, time: LocalTime): Boolean =
        date.dayOfWeek == DayOfWeek.SUNDAY && !time.isBefore(EVENING_START)

    /** [points] are the days of one week. */
    fun weeklySummary(points: List<DayPoint>, weeklyGoal: Int): WeeklySummary {
        val total = points.sumOf { it.steps.toLong() }
        val best = points.maxByOrNull { it.steps }?.takeIf { it.steps > 0 }
        return WeeklySummary(
            totalSteps = total,
            avgPerDay = (total / points.size.coerceAtLeast(1)).toInt(),
            bestDay = best?.date,
            bestSteps = best?.steps ?: 0,
            percentOfGoal = if (weeklyGoal > 0) (total * 100 / weeklyGoal).toInt() else 0,
            daysGoalMet = points.count { it.steps > 0 && it.steps >= it.goal },
        )
    }
}
