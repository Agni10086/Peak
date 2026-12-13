package com.peak.fitness

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.peak.fitness.data.local.AppMetaEntity
import com.peak.fitness.data.local.ExerciseEntity
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.data.local.PlanDayEntity
import com.peak.fitness.data.local.SetLogEntity
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 跨进程持久化验证（第一步）：写一条计划与部分打卡后关闭数据库。
 * 与 PersistVerifyTest 分两次独立的 am instrument 调用运行，用来证明「杀进程再打开数据仍在」。
 */
@RunWith(AndroidJUnit4::class)
class PersistSeedTest {

    @Test
    fun writePlanThenCloseDatabase() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(PeakDatabase.DB_NAME)

        val db = Room.databaseBuilder(context, PeakDatabase::class.java, PeakDatabase.DB_NAME).build()
        try {
            db.planDao().upsertPlan(
                PlanDayEntity(
                    date = "2026-12-13",
                    title = "持久化验证日",
                    status = "planned",
                    estimatedMinutes = 40,
                    generatedAt = 1L,
                    modelName = "seed",
                    promptSnapshot = "{}"
                )
            )
            val id = db.planDao().insertExercises(
                listOf(
                    ExerciseEntity(
                        planDate = "2026-12-13",
                        orderIndex = 0,
                        name = "杠铃卧推",
                        primaryMuscles = listOf("chest_major"),
                        secondaryMuscles = listOf("triceps"),
                        sets = 2,
                        reps = 8,
                        restSec = 90,
                        targetWeightKg = 40f,
                        note = ""
                    )
                )
            ).first()
            db.workoutDao().upsertSetLog(
                SetLogEntity(exerciseId = id, setIndex = 1, weightKg = 40f, reps = 8, done = true, doneAt = 1L)
            )
            db.workoutDao().upsertSetLog(
                SetLogEntity(exerciseId = id, setIndex = 2, weightKg = 40f, reps = 8, done = false)
            )
            db.metaDao().put(AppMetaEntity("schemaVersion", "1"))
        } finally {
            db.close()
        }
    }
}