package com.peak.fitness.data

import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.data.local.SetLogEntity
import com.peak.fitness.data.local.SessionEntity
import com.peak.fitness.domain.SessionStatus
import com.peak.fitness.domain.SessionView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WorkoutRepository(private val db: PeakDatabase) {

    private val workoutDao = db.workoutDao()
    private val planDao = db.planDao()

    fun observeFinishedSessions(): Flow<List<SessionView>> =
        workoutDao.observeFinishedSessions().map { list -> list.map { it.toView() } }

    suspend fun finishedSessions(): List<SessionView> =
        workoutDao.finishedSessions().map { it.toView() }

    suspend fun getSession(id: Long): SessionView? = workoutDao.getSession(id)?.toView()

    suspend fun activeSession(): SessionView? = workoutDao.activeSession()?.toView()

    /** 开始训练：当天已有未完成的训练就接着用，避免产生两条并行记录。 */
    suspend fun startSession(date: String): SessionView {
        val planned = planDao.getExercises(date).sumOf { it.sets }
        val existing = workoutDao.activeSession()
        if (existing != null && existing.date == date) {
            return existing.toView()
        }
        val id = workoutDao.insertSession(
            SessionEntity(
                date = date,
                startedAt = System.currentTimeMillis(),
                plannedSets = planned,
                doneSets = 0,
                status = SessionStatus.IN_PROGRESS
            )
        )
        return workoutDao.getSession(id)!!.toView()
    }

    /** 完成一组：写入或更新该组的打卡记录。 */
    suspend fun completeSet(exerciseId: Long, setIndex: Int, weightKg: Float, reps: Int) {
        val logs = workoutDao.getSetLogs(exerciseId)
        val existing = logs.firstOrNull { it.setIndex == setIndex }
        if (existing == null) {
            workoutDao.upsertSetLog(
                SetLogEntity(
                    exerciseId = exerciseId,
                    setIndex = setIndex,
                    weightKg = weightKg,
                    reps = reps,
                    done = true,
                    doneAt = System.currentTimeMillis()
                )
            )
        } else {
            workoutDao.updateSetLog(
                existing.copy(weightKg = weightKg, reps = reps, done = true, doneAt = System.currentTimeMillis())
            )
        }
    }

    suspend fun undoSet(exerciseId: Long, setIndex: Int) {
        val existing = workoutDao.getSetLogs(exerciseId).firstOrNull { it.setIndex == setIndex } ?: return
        workoutDao.updateSetLog(existing.copy(done = false, doneAt = null))
    }

    suspend fun updateSetWeightAndReps(exerciseId: Long, setIndex: Int, weightKg: Float, reps: Int) {
        val existing = workoutDao.getSetLogs(exerciseId).firstOrNull { it.setIndex == setIndex } ?: return
        workoutDao.updateSetLog(existing.copy(weightKg = weightKg, reps = reps))
    }

    suspend fun setLogsOf(exerciseId: Long): List<SetLogEntity> = workoutDao.getSetLogs(exerciseId)

    /** 结束训练：写入时长与完成组数，并把当天计划状态同步成实际结果。 */
    suspend fun finishSession(sessionId: Long, date: String, durationSec: Int, status: String = SessionStatus.FINISHED) {
        val session = workoutDao.getSession(sessionId) ?: return
        val done = workoutDao.doneSetCount(date)
        val planned = session.plannedSets
        workoutDao.updateSession(
            session.copy(
                finishedAt = System.currentTimeMillis(),
                durationSec = durationSec,
                doneSets = done,
                status = if (done == 0) SessionStatus.ABANDONED else status
            )
        )
        // 用 UPDATE 而不是 REPLACE：REPLACE 会触发外键级联，把当天动作与打卡记录一起删掉
        val planStatus = if (planned > 0 && done >= planned) {
            com.peak.fitness.domain.PlanStatus.COMPLETED
        } else {
            com.peak.fitness.domain.PlanStatus.IN_PROGRESS
        }
        db.planDao().updateStatus(date, planStatus)
    }

    suspend fun deleteSession(id: Long) {
        workoutDao.deleteSession(id)
    }

    suspend fun doneSetCount(date: String): Int = workoutDao.doneSetCount(date)

    private fun SessionEntity.toView() = SessionView(
        id = id,
        date = date,
        startedAt = startedAt,
        finishedAt = finishedAt,
        durationSec = durationSec,
        plannedSets = plannedSets,
        doneSets = doneSets,
        status = status,
        note = note
    )
}