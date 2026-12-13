package com.peak.fitness.ui.wizard

import com.peak.fitness.data.ai.FailureReason
import com.peak.fitness.domain.Equipment
import com.peak.fitness.domain.Experience
import com.peak.fitness.domain.Goal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WizardStateTest {

    @Test
    fun startsAtGoalStep() {
        val s = WizardUiState()
        assertEquals(WizardStep.GOAL, s.step)
        assertEquals(1, if (s.isLastStep) 3 else 1)
        assertFalse(s.canGoBack)
    }

    @Test
    fun stepsAdvanceInOrder() {
        var s = WizardUiState()
        s = WizardLogic.next(s)
        assertEquals(WizardStep.BODY, s.step)
        s = WizardLogic.next(s)
        assertEquals(WizardStep.CONFIRM, s.step)
        assertTrue(s.isLastStep)
        assertEquals(WizardStep.CONFIRM, WizardLogic.next(s).step)
    }

    @Test
    fun backReturnsToPreviousStep() {
        val atConfirm = WizardUiState(step = WizardStep.CONFIRM)
        assertEquals(WizardStep.BODY, WizardLogic.back(atConfirm).step)
        assertEquals(WizardStep.GOAL, WizardLogic.back(WizardUiState(step = WizardStep.BODY)).step)
        assertEquals(WizardStep.GOAL, WizardLogic.back(WizardUiState()).step)
    }

    @Test
    fun backIsDisabledWhilePreviewShown() {
        val withPreview = WizardUiState(
            step = WizardStep.CONFIRM,
            preview = com.peak.fitness.data.ai.GeneratedPlan(
                title = "t", estimatedMinutes = 40,
                exercises = listOf(
                    com.peak.fitness.domain.ExerciseDraft(
                        "卧推", listOf(com.peak.fitness.domain.MuscleGroup.CHEST_MAJOR),
                        emptyList(), 4, 8, 90
                    )
                )
            )
        )
        assertFalse(withPreview.canGoBack)
    }

    @Test
    fun daysAreClampedToValidRange() {
        assertEquals(1, WizardLogic.clampDays(0))
        assertEquals(1, WizardLogic.clampDays(-3))
        assertEquals(7, WizardLogic.clampDays(9))
        assertEquals(5, WizardLogic.clampDays(5))
    }

    @Test
    fun minutesAreClampedToValidRange() {
        assertEquals(20, WizardLogic.clampMinutes(10))
        assertEquals(120, WizardLogic.clampMinutes(300))
        assertEquals(45, WizardLogic.clampMinutes(45))
    }

    @Test
    fun injuryTogglesOnAndOff() {
        val base = WizardParams()
        val withKnee = WizardLogic.toggleInjury(base, "膝")
        assertTrue(withKnee.injuries.contains("膝"))
        val removed = WizardLogic.toggleInjury(withKnee, "膝")
        assertFalse(removed.injuries.contains("膝"))
    }

    @Test
    fun paramsConvertToRequest() {
        val params = WizardParams(
            goal = Goal.FAT_LOSS,
            experience = Experience.INTERMEDIATE,
            equipment = Equipment.DUMBBELL,
            weeklyDays = 4,
            sessionMinutes = 50,
            injuries = setOf("腰"),
            note = "晚上练"
        )
        val request = params.toRequest("2026-12-13")
        assertEquals("2026-12-13", request.date)
        assertEquals(Goal.FAT_LOSS, request.goal)
        assertEquals(Equipment.DUMBBELL, request.equipment)
        assertEquals(4, request.weeklyDays)
        assertEquals(50, request.sessionMinutes)
        assertEquals(listOf("腰"), request.injuries)
        assertEquals("晚上练", request.note)
    }

    @Test
    fun eachFailureHasItsOwnMessage() {
        val messages = FailureReason.entries.map { WizardLogic.errorMessage(it, "raw") }
        assertEquals(FailureReason.entries.size, messages.toSet().size)
        assertTrue(WizardLogic.errorMessage(FailureReason.NETWORK, "").contains("网络"))
        assertTrue(WizardLogic.errorMessage(FailureReason.AUTH, "").contains("Key"))
        assertTrue(WizardLogic.errorMessage(FailureReason.QUOTA, "").contains("额度"))
        assertTrue(WizardLogic.errorMessage(FailureReason.FORMAT, "").contains("格式"))
    }

    @Test
    fun summaryListsAllConditions() {
        val lines = WizardLogic.summaryLines(
            WizardParams(goal = Goal.RECOMP, weeklyDays = 5, sessionMinutes = 60, injuries = setOf("膝"))
        )
        assertEquals(5, lines.size)
        assertTrue(lines.any { it.contains("塑形") })
        assertTrue(lines.any { it.contains("5") && it.contains("60") })
        assertTrue(lines.any { it.contains("膝") })
    }
}