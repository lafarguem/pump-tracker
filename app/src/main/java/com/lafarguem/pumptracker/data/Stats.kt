package com.lafarguem.pumptracker.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

enum class StatsRange(val label: String, val title: String) {
    WEEK("Week", "Last 7 days"),
    MONTH("Month", "Last 30 days"),
    YEAR("Year", "Last 12 months"),
}

/** One bar of the chart: [label] goes under the bar (may be blank), [title] describes it in full. */
data class Bar(val label: String, val title: String, val value: Int)

data class BestDay(val date: LocalDate, val total: Int)

enum class Direction { UP, DOWN, FLAT }

/** A period total next to the total of the equally long period just before it. */
data class Change(val current: Int, val previous: Int) {
    /** Null when there is no earlier activity to compare against. */
    val percent: Int?
        get() = if (previous > 0) ((current - previous) * 100.0 / previous).roundToInt() else null

    val direction: Direction
        get() = when {
            current > previous -> Direction.UP
            current < previous -> Direction.DOWN
            else -> Direction.FLAT
        }

    /** "▲ 12%", "▼ 8%", "0%", "New" (nothing before), or null when both periods are empty. */
    fun label(): String? {
        val percent = percent ?: return if (current > 0) "New" else null
        return when {
            percent > 0 -> "▲ $percent%"
            percent < 0 -> "▼ ${-percent}%"
            else -> "0%"
        }
    }
}

data class Stats(
    val bars: List<Bar>,
    val periodStart: LocalDate,
    /** The selected range against the period before it; `change.current` is the sum of [bars]. */
    val change: Change,
    /** Same comparison for every range, so week, month and year trends can be shown side by side. */
    val trends: Map<StatsRange, Change>,
    /** Running total for each day of the period, and for the same days of the period before. */
    val cumulative: List<Int>,
    val previousCumulative: List<Int>,
    /** Average reps on each weekday (Monday first) since the first logged day, rest days included. */
    val weekdays: List<Bar>,
    /** Average per calendar day of the period, rest days included. */
    val dailyAverage: Double,
    val activeDays: Int,
    val periodDays: Int,
    val allTimeTotal: Int,
    /** All-time average over the days with at least one rep. */
    val perActiveDay: Double,
    val bestDay: BestDay?,
    /** Highest total over any 7 consecutive days. */
    val bestWeek: Int,
    /** Consecutive days with at least one rep, ending today (or yesterday if today is still empty). */
    val currentStreak: Int,
    val longestStreak: Int,
)

/** One exercise in the all-exercises view. */
data class OverviewLine(
    val exercise: Exercise,
    /** Trailing average per day; compare shapes, not heights, since each exercise has its own scale. */
    val points: List<Float>,
    val change: Change,
    val allTime: Int,
)

data class Overview(val lines: List<OverviewLine>, val periodStart: LocalDate, val caption: String)

/** What the Today screen and the widget show for one exercise. */
data class Recent(val today: Int, val week: Change)

fun formatCount(count: Int): String = String.format(Locale.getDefault(), "%,d", count)

/** [rows] must cover the 14 days ending on [today]. Every exercise gets an entry. */
fun recentOf(rows: List<ExerciseDayTotal>, today: Long): Map<Exercise, Recent> =
    Exercise.entries.associateWith { exercise ->
        val mine = rows.filter { it.exercise == exercise }
        Recent(
            today = mine.filter { it.day == today }.sumOf { it.total },
            week = Change(
                current = mine.filter { it.day in today - 6..today }.sumOf { it.total },
                previous = mine.filter { it.day in today - 13..today - 7 }.sumOf { it.total },
            ),
        )
    }

fun totalsByExercise(rows: List<ExerciseDayTotal>): Map<Exercise, Map<Long, Int>> =
    rows.groupBy { it.exercise }.mapValues { (_, mine) -> mine.associate { it.day to it.total } }

/** The [window]-day trailing average for each of the [days] days ending on [today]. */
fun smoothedSeries(totals: Map<Long, Int>, today: Long, days: Int, window: Int): List<Float> =
    (days - 1 downTo 0).map { back ->
        val day = today - back
        (0 until window).sumOf { totals[day - it] ?: 0 }.toFloat() / window
    }

private fun periodStart(today: LocalDate, range: StatsRange): LocalDate = when (range) {
    StatsRange.WEEK -> today.minusDays(6)
    StatsRange.MONTH -> today.minusDays(29)
    StatsRange.YEAR -> YearMonth.from(today).minusMonths(11).atDay(1)
}

/** Start of the period that the [range] ending on [today] is compared against. */
private fun previousStart(today: LocalDate, range: StatsRange): LocalDate {
    val start = periodStart(today, range)
    return when (range) {
        StatsRange.WEEK -> start.minusDays(7)
        StatsRange.MONTH -> start.minusDays(30)
        // Same stretch of the calendar one year earlier, so partial months line up.
        StatsRange.YEAR -> start.minusYears(1)
    }
}

private fun Map<Long, Int>.between(from: LocalDate, to: LocalDate): Int {
    val days = from.toEpochDay()..to.toEpochDay()
    return entries.sumOf { if (it.key in days) it.value else 0 }
}

private fun changeOf(totals: Map<Long, Int>, today: LocalDate, range: StatsRange): Change {
    val start = periodStart(today, range)
    val previousEnd = if (range == StatsRange.YEAR) today.minusYears(1) else start.minusDays(1)
    return Change(totals.between(start, today), totals.between(previousStart(today, range), previousEnd))
}

fun computeOverview(all: Map<Exercise, Map<Long, Int>>, today: LocalDate, range: StatsRange): Overview {
    val start = periodStart(today, range)
    val days = (today.toEpochDay() - start.toEpochDay() + 1).toInt()
    val window = when (range) {
        StatsRange.WEEK -> 1
        StatsRange.MONTH -> 7
        StatsRange.YEAR -> 30
    }
    return Overview(
        lines = Exercise.entries.map { exercise ->
            val totals = all[exercise].orEmpty()
            OverviewLine(
                exercise = exercise,
                points = smoothedSeries(totals, today.toEpochDay(), days, window),
                change = changeOf(totals, today, range),
                allTime = totals.values.sum(),
            )
        },
        periodStart = start,
        caption = (if (window == 1) "Daily reps" else "$window-day average") + ", each line on its own scale",
    )
}

/** [totals] maps an epoch day to the reps done that day. */
fun computeStats(
    totals: Map<Long, Int>,
    today: LocalDate,
    range: StatsRange,
    locale: Locale = Locale.getDefault(),
): Stats {
    fun on(date: LocalDate) = totals[date.toEpochDay()] ?: 0
    fun running(from: LocalDate, days: Int): List<Int> {
        var sum = 0
        return (0 until days).map { sum += on(from.plusDays(it.toLong())); sum }
    }

    val start = periodStart(today, range)
    val periodDays = (today.toEpochDay() - start.toEpochDay() + 1).toInt()
    val dayTitle = DateTimeFormatter.ofPattern("EEE d MMM", locale)
    val bars = when (range) {
        StatsRange.WEEK -> (6L downTo 0L).map { back ->
            val date = today.minusDays(back)
            Bar(date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), date.format(dayTitle), on(date))
        }

        StatsRange.MONTH -> (29L downTo 0L).map { back ->
            val date = today.minusDays(back)
            // Label every 5th bar, anchored on today, so the axis stays readable.
            val label = if (back % 5 == 0L) date.dayOfMonth.toString() else ""
            Bar(label, date.format(dayTitle), on(date))
        }

        StatsRange.YEAR -> {
            val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
            val first = YearMonth.from(start)
            val byMonth = totals.entries.groupingBy { YearMonth.from(LocalDate.ofEpochDay(it.key)) }
                .fold(0) { sum, entry -> sum + entry.value }
            (0L..11L).map { i ->
                val month = first.plusMonths(i)
                Bar(
                    month.month.getDisplayName(TextStyle.NARROW, locale),
                    month.format(monthTitle),
                    byMonth[month] ?: 0,
                )
            }
        }
    }

    var cursor = if (on(today) > 0) today else today.minusDays(1)
    var streak = 0
    while (on(cursor) > 0) {
        streak++
        cursor = cursor.minusDays(1)
    }

    var longest = 0
    var run = 0
    var last = Long.MIN_VALUE
    totals.filterValues { it > 0 }.keys.sorted().forEach { day ->
        run = if (day == last + 1) run + 1 else 1
        longest = maxOf(longest, run)
        last = day
    }

    val active = totals.filterValues { it > 0 }
    val firstDay = active.keys.minOrNull()
    val weekdays = DayOfWeek.entries.map { weekday ->
        // Days of this weekday between the first logged day and today, rest days included.
        val occurrences = if (firstDay == null) 0 else
            (firstDay..today.toEpochDay()).count { LocalDate.ofEpochDay(it).dayOfWeek == weekday }
        val sum = active.entries.sumOf { if (LocalDate.ofEpochDay(it.key).dayOfWeek == weekday) it.value else 0 }
        Bar(
            weekday.getDisplayName(TextStyle.SHORT, locale),
            weekday.getDisplayName(TextStyle.FULL, locale),
            if (occurrences == 0) 0 else (sum.toDouble() / occurrences).roundToInt(),
        )
    }

    val trends = StatsRange.entries.associateWith { changeOf(totals, today, it) }
    val current = trends.getValue(range)
    return Stats(
        bars = bars,
        periodStart = start,
        change = current,
        trends = trends,
        cumulative = running(start, periodDays),
        previousCumulative = running(previousStart(today, range), periodDays),
        weekdays = weekdays,
        dailyAverage = current.current.toDouble() / periodDays,
        activeDays = (0 until periodDays).count { on(start.plusDays(it.toLong())) > 0 },
        periodDays = periodDays,
        allTimeTotal = totals.values.sum(),
        perActiveDay = if (active.isEmpty()) 0.0 else active.values.sum().toDouble() / active.size,
        bestWeek = active.keys.maxOfOrNull { day -> (0L..6L).sumOf { totals[day + it] ?: 0 } } ?: 0,
        bestDay = totals.entries.filter { it.value > 0 }.maxByOrNull { it.value }
            ?.let { BestDay(LocalDate.ofEpochDay(it.key), it.value) },
        currentStreak = streak,
        longestStreak = longest,
    )
}
