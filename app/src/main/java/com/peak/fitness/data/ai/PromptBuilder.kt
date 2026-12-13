package com.peak.fitness.data.ai

import com.peak.fitness.domain.Equipment
import com.peak.fitness.domain.Experience
import com.peak.fitness.domain.Goal
import com.peak.fitness.domain.MuscleGroup

/**
 * 提示词构造：把条件、19 项肌群编码表、输出格式一次性下发。
 * 编码表固定下发是为了避免模型自创肌群名，导致图上高亮不出来（PRD 5.3）。
 */
object PromptBuilder {

    private const val SYSTEM = "你是一名严谨的力量训练教练。只输出 JSON，不要输出任何解释文字。"

    fun userPrompt(request: PlanRequest): String {
        val codes = MuscleGroup.allCodes().joinToString(", ")
        val injuryText = if (request.injuries.isEmpty()) "无" else request.injuries.joinToString("、")
        return """
请为 ${request.date} 设计一套当天可完成的训练计划。

训练条件：
- 目标：${Goal.label(request.goal)}
- 经验：${Experience.label(request.experience)}
- 场地器械：${Equipment.label(request.equipment)}
- 每周训练天数：${request.weeklyDays}
- 单次可用时长：${request.sessionMinutes} 分钟
- 伤病限制：$injuryText
- 额外说明：${request.note.ifBlank { "无" }}

要求：
1. 动作数量 3 到 6 个，整体时长贴近 ${request.sessionMinutes} 分钟。
2. 每个动作必须给出组数（1-6）、次数（1-30）、组间休息秒数（30-180）。
3. 每个动作必须标注目标肌群，只能从下面的编码表里选，禁止自创：
   $codes
4. 有伤病限制时，避免会加重该部位的动作。
5. 计划标题控制在 12 个字以内，例如「推日（胸 + 三头）」。

只返回如下 JSON：
{"title":"推日（胸 + 三头）","estimated_minutes":45,
 "exercises":[{"name":"杠铃卧推","primary_muscles":["chest_major"],"secondary_muscles":["triceps"],
 "sets":4,"reps":8,"rest_sec":90,"note":"肩胛下沉"}]}
        """.trimIndent()
    }

    fun systemPrompt(): String = SYSTEM
}