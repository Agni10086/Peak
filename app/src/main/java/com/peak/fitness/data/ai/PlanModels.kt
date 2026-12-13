package com.peak.fitness.data.ai

import com.peak.fitness.domain.ExerciseDraft

/** 生成计划时提交给模型的条件（来自档案 + 本次参数）。 */
data class PlanRequest(
    val date: String,
    val goal: String,
    val experience: String,
    val equipment: String,
    val weeklyDays: Int,
    val sessionMinutes: Int,
    val injuries: List<String> = emptyList(),
    val note: String = ""
)

/** 模型返回、已通过本地校验的计划。 */
data class GeneratedPlan(
    val title: String,
    val estimatedMinutes: Int,
    val exercises: List<ExerciseDraft>
)

sealed interface GenerationResult {
    data class Success(val plan: GeneratedPlan) : GenerationResult
    data class Failure(val reason: FailureReason, val message: String) : GenerationResult
}

enum class FailureReason { NETWORK, AUTH, QUOTA, FORMAT, UNKNOWN }

/** 模型输出结构不合法（缺字段、肌群编码不在白名单、数值越界）。 */
class PlanFormatException(message: String) : Exception(message)