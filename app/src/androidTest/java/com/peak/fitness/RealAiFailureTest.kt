package com.peak.fitness

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.peak.fitness.data.ai.DeepSeekClient
import com.peak.fitness.data.ai.FailureReason
import com.peak.fitness.data.ai.GenerationResult
import com.peak.fitness.data.ai.PlanRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 真机/模拟器上的真实网络验证（AC-12）：用一个无效 Key 打 DeepSeek 官方接口，
 * 必须被识别成「鉴权失败」而不是笼统的"出错了"。
 * 需要网络；断网环境下会得到 NETWORK，测试会明确失败提示原因。
 */
@RunWith(AndroidJUnit4::class)
class RealAiFailureTest {

    @Test
    fun invalidKeyIsClassifiedAsAuthFailure() = runBlocking {
        val client = DeepSeekClient()
        val result = client.testConnection("sk-this-key-does-not-exist")
        assertTrue("期望鉴权失败，实际: $result", result is GenerationResult.Failure)
        assertEquals(FailureReason.AUTH, (result as GenerationResult.Failure).reason)
    }

    @Test
    fun generateWithInvalidKeyAlsoReportsAuth() = runBlocking {
        val result = DeepSeekClient().generate(
            apiKey = "sk-this-key-does-not-exist",
            request = PlanRequest(
                date = "2026-12-13",
                goal = "muscle_gain",
                experience = "beginner",
                equipment = "gym",
                weeklyDays = 3,
                sessionMinutes = 45
            )
        )
        assertTrue(result is GenerationResult.Failure)
        assertEquals(FailureReason.AUTH, (result as GenerationResult.Failure).reason)
    }
}