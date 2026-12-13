package com.peak.fitness

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.data.backup.BackupCodec
import com.peak.fitness.data.backup.BackupRepository
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.domain.ExerciseDraft
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.PlanStatus
import com.peak.fitness.domain.SessionStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 设备侧（真实 SQLite）验证：计划落库 → 打卡 → 结束训练 → 备份往返 → 删除级联。
 * 覆盖 PRD F23 / AC-34 / AC-36 / AC-38 / AC-24 的核心口径。
 */
@RunWith(AndroidJUnit4::class)
class WorkoutFlowTest {

    private lateinit var db: PeakDatabase
    private lateinit var plans: PlanRepository
    private lateinit var workouts: WorkoutRepository
    private lateinit var backup: BackupRepository

    private val date = "2026-12-13"

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, PeakDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        plans = PlanRepository(db)
        workouts = WorkoutRepository(db)
        backup = BackupRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedPlan(sets: Int = 4) {
        plans.saveGeneratedPlan(
            date = date,
            title = "推日（胸 + 三头）",
            estimatedMinutes = 45,
            promptSnapshot = "{}",
            modelName = "deepseek-chat",
            drafts = listOf(
                ExerciseDraft("杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR), listOf(MuscleGroup.TRICEPS), sets, 8, 90, 40f),
                ExerciseDraft("绳索下压", listOf(MuscleGroup.TRICEPS), emptyList(), 3, 12, 60, 20f)
            )
        )
    }

    @Test
    fun planSavesWithAllFields() = runBlocking {
        seedPlan()
        val day = plans.getDay(date)
        assertNotNull(day)
        assertEquals("推日（胸 + 三头）", day!!.title)
        assertEquals(2, day.exerciseCount)
        assertEquals(7, day.totalSets)
        assertEquals(0, day.doneSets)
        assertEquals(listOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.TRICEPS), day.targetMuscles)
        assertEquals(listOf(0, 1), day.exercises.map { it.orderIndex })
    }

    @Test
    fun completeSetsThenFinishSession() = runBlocking {
        seedPlan(sets = 2)
        val day = plans.getDay(date)!!
        val bench = day.exercises.first()
        val session = workouts.startSession(date)

        workouts.completeSet(bench.id, 1, 40f, 8)
        workouts.completeSet(bench.id, 2, 42.5f, 6)
        // 改重量不取消完成状态（AC-20）
        workouts.updateSetWeightAndReps(bench.id, 2, 45f, 5)

        val afterLogs = plans.getDay(date)!!
        assertEquals(2, afterLogs.doneSets)
        assertTrue(afterLogs.exercises.first { it.id == bench.id }.isDone)

        workouts.finishSession(session.id, date, durationSec = 2700)

        val saved = workouts.getSession(session.id)!!
        assertEquals(SessionStatus.FINISHED, saved.status)
        assertEquals(2, saved.doneSets)
        assertEquals(2700, saved.durationSec)
        assertNotNull(saved.finishedAt)
        assertEquals(PlanStatus.IN_PROGRESS, plans.getDay(date)!!.status)
    }

    @Test
    fun finishingAllSetsMarksPlanCompleted() = runBlocking {
        plans.saveGeneratedPlan(
            date = date,
            title = "小套餐",
            estimatedMinutes = 20,
            promptSnapshot = "{}",
            modelName = "deepseek-chat",
            drafts = listOf(
                ExerciseDraft("绳索下压", listOf(MuscleGroup.TRICEPS), emptyList(), 2, 12, 60, 20f)
            )
        )
        val exercise = plans.getDay(date)!!.exercises.first()
        val session = workouts.startSession(date)
        workouts.completeSet(exercise.id, 1, 20f, 12)
        workouts.completeSet(exercise.id, 2, 20f, 12)
        workouts.finishSession(session.id, date, 600)
        assertEquals(PlanStatus.COMPLETED, plans.getDay(date)!!.status)
    }

    @Test
    fun backupJsonHasNoApiKeyAndRoundTrips() = runBlocking {
        seedPlan(sets = 2)
        val session = workouts.startSession(date)
        val bench = plans.getDay(date)!!.exercises.first()
        workouts.completeSet(bench.id, 1, 40f, 8)
        workouts.finishSession(session.id, date, 900)

        val json = backup.exportJson("1.0.0")
        assertTrue(json.contains("peak") || json.contains("schemaVersion"))
        assertTrue("备份里不应出现 sk- 开头的 Key", !json.contains("sk-"))

        val parsed = BackupCodec.decode(json)
        assertEquals(1, parsed.plans.size)
        assertEquals(1, parsed.sessions.size)
        assertEquals(2, parsed.plans.first().exercises.size)

        backup.clearAll()
        assertNull(plans.getDay(date))
        assertTrue(workouts.finishedSessions().isEmpty())

        val summary = backup.restore(parsed)
        assertEquals(1, summary.planCount)
        assertEquals(1, summary.sessionCount)

        val restored = plans.getDay(date)
        assertNotNull(restored)
        assertEquals("推日（胸 + 三头）", restored!!.title)
        assertEquals(2, restored.exerciseCount)
        // 完成的那一组也恢复了
        assertTrue(restored.doneSets >= 1)
        assertEquals(1, workouts.finishedSessions().size)
    }

    @Test
    fun deletingPlanCascadesExercisesAndLogs() = runBlocking {
        seedPlan()
        val before = db.planDao().getExercises(date).size
        assertEquals(2, before)
        plans.deletePlan(date)
        assertNull(plans.getDay(date))
        assertEquals(0, db.planDao().getExercises(date).size)
        assertEquals(0, db.workoutDao().setLogsForDate(date).size)
    }

    @Test
    fun deletingSessionRemovesItFromHistory() = runBlocking {
        seedPlan(sets = 1)
        val session = workouts.startSession(date)
        val exercise = plans.getDay(date)!!.exercises.first()
        workouts.completeSet(exercise.id, 1, 40f, 8)
        workouts.finishSession(session.id, date, 300)
        assertEquals(1, workouts.finishedSessions().size)
        workouts.deleteSession(session.id)
        assertTrue(workouts.finishedSessions().isEmpty())
    }
}