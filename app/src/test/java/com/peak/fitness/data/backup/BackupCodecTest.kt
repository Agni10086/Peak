package com.peak.fitness.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.ProfileRepository
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.domain.ExerciseDraft
import com.peak.fitness.domain.MuscleGroup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** PRD 7.3/7.4 + AC-36–AC-38：备份要能带得走、回得去，并且不含密钥。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupCodecTest {

    private lateinit var db: PeakDatabase
    private lateinit var plans: PlanRepository
    private lateinit var workouts: WorkoutRepository
    private lateinit var profiles: ProfileRepository
    private lateinit var backup: BackupRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PeakDatabase::class.java
        ).allowMainThreadQueries().build()
        plans = PlanRepository(db)
        workouts = WorkoutRepository(db)
        profiles = ProfileRepository(db)
        backup = BackupRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun seed() {
        profiles.ensureSeeded()
        plans.saveGeneratedPlan(
            date = "2026-12-13",
            title = "推日（胸 + 三头）",
            estimatedMinutes = 45,
            promptSnapshot = "goal=muscle_gain",
            modelName = "deepseek-chat",
            drafts = listOf(
                ExerciseDraft("杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR), listOf(MuscleGroup.TRICEPS), 4, 8, 90)
            )
        )
        val day = plans.getDay("2026-12-13")!!
        workouts.completeSet(day.exercises[0].id, 1, 40f, 8)
        val session = workouts.startSession("2026-12-13")
        workouts.finishSession(session.id, "2026-12-13", 2700)
    }

    @Test
    fun exportThenDecodeKeepsEverything() = runBlocking {
        seed()
        // 回归：结束训练后动作必须还在（曾被 REPLACE + 外键级联误删）
        val byDate = db.planDao().getExercises("2026-12-13")
        assertEquals("导出前当天动作应存在", 1, byDate.size)
        assertEquals(
            "整库查询应与按日期查询一致",
            byDate.size,
            db.planDao().getAllExercises().size
        )
        assertEquals("打卡记录应保留", 1, db.workoutDao().getAllSetLogs().size)

        val json = backup.exportJson("1.0.0")
        val file = BackupCodec.decode(json)

        assertEquals(1, file.plans.size)
        assertEquals("推日（胸 + 三头）", file.plans[0].title)
        assertEquals(
            "动作导出为空，JSON 片段：${json.take(700)}",
            1,
            file.plans[0].exercises.size
        )
        assertEquals(1, file.plans[0].exercises[0].setLogs.size)
        assertEquals(1, file.sessions.size)
        assertEquals("muscle_gain", file.profile?.goal)
    }

    @Test
    fun backupContainsNoApiKey() = runBlocking {
        seed()
        val json = backup.exportJson("1.0.0")
        assertTrue("备份文件不应出现 sk- 前缀的密钥", !json.contains("sk-"))
        assertTrue(!json.lowercase().contains("apikey"))
        assertTrue(!json.lowercase().contains("api_key"))
    }

    @Test
    fun restoreRebuildsDataAndCounts() = runBlocking {
        seed()
        val file = BackupCodec.decode(backup.exportJson("1.0.0"))

        backup.clearAll()
        assertEquals(0, db.planDao().getAllPlans().size)

        val summary = backup.restore(file)
        assertEquals(1, summary.planCount)
        assertEquals(1, summary.sessionCount)

        val day = plans.getDay("2026-12-13")
        assertEquals("推日（胸 + 三头）", day?.title)
        assertEquals(1, day?.doneSets)
        assertEquals(1, db.workoutDao().getAllSessions().size)
        assertEquals(1, db.workoutDao().getAllSetLogs().size)
    }

    @Test
    fun restoreRejectsTooNewSchema() {
        val json = """
            {"schemaVersion":99,"appVersion":"9.9.9","exportedAt":"x",
             "plans":[{"date":"2026-12-13","title":"t","exercises":[]}],"sessions":[]}
        """.trimIndent()
        try {
            BackupCodec.decode(json)
            fail("应当拒绝更高 schema 的备份")
        } catch (e: BackupInvalidException) {
            assertTrue(e.message!!.contains("升级"))
        }
    }

    @Test
    fun restoreRejectsGarbage() {
        try {
            BackupCodec.decode("这不是备份文件")
            fail("应当拒绝非 JSON")
        } catch (e: BackupInvalidException) {
            assertTrue(e.message!!.contains("不是有效的"))
        }
    }

    @Test
    fun rejectsEmptyBackup() {
        val json = """{"schemaVersion":1,"appVersion":"1.0.0","exportedAt":"x","plans":[],"sessions":[]}"""
        try {
            BackupCodec.decode(json)
            fail("应当拒绝空备份")
        } catch (e: BackupInvalidException) {
            assertTrue(e.message!!.contains("没有任何"))
        }
    }

    @Test
    fun rejectsBadDateFormat() {
        val json = """
            {"schemaVersion":1,"appVersion":"1.0.0","exportedAt":"x",
             "plans":[{"date":"13/12/2026","title":"t","exercises":[]}],"sessions":[]}
        """.trimIndent()
        try {
            BackupCodec.decode(json)
            fail("应当拒绝非法日期")
        } catch (e: BackupInvalidException) {
            assertTrue(e.message!!.contains("日期格式"))
        }
    }

    @Test
    fun sessionStatusSurvivesRoundTrip() = runBlocking {
        seed()
        val file = BackupCodec.decode(backup.exportJson("1.0.0"))
        backup.clearAll()
        backup.restore(file)
        val sessions = db.workoutDao().getAllSessions()
        assertEquals("finished", sessions.first().status)
        assertEquals(2700, sessions.first().durationSec)
    }
}