package com.steppace.core

/** Daily-goal milestones that get a sound and a notification. */
object Milestones {
    val PERCENTS = listOf(50, 100)

    /** Which milestones a step increase from [before] to [after] crossed, in ascending order. */
    fun crossed(before: Int, after: Int, goal: Int): List<Int> {
        if (goal <= 0 || after <= before) return emptyList()
        return PERCENTS.filter { pct ->
            val threshold = (goal * pct + 99) / 100 // round up
            before < threshold && after >= threshold
        }
    }
}
