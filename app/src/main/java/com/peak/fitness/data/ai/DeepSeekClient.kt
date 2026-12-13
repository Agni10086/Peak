package com.peak.fitness.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * DeepSeek 对话接口客户端。
 * 失败必须分类（网络 / 鉴权 / 额度 / 格式），PRD 5.3 要求四类分开提示。
 */
class DeepSeekClient(
    private val baseUrl: String = "https://api.deepseek.com/chat/completions",
    private val model: String = "deepseek-chat",
    client: OkHttpClient? = null
) {

    private val http: OkHttpClient = client ?: OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class ChatMessage(val role: String, val content: String)

    @Serializable
    private data class ChatRequest(
        val model: String,
        val messages: List<ChatMessage>,
        val temperature: Double = 0.7,
        @SerialName("response_format") val responseFormat: Map<String, String> = mapOf("type" to "json_object"),
        val stream: Boolean = false
    )

    @Serializable
    private data class ChatChoice(val message: ChatMessage? = null)

    @Serializable
    private data class ChatResponse(val choices: List<ChatChoice> = emptyList())

    /** 带一次格式重试的生成入口。 */
    suspend fun generate(apiKey: String, request: PlanRequest, retries: Int = 1): GenerationResult {
        var attempt = 0
        var lastFormat: String? = null
        while (attempt <= retries) {
            val result = callOnce(apiKey, request)
            if (result is GenerationResult.Failure && result.reason == FailureReason.FORMAT) {
                lastFormat = result.message
                attempt++
                continue
            }
            return result
        }
        return GenerationResult.Failure(
            FailureReason.FORMAT,
            lastFormat ?: "生成结果格式异常，请重试"
        )
    }

    private suspend fun callOnce(apiKey: String, plan: PlanRequest): GenerationResult =
        withContext(Dispatchers.IO) {
            val payload = ChatRequest(
                model = model,
                messages = listOf(
                    ChatMessage("system", PromptBuilder.systemPrompt()),
                    ChatMessage("user", PromptBuilder.userPrompt(plan))
                )
            )

            val body = json.encodeToString(ChatRequest.serializer(), payload)
                .toRequestBody("application/json".toMediaType())

            val httpRequest = Request.Builder()
                .url(baseUrl)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build()

            try {
                http.newCall(httpRequest).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    when {
                        response.code == 401 || response.code == 403 ->
                            GenerationResult.Failure(FailureReason.AUTH, "Key 无效或没有权限，请到 DeepSeek 平台核对")

                        response.code == 402 || response.code == 429 ->
                            GenerationResult.Failure(FailureReason.QUOTA, "额度不足或被限流，请稍后再试或充值")

                        !response.isSuccessful ->
                            GenerationResult.Failure(FailureReason.UNKNOWN, "服务返回 ${response.code}")

                        else -> {
                            val content = extractContent(text)
                                ?: return@use GenerationResult.Failure(FailureReason.FORMAT, "响应里没有内容")
                            runCatching { PlanJsonParser.parse(content) }
                                .fold(
                                    onSuccess = { GenerationResult.Success(it) },
                                    onFailure = { error ->
                                        GenerationResult.Failure(
                                            FailureReason.FORMAT,
                                            error.message ?: "生成结果格式异常"
                                        )
                                    }
                                )
                        }
                    }
                }
            } catch (e: IOException) {
                GenerationResult.Failure(FailureReason.NETWORK, "网络不可用，请检查连接后重试")
            } catch (e: Exception) {
                GenerationResult.Failure(FailureReason.UNKNOWN, e.message ?: "未知错误")
            }
        }

    private fun extractContent(raw: String): String? = runCatching {
        val parsed = json.decodeFromString(ChatResponse.serializer(), raw)
        parsed.choices.firstOrNull()?.message?.content
    }.getOrNull()

    /** 只发一次极小的请求验证 Key 是否可用（PRD F19 测试连接）。 */
    suspend fun testConnection(apiKey: String): GenerationResult = withContext(Dispatchers.IO) {
        val probe = PlanRequest(
            date = "probe",
            goal = "muscle_gain",
            experience = "beginner",
            equipment = "gym",
            weeklyDays = 3,
            sessionMinutes = 30
        )
        callOnce(apiKey, probe)
    }
}