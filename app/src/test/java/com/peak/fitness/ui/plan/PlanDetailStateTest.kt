package com.peak.fitness.ui.plan

import com.peak.fitness.domain.DayPlan
import com.peak.fitness.domain.ExerciseView
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView
import com.peak.fitness.domain.PlanStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanDetailStateTest {

    private fun ex(
        id: Long,
        name: String,
        primary: List<MuscleGroup>,
        done: Int = 0,
        sets: Int = 4
    ) = ExerciseView(
        id = id,
        orderIndex = id.toInt(),
        name = name,
        primaryMuscles = primary,
        secondaryMuscles = emptyList(),
        sets = sets,
        reps = 8,
        restSec = 90,
        targetWeightKg = 40f,
        note = "",
        doneSets = done
    )

    private val plan = DayPlan(
        date = "2026-12-13",
        title = "推日",
        status = PlanStatus.PLANNED,
        estimatedMinutes = 45,
        modelName = "deepseek-chat",
        exercises = listOf(
            ex(1, "杠铃卧推", listOf(MuscleGroup.CHEST_MAJOR), done = 4),
            ex(2, "上斜哑铃推举", listOf(MuscleGroup.CHEST_MAJOR)),
            ex(3, "绳索下压", listOf(MuscleGroup.TRICEPS)),
            ex(4, "三头臂屈伸", listOf(MuscleGroup.TRICEPS))
        )
    )

    @Test
    fun noPlan_showsEmpty() {
        val s = PlanDetailStateBuilder.build("2026-12-13", null, emptySet(), MuscleView.FRONT)
        assertFalse(s.hasPlan)
        assertTrue(s.empty)
        assertTrue(s.targetMuscles.isEmpty())
    }

    @Test
    fun noFilter_showsAllExercisesInOrder() {
        val s = PlanDetailStateBuilder.build("2026-12-13", plan, emptySet(), MuscleView.FRONT)
        assertEquals(4, s.visibleExercises.size)
        assertEquals(listOf(1L, 2L, 3L, 4L), s.visibleExercises.map { it.id })
        assertEquals(setOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.TRICEPS), s.highlight)
        assertFalse(s.isFiltering)
    }

    @Test
    fun filteringByChest_keepsOnlyChestExercises() {
        val s = PlanDetailStateBuilder.build(
            "2026-12-13", plan, setOf(MuscleGroup.CHEST_MAJOR), MuscleView.FRONT
        )
        assertEquals(listOf(1L, 2L), s.visibleExercises.map { it.id })
        assertEquals(setOf(MuscleGroup.CHEST_MAJOR), s.highlight)
        assertTrue(s.isFiltering)
    }

    @Test
    fun filteringByTwoMuscles_isUnion() {
        val s = PlanDetailStateBuilder.build(
            "2026-12-13", plan,
            setOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.TRICEPS), MuscleView.FRONT
        )
        assertEquals(4, s.visibleExercises.size)
    }

    @Test
    fun highlightNeverLeavesThePlan() {
        val s = PlanDetailStateBuilder.build("2026-12-13", plan, emptySet(), MuscleView.BACK)
        val planMuscles = plan.targetMuscles.toSet()
        assertTrue(planMuscles.containsAll(s.highlight))
    }

    @Test
    fun doneSetsComeFromPlan() {
        val s = PlanDetailStateBuilder.build("2026-12-13", plan, emptySet(), MuscleView.FRONT)
        assertEquals(4, s.doneSets)
        assertEquals(16, s.totalSets)
    }

    @Test
    fun movedReordersList() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "a", "c", "d"), list.moved(0, 1))
        assertEquals(listOf("a", "c", "d", "b"), list.moved(1, 3))
    }

    @Test
    fun movedIgnoresInvalidIndexes() {
        val list = listOf("a", "b")
        assertEquals(list, list.moved(0, 5))
        assertEquals(list, list.moved(-1, 1))
        assertEquals(list, list.moved(1, 1))
    }

    @Test
    fun movingUpAndDownKeepsAllElements() {
        val ids = listOf(1L, 2L, 3L)
        val down = ids.moved(0, 1)
        assertEquals(listOf(2L, 1L, 3L), down)
        val back = down.moved(1, 0)
        assertEquals(ids, back)
    }
}