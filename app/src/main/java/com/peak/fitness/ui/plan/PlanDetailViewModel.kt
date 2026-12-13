package com.peak.fitness.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlanDetailViewModel(
    private val date: String,
    private val plans: PlanRepository,
    private val workouts: WorkoutRepository
) : ViewModel() {

    private val selected = MutableStateFlow<Set<MuscleGroup>>(emptySet())
    private val muscleView = MutableStateFlow(MuscleView.FRONT)

    val state: StateFlow<PlanDetailUiState> = combine(
        plans.observeDay(date),
        selected,
        muscleView
    ) { plan, sel, view ->
        PlanDetailStateBuilder.build(date, plan, sel, view)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlanDetailStateBuilder.build(date, null, emptySet(), MuscleView.FRONT)
    )

    fun toggleMuscle(group: MuscleGroup) {
        selected.value = if (selected.value.contains(group)) selected.value - group else selected.value + group
    }

    fun clearFilter() {
        selected.value = emptySet()
    }

    fun switchView() {
        muscleView.value = if (muscleView.value == MuscleView.FRONT) MuscleView.BACK else MuscleView.FRONT
    }

    /** 拖拽排序：把某个动作上下移动一格并立即落库。 */
    fun move(exerciseId: Long, step: Int) {
        viewModelScope.launch {
            val current = state.value.allExercises
            val index = current.indexOfFirst { it.id == exerciseId }
            val target = index + step
            if (index < 0 || target !in current.indices) return@launch
            val ordered = current.map { it.id }.moved(index, target)
            plans.reorder(date, ordered)
        }
    }

    fun deletePlan() {
        viewModelScope.launch { plans.deletePlan(date) }
    }

    suspend fun startSession(): Long = workouts.startSession(date).id
}