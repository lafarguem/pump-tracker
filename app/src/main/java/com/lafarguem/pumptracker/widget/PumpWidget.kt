package com.lafarguem.pumptracker.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.lafarguem.pumptracker.MainActivity
import com.lafarguem.pumptracker.data.Direction
import com.lafarguem.pumptracker.data.Exercise
import com.lafarguem.pumptracker.data.ExerciseDayTotal
import com.lafarguem.pumptracker.data.Repository
import com.lafarguem.pumptracker.data.formatCount
import com.lafarguem.pumptracker.data.recentOf
import com.lafarguem.pumptracker.data.smoothedSeries
import com.lafarguem.pumptracker.data.totalsByExercise
import com.lafarguem.pumptracker.ui.TrendDown
import com.lafarguem.pumptracker.ui.TrendUp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId

/**
 * Home-screen widget: today's total per exercise with one-tap "+N" buttons.
 * It adapts to its size: fewer buttons when narrow, a 7-day trend when tall, a chart when taller still.
 */
class PumpWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = Repository.get(context)
        val initial = repo.rows(Repository.today(), HISTORY_DAYS).first()
        provideContent {
            // Roll over to the new day if the widget session happens to be alive at midnight.
            val day by produceState(Repository.today()) {
                while (true) {
                    delay(nextMidnightMillis() - System.currentTimeMillis() + 500)
                    value = Repository.today()
                }
            }
            val rows by remember(day) { repo.rows(day, HISTORY_DAYS) }.collectAsState(initial)
            val presets by repo.presets.collectAsState()
            GlanceTheme { WidgetContent(rows, day, presets) }
        }
    }
}

/** The chart shows [CHART_DAYS] days of a [CHART_WINDOW]-day trailing average. */
private const val CHART_DAYS = 30
private const val CHART_WINDOW = 7
private const val HISTORY_DAYS = CHART_DAYS + CHART_WINDOW - 1
private val ROW_HEIGHT = 68.dp
private val CAPTION_HEIGHT = 20.dp
private val CHART_GAP = 4.dp

@Composable
private fun WidgetContent(rows: List<ExerciseDayTotal>, day: Long, presets: Map<Exercise, List<Int>>) {
    val context = LocalContext.current
    val size = LocalSize.current
    val recent = recentOf(rows, day)
    // Tall widgets pin the rows to a fixed height and give the rest to the chart.
    val showChart = size.height >= 340.dp
    val verticalPadding = if (showChart) 12.dp else 8.dp
    val buttons = when {
        size.width >= 290.dp -> 3
        size.width >= 225.dp -> 2
        size.width >= 150.dp -> 1
        else -> 0
    }
    val dense = size.height < 170.dp
    val showTrend = size.height >= 220.dp
    val openApp = actionStartActivity<MainActivity>()

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = verticalPadding),
    ) {
        Exercise.entries.forEach { exercise ->
            val label = context.getString(exercise.label)
            val today = formatCount(recent[exercise]?.today ?: 0)
            val week = recent[exercise]?.week
            val labelStyle = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp)

            Row(
                    modifier = if (showChart) {
                        GlanceModifier.fillMaxWidth().height(ROW_HEIGHT)
                    } else {
                        GlanceModifier.fillMaxWidth().defaultWeight()
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dense) {
                    Row(
                        modifier = GlanceModifier.defaultWeight().clickable(openApp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Dot(exercise)
                        Text(label, style = labelStyle, maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(
                            today,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                } else {
                    Column(GlanceModifier.defaultWeight().clickable(openApp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dot(exercise)
                            Text(label, style = labelStyle, maxLines = 1)
                        }
                        Text(
                            today,
                            style = TextStyle(
                                color = GlanceTheme.colors.onSurface,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                        if (showTrend && week != null) {
                            Row {
                                Text("7d ${formatCount(week.current)}", style = labelStyle.copy(fontSize = 11.sp), maxLines = 1)
                                week.label()?.let { trend ->
                                    Text(
                                        " $trend",
                                        style = TextStyle(
                                            color = when (week.direction) {
                                                Direction.UP -> ColorProvider(TrendUp)
                                                Direction.DOWN -> ColorProvider(TrendDown)
                                                Direction.FLAT -> GlanceTheme.colors.onSurfaceVariant
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                (presets[exercise] ?: exercise.defaultSteps).take(buttons).forEach { step ->
                    Spacer(GlanceModifier.width(6.dp))
                    Box(
                        modifier = GlanceModifier
                            .width(50.dp)
                            .height(if (dense) 30.dp else 40.dp)
                            .background(GlanceTheme.colors.primaryContainer)
                            .cornerRadius(20.dp)
                            .clickable(
                                actionRunCallback<AddRepsAction>(
                                    actionParametersOf(
                                        AddRepsAction.EXERCISE to exercise.name,
                                        AddRepsAction.AMOUNT to step,
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "+$step",
                            style = TextStyle(
                                color = GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (showChart) {
            Spacer(GlanceModifier.height(CHART_GAP))
            Text(
                "$CHART_DAYS days · $CHART_WINDOW-day average",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                maxLines = 1,
                modifier = GlanceModifier.height(CAPTION_HEIGHT),
            )
            val density = context.resources.displayMetrics.density
            val widthPx = ((size.width - 28.dp).value * density).toInt().coerceAtLeast(1)
            val heightPx = ((size.height - verticalPadding * 2 - ROW_HEIGHT * 3 - CHART_GAP - CAPTION_HEIGHT).value * density).toInt().coerceAtLeast(1)
            val chart = remember(rows, day, widthPx, heightPx) {
                val totals = totalsByExercise(rows)
                lineChartBitmap(
                    widthPx,
                    heightPx,
                    density,
                    Exercise.entries.map { exercise ->
                        exercise.accent.toArgb() to
                            smoothedSeries(totals[exercise].orEmpty(), day, CHART_DAYS, CHART_WINDOW)
                    },
                )
            }
            Image(
                provider = ImageProvider(chart),
                contentDescription = "Trend of each exercise over the last $CHART_DAYS days",
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight().clickable(openApp),
            )
        }
    }
}

/** One line per exercise, each scaled to its own peak so that small numbers stay readable. */
private fun lineChartBitmap(widthPx: Int, heightPx: Int, density: Float, lines: List<Pair<Int, List<Float>>>): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val inset = 6 * density
    val width = widthPx - 2 * inset
    val height = heightPx - 2 * inset
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    // Zero line: the lines start from zero, so the gap under them is part of the scale.
    val baseline = Paint().apply {
        color = 0x40808080
        strokeWidth = density
    }
    canvas.drawLine(0f, inset + height, widthPx.toFloat(), inset + height, baseline)

    lines.filter { it.second.size >= 2 }.forEach { (color, points) ->
        val peak = points.max().takeIf { it > 0f } ?: 1f
        fun x(i: Int) = inset + width * i / (points.size - 1)
        fun y(i: Int) = inset + height * (1f - points[i] / peak)
        val path = Path().apply {
            moveTo(x(0), y(0))
            for (i in 1 until points.size) lineTo(x(i), y(i))
        }
        stroke.color = color
        dot.color = color
        canvas.drawPath(path, stroke)
        canvas.drawCircle(x(points.lastIndex), y(points.lastIndex), 4 * density, dot)
    }
    return bitmap
}

@Composable
private fun Dot(exercise: Exercise) {
    Box(GlanceModifier.size(8.dp).background(exercise.accent).cornerRadius(4.dp)) {}
    Spacer(GlanceModifier.width(6.dp))
}

class AddRepsAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val exercise = parameters[EXERCISE]?.let(Exercise::valueOf) ?: return
        val amount = parameters[AMOUNT] ?: return
        Repository.get(context).add(exercise, amount)
    }

    companion object {
        val EXERCISE = ActionParameters.Key<String>("exercise")
        val AMOUNT = ActionParameters.Key<Int>("amount")
    }
}

/** The 2×2 entry of the widget picker; same widget, smaller default size. */
class PumpWidgetCompactReceiver : PumpWidgetReceiver()

/** The 4×4 entry of the widget picker; tall enough to show the chart. */
class PumpWidgetLargeReceiver : PumpWidgetReceiver()

open class PumpWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PumpWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        scheduleMidnightRefresh(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        context.getSystemService(AlarmManager::class.java).cancel(refreshIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // The counts are per day, so redraw when the day (or the clock) changes.
            ACTION_REFRESH, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
                if (ids.isNotEmpty()) onUpdate(context, manager, ids)
            }

            else -> super.onReceive(context, intent)
        }
    }

    private fun scheduleMidnightRefresh(context: Context) {
        // Inexact and non-waking: the widget only has to be right by the time the screen is on.
        context.getSystemService(AlarmManager::class.java)
            .set(AlarmManager.RTC, nextMidnightMillis() + 1_000, refreshIntent(context))
    }

    private fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, javaClass).setAction(ACTION_REFRESH),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val ACTION_REFRESH = "com.lafarguem.pumptracker.widget.REFRESH"
    }
}

private fun nextMidnightMillis(): Long =
    LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
