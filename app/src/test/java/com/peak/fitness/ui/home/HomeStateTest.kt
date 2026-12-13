package com.peak.fitness.ui.home

import com.peak.fitness.domain.DayPlan
import com.peak.fitness.domain.ExerciseView
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.PlanStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** PRD 3.3：首页五种状态与主按钮文案。 */
class HomeStateTest {

    private fun plan(
        exercises: List<ExerciseView>,
        title: String = "推日（胸 + 三头）",
        minutes: Int = 45
    ) = DayPlan(
        date = "2026-12-13",
        title = title,
        status = PlanStatus.PLANNED,
        estimatedMinutes = minutes,
        modelName = "deepseek-chat",
        exercises = exercises
    )

    private fun exercise(
        id: Long,
        name: String,
        muscles: List<MuscleGroup>,
        sets: Int = 4,
        done: Int = 0
    ) = ExerciseView(
        id = id,
        orderIndex = id.toInt(),
        name = name,
        primaryMuscles = muscles,
        secondaryMuscles = emptyList(),
        sets = sets,
        reps = 8,
        restSec = 90,
        targetWeightKg = 40f,
        note = "",
        doneSets = done
    )

    @Test
    fun noPlanAndNoKey_asksForKeyFirst() {
        val s = HomeStateBuilder.build("2026-12-13", null, hasApiKey = false, sessionDates = emptyList())
        assertEquals(HomeMode.EMPTY_NO_KEY, s.mode)
        assertEquals("先配置 API Key", s.primaryActionLabel)
        assertFalse(s.hasPlan)
        assertTrue(s.targetMuscles.isEmpty())
    }

    @Test
    fun noPlanWithKey_offersGeneration() {
        val s = HomeStateBuilder.build("2026-12-13", null, hasApiKey = true, sessionDates = emptyList())
        assertEquals(HomeMode.EMPTY, s.mode)
        assertEquals("生成今日计划", s.primaryActionLabel)
    }

    @Test
    fun planWithNothingDone_isNotStarted() {
        val p = plan(listOf(exercise(1, "杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR))))
        val s = HomeStateBuilder.build("2026-12-13", p, hasApiKey = true, sessionDates = emptyList())
        assertEquals(HomeMode.NOT_STARTED, s.mode)
        assertEquals("开始训练", s.primaryActionLabel)
        assertEquals(0f, s.progressFraction, 0.001f)
    }

    @Test
    fun partiallyDone_showsContinueWithExerciseCounts() {
        val p = plan(
            listOf(
                exercise(1, "杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR), sets = 4, done = 4),
                exercise(2, "上斜哑铃推举", listOf(MuscleGroup.CHEST_MAJOR), sets = 3, done = 1),
                exercise(3, "绳索下压", listOf(MuscleGroup.TRICEPS), sets = 3, done = 0),
                exercise(4, "双杠臂屈伸", listOf(MuscleGroup.TRICEPS), sets = 3, done = 0)
            )
        )
        val s = HomeStateBuilder.build("2026-12-13", p, hasApiKey = true, sessionDates = emptyList())
        assertEquals(HomeMode.IN_PROGRESS, s.mode)
        assertEquals("继续训练 1/4", s.primaryActionLabel)
        assertEquals(5, s.doneSets)
        assertEquals(13, s.totalSets)
    }

    @Test
    fun fullyDone_isCompleted() {
        val p = plan(
            listOf(
                exercise(1, "杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR), sets = 4, done = 4),
                exercise(2, "绳索下压", listOf(MuscleGroup.TRICEPS), sets = 3, done = 3)
            )
        )
        val s = HomeStateBuilder.build("2026-12-13", p, hasApiKey = true, sessionDates = emptyList())
        assertEquals(HomeMode.COMPLETED, s.mode)
        assertEquals("今日已完成 ✓", s.primaryActionLabel)
        assertEquals(1f, s.progressFraction, 0.001f)
    }

    @Test
    fun targetMusclesFollowPlanAndAreDeduplicated() {
        val p = plan(
            listOf(
                exercise(1, "杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.TRICEPS)),
                exercise(2, "绳索下压", listOf(MuscleGroup.TRICEPS))
            )
        )
        val s = HomeStateBuilder.build("2026-12-13", p, hasApiKey = true, sessionDates = emptyList())
        assertEquals(listOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.TRICEPS), s.targetMuscles)
    }

    @Test
    fun statsBar_countsStreakWeekAndTotal() {
        val dates = listOf("2026-12-13", "2026-12-12", "2026-12-07", "2026-12-01")
        val s = HomeStateBuilder.build("2026-12-13", null, hasApiKey = true, sessionDates = dates)
        assertEquals(2, s.streakDays)
        // 12-07 周一 ~ 12-13 周日：12-13、12-12、12-07 共 3 次
        assertEquals(3, s.weekCount)
        assertEquals(4, s.totalCount)
    }

    @Test
    fun dateLabel_isChineseFormat() {
        assertEquals("12月13日 周日", HomeStateBuilder.dateLabel("2026-12-13"))
    }
}