package com.peak.fitness.data.backup

import com.peak.fitness.data.local.AppMetaEntity
import com.peak.fitness.data.local.ExerciseEntity
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.data.local.PlanDayEntity
import com.peak.fitness.data.local.ProfileEntity
import com.peak.fitness.data.local.SessionEntity
import com.peak.fitness.data.local.SetLogEntity
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class ImportSummary(val planCount: Int, val sessionCount: Int)

/**
 * 备份的读写（PRD 7.4）：导出全量 JSON，恢复走"先校验、再预览、最后整库覆盖"。
 */
class BackupRepository(private val db: PeakDatabase) {

    suspend fun buildBackup(appVersion: String): BackupFile {
        val profile = db.profileDao().get()
        val plans = db.planDao().getAllPlans()
        val exercises = db.planDao().getAllExercises()
        val setLogs = db.workoutDao().getAllSetLogs()
        val sessions = db.workoutDao().getAllSessions()

        val logsByExercise = setLogs.groupBy { it.exerciseId }
        val exercisesByDate = exercises.groupBy { it.planDate }

        return BackupFile(
            schemaVersion = BackupCodec.CURRENT_SCHEMA,
            appVersion = appVersion,
            exportedAt = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            profile = profile?.let {
                BackupProfile(
                    heightCm = it.heightCm,
                    weightKg = it.weightKg,
                    goal = it.goal,
                    experience = it.experience,
                    equipment = it.equipment,
                    weeklyDays = it.weeklyDays,
                    sessionMinutes = it.sessionMinutes,
                    injuries = it.injuries
                )
            },
            plans = plans.map { plan ->
                BackupPlan(
                    date = plan.date,
                    title = plan.title,
                    status = plan.status,
                    estimatedMinutes = plan.estimatedMinutes,
                    generatedAt = plan.generatedAt,
                    modelName = plan.modelName,
                    promptSnapshot = plan.promptSnapshot,
                    exercises = exercisesByDate[plan.date].orEmpty().map { ex ->
                        BackupExercise(
                            orderIndex = ex.orderIndex,
                            name = ex.name,
                            primaryMuscles = ex.primaryMuscles,
                            secondaryMuscles = ex.secondaryMuscles,
                            sets = ex.sets,
                            reps = ex.reps,
                            restSec = ex.restSec,
                            targetWeightKg = ex.targetWeightKg,
                            note = ex.note,
                            setLogs = logsByExercise[ex.id].orEmpty().map { log ->
                                BackupSetLog(
                                    setIndex = log.setIndex,
                                    weightKg = log.weightKg,
                                    reps = log.reps,
                                    done = log.done,
                                    doneAt = log.doneAt
                                )
                            }
                        )
                    }
                )
            },
            sessions = sessions.map { s ->
                BackupSession(
                    date = s.date,
                    startedAt = s.startedAt,
                    finishedAt = s.finishedAt,
                    durationSec = s.durationSec,
                    plannedSets = s.plannedSets,
                    doneSets = s.doneSets,
                    status = s.status,
                    note = s.note
                )
            }
        )
    }

    suspend fun exportJson(appVersion: String): String = BackupCodec.encode(buildBackup(appVersion))

    /** 恢复：整库覆盖（第一版不做合并）。返回恢复了多少条，便于用户核对。 */
    suspend fun restore(backup: BackupFile): ImportSummary {
        clearAll()
        backup.profile?.let { p ->
            db.profileDao().upsert(
                ProfileEntity(
                    heightCm = p.heightCm,
                    weightKg = p.weightKg,
                    goal = p.goal,
                    experience = p.experience,
                    equipment = p.equipment,
                    weeklyDays = p.weeklyDays,
                    sessionMinutes = p.sessionMinutes,
                    injuries = p.injuries,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        backup.plans.forEach { plan ->
            db.planDao().upsertPlan(
                PlanDayEntity(
                    date = plan.date,
                    title = plan.title,
                    status = plan.status,
                    estimatedMinutes = plan.estimatedMinutes,
                    generatedAt = plan.generatedAt,
                    modelName = plan.modelName,
                    promptSnapshot = plan.promptSnapshot
                )
            )
            val exercises = plan.exercises.map { ex ->
                ExerciseEntity(
                    planDate = plan.date,
                    orderIndex = ex.orderIndex,
                    name = ex.name,
                    primaryMuscles = ex.primaryMuscles,
                    secondaryMuscles = ex.secondaryMuscles,
                    sets = ex.sets,
                    reps = ex.reps,
                    restSec = ex.restSec,
                    targetWeightKg = ex.targetWeightKg,
                    note = ex.note
                )
            }
            val ids = db.planDao().insertExercises(exercises)
            plan.exercises.forEachIndexed { index, ex ->
                val exerciseId = ids.getOrNull(index) ?: return@forEachIndexed
                ex.setLogs.forEach { log ->
                    db.workoutDao().upsertSetLog(
                        SetLogEntity(
                            exerciseId = exerciseId,
                            setIndex = log.setIndex,
                            weightKg = log.weightKg,
                            reps = log.reps,
                            done = log.done,
                            doneAt = log.doneAt
                        )
                    )
                }
            }
        }
        backup.sessions.forEach { s ->
            db.workoutDao().insertSession(
                SessionEntity(
                    date = s.date,
                    startedAt = s.startedAt,
                    finishedAt = s.finishedAt,
                    durationSec = s.durationSec,
                    plannedSets = s.plannedSets,
                    doneSets = s.doneSets,
                    status = s.status,
                    note = s.note
                )
            )
        }
        db.metaDao().put(AppMetaEntity("schemaVersion", backup.schemaVersion.toString()))
        return ImportSummary(planCount = backup.plans.size, sessionCount = backup.sessions.size)
    }

    suspend fun clearAll() {
        db.workoutDao().clearSetLogs()
        db.workoutDao().clearSessions()
        db.planDao().clearExercises()
        db.planDao().clearPlans()
    }
}