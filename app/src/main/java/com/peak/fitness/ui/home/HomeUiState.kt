package com.peak.fitness.ui.home

import com.peak.fitness.domain.DayPlan
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.StatsCalculator
import com.peak.fitness.domain.body.MuscleHeatPlan
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class HomeMode {
    /** 今天没排计划，也没配 Key */
    EMPTY_NO_KEY,

    /** 今天没排计划，但有 Key */
    EMPTY,

    /** 有计划、一组都没练 */
    NOT_STARTED,

    /** 练了一部分 */
    IN_PROGRESS,

    /** 全部练完 */
    COMPLETED
}

data class HomeUiState(
    val date: String,
    val mode: HomeMode,
    val title: String?,
    val exerciseCount: Int,
    val estimatedMinutes: Int,
    val doneSets: Int,
    val totalSets: Int,
    val doneExercises: Int,
    val targetMuscles: List<MuscleGroup>,
    val heat: Map<MuscleGroup, Int>,
    val primaryActionLabel: String,
    val streakDays: Int,
    val weekCount: Int,
    val totalCount: Int
) {
    val hasPlan: Boolean get() = title != null
    val progressFraction: Float
        get() = if (totalSets <= 0) 0f else (doneSets.toFloat() / totalSets).coerceIn(0f, 1f)
}

/**
 * 首页状态的全部判定规则集中在这里（纯函数，可单测）。
 * 对应 PRD 3.3「首页的状态变化」。
 */
object HomeStateBuilder {

    fun build(
        date: String,
        plan: DayPlan?,
        hasApiKey: Boolean,
        sessionDates: List<String>,
        today: String = date
    ): HomeUiState {
        val streak = StatsCalculator.streakDays(sessionDates, today)
        val week = StatsCalculator.weekCount(sessionDates, today)
        val total = sessionDates.size

        if (plan == null) {
            return HomeUiState(
                date = date,
                mode = if (hasApiKey) HomeMode.EMPTY else HomeMode.EMPTY_NO_KEY,
                title = null,
                exerciseCount = 0,
                estimatedMinutes = 0,
                doneSets = 0,
                totalSets = 0,
                doneExercises = 0,
                targetMuscles = emptyList(),
                heat = emptyMap(),
                primaryActionLabel = if (hasApiKey) "生成今日计划" else "先配置 API Key",
                streakDays = streak,
                weekCount = week,
                totalCount = total
            )
        }

        val mode = when {
            plan.totalSets > 0 && plan.doneSets >= plan.totalSets -> HomeMode.COMPLETED
            plan.doneSets > 0 -> HomeMode.IN_PROGRESS
            else -> HomeMode.NOT_STARTED
        }

        val action = when (mode) {
            HomeMode.COMPLETED -> "今日已完成 ✓"
            HomeMode.IN_PROGRESS -> "继续训练 ${plan.doneExerciseCount}/${plan.exerciseCount}"
            else -> "开始训练"
        }

        return HomeUiState(
            date = date,
            mode = mode,
            title = plan.title,
            exerciseCount = plan.exerciseCount,
            estimatedMinutes = plan.estimatedMinutes,
            doneSets = plan.doneSets,
            totalSets = plan.totalSets,
            doneExercises = plan.doneExerciseCount,
            targetMuscles = plan.targetMuscles,
            heat = MuscleHeatPlan.levels(plan),
            primaryActionLabel = action,
            streakDays = streak,
            weekCount = week,
            totalCount = total
        )
    }

    /** 顶栏日期，例如「12月13日 周六」。 */
    fun dateLabel(date: String): String = runCatching {
        LocalDate.parse(date).format(DateTimeFormatter.ofPattern("M月d日 E", Locale.CHINA))
    }.getOrDefault(date)
}