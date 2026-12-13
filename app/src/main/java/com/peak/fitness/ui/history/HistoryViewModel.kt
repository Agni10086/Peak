package com.peak.fitness.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.domain.MuscleGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class HistoryUiState(
    val loading: Boolean = true,
    val items: List<HistoryItem> = emptyList(),
    val filter: HistoryFilter = HistoryFilter(),
    val stats: HistoryStats = HistoryStats(0, 0, 0)
) {
    val empty: Boolean get() = !loading && items.isEmpty()
}

class HistoryViewModel(
    private val plans: PlanRepository,
    private val workouts: WorkoutRepository,
    private val today: String = LocalDate.now().toString()
) : ViewModel() {

    private val filter = MutableStateFlow(HistoryFilter())

    private val allItems = workouts.observeFinishedSessions().map { sessions ->
        sessions.map { session ->
            val plan = plans.getDay(session.date)
            HistoryItem(
                session = session,
                title = plan?.title ?: "自由训练",
                muscles = plan?.targetMuscles?.toSet() ?: emptySet()
            )
        }
    }

    val state: StateFlow<HistoryUiState> = combine(allItems, filter) { items, f ->
        val visible = HistoryLogic.apply(items, f, today)
        HistoryUiState(
            loading = false,
            items = visible,
            filter = f,
            stats = HistoryLogic.stats(visible, today)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState()
    )

    fun setRange(range: TimeRange) {
        filter.value = filter.value.copy(range = range)
    }

    fun toggleMuscle(group: MuscleGroup) {
        val current = filter.value.muscles
        filter.value = filter.value.copy(
            muscles = if (current.contains(group)) current - group else current + group
        )
    }

    fun setStatus(status: StatusFilter) {
        filter.value = filter.value.copy(status = status)
    }

    fun reset() {
        filter.value = HistoryFilter()
    }

    fun delete(sessionId: Long) {
        viewModelScope.launch { workouts.deleteSession(sessionId) }
    }
}