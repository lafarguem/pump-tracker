package com.lafarguem.pumptracker.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.room.Room
import com.lafarguem.pumptracker.widget.PumpWidget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Single entry point for reads and writes, shared by the app and the widget. */
class Repository private constructor(private val context: Context, private val dao: EntryDao) {
    private val prefs = context.getSharedPreferences("presets", Context.MODE_PRIVATE)
    private val presetState = MutableStateFlow(loadPresets())

    /** The quick-add amounts of each exercise, in the order the user entered them. */
    val presets: StateFlow<Map<Exercise, List<Int>>> = presetState

    fun entriesFor(day: Long): Flow<List<Entry>> = dao.observeDay(day)

    /** Per-exercise daily totals for the [days] days ending on [day]. */
    fun rows(day: Long, days: Int): Flow<List<ExerciseDayTotal>> = dao.observeRange(day - days + 1, day)

    /** Today's total and the last-7-days trend of every exercise, as of [day]. */
    fun recent(day: Long): Flow<Map<Exercise, Recent>> = rows(day, 14).map { rows -> recentOf(rows, day) }

    /** Total reps per day (epoch day) of every exercise, over all time. */
    fun allTotals(): Flow<Map<Exercise, Map<Long, Int>>> = dao.observeAllDaily().map(::totalsByExercise)

    /** Logs [amount] reps for today and returns the new entry id (usable for undo). */
    suspend fun add(exercise: Exercise, amount: Int): Long {
        val id = dao.insert(
            Entry(
                exercise = exercise,
                amount = amount,
                day = today(),
                timestamp = System.currentTimeMillis(),
            )
        )
        PumpWidget().updateAll(context)
        return id
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        PumpWidget().updateAll(context)
    }

    suspend fun setPresets(presets: Map<Exercise, List<Int>>) {
        val editor = prefs.edit()
        presets.forEach { (exercise, steps) -> editor.putString(exercise.name, steps.joinToString(",")) }
        editor.apply()
        presetState.value = loadPresets()
        PumpWidget().updateAll(context)
    }

    private fun loadPresets(): Map<Exercise, List<Int>> = Exercise.entries.associateWith { exercise ->
        prefs.getString(exercise.name, null)
            ?.split(",")
            ?.mapNotNull { it.toIntOrNull()?.takeIf { step -> step > 0 } }
            ?.takeIf { it.size == Exercise.STEP_COUNT }
            ?: exercise.defaultSteps
    }

    companion object {
        @Volatile
        private var instance: Repository? = null

        fun get(context: Context): Repository = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                val db = Room.databaseBuilder(app, AppDatabase::class.java, "pump-tracker.db").build()
                Repository(app, db.entryDao()).also { instance = it }
            }
        }

        fun today(): Long = LocalDate.now().toEpochDay()
    }
}
