package com.peak.fitness

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.SettingsStore
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.domain.ExerciseDraft
import com.peak.fitness.domain.MuscleGroup
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * 走查辅助（仅测试）：把今天计划全部组打完并结束训练，用来核对首页「今日已完成 ✓」与总结页。
 * 同时可选写入一个假 Key，便于人工核对「测试连接」的鉴权失败提示。
 */
@RunWith(AndroidJUnit4::class)
class DemoCompleteSeedTest {

    @Test
    fun completeWholePlanAndSeedFakeKey() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SettingsStore(context).setApiKey("sk-demo-invalid-key-for-auth-check")

        val db = Room.databaseBuilder(context, PeakDatabase::class.java, PeakDatabase.DB_NAME).build()
        try {
            val plans = PlanRepository(db)
            val workouts = WorkoutRepository(db)
            val today = LocalDate.now().toString()

            plans.saveGeneratedPlan(
                date = today,
                title = "全身循环（完成态）",
                estimatedMinutes = 35,
                promptSnapshot = "{}",
                modelName = "deepseek-chat",
                drafts = listOf(
                    ExerciseDraft("哑铃深蹲", listOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEUS), emptyList(), 3, 12, 75, 12f),
                    ExerciseDraft("俯身划船", listOf(MuscleGroup.LATISSIMUS), listOf(MuscleGroup.BICEPS), 3, 10, 75, 14f)
                )
            )

            // 清掉已有会话，保证只有一次完整训练
            db.workoutDao().clearSessions()

            val exercises = plans.getDay(today)!!.exercises
            val session = workouts.startSession(today)
            exercises.forEach { ex ->
                repeat(ex.sets) { index ->
                    workouts.completeSet(ex.id, index + 1, ex.targetWeightKg, ex.reps)
                }
            }
            workouts.finishSession(session.id, today, 2100)
        } finally {
            db.close()
        }
    }
}