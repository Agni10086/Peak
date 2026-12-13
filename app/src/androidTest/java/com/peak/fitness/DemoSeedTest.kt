package com.peak.fitness

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.domain.ExerciseDraft
import com.peak.fitness.domain.MuscleGroup
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * 设备侧演示数据（仅测试用）：往真实 peak.db 里写今天与昨天的数据，
 * 便于在模拟器上走查首页肌肉高亮、计划详情、训练中、记录详情等界面。
 * 不属于交付逻辑，不会被打进应用运行时。
 */
@RunWith(AndroidJUnit4::class)
class DemoSeedTest {

    @Test
    fun seedTodayAndYesterday() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, PeakDatabase::class.java, PeakDatabase.DB_NAME).build()
        try {
            val plans = PlanRepository(db)
            val workouts = WorkoutRepository(db)

            val today = LocalDate.now().toString()
            val yesterday = LocalDate.now().minusDays(1).toString()

            plans.saveGeneratedPlan(
                date = today,
                title = "推日（胸 + 三头）",
                estimatedMinutes = 45,
                promptSnapshot = "{}",
                modelName = "deepseek-chat",
                drafts = listOf(
                    ExerciseDraft("杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR), listOf(MuscleGroup.TRICEPS), 4, 8, 90, 40f, "肩胛骨收紧，下放到胸口"),
                    ExerciseDraft("上斜哑铃卧推", listOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.DELTOID_FRONT), emptyList(), 3, 10, 75, 16f),
                    ExerciseDraft("绳索下压", listOf(MuscleGroup.TRICEPS), emptyList(), 3, 12, 60, 20f),
                    ExerciseDraft("俯卧撑", listOf(MuscleGroup.CHEST_MAJOR), listOf(MuscleGroup.TRICEPS, MuscleGroup.ABS), 3, 15, 60, 0f)
                )
            )

            // 今天的训练只做了一部分，首页应显示「继续训练 x/n」
            val todayExercises = plans.getDay(today)!!.exercises
            val session = workouts.startSession(today)
            workouts.completeSet(todayExercises[0].id, 1, 40f, 8)
            workouts.completeSet(todayExercises[0].id, 2, 40f, 8)
            workouts.completeSet(todayExercises[1].id, 1, 16f, 10)
            workouts.finishSession(session.id, today, 900)

            // 昨天的完整训练，用于记录页与筛选
            plans.saveGeneratedPlan(
                date = yesterday,
                title = "拉日（背 + 二头）",
                estimatedMinutes = 40,
                promptSnapshot = "{}",
                modelName = "deepseek-chat",
                drafts = listOf(
                    ExerciseDraft("引体向上", listOf(MuscleGroup.LATISSIMUS), listOf(MuscleGroup.BICEPS), 4, 6, 90, 0f),
                    ExerciseDraft("哑铃弯举", listOf(MuscleGroup.BICEPS), emptyList(), 3, 12, 60, 12f)
                )
            )
            val yExercises = plans.getDay(yesterday)!!.exercises
            val ySession = workouts.startSession(yesterday)
            yExercises.forEach { ex ->
                repeat(ex.sets) { index ->
                    workouts.completeSet(ex.id, index + 1, ex.targetWeightKg, ex.reps)
                }
            }
            workouts.finishSession(ySession.id, yesterday, 2400)
        } finally {
            db.close()
        }
    }
}