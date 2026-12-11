package com.lafarguem.pumptracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lafarguem.pumptracker.data.Entry
import com.lafarguem.pumptracker.data.Exercise
import com.lafarguem.pumptracker.data.Overview
import com.lafarguem.pumptracker.data.Recent
import com.lafarguem.pumptracker.data.Repository
import com.lafarguem.pumptracker.data.Stats
import com.lafarguem.pumptracker.data.StatsRange
import com.lafarguem.pumptracker.data.computeOverview
import com.lafarguem.pumptracker.data.computeStats
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface StatsUi {
    data class All(val overview: Overview) : StatsUi
    data class Single(val exercise: Exercise, val stats: Stats) : StatsUi
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository.get(app)

    /** Re-read on every resume so the screen rolls over to the new day after midnight. */
    val today = MutableStateFlow(LocalDate.now())
    /** Null shows all exercises together. */
    val statsExercise = MutableStateFlow<Exercise?>(null)
    val statsRange = MutableStateFlow(StatsRange.WEEK)

    val todayEntries: StateFlow<List<Entry>> = today
        .flatMapLatest { repo.entriesFor(it.toEpochDay()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recent: StateFlow<Map<Exercise, Recent>> = today
        .flatMapLatest { repo.recent(it.toEpochDay()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val presets: StateFlow<Map<Exercise, List<Int>>> = repo.presets

    val stats: StateFlow<StatsUi?> = combine(repo.allTotals(), today, statsRange, statsExercise) { all, day, range, exercise ->
        if (exercise == null) {
            StatsUi.All(computeOverview(all, day, range))
        } else {
            StatsUi.Single(exercise, computeStats(all[exercise].orEmpty(), day, range))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshToday() {
        today.value = LocalDate.now()
    }

    suspend fun add(exercise: Exercise, amount: Int): Long = repo.add(exercise, amount)

    fun setPresets(presets: Map<Exercise, List<Int>>) {
        viewModelScope.launch { repo.setPresets(presets) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.delete(id) }
    }
}
