package com.peak.fitness.data.ai

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** PRD 5.3：四类失败必须分得开，格式异常自动重试一次。 */
class DeepSeekClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: DeepSeekClient

    private val request = PlanRequest(
        date = "2026-12-13",
        goal = "muscle_gain",
        experience = "beginner",
        equipment = "gym",
        weeklyDays = 3,
        sessionMinutes = 45
    )

    private val goodPlan = """
        {"title":"推日","estimated_minutes":40,
         "exercises":[{"name":"杠铃卧推","primary_muscles":["chest_major"],"secondary_muscles":[],
         "sets":4,"reps":8,"rest_sec":90}]}
    """.trimIndent()

    private fun chatBody(content: String): String {
        val escaped = content.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        return """{"choices":[{"message":{"role":"assistant","content":"$escaped"}}]}"""
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = DeepSeekClient(baseUrl = server.url("/chat/completions").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun successReturnsParsedPlan() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(chatBody(goodPlan)))

        val result = client.generate("sk-test", request)

        assertTrue(result is GenerationResult.Success)
        val plan = (result as GenerationResult.Success).plan
        assertEquals("推日", plan.title)
        assertEquals(1, plan.exercises.size)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun unauthorizedIsClassifiedAsAuth() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"invalid key"}"""))

        val result = client.generate("sk-bad", request)

        assertTrue(result is GenerationResult.Failure)
        assertEquals(FailureReason.AUTH, (result as GenerationResult.Failure).reason)
    }

    @Test
    fun paymentRequiredIsClassifiedAsQuota() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(402).setBody("""{"error":"insufficient balance"}"""))

        val result = client.generate("sk-test", request) as GenerationResult.Failure

        assertEquals(FailureReason.QUOTA, result.reason)
    }

    @Test
    fun serverErrorIsUnknown() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))

        val result = client.generate("sk-test", request) as GenerationResult.Failure

        assertEquals(FailureReason.UNKNOWN, result.reason)
    }

    @Test
    fun malformedContentIsFormatAndRetriesOnce() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(chatBody("这不是 JSON")))
        server.enqueue(MockResponse().setResponseCode(200).setBody(chatBody("还是不是 JSON")))

        val result = client.generate("sk-test", request, retries = 1)

        assertTrue(result is GenerationResult.Failure)
        assertEquals(FailureReason.FORMAT, (result as GenerationResult.Failure).reason)
        assertEquals("格式异常应重试一次，共请求 2 次", 2, server.requestCount)
    }

    @Test
    fun formatErrorRecoversOnSecondAttempt() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(chatBody("坏数据")))
        server.enqueue(MockResponse().setResponseCode(200).setBody(chatBody(goodPlan)))

        val result = client.generate("sk-test", request, retries = 1)

        assertTrue(result is GenerationResult.Success)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun requestCarriesBearerTokenAndModel() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(chatBody(goodPlan)))

        client.generate("sk-abc", request)

        val recorded = server.takeRequest()
        assertEquals("Bearer sk-abc", recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("deepseek-chat"))
        assertTrue(body.contains("chest_major"))
    }

    @Test
    fun networkFailureIsClassifiedAsNetwork() = runBlocking {
        server.shutdown() // 服务关闭，模拟断网

        val result = client.generate("sk-test", request, retries = 0)

        assertTrue(result is GenerationResult.Failure)
        assertEquals(FailureReason.NETWORK, (result as GenerationResult.Failure).reason)
    }
}