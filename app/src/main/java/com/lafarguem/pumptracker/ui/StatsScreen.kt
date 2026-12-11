package com.lafarguem.pumptracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lafarguem.pumptracker.data.Bar
import com.lafarguem.pumptracker.data.Exercise
import com.lafarguem.pumptracker.data.Overview
import com.lafarguem.pumptracker.data.Stats
import com.lafarguem.pumptracker.data.StatsRange
import com.lafarguem.pumptracker.data.formatCount
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val axisFormat = DateTimeFormatter.ofPattern("d MMM")
private val bestDayFormat = DateTimeFormatter.ofPattern("d MMM yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    selected: Exercise?,
    range: StatsRange,
    ui: StatsUi?,
    onExercise: (Exercise?) -> Unit,
    onRange: (StatsRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Stats", style = MaterialTheme.typography.headlineMedium)

        val tabs = listOf<Exercise?>(null) + Exercise.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { i, item ->
                SegmentedButton(
                    selected = item == selected,
                    onClick = { onExercise(item) },
                    shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                    icon = {},
                    // "All" needs less room than the exercise names.
                    modifier = Modifier.weight(if (item == null) 0.6f else 1f),
                ) { Text(item?.let { stringResource(it.label) } ?: "All", maxLines = 1) }
            }
        }

        when (ui) {
            null -> Unit
            is StatsUi.All -> OverviewContent(ui.overview, range, onExercise, onRange)
            is StatsUi.Single -> ExerciseContent(ui.exercise, ui.stats, range, onRange)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeSelector(range: StatsRange, onRange: (StatsRange) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        StatsRange.entries.forEachIndexed { i, item ->
            SegmentedButton(
                selected = item == range,
                onClick = { onRange(item) },
                shape = SegmentedButtonDefaults.itemShape(i, StatsRange.entries.size),
                icon = {},
            ) { Text(item.label) }
        }
    }
}

/** Start and end of the time axis, under a line chart. */
@Composable
private fun AxisDates(start: LocalDate) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.labelSmall
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(start.format(axisFormat), style = style, color = color)
        Text("Today", style = style, color = color)
    }
}

@Composable
private fun OverviewContent(
    overview: Overview,
    range: StatsRange,
    onExercise: (Exercise?) -> Unit,
    onRange: (StatsRange) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                range.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LineChart(
                lines = overview.lines.map { line ->
                    val peak = line.points.max().takeIf { it > 0f } ?: 1f
                    ChartLine(line.points.map { it / peak }, line.exercise.accent)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(180.dp),
            )
            AxisDates(overview.periodStart)
            Text(
                overview.caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            RangeSelector(range, onRange)
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            SectionTitle("By exercise")
            overview.lines.forEach { line ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onExercise(line.exercise) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExerciseDot(line.exercise)
                    Text(
                        stringResource(line.exercise.label),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    )
                    Text(
                        formatCount(line.change.current),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TrendText(line.change, Modifier.widthIn(min = 72.dp), placeholder = "–", textAlign = TextAlign.End)
                }
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            SectionTitle("All time")
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                overview.lines.forEach { line ->
                    KeyNumber(stringResource(line.exercise.label), formatCount(line.allTime), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ExerciseContent(exercise: Exercise, stats: Stats, range: StatsRange, onRange: (StatsRange) -> Unit) {
    // Tapping a bar pins its value in the card header; it resets when the selection changes.
    var selected by remember(exercise, range) { mutableStateOf<Int?>(null) }
    val selectedBar = selected?.let(stats.bars::getOrNull)
    val comparison = "the ${range.title.removePrefix("Last ")} before"

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExerciseDot(exercise)
                Text(
                    selectedBar?.title ?: range.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(
                formatCount(selectedBar?.value ?: stats.change.current),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedBar == null) {
                    TrendText(stats.change, Modifier.padding(end = 6.dp))
                }
                Text(
                    when {
                        selectedBar != null -> "Tap the bar again to go back"
                        stats.change.label() == null -> "Nothing logged yet"
                        else -> "vs $comparison"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BarChart(
                bars = stats.bars,
                color = exercise.accent,
                selected = selected,
                onSelect = { selected = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .height(180.dp),
            )
            RangeSelector(range, onRange)
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Cumulative · ${range.title.lowercase()}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val top = maxOf(stats.cumulative.last(), stats.previousCumulative.last(), 1).toFloat()
            LineChart(
                lines = listOf(
                    ChartLine(
                        stats.previousCumulative.map { it / top },
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        dashed = true,
                    ),
                    ChartLine(stats.cumulative.map { it / top }, exercise.accent, fill = true),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(140.dp),
            )
            AxisDates(stats.periodStart)
            Text(
                "Dashed: $comparison (${formatCount(stats.previousCumulative.last())})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            SectionTitle("Trend")
            StatsRange.entries.forEach { item ->
                val change = stats.trends.getValue(item)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onRange(item) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        formatCount(change.current),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TrendText(change, Modifier.widthIn(min = 72.dp), placeholder = "–", textAlign = TextAlign.End)
                }
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Average by weekday · all time",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            var weekday by remember(exercise) { mutableStateOf<Int?>(null) }
            val best = stats.weekdays.maxBy { it.value }
            val shown = weekday?.let(stats.weekdays::getOrNull)
            Text(
                when {
                    shown != null -> "${shown.title}: ${formatCount(shown.value)} on average"
                    best.value == 0 -> "Nothing logged yet"
                    else -> "${best.title} is your strongest day"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BarChart(
                bars = stats.weekdays,
                color = exercise.accent,
                selected = weekday,
                onSelect = { weekday = it },
                showAverage = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(110.dp),
            )
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle("Key numbers")
            KeyNumberRow(
                "Daily average" to String.format(Locale.getDefault(), "%.1f", stats.dailyAverage),
                "Active days" to "${stats.activeDays} of ${stats.periodDays}",
            )
            KeyNumberRow(
                "Current streak" to days(stats.currentStreak),
                "Longest streak" to days(stats.longestStreak),
            )
            KeyNumberRow(
                "Best day" to (stats.bestDay?.let { "${formatCount(it.total)} · ${it.date.format(bestDayFormat)}" } ?: "–"),
                "Best 7 days" to formatCount(stats.bestWeek),
            )
            KeyNumberRow(
                "Per active day" to String.format(Locale.getDefault(), "%.1f", stats.perActiveDay),
                "All time" to formatCount(stats.allTimeTotal),
            )
        }
    }
}

private fun days(count: Int) = if (count == 1) "1 day" else "$count days"

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun KeyNumberRow(left: Pair<String, String>, right: Pair<String, String>) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        listOf(left, right).forEach { (label, value) -> KeyNumber(label, value, Modifier.weight(1f)) }
    }
}

@Composable
private fun KeyNumber(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** A line of a [LineChart]; [points] are already scaled to 0..1 of the chart height. */
data class ChartLine(val points: List<Float>, val color: Color, val dashed: Boolean = false, val fill: Boolean = false)

@Composable
private fun LineChart(lines: List<ChartLine>, modifier: Modifier = Modifier) {
    val baseline = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val stroke = 2.5.dp.toPx()
        val inset = 5.dp.toPx() // room for the stroke and the end dot
        val width = size.width - 2 * inset
        val height = size.height - 2 * inset
        drawLine(baseline, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx())

        lines.filter { it.points.size >= 2 }.forEach { line ->
            fun at(i: Int) = Offset(
                inset + width * i / (line.points.size - 1),
                inset + height * (1f - line.points[i].coerceIn(0f, 1f)),
            )
            val path = Path().apply {
                moveTo(at(0).x, at(0).y)
                for (i in 1 until line.points.size) lineTo(at(i).x, at(i).y)
            }
            if (line.fill) {
                val area = Path().apply {
                    addPath(path)
                    lineTo(inset + width, size.height)
                    lineTo(inset, size.height)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(line.color.copy(alpha = 0.28f), Color.Transparent)))
            }
            drawPath(
                path,
                color = line.color.copy(alpha = if (line.dashed) 0.7f else 1f),
                style = Stroke(
                    width = if (line.dashed) 1.5.dp.toPx() else stroke,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = if (line.dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) else null,
                ),
            )
            if (!line.dashed) drawCircle(line.color, radius = 4.dp.toPx(), center = at(line.points.lastIndex))
        }
    }
}

@Composable
private fun BarChart(
    bars: List<Bar>,
    color: Color,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    showAverage: Boolean = true,
) {
    val emptyColor = MaterialTheme.colorScheme.outlineVariant
    val averageColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val currentSelected by rememberUpdatedState(selected)
    val max = bars.maxOf { it.value }.coerceAtLeast(1)
    val average = bars.sumOf { it.value }.toFloat() / bars.size

    Canvas(
        modifier.pointerInput(bars.size) {
            detectTapGestures { tap ->
                val index = (tap.x / (size.width.toFloat() / bars.size)).toInt().coerceIn(0, bars.lastIndex)
                onSelect(if (index == currentSelected) null else index)
            }
        }
    ) {
        val labelHeight = 20.dp.toPx()
        val chartHeight = size.height - labelHeight
        val slot = size.width / bars.size
        val barWidth = (slot * 0.7f).coerceAtMost(36.dp.toPx())
        val radius = CornerRadius((barWidth / 2).coerceAtMost(6.dp.toPx()))

        bars.forEachIndexed { i, bar ->
            val center = slot * i + slot / 2
            val dimmed = selected != null && selected != i
            if (bar.value > 0) {
                val height = (chartHeight * bar.value / max).coerceAtLeast(4.dp.toPx())
                drawRoundRect(
                    color = color.copy(alpha = if (dimmed) 0.35f else 1f),
                    topLeft = Offset(center - barWidth / 2, chartHeight - height),
                    size = Size(barWidth, height),
                    cornerRadius = radius,
                )
            } else {
                // Rest days keep a faint stub so the time axis stays readable.
                val stub = 2.dp.toPx()
                drawRect(
                    color = emptyColor,
                    topLeft = Offset(center - barWidth / 2, chartHeight - stub),
                    size = Size(barWidth, stub),
                )
            }
            if (bar.label.isNotEmpty()) {
                val text = measurer.measure(bar.label, labelStyle)
                val x = (center - text.size.width / 2f).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                drawText(text, topLeft = Offset(x, size.height - text.size.height))
            }
        }

        // Dashed line at the average bar height, drawn over the bars.
        if (showAverage && average > 0f) {
            val y = chartHeight - chartHeight * average / max
            drawLine(
                color = averageColor.copy(alpha = 0.7f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }
    }
}
