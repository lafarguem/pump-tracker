package com.lafarguem.pumptracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class StatsTest {
    private val today = LocalDate.of(2026, 11, 26)
    private fun day(back: Long) = today.minusDays(back).toEpochDay()
    private fun stats(totals: Map<Long, Int>, range: StatsRange) = computeStats(totals, today, range, Locale.US)

    @Test
    fun emptyHistory() {
        val s = stats(emptyMap(), StatsRange.WEEK)
        assertEquals(7, s.bars.size)
        assertEquals(Change(0, 0), s.change)
        assertNull(s.change.label())
        assertEquals(0, s.currentStreak)
        assertEquals(0, s.longestStreak)
        assertEquals(0, s.activeDays)
        assertNull(s.bestDay)
    }

    @Test
    fun weekComparesWithTheSevenDaysBefore() {
        val s = stats(mapOf(day(0) to 50, day(6) to 20, day(7) to 40, day(13) to 10, day(14) to 999), StatsRange.WEEK)
        assertEquals(Change(70, 50), s.change)
        assertEquals(40, s.change.percent)
        assertEquals("▲ 40%", s.change.label())
        assertEquals(10.0, s.dailyAverage, 1e-9)
        assertEquals(2, s.activeDays)
        assertEquals(7, s.periodDays)
        assertEquals(20, s.bars.first().value)
        assertEquals(50, s.bars.last().value)
        assertEquals("Thu", s.bars.last().label)
        assertEquals(1119, s.allTimeTotal)
        assertEquals(BestDay(today.minusDays(14), 999), s.bestDay)
    }

    @Test
    fun monthHasThirtyBarsEndingToday() {
        val s = stats(mapOf(day(29) to 5, day(30) to 7, day(59) to 3, day(60) to 100), StatsRange.MONTH)
        assertEquals(30, s.bars.size)
        assertEquals(Change(5, 10), s.change)
        assertEquals("▼ 50%", s.change.label())
        assertEquals("26", s.bars.last().label)
    }

    @Test
    fun yearGroupsByCalendarMonthAndComparesWithTheYearBefore() {
        val totals = mapOf(
            LocalDate.of(2026, 11, 1).toEpochDay() to 10,
            LocalDate.of(2026, 11, 26).toEpochDay() to 5,
            LocalDate.of(2025, 12, 31).toEpochDay() to 3,
            LocalDate.of(2025, 11, 30).toEpochDay() to 100, // after 26 Nov 2025: in neither period
            LocalDate.of(2025, 11, 26).toEpochDay() to 9,
            LocalDate.of(2024, 12, 1).toEpochDay() to 9,
            LocalDate.of(2024, 11, 30).toEpochDay() to 500,
        )
        val s = stats(totals, StatsRange.YEAR)
        assertEquals(12, s.bars.size)
        assertEquals(15, s.bars.last().value)
        assertEquals("November 2026", s.bars.last().title)
        assertEquals(3, s.bars.first().value)
        assertEquals(Change(18, 18), s.change)
        assertEquals("0%", s.change.label())
        assertEquals(s.change, s.trends[StatsRange.YEAR])
    }

    @Test
    fun trendsCoverEveryRange() {
        val s = stats(mapOf(day(0) to 10, day(10) to 20), StatsRange.WEEK)
        assertEquals(Change(10, 20), s.trends[StatsRange.WEEK])
        assertEquals(Change(30, 0), s.trends[StatsRange.MONTH])
        assertEquals("New", s.trends.getValue(StatsRange.MONTH).label())
    }

    @Test
    fun streaks() {
        val broken = stats(mapOf(day(1) to 1, day(2) to 1, day(3) to 1, day(5) to 1), StatsRange.WEEK)
        assertEquals(3, broken.currentStreak)
        assertEquals(3, broken.longestStreak)
        assertEquals(2, stats(mapOf(day(0) to 1, day(1) to 1), StatsRange.WEEK).currentStreak)
        val old = stats(mapOf(day(2) to 1, day(20) to 1, day(21) to 1, day(22) to 1, day(23) to 1), StatsRange.WEEK)
        assertEquals(0, old.currentStreak)
        assertEquals(4, old.longestStreak)
    }

    @Test
    fun cumulativeRunsOverThePeriodAndTheOneBefore() {
        val s = stats(mapOf(day(6) to 5, day(4) to 10, day(0) to 1, day(13) to 2, day(7) to 3), StatsRange.WEEK)
        assertEquals(listOf(5, 5, 15, 15, 15, 15, 16), s.cumulative)
        assertEquals(listOf(2, 2, 2, 2, 2, 2, 5), s.previousCumulative)
        assertEquals(s.change, Change(s.cumulative.last(), s.previousCumulative.last()))
    }

    @Test
    fun weekdayAveragesIncludeRestDays() {
        // 26 Nov 2026 is a Thursday; history starts two Thursdays earlier.
        val s = stats(mapOf(day(14) to 30, day(0) to 60, day(1) to 8), StatsRange.WEEK)
        assertEquals(listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"), s.weekdays.map { it.label })
        assertEquals(30, s.weekdays[3].value) // (30 + 0 + 60) / 3 Thursdays
        assertEquals(4, s.weekdays[2].value) // 8 / 2 Wednesdays
        assertEquals(0, s.weekdays[0].value)
    }

    @Test
    fun bestWeekAndPerActiveDay() {
        val s = stats(mapOf(day(20) to 10, day(14) to 20, day(13) to 100, day(0) to 50), StatsRange.WEEK)
        assertEquals(120, s.bestWeek) // days 14 and 13 back; day 20 is one day too far
        assertEquals(45.0, s.perActiveDay, 1e-9)
    }

    @Test
    fun smoothedSeriesIsATrailingAverage() {
        val t = today.toEpochDay()
        assertEquals(listOf(0f, 3f, 3f, 4f), smoothedSeries(mapOf(t - 2 to 6, t to 8), t, days = 4, window = 2))
    }

    @Test
    fun overviewHasOneLinePerExercise() {
        val t = today.toEpochDay()
        val o = computeOverview(mapOf(Exercise.PUSH_UPS to mapOf(t to 10, t - 7 to 5)), today, StatsRange.WEEK)
        assertEquals(Exercise.entries.toList(), o.lines.map { it.exercise })
        assertEquals(7, o.lines[0].points.size)
        assertEquals(10f, o.lines[0].points.last())
        assertEquals(Change(10, 5), o.lines[0].change)
        assertEquals(15, o.lines[0].allTime)
        assertEquals(Change(0, 0), o.lines[2].change)
        assertEquals(30, computeOverview(emptyMap(), today, StatsRange.MONTH).lines[0].points.size)
    }

    @Test
    fun recentSplitsTodayThisWeekAndLastWeek() {
        val t = today.toEpochDay()
        val rows = listOf(
            ExerciseDayTotal(Exercise.PUSH_UPS, t, 50),
            ExerciseDayTotal(Exercise.PUSH_UPS, t - 6, 25),
            ExerciseDayTotal(Exercise.PUSH_UPS, t - 7, 30),
            ExerciseDayTotal(Exercise.PUSH_UPS, t - 13, 20),
            ExerciseDayTotal(Exercise.SQUATS, t - 1, 40),
        )
        val recent = recentOf(rows, t)
        assertEquals(Recent(50, Change(75, 50)), recent[Exercise.PUSH_UPS])
        assertEquals(Recent(0, Change(40, 0)), recent[Exercise.SQUATS])
        assertEquals(Recent(0, Change(0, 0)), recent[Exercise.PULL_UPS])
    }
}
