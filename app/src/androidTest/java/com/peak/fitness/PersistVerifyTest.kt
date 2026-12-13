package com.peak.fitness

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.peak.fitness.data.local.PeakDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 跨进程持久化验证（第二步）：新进程重新打开同一个 peak.db，数据必须还在。 */
@RunWith(AndroidJUnit4::class)
class PersistVerifyTest {

    @Test
    fun planStillThereAfterProcessRestart() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, PeakDatabase::class.java, PeakDatabase.DB_NAME).build()
        try {
            val plan = db.planDao().getPlan("2026-12-13")
            assertNotNull("重启后计划丢失", plan)
            assertEquals("持久化验证日", plan!!.title)
            assertEquals("seed", plan.modelName)

            val exercises = db.planDao().getExercises("2026-12-13")
            assertEquals(1, exercises.size)
            assertEquals(listOf("chest_major"), exercises[0].primaryMuscles)
            assertEquals(listOf("triceps"), exercises[0].secondaryMuscles)

            val logs = db.workoutDao().getSetLogs(exercises[0].id)
            assertEquals(2, logs.size)
            assertEquals(1, logs.count { it.done })
            assertEquals(40f, logs.first { it.done }.weightKg, 0.01f)

            assertEquals("1", db.metaDao().get("schemaVersion"))
            assertTrue(context.getDatabasePath(PeakDatabase.DB_NAME).absolutePath.contains("databases"))
        } finally {
            db.close()
        }
    }
}