package com.peak.fitness.data

import com.peak.fitness.data.local.ExerciseEntity
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.data.local.PlanDayEntity
import com.peak.fitness.domain.DayPlan
import com.peak.fitness.domain.ExerciseDraft
import com.peak.fitness.domain.ExerciseView
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.PlanStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class PlanRepository(private val db: PeakDatabase) {

    private val planDao = db.planDao()
    private val workoutDao = db.workoutDao()

    fun observeDay(date: String): Flow<DayPlan?> =
        combine(
            planDao.observePlan(date),
            planDao.observeExercises(date),
            workoutDao.observeDoneSetCount(date)
        ) { plan, exercises, _ ->
            plan?.let { toDayPlan(it, exercises, workoutDao.setLogsForDate(date)) }
        }

    suspend fun getDay(date: String): DayPlan? {
        val plan = planDao.getPlan(date) ?: return null
        val exercises = planDao.getExercises(date)
        return toDayPlan(plan, exercises, workoutDao.setLogsForDate(date))
    }

    suspend fun hasPlan(date: String): Boolean = planDao.getPlan(date) != null

    /** 保存 AI 生成的整套计划：整日覆盖，不会留下半截数据。 */
    suspend fun saveGeneratedPlan(
        date: String,
        title: String,
        estimatedMinutes: Int,
        promptSnapshot: String,
        modelName: String,
        drafts: List<ExerciseDraft>
    ) {
        require(drafts.isNotEmpty()) { "计划不能为空" }
        val now = System.currentTimeMillis()
        val plan = PlanDayEntity(
            date = date,
            title = title,
            status = PlanStatus.PLANNED,
            estimatedMinutes = estimatedMinutes,
            generatedAt = now,
            modelName = modelName,
            promptSnapshot = promptSnapshot
        )
        val exercises = drafts.mapIndexed { index, draft ->
            ExerciseEntity(
                planDate = date,
                orderIndex = index,
                name = draft.name,
                primaryMuscles = draft.primaryMuscles.map { it.code },
                secondaryMuscles = draft.secondaryMuscles.map { it.code },
                sets = draft.sets,
                reps = draft.reps,
                restSec = draft.restSec,
                targetWeightKg = draft.targetWeightKg,
                note = draft.note
            )
        }
        planDao.replacePlan(plan, exercises)
    }

    suspend fun deletePlan(date: String) {
        workoutDao.clearSetLogsForDate(date)
        planDao.deletePlan(date)
    }

    suspend fun reorder(date: String, orderedIds: List<Long>) {
        planDao.reorder(date, orderedIds)
    }

    suspend fun updateExercise(exercise: ExerciseEntity) {
        planDao.updateExercise(exercise)
    }

    suspend fun markStatus(date: String, status: String) {
        planDao.updateStatus(date, status)
    }

    fun observeRecentPlans(limit: Int): Flow<List<PlanDayEntity>> =
        planDao.observeRecentPlans(limit)

    private fun toDayPlan(
        plan: PlanDayEntity,
        exercises: List<ExerciseEntity>,
        setLogs: List<com.peak.fitness.data.local.SetLogEntity>
    ): DayPlan {
        val doneByExercise = setLogs.filter { it.done }.groupingBy { it.exerciseId }.eachCount()
        return DayPlan(
            date = plan.date,
            title = plan.title,
            status = plan.status,
            estimatedMinutes = plan.estimatedMinutes,
            modelName = plan.modelName,
            exercises = exercises.map { e ->
                ExerciseView(
                    id = e.id,
                    orderIndex = e.orderIndex,
                    name = e.name,
                    primaryMuscles = e.primaryMuscles.mapNotNull { MuscleGroup.fromCode(it) },
                    secondaryMuscles = e.secondaryMuscles.mapNotNull { MuscleGroup.fromCode(it) },
                    sets = e.sets,
                    reps = e.reps,
                    restSec = e.restSec,
                    targetWeightKg = e.targetWeightKg,
                    note = e.note,
                    doneSets = doneByExercise[e.id] ?: 0
                )
            }
        )
    }
}