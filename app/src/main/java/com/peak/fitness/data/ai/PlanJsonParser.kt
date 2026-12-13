package com.peak.fitness.data.ai

import com.peak.fitness.domain.ExerciseDraft
import com.peak.fitness.domain.MuscleGroup
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class AiPlanDto(
    val title: String = "",
    @SerialName("estimated_minutes") val estimatedMinutes: Int = 45,
    val exercises: List<AiExerciseDto> = emptyList()
)

@Serializable
internal data class AiExerciseDto(
    val name: String = "",
    @SerialName("primary_muscles") val primaryMuscles: List<String> = emptyList(),
    @SerialName("secondary_muscles") val secondaryMuscles: List<String> = emptyList(),
    val sets: Int = 3,
    val reps: Int = 10,
    @SerialName("rest_sec") val restSec: Int = 90,
    val note: String = ""
)

/**
 * 把模型返回的文本变成可执行计划。
 * 任何一项不合规都抛 [PlanFormatException]，由调用方决定重试或报错，
 * 绝不把半成品写进数据库。
 */
object PlanJsonParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val fence = Regex("```(?:json)?\\s*([\\s\\S]*?)```")

    fun parse(raw: String): GeneratedPlan {
        val text = raw.trim()
        if (text.isEmpty()) throw PlanFormatException("模型返回为空")

        val candidate = fence.find(text)?.groupValues?.getOrNull(1)?.trim()
            ?: text.substring(text.indexOf('{').takeIf { it >= 0 } ?: 0).let {
                if (it.isBlank()) text else it.substringBeforeLast('}')
            }

        val body = if (candidate.startsWith("{")) {
            if (candidate.endsWith("}")) candidate else "$candidate}"
        } else {
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) throw PlanFormatException("模型返回里没有 JSON 对象")
            text.substring(start, end + 1)
        }

        val dto = runCatching { json.decodeFromString(AiPlanDto.serializer(), body) }
            .getOrElse { throw PlanFormatException("JSON 解析失败：${it.message}") }

        if (dto.exercises.isEmpty()) throw PlanFormatException("计划里没有动作")
        if (dto.exercises.size > 12) throw PlanFormatException("动作数异常：${dto.exercises.size}")

        val exercises = dto.exercises.mapIndexed { index, e -> toDraft(index, e) }
        val title = dto.title.ifBlank { "今日训练" }
        val minutes = dto.estimatedMinutes.takeIf { it in 10..180 } ?: 45

        return GeneratedPlan(title = title, estimatedMinutes = minutes, exercises = exercises)
    }

    private fun toDraft(index: Int, dto: AiExerciseDto): ExerciseDraft {
        val label = "第 ${index + 1} 个动作"
        if (dto.name.isBlank()) throw PlanFormatException("$label 缺少名称")

        val primary = dto.primaryMuscles.map { code ->
            MuscleGroup.fromCode(code) ?: throw PlanFormatException("$label 使用了表外肌群编码：$code")
        }
        if (primary.isEmpty()) throw PlanFormatException("$label 没有目标肌群")

        val secondary = dto.secondaryMuscles.mapNotNull { MuscleGroup.fromCode(it) }
            .filterNot { primary.contains(it) }

        if (dto.sets !in 1..6) throw PlanFormatException("$label 组数越界：${dto.sets}")
        if (dto.reps !in 1..30) throw PlanFormatException("$label 次数越界：${dto.reps}")
        if (dto.restSec !in 15..300) throw PlanFormatException("$label 休息时长越界：${dto.restSec}")

        return ExerciseDraft(
            name = dto.name.trim(),
            primaryMuscles = primary,
            secondaryMuscles = secondary,
            sets = dto.sets,
            reps = dto.reps,
            restSec = dto.restSec,
            note = dto.note.trim()
        )
    }
}