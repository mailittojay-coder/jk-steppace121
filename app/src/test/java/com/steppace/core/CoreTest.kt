package com.steppace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalcTest {
    @Test
    fun manualStrideWins() {
        assertEquals(0.8, Calc.strideLengthM(170, 120.0, 0.8, true), 1e-9)
    }

    @Test
    fun flatStrideFromHeight() {
        assertEquals(1.70 * 0.415, Calc.strideLengthM(170, null, null, false), 1e-9)
    }

    @Test
    fun strideGrowsWithCadence() {
        val slow = Calc.strideLengthM(170, 80.0, null, true)
        val fast = Calc.strideLengthM(170, 140.0, null, true)
        assertTrue(fast > slow)
    }

    @Test
    fun paceFromSpeed() {
        // 1.25 m/s is 4.5 km/h, which is 800 s/km (13:20).
        assertEquals(800.0, Calc.paceSecPerKm(1.25)!!, 1e-9)
        assertNull(Calc.paceSecPerKm(0.1))
        assertNull(Calc.paceSecPerKm(9.0))
    }

    @Test
    fun caloriesScaleWithWeightAndTime() {
        val a = Calc.netKcal(1.4, 70, 3600.0)
        val b = Calc.netKcal(1.4, 140, 3600.0)
        assertEquals(a * 2, b, 1e-9)
        assertTrue(a > 100 && a < 300)
    }
}

class PaceEstimatorTest {
    @Test
    fun steadyWalkGivesExpectedCadence() {
        val p = PaceEstimator()
        // 2 steps per second = 120 steps/min.
        var t = 0L
        repeat(20) {
            p.onSteps(1, t)
            t += 500
        }
        val c = p.cadenceSpm
        assertNotNull(c)
        assertEquals(120.0, c!!, 6.0)
    }

    @Test
    fun decaysToNullWhenStopped() {
        val p = PaceEstimator()
        var t = 0L
        repeat(20) {
            p.onSteps(1, t)
            t += 500
        }
        assertNotNull(p.update(t))
        assertNull(p.update(t + 10_000))
    }

    @Test
    fun tooFewStepsGiveNothing() {
        val p = PaceEstimator()
        p.onSteps(1, 0)
        p.onSteps(1, 600)
        assertNull(p.cadenceSpm)
    }

    @Test
    fun pauseResetsWindow() {
        val p = PaceEstimator()
        var t = 0L
        repeat(15) { p.onSteps(1, t); t += 500 }
        t += 20_000
        p.onSteps(1, t)
        assertNull(p.cadenceSpm)
    }
}

class SessionStateTest {
    private fun fresh(unit: Double = 1000.0) =
        SessionState(startedAtMs = 0L, segmentStartElapsed = 0L, splitUnitM = unit)

    @Test
    fun movingTimeExcludesPauses() {
        var s = fresh()
        s = s.copy(accumulatedMs = s.movingMs(10_000), segmentStartElapsed = null)
        assertEquals(10_000L, s.movingMs(500_000))
        s = s.copy(segmentStartElapsed = 100_000)
        assertEquals(15_000L, s.movingMs(105_000))
    }

    @Test
    fun ignoresStepsWhilePaused() {
        val s = fresh().copy(segmentStartElapsed = null)
        val after = s.applySteps(5, 4.0, 1.0, 600.0, 1000)
        assertEquals(0, after.steps)
    }

    @Test
    fun recordsSplitsAtEachBoundary() {
        var s = fresh()
        // 1.2 km after 600 s, then 2.1 km after 1100 s.
        s = s.applySteps(100, 1200.0, 50.0, 500.0, 600_000)
        assertEquals(listOf(600), s.splitsSec)
        s = s.applySteps(100, 900.0, 40.0, 500.0, 1_100_000)
        assertEquals(listOf(600, 500), s.splitsSec)
    }

    @Test
    fun bestPaceNeedsEnoughSteps() {
        var s = fresh()
        s = s.applySteps(5, 3.0, 0.1, 300.0, 3000)
        assertNull(s.bestPaceSecPerKm)
        s = s.applySteps(20, 14.0, 0.5, 420.0, 12_000)
        assertEquals(420.0, s.bestPaceSecPerKm!!, 1e-9)
        s = s.applySteps(20, 14.0, 0.5, 500.0, 24_000)
        assertEquals(420.0, s.bestPaceSecPerKm!!, 1e-9)
    }

    @Test
    fun codecRoundTrips() {
        val s = SessionState(
            startedAtMs = 123L,
            accumulatedMs = 4567L,
            segmentStartElapsed = null,
            steps = 99,
            distanceM = 70.25,
            calories = 3.5,
            bestPaceSecPerKm = 480.0,
            splitsSec = listOf(610, 590),
            lastSplitMovingMs = 1_200_000L,
            splitUnitM = 1609.344,
        )
        assertEquals(s, SessionCodec.decode(SessionCodec.encode(s)))

        val running = s.copy(segmentStartElapsed = 42L, bestPaceSecPerKm = null, splitsSec = emptyList())
        assertEquals(running, SessionCodec.decode(SessionCodec.encode(running)))
    }

    @Test
    fun codecRejectsGarbage() {
        assertNull(SessionCodec.decode(null))
        assertNull(SessionCodec.decode(""))
        assertNull(SessionCodec.decode("1|2|3"))
        assertNull(SessionCodec.decode("a|b|c|d|e|f|g|h|i|j"))
    }
}

class StatsTest {
    private val today = LocalDate.of(2026, 12, 10)

    private fun pt(daysAgo: Int, steps: Int, goal: Int = 8000) =
        DayPoint(today.minusDays(daysAgo.toLong()), steps, goal, steps * 0.7)

    @Test
    fun seriesFillsMissingDaysWithZero() {
        val records = mapOf(today to pt(0, 5000), today.minusDays(2) to pt(2, 9000))
        val s = Stats.series(records, today, 4, 8000)
        assertEquals(4, s.size)
        assertEquals(today.minusDays(3), s.first().date)
        assertEquals(today, s.last().date)
        assertEquals(listOf(0, 9000, 0, 5000), s.map { it.steps })
    }

    @Test
    fun summaryIgnoresEmptyDaysForAverage() {
        val sum = Stats.summarize(listOf(pt(3, 0), pt(2, 10_000), pt(1, 6000), pt(0, 8000)))
        assertEquals(8000, sum.avgSteps)
        assertEquals(10_000, sum.bestSteps)
        assertEquals(24_000L, sum.totalSteps)
        assertEquals(2, sum.goalsHit)
        assertEquals(3, sum.activeDays)
    }

    @Test
    fun streakSurvivesAnUnfinishedToday() {
        val met = mapOf(
            today.minusDays(1) to true,
            today.minusDays(2) to true,
            today.minusDays(3) to false,
        )
        assertEquals(2, Stats.currentStreak(met, today))
        assertEquals(3, Stats.currentStreak(met + (today to true), today))
        assertEquals(0, Stats.currentStreak(emptyMap(), today))
    }

    @Test
    fun hourlyCodecHandlesShortAndBadInput() {
        val decoded = Hourly.decode("1,2,x,4")
        assertEquals(24, decoded.size)
        assertEquals(listOf(1, 2, 0, 4), decoded.take(4))
        assertEquals("1,2,3", Hourly.encode(listOf(1, 2, 3)))
    }
}

class AvgCadenceTest {
    @Test
    fun averageIsStepsPerActiveMinute() {
        // 6000 steps in 50 active minutes = 120 steps/min.
        assertEquals(120.0, Stats.avgCadenceSpm(6000, 3000)!!, 1e-9)
    }

    @Test
    fun needsAMinuteOfActivity() {
        assertNull(Stats.avgCadenceSpm(100, 59))
        assertNull(Stats.avgCadenceSpm(0, 600))
        assertNotNull(Stats.avgCadenceSpm(100, 60))
    }
}

class WeekAndCsvTest {
    // Thursday 10 Dec 2026, so the week began on Monday 7 Dec.
    private val today = LocalDate.of(2026, 12, 10)

    private fun pt(date: LocalDate, steps: Int) = DayPoint(date, steps, 8000, 0.0)

    @Test
    fun weekStartIsMonday() {
        assertEquals(LocalDate.of(2026, 12, 7), Stats.weekStart(today))
        assertEquals(LocalDate.of(2026, 12, 7), Stats.weekStart(LocalDate.of(2026, 12, 7)))
        assertEquals(LocalDate.of(2026, 12, 7), Stats.weekStart(LocalDate.of(2026, 12, 13)))
    }

    @Test
    fun weekStepsCountsOnlyThisWeekUpToToday() {
        val records = listOf(
            pt(LocalDate.of(2026, 12, 6), 9999), // last Sunday: excluded
            pt(LocalDate.of(2026, 12, 7), 1000),
            pt(LocalDate.of(2026, 12, 9), 2000),
            pt(today, 500),
            pt(LocalDate.of(2026, 12, 11), 7777), // future: excluded
        ).associateBy { it.date }
        assertEquals(3500, Stats.weekSteps(records, today))
        assertEquals(0, Stats.weekSteps(emptyMap(), today))
    }

    @Test
    fun csvEscapesSpecialCharacters() {
        assertEquals("plain", Csv.escape("plain"))
        assertEquals("\"a,b\"", Csv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.escape("say \"hi\""))
        assertEquals("", Csv.escape(null))
        assertEquals("1.500", Csv.escape(1.5))
        assertEquals("", Csv.escape(Double.NaN))
    }

    @Test
    fun csvBuildsHeaderAndRows() {
        val text = Csv.build(listOf("a", "b"), listOf(listOf(1, "x,y"), listOf(null, 2.0)))
        assertEquals("a,b\r\n1,\"x,y\"\r\n,2.000\r\n", text)
    }
}

class V12Test {
    private val d0 = LocalDate.of(2026, 12, 7)

    @Test
    fun paceSamplesRecordedPerTenSecondSlot() {
        var s = SessionState(startedAtMs = 0L, segmentStartElapsed = 0L)
        s = s.applySteps(10, 7.0, 0.4, 600.0, 25_000)
        assertEquals(listOf(0, 0, 600), s.paceSamples)
        s = s.applySteps(10, 7.0, 0.4, 590.0, 26_000)
        assertEquals(listOf(0, 0, 590), s.paceSamples)
        s = s.applySteps(10, 7.0, 0.4, 580.0, 31_000)
        assertEquals(listOf(0, 0, 590, 580), s.paceSamples)
    }

    @Test
    fun codecKeepsSamplesAndAcceptsLegacy() {
        val s = SessionState(startedAtMs = 5L, segmentStartElapsed = 9L, paceSamples = listOf(0, 640, 630))
        assertEquals(s, SessionCodec.decode(SessionCodec.encode(s)))
        val legacy = "1|2|-|3|4.5|1.0|-|-|0|1000.0"
        val d = SessionCodec.decode(legacy)
        assertNotNull(d)
        assertEquals(emptyList<Int>(), d!!.paceSamples)
    }

    @Test
    fun paceZones() {
        assertEquals(PaceZone.ON_PACE, Pace.zone(600.0, 600))
        assertEquals(PaceZone.ON_PACE, Pace.zone(655.0, 600))
        assertEquals(PaceZone.TOO_SLOW, Pace.zone(670.0, 600))
        assertEquals(PaceZone.TOO_FAST, Pace.zone(530.0, 600))
    }

    @Test
    fun coachWaitsThenAlertsThenRepeatsSlowly() {
        val c = PaceCoach(outsideMs = 10_000, repeatMs = 30_000)
        assertNull(c.check(0, 700.0, 600, true))
        assertNull(c.check(5_000, 700.0, 600, true))
        assertEquals(PaceAlert.TOO_SLOW, c.check(10_000, 700.0, 600, true))
        assertNull(c.check(20_000, 700.0, 600, true))
        assertEquals(PaceAlert.TOO_SLOW, c.check(40_000, 700.0, 600, true))
    }

    @Test
    fun coachResetsWhenBackOnPaceOrInactive() {
        val c = PaceCoach(outsideMs = 10_000, repeatMs = 30_000)
        assertNull(c.check(0, 700.0, 600, true))
        assertNull(c.check(5_000, 600.0, 600, true))
        assertNull(c.check(12_000, 700.0, 600, true))
        assertNull(c.check(15_000, 700.0, 0, true))
        assertNull(c.check(30_000, 700.0, 600, false))
        assertNull(c.check(31_000, null, 600, true))
    }

    @Test
    fun reminderRules() {
        val evening = java.time.LocalTime.of(19, 30)
        assertTrue(Reminders.shouldNudgeEvening(evening, 3000, 8000, false))
        assertTrue(!Reminders.shouldNudgeEvening(evening, 7000, 8000, false))
        assertTrue(!Reminders.shouldNudgeEvening(evening, 3000, 8000, true))
        assertTrue(!Reminders.shouldNudgeEvening(java.time.LocalTime.of(15, 0), 3000, 8000, false))
        assertTrue(Reminders.shouldNudgeInactivity(java.time.LocalTime.of(14, 0), 61, false))
        assertTrue(!Reminders.shouldNudgeInactivity(java.time.LocalTime.of(23, 0), 90, false))
        assertTrue(!Reminders.shouldNudgeInactivity(java.time.LocalTime.of(14, 0), 30, false))
        assertTrue(Reminders.isWeeklySummaryTime(LocalDate.of(2026, 12, 13), java.time.LocalTime.of(19, 5)))
        assertTrue(!Reminders.isWeeklySummaryTime(LocalDate.of(2026, 12, 12), java.time.LocalTime.of(19, 5)))
    }

    @Test
    fun weeklySummaryNumbers() {
        val pts = (0L..6L).map { DayPoint(d0.plusDays(it), if (it == 2L) 12_000 else 6000, 8000, 0.0) }
        val w = Reminders.weeklySummary(pts, 56_000)
        assertEquals(48_000L, w.totalSteps)
        assertEquals(6857, w.avgPerDay)
        assertEquals(d0.plusDays(2), w.bestDay)
        assertEquals(85, w.percentOfGoal)
        assertEquals(1, w.daysGoalMet)
    }

    @Test
    fun recordsAndBadges() {
        val a = WalkLite(1L, 3000.0, 1800, 600.0, listOf(610, 590, 600), 1000.0)
        val b = WalkLite(2L, 5000.0, 2700, 540.0, listOf(560, 520, 540, 540, 540), 1000.0)
        val days = mapOf(
            d0 to DayPoint(d0, 9000, 8000, 0.0),
            d0.plusDays(1) to DayPoint(d0.plusDays(1), 9500, 8000, 0.0),
            d0.plusDays(3) to DayPoint(d0.plusDays(3), 4000, 8000, 0.0),
        )
        val r = RecordsCalc.compute(listOf(a, b), days)
        assertEquals(2, r.walkCount)
        assertEquals(2L, r.fastestAvgPace!!.startedAtMs)
        assertEquals(520.0, r.fastestSplitPaceSecPerKm!!, 1e-9)
        assertEquals(2L, r.longestWalk!!.startedAtMs)
        assertEquals(9500, r.bestDay!!.steps)
        assertEquals(d0, r.bestWeekStart)
        assertEquals(22_500, r.bestWeekSteps)
        assertEquals(2, r.longestStreak)
        assertEquals(listOf("Fastest average pace", "Fastest split", "Longest walk"), RecordsCalc.badgesFor(r, 2L))
        assertEquals(emptyList<String>(), RecordsCalc.badgesFor(r, 1L))
        assertEquals(emptyList<String>(), RecordsCalc.badgesFor(RecordsCalc.compute(listOf(a), days), 1L))
    }

    @Test
    fun csvParseRoundTrip() {
        val rows = listOf(listOf<Any?>(1, "a,b", "say \"hi\""), listOf<Any?>(null, 2.5, "x"))
        val text = Csv.build(listOf("h1", "h2", "h3"), rows)
        val parsed = Csv.parse("\uFEFF" + text)
        assertEquals(listOf("h1", "h2", "h3"), parsed[0])
        assertEquals(listOf("1", "a,b", "say \"hi\""), parsed[1])
        assertEquals(listOf("", "2.500", "x"), parsed[2])
        assertEquals(3, parsed.size)
        assertEquals(listOf(listOf("a", "b")), Csv.parse("a,b"))
    }

    @Test
    fun imperialHeightAndWeight() {
        assertEquals("5 ft 7 in", Format.height(170, UnitSystem.IMPERIAL))
        assertEquals("170 cm", Format.height(170, UnitSystem.METRIC))
        assertEquals(173, Format.stepHeightCm(170, 1, UnitSystem.IMPERIAL))
        assertEquals(171, Format.stepHeightCm(170, 1, UnitSystem.METRIC))
        assertEquals("154 lb", Format.weight(70, UnitSystem.IMPERIAL))
    }

    @Test
    fun longestStreakFindsBestRun() {
        val m = mapOf(
            d0 to true, d0.plusDays(1) to true, d0.plusDays(2) to false,
            d0.plusDays(3) to true, d0.plusDays(4) to true, d0.plusDays(5) to true,
        )
        assertEquals(3, Stats.longestStreak(m))
        assertEquals(0, Stats.longestStreak(emptyMap()))
    }
}

class MilestonesTest {
    @Test
    fun crossingHalfAndFull() {
        assertEquals(emptyList<Int>(), Milestones.crossed(0, 100, 8000))
        assertEquals(listOf(50), Milestones.crossed(3999, 4000, 8000))
        assertEquals(emptyList<Int>(), Milestones.crossed(4000, 4100, 8000))
        assertEquals(listOf(100), Milestones.crossed(7990, 8010, 8000))
        assertEquals(listOf(50, 100), Milestones.crossed(0, 9000, 8000))
    }

    @Test
    fun oddGoalsRoundUp() {
        assertEquals(emptyList<Int>(), Milestones.crossed(0, 4000, 8001))
        assertEquals(listOf(50), Milestones.crossed(4000, 4001, 8001))
    }

    @Test
    fun ignoresBadInput() {
        assertEquals(emptyList<Int>(), Milestones.crossed(5000, 5000, 8000))
        assertEquals(emptyList<Int>(), Milestones.crossed(9000, 100, 8000))
        assertEquals(emptyList<Int>(), Milestones.crossed(0, 100, 0))
    }
}

class FormatTest {
    @Test
    fun paceFormatting() {
        assertEquals("10:00", Format.pace(600.0, UnitSystem.METRIC))
        assertEquals("16:06", Format.pace(600.0, UnitSystem.IMPERIAL))
        assertEquals("--:--", Format.pace(null, UnitSystem.METRIC))
        assertEquals("--:--", Format.pace(Double.POSITIVE_INFINITY, UnitSystem.METRIC))
    }

    @Test
    fun durationFormatting() {
        assertEquals("05:09", Format.duration(309))
        assertEquals("1:02:05", Format.duration(3725))
        assertEquals("00:00", Format.duration(-4))
        assertEquals("1h 23m", Format.activeTime(83 * 60L))
        assertEquals("7m", Format.activeTime(7 * 60L))
    }

    @Test
    fun distanceAndSpeed() {
        assertEquals("1.61", Format.distance(1609.344, UnitSystem.METRIC))
        assertEquals("1.00", Format.distance(1609.344, UnitSystem.IMPERIAL))
        assertEquals("5.0", Format.speed(1.3889, UnitSystem.METRIC))
    }
}
