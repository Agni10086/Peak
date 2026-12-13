package com.peak.fitness.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutLogicTest {

    private fun ex(id: Long, doneSets: Int, sets: Int = 4) = ExerciseView(
        id = id,
        orderIndex = id.toInt(),
        name = "动作$id",
        primaryMuscles = listOf(MuscleGroup.CHEST_MAJOR),
        secondaryMuscles = emptyList(),
        sets = sets,
        reps = 8,
        restSec = 90,
        targetWeightKg = 40f,
        note = "",
        doneSets = doneSets
    )

    @Test
    fun nextPendingSkipsFinishedExercises() {
        val list = listOf(ex(1, 4), ex(2, 0), ex(3, 0))
        assertEquals(1, WorkoutLogic.nextPendingIndex(list, 0))
    }

    @Test
    fun nextPendingWrapsAround() {
        val list = listOf(ex(1, 0), ex(2, 4))
        assertEquals(0, WorkoutLogic.nextPendingIndex(list, 1))
    }

    @Test
    fun nextPendingReturnsMinusOneWhenAllDone() {
        val list = listOf(ex(1, 4), ex(2, 4))
        assertEquals(-1, WorkoutLogic.nextPendingIndex(list, 1))
    }

    @Test
    fun nextPendingHandlesEmptyPlan() {
        assertEquals(-1, WorkoutLogic.nextPendingIndex(emptyList(), 0))
    }

    @Test
    fun afterExerciseDoneMovesToNextIncomplete() {
        val list = listOf(ex(1, 4), ex(2, 2), ex(3, 0))
        assertEquals(1, WorkoutLogic.indexAfterExerciseDone(list, 0))
    }

    @Test
    fun totalVolumeSumsWeightTimesReps() {
        val sets = listOf(40f to 8, 42.5f to 8, 0f to 10)
        assertEquals(660f, WorkoutLogic.totalVolume(sets), 0.01f)
    }

    @Test
    fun totalVolumeOfEmptyIsZero() {
        assertEquals(0f, WorkoutLogic.totalVolume(emptyList()), 0.001f)
    }

    @Test
    fun durationFormatsShortAndLong() {
        assertEquals("00:00", WorkoutLogic.formatDuration(0))
        assertEquals("00:59", WorkoutLogic.formatDuration(59))
        assertEquals("45:12", WorkoutLogic.formatDuration(2712))
        assertEquals("42秒", WorkoutLogic.formatDurationLong(42))
        assertEquals("45分12秒", WorkoutLogic.formatDurationLong(2712))
    }

    @Test
    fun negativeDurationIsClamped() {
        assertEquals("00:00", WorkoutLogic.formatDuration(-5))
    }

    @Test
    fun restIsClamped() {
        assertEquals(0, WorkoutLogic.clampRest(-30))
        assertEquals(300, WorkoutLogic.clampRest(999))
        assertEquals(90, WorkoutLogic.clampRest(90))
    }

    @Test
    fun progressHandlesZeroAndOverflow() {
        assertEquals(0f, WorkoutLogic.progress(0, 0), 0.001f)
        assertEquals(0.5f, WorkoutLogic.progress(8, 16), 0.001f)
        assertEquals(1f, WorkoutLogic.progress(20, 16), 0.001f)
    }
}