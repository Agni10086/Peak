package com.peak.fitness.data.ai

import com.peak.fitness.domain.MuscleGroup
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptBuilderTest {

    private val request = PlanRequest(
        date = "2026-12-13",
        goal = "muscle_gain",
        experience = "beginner",
        equipment = "gym",
        weeklyDays = 4,
        sessionMinutes = 45,
        injuries = listOf("膝盖"),
        note = "最近睡眠一般"
    )

    @Test
    fun promptContainsAllNineteenMuscleCodes() {
        val prompt = PromptBuilder.userPrompt(request)
        MuscleGroup.allCodes().forEach { code ->
            assertTrue("提示词缺少编码 $code", prompt.contains(code))
        }
    }

    @Test
    fun promptCarriesUserConditions() {
        val prompt = PromptBuilder.userPrompt(request)
        assertTrue(prompt.contains("增肌"))
        assertTrue(prompt.contains("初级"))
        assertTrue(prompt.contains("健身房"))
        assertTrue(prompt.contains("4"))
        assertTrue(prompt.contains("45"))
        assertTrue(prompt.contains("膝盖"))
        assertTrue(prompt.contains("最近睡眠一般"))
    }

    @Test
    fun promptSpecifiesOutputShape() {
        val prompt = PromptBuilder.userPrompt(request)
        listOf("title", "estimated_minutes", "exercises", "primary_muscles", "rest_sec").forEach {
            assertTrue("提示词缺少字段 $it", prompt.contains(it))
        }
    }

    @Test
    fun emptyInjuriesAndNoteAreHandled() {
        val prompt = PromptBuilder.userPrompt(
            request.copy(injuries = emptyList(), note = "")
        )
        assertTrue(prompt.contains("伤病限制：无"))
        assertTrue(prompt.contains("额外说明：无"))
    }
}