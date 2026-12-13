package com.peak.fitness.data.ai

import com.peak.fitness.domain.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PlanJsonParserTest {

    private val good = """
        {"title":"推日（胸 + 三头）","estimated_minutes":45,
         "exercises":[
           {"name":"杠铃卧推","primary_muscles":["chest_major"],"secondary_muscles":["triceps"],
            "sets":4,"reps":8,"rest_sec":90,"note":"肩胛下沉"},
           {"name":"绳索下压","primary_muscles":["triceps"],"secondary_muscles":[],
            "sets":3,"reps":12,"rest_sec":60,"note":""}
         ]}
    """.trimIndent()

    @Test
    fun parsesWellFormedJson() {
        val plan = PlanJsonParser.parse(good)
        assertEquals("推日（胸 + 三头）", plan.title)
        assertEquals(45, plan.estimatedMinutes)
        assertEquals(2, plan.exercises.size)
        assertEquals(MuscleGroup.CHEST_MAJOR, plan.exercises[0].primaryMuscles.first())
        assertEquals(MuscleGroup.TRICEPS, plan.exercises[0].secondaryMuscles.first())
        assertEquals(4, plan.exercises[0].sets)
        assertEquals(90, plan.exercises[0].restSec)
    }

    @Test
    fun parsesJsonInsideCodeFence() {
        val plan = PlanJsonParser.parse("```json\n$good\n```")
        assertEquals(2, plan.exercises.size)
    }

    @Test
    fun parsesJsonWithSurroundingText() {
        val plan = PlanJsonParser.parse("好的，下面是计划：\n$good\n希望有帮助。")
        assertEquals(2, plan.exercises.size)
    }

    @Test
    fun blankTitleFallsBackToDefault() {
        val plan = PlanJsonParser.parse(good.replace("\"推日（胸 + 三头）\"", "\"\""))
        assertEquals("今日训练", plan.title)
    }

    @Test
    fun rejectsUnknownMuscleCode() {
        val bad = good.replace("chest_major", "chest_lower")
        try {
            PlanJsonParser.parse(bad)
            fail("应当拒绝表外肌群编码")
        } catch (e: PlanFormatException) {
            assertTrue(e.message!!.contains("表外肌群"))
        }
    }

    @Test
    fun rejectsMissingPrimaryMuscles() {
        val bad = good.replace("\"primary_muscles\":[\"chest_major\"]", "\"primary_muscles\":[]")
        try {
            PlanJsonParser.parse(bad)
            fail("应当拒绝没有目标肌群的动作")
        } catch (e: PlanFormatException) {
            assertTrue(e.message!!.contains("没有目标肌群"))
        }
    }

    @Test
    fun rejectsSetCountOutOfRange() {
        val bad = good.replace("\"sets\":4", "\"sets\":9")
        try {
            PlanJsonParser.parse(bad)
            fail("应当拒绝组数越界")
        } catch (e: PlanFormatException) {
            assertTrue(e.message!!.contains("组数越界"))
        }
    }

    @Test
    fun rejectsRepsOutOfRange() {
        val bad = good.replace("\"reps\":8", "\"reps\":60")
        try {
            PlanJsonParser.parse(bad)
            fail("应当拒绝次数越界")
        } catch (e: PlanFormatException) {
            assertTrue(e.message!!.contains("次数越界"))
        }
    }

    @Test
    fun rejectsRestOutOfRange() {
        val bad = good.replace("\"rest_sec\":90", "\"rest_sec\":5")
        try {
            PlanJsonParser.parse(bad)
            fail("应当拒绝休息时长越界")
        } catch (e: PlanFormatException) {
            assertTrue(e.message!!.contains("休息时长越界"))
        }
    }

    @Test
    fun rejectsEmptyExerciseList() {
        val bad = """{"title":"空","estimated_minutes":30,"exercises":[]}"""
        try {
            PlanJsonParser.parse(bad)
            fail("应当拒绝空计划")
        } catch (e: PlanFormatException) {
            assertTrue(e.message!!.contains("没有动作"))
        }
    }

    @Test
    fun rejectsNonJsonText() {
        try {
            PlanJsonParser.parse("抱歉，我无法完成这个请求。")
            fail("应当拒绝非 JSON")
        } catch (e: PlanFormatException) {
            assertTrue(true)
        }
    }

    @Test
    fun secondaryMusclesAreDeduplicatedAgainstPrimary() {
        val body = """
            {"title":"腿日","estimated_minutes":40,
             "exercises":[{"name":"深蹲","primary_muscles":["quadriceps","gluteus"],
             "secondary_muscles":["quadriceps","hamstrings"],"sets":4,"reps":10,"rest_sec":120}]}
        """.trimIndent()
        val plan = PlanJsonParser.parse(body)
        val ex = plan.exercises.first()
        assertEquals(listOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEUS), ex.primaryMuscles)
        assertEquals(listOf(MuscleGroup.HAMSTRINGS), ex.secondaryMuscles)
    }
}