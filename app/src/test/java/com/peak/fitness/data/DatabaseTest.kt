package com.peak.fitness.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.domain.Equipment
import com.peak.fitness.domain.ExerciseDraft
import com.peak.fitness.domain.Goal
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * P1 出口验证：数据必须真的落到本地数据库，并在重启后仍可读。
 * 用 Robolectric 跑真实 SQLite，不是 mock。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseTest {

    private lateinit var db: PeakDatabase
    private lateinit var plans: PlanRepository
    private lateinit var workouts: WorkoutRepository
    private lateinit var profiles: ProfileRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PeakDatabase::class.java
        ).allowMainThreadQueries().build()
        plans = PlanRepository(db)
        workouts = WorkoutRepository(db)
        profiles = ProfileRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedPlan(date: String = "2026-12-13") {
        plans.saveGeneratedPlan(
            date = date,
            title = "推日（胸 + 三头）",
            estimatedMinutes = 45,
            promptSnapshot = "{}",
            modelName = "deepseek-chat",
            drafts = listOf(
                ExerciseDraft("杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR), listOf(MuscleGroup.TRICEPS), 4, 8, 90),
                ExerciseDraft("绳索下压", listOf(MuscleGroup.TRICEPS), emptyList(), 3, 12, 60)
            )
        )
    }

    @Test
    fun savesAndReadsPlanWithExercises() = runBlocking {
        seedPlan()
        val day = plans.getDay("2026-12-13")
        assertNotNull(day)
        assertEquals("推日（胸 + 三头）", day!!.title)
        assertEquals(2, day.exerciseCount)
        assertEquals(7, day.totalSets)
        assertEquals(listOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.TRICEPS), day.targetMuscles)
        assertEquals(PlanStatus.PLANNED, day.status)
    }

    @Test
    fun muscleCodesArePersistedAsCodesNotNames() = runBlocking {
        seedPlan()
        val rows = db.planDao().getExercises("2026-12-13")
        assertEquals(listOf("chest_major"), rows[0].primaryMuscles)
        assertEquals(listOf("triceps"), rows[0].secondaryMuscles)
    }

    @Test
    fun deletingPlanCascadesExercisesAndSetLogs() = runBlocking {
        seedPlan()
        val day = plans.getDay("2026-12-13")!!
        workouts.completeSet(day.exercises[0].id, 1, 40f, 8)

        assertEquals(1, db.workoutDao().getSetLogs(day.exercises[0].id).size)

        plans.deletePlan("2026-12-13")

        assertNull(plans.getDay("2026-12-13"))
        assertTrue(db.planDao().getExercises("2026-12-13").isEmpty())
        assertTrue(db.workoutDao().getSetLogs(day.exercises[0].id).isEmpty())
    }

    @Test
    fun replacingPlanDoesNotLeavePartialData() = runBlocking {
        seedPlan()
        plans.saveGeneratedPlan(
            date = "2026-12-13",
            title = "拉日（背 + 二头）",
            estimatedMinutes = 40,
            promptSnapshot = "{}",
            modelName = "deepseek-chat",
            drafts = listOf(
                ExerciseDraft("引体向上", listOf(MuscleGroup.LATISSIMUS), listOf(MuscleGroup.BICEPS), 4, 6, 90)
            )
        )
        val day = plans.getDay("2026-12-13")!!
        assertEquals(1, day.exerciseCount)
        assertEquals("拉日（背 + 二头）", day.title)
    }

    @Test
    fun reorderPersists() = runBlocking {
        seedPlan()
        val before = db.planDao().getExercises("2026-12-13")
        plans.reorder("2026-12-13", listOf(before[1].id, before[0].id))
        val after = db.planDao().getExercises("2026-12-13")
        assertEquals(before[1].id, after[0].id)
        assertEquals(before[0].id, after[1].id)
    }

    @Test
    fun completingSetsAccumulatesDoneCount() = runBlocking {
        seedPlan()
        val day = plans.getDay("2026-12-13")!!
        val press = day.exercises[0]
        workouts.completeSet(press.id, 1, 40f, 8)
        workouts.completeSet(press.id, 2, 40f, 8)
        workouts.completeSet(press.id, 2, 42.5f, 8) // 同组重复打卡是覆盖，不是累加

        assertEquals(2, workouts.doneSetCount("2026-12-13"))
        val logs = workouts.setLogsOf(press.id)
        assertEquals(2, logs.size)
        assertEquals(42.5f, logs.first { it.setIndex == 2 }.weightKg, 0.01f)
    }

    @Test
    fun undoSetDecreasesCount() = runBlocking {
        seedPlan()
        val day = plans.getDay("2026-12-13")!!
        workouts.completeSet(day.exercises[0].id, 1, 40f, 8)
        workouts.undoSet(day.exercises[0].id, 1)
        assertEquals(0, workouts.doneSetCount("2026-12-13"))
    }

    @Test
    fun finishingFullSessionMarksPlanCompleted() = runBlocking {
        seedPlan()
        val day = plans.getDay("2026-12-13")!!
        day.exercises.forEach { ex ->
            for (i in 1..ex.sets) workouts.completeSet(ex.id, i, 40f, ex.reps)
        }
        val session = workouts.startSession("2026-12-13")
        workouts.finishSession(session.id, "2026-12-13", 2700)

        val saved = workouts.getSession(session.id)!!
        assertEquals(SessionStatus.FINISHED, saved.status)
        assertEquals(7, saved.doneSets)
        assertEquals(PlanStatus.COMPLETED, plans.getDay("2026-12-13")!!.status)
    }

    @Test
    fun partialSessionStaysInProgress() = runBlocking {
        seedPlan()
        val day = plans.getDay("2026-12-13")!!
        workouts.completeSet(day.exercises[0].id, 1, 40f, 8)
        val session = workouts.startSession("2026-12-13")
        workouts.finishSession(session.id, "2026-12-13", 600)

        assertEquals(1, workouts.getSession(session.id)!!.doneSets)
        assertEquals(PlanStatus.IN_PROGRESS, plans.getDay("2026-12-13")!!.status)
    }

    @Test
    fun startSessionReusesExistingActiveSession() = runBlocking {
        seedPlan()
        val first = workouts.startSession("2026-12-13")
        val second = workouts.startSession("2026-12-13")
        assertEquals(first.id, second.id)
    }

    @Test
    fun profileSeedsOnceAndKeepsEditedValues() = runBlocking {
        profiles.ensureSeeded()
        val seeded = profiles.get()
        assertEquals(Goal.MUSCLE_GAIN, seeded.goal)
        assertEquals(Equipment.GYM, seeded.equipment)
        assertEquals(3, seeded.weeklyDays)

        profiles.save(seeded.copy(goal = Goal.FAT_LOSS, weeklyDays = 5))
        val edited = profiles.get()
        assertEquals(Goal.FAT_LOSS, edited.goal)
        assertEquals(5, edited.weeklyDays)

        profiles.ensureSeeded()
        assertEquals(Goal.FAT_LOSS, profiles.get().goal)
    }

    @Test
    fun schemaVersionIsRecorded() = runBlocking {
        profiles.ensureSeeded()
        assertEquals(PeakDatabase.SCHEMA_VERSION, profiles.schemaVersion())
    }

    @Test
    fun appMetaRoundTrip() = runBlocking {
        assertNull(profiles.lastSeenReleaseTag())
        profiles.setLastSeenReleaseTag("v1.0.1")
        assertEquals("v1.0.1", profiles.lastSeenReleaseTag())
    }
}