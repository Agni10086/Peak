package com.peak.fitness.domain

import com.peak.fitness.domain.body.BodyHeat
import com.peak.fitness.domain.body.MuscleHeatPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 热力接线的数据口径：计划组数 / 完成组数 → 各肌群强度。 */
class MuscleHeatPlanTest {

    private fun ex(
        id: Long,
        primary: List<MuscleGroup>,
        secondary: List<MuscleGroup> = emptyList(),
        sets: Int = 4,
        done: Int = 0
    ) = ExerciseView(
        id = id,
        orderIndex = id.toInt(),
        name = "动作$id",
        primaryMuscles = primary,
        secondaryMuscles = secondary,
        sets = sets,
        reps = 8,
        restSec = 90,
        targetWeightKg = 40f,
        note = "",
        doneSets = done
    )

    private fun plan(vararg items: ExerciseView) = DayPlan(
        date = "2026-12-13",
        title = "推日",
        status = PlanStatus.PLANNED,
        estimatedMinutes = 45,
        modelName = "deepseek-chat",
        exercises = items.toList()
    )

    @Test
    fun noPlan_returnsEmpty() {
        assertTrue(MuscleHeatPlan.setsByMuscle(null).isEmpty())
        assertTrue(MuscleHeatPlan.levels(null).isEmpty())
        assertTrue(MuscleHeatPlan.setsByMuscle(plan()).isEmpty())
    }

    @Test
    fun primaryMusclesSumPlainSets() {
        val p = plan(
            ex(1, listOf(MuscleGroup.CHEST_MAJOR), sets = 4),
            ex(2, listOf(MuscleGroup.CHEST_MAJOR), sets = 3)
        )
        assertEquals(7, MuscleHeatPlan.setsByMuscle(p)[MuscleGroup.CHEST_MAJOR])
    }

    @Test
    fun secondaryMusclesCountHalf() {
        val p = plan(
            ex(1, listOf(MuscleGroup.CHEST_MAJOR), secondary = listOf(MuscleGroup.TRICEPS), sets = 4)
        )
        val sets = MuscleHeatPlan.setsByMuscle(p)
        assertEquals(4, sets[MuscleGroup.CHEST_MAJOR])
        assertEquals("次要肌群 4 组算 2 组", 2, sets[MuscleGroup.TRICEPS])
    }

    @Test
    fun sameMuscleAsPrimaryAndSecondary_countsOnce() {
        val p = plan(
            ex(
                id = 1,
                primary = listOf(MuscleGroup.CHEST_MAJOR),
                secondary = listOf(MuscleGroup.CHEST_MAJOR),
                sets = 4
            )
        )
        assertEquals(4, MuscleHeatPlan.setsByMuscle(p)[MuscleGroup.CHEST_MAJOR])
    }

    @Test
    fun doneOnlyUsesCompletedSets() {
        val p = plan(
            ex(1, listOf(MuscleGroup.CHEST_MAJOR), sets = 4, done = 1),
            ex(2, listOf(MuscleGroup.LATISSIMUS), sets = 4, done = 0)
        )
        val planned = MuscleHeatPlan.setsByMuscle(p, doneOnly = false)
        val done = MuscleHeatPlan.setsByMuscle(p, doneOnly = true)
        assertEquals(4, planned[MuscleGroup.CHEST_MAJOR])
        assertEquals(1, done[MuscleGroup.CHEST_MAJOR])
        assertTrue("一组没练的肌群不该出现在完成口径里", done[MuscleGroup.LATISSIMUS] == null)
    }

    @Test
    fun levelsClampAndScale() {
        val p = plan(
            ex(1, listOf(MuscleGroup.CHEST_MAJOR), sets = 12),
            ex(2, listOf(MuscleGroup.TRICEPS), sets = 6),
            ex(3, listOf(MuscleGroup.LATISSIMUS), sets = 1)
        )
        val levels = MuscleHeatPlan.levels(p)
        assertEquals(BodyHeat.MAX_LEVEL, levels[MuscleGroup.CHEST_MAJOR])
        assertEquals(5, levels[MuscleGroup.TRICEPS])
        assertEquals("1 组也有最低一档颜色，便于看出练过", 1, levels[MuscleGroup.LATISSIMUS])
    }

    @Test
    fun levelsNeverExceedMaxEvenForHugeVolume() {
        val p = plan(ex(1, listOf(MuscleGroup.QUADRICEPS), sets = 60))
        val level = MuscleHeatPlan.levels(p)[MuscleGroup.QUADRICEPS]
        assertTrue(level in 1..BodyHeat.MAX_LEVEL)
        assertEquals(BodyHeat.MAX_LEVEL, level)
    }

    @Test
    fun everyHighlightedMuscleGetsColorableLevel() {
        val p = plan(
            ex(1, listOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.DELTOID_FRONT), secondary = listOf(MuscleGroup.TRICEPS), sets = 4)
        )
        val levels = MuscleHeatPlan.levels(p)
        p.targetMuscles.forEach { muscle ->
            val level = levels[muscle]
            assertTrue("$muscle 应有等级", level != null && level > 0)
        }
    }
}