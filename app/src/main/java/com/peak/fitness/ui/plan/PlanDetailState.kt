package com.peak.fitness.ui.plan

import com.peak.fitness.domain.DayPlan
import com.peak.fitness.domain.ExerciseView
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView
import com.peak.fitness.domain.body.MuscleHeatPlan

data class PlanDetailUiState(
    val date: String,
    val hasPlan: Boolean,
    val title: String,
    val estimatedMinutes: Int,
    val allExercises: List<ExerciseView>,
    val visibleExercises: List<ExerciseView>,
    val targetMuscles: List<MuscleGroup>,
    val heat: Map<MuscleGroup, Int>,
    val selectedMuscles: Set<MuscleGroup>,
    val muscleView: MuscleView,
    val doneSets: Int,
    val totalSets: Int
) {
    /** 图上要点亮的肌群：没筛选时亮全部目标肌群，筛选后只亮选中的。 */
    val highlight: Set<MuscleGroup>
        get() = if (selectedMuscles.isEmpty()) targetMuscles.toSet() else selectedMuscles

    val isFiltering: Boolean get() = selectedMuscles.isNotEmpty()

    val empty: Boolean get() = !hasPlan || visibleExercises.isEmpty()
}

/**
 * 计划详情页的状态规则（PRD 三/四/六）：肌肉图与动作列表必须始终一致。
 * 纯函数，可单测。
 */
object PlanDetailStateBuilder {

    fun build(
        date: String,
        plan: DayPlan?,
        selected: Set<MuscleGroup>,
        view: MuscleView
    ): PlanDetailUiState {
        if (plan == null) {
            return PlanDetailUiState(
                date = date,
                hasPlan = false,
                title = "",
                estimatedMinutes = 0,
                allExercises = emptyList(),
                visibleExercises = emptyList(),
                targetMuscles = emptyList(),
                heat = emptyMap(),
                selectedMuscles = selected,
                muscleView = view,
                doneSets = 0,
                totalSets = 0
            )
        }
        val visible = if (selected.isEmpty()) {
            plan.exercises
        } else {
            plan.exercises.filter { ex -> ex.primaryMuscles.any { it in selected } }
        }
        return PlanDetailUiState(
            date = plan.date,
            hasPlan = true,
            title = plan.title,
            estimatedMinutes = plan.estimatedMinutes,
            allExercises = plan.exercises,
            visibleExercises = visible,
            targetMuscles = plan.targetMuscles,
            heat = MuscleHeatPlan.levels(plan),
            selectedMuscles = selected,
            muscleView = view,
            doneSets = plan.doneSets,
            totalSets = plan.totalSets
        )
    }
}

/** 列表元素交换位置（拖拽排序的纯逻辑部分）。 */
fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    val list = toMutableList()
    val item = list.removeAt(from)
    list.add(to, item)
    return list
}