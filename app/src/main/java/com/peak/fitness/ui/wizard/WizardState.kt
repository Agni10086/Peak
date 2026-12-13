package com.peak.fitness.ui.wizard

import com.peak.fitness.data.ai.FailureReason
import com.peak.fitness.data.ai.GeneratedPlan
import com.peak.fitness.data.ai.PlanRequest
import com.peak.fitness.domain.Equipment
import com.peak.fitness.domain.Experience
import com.peak.fitness.domain.Goal

enum class WizardStep { GOAL, BODY, CONFIRM }

/** 生成条件（从档案预填，本次可改）。 */
data class WizardParams(
    val goal: String = Goal.MUSCLE_GAIN,
    val experience: String = Experience.BEGINNER,
    val equipment: String = Equipment.GYM,
    val weeklyDays: Int = 3,
    val sessionMinutes: Int = 45,
    val injuries: Set<String> = emptySet(),
    val note: String = ""
) {
    fun toRequest(date: String) = PlanRequest(
        date = date,
        goal = goal,
        experience = experience,
        equipment = equipment,
        weeklyDays = weeklyDays,
        sessionMinutes = sessionMinutes,
        injuries = injuries.toList(),
        note = note
    )
}

data class WizardUiState(
    val step: WizardStep = WizardStep.GOAL,
    val params: WizardParams = WizardParams(),
    val loading: Boolean = false,
    val preview: GeneratedPlan? = null,
    val error: String? = null,
    val errorReason: FailureReason? = null,
    val saved: Boolean = false,
    val savedDate: String = ""
) {
    val canGoBack: Boolean get() = step != WizardStep.GOAL && preview == null && !loading
    val isLastStep: Boolean get() = step == WizardStep.CONFIRM
}

/** 向导的纯逻辑：步进、边界、错误文案。 */
object WizardLogic {

    val injuryOptions = listOf("肩", "腰", "膝", "肘", "腕")

    fun clampDays(value: Int): Int = value.coerceIn(1, 7)

    fun clampMinutes(value: Int): Int = value.coerceIn(20, 120)

    fun next(state: WizardUiState): WizardUiState = when (state.step) {
        WizardStep.GOAL -> state.copy(step = WizardStep.BODY, error = null, errorReason = null)
        WizardStep.BODY -> state.copy(step = WizardStep.CONFIRM, error = null, errorReason = null)
        WizardStep.CONFIRM -> state
    }

    fun back(state: WizardUiState): WizardUiState = when (state.step) {
        WizardStep.CONFIRM -> state.copy(step = WizardStep.BODY, preview = null, error = null)
        WizardStep.BODY -> state.copy(step = WizardStep.GOAL, error = null)
        WizardStep.GOAL -> state
    }

    fun toggleInjury(params: WizardParams, injury: String): WizardParams =
        if (params.injuries.contains(injury)) {
            params.copy(injuries = params.injuries - injury)
        } else {
            params.copy(injuries = params.injuries + injury)
        }

    /** 四类失败各自说清原因，不统一成"出错了"（PRD 5.3）。 */
    fun errorMessage(reason: FailureReason, raw: String): String = when (reason) {
        FailureReason.NETWORK -> "网络不可用，检查连接后重试"
        FailureReason.AUTH -> "Key 无效或没有权限，去「我的 → AI 设置」核对"
        FailureReason.QUOTA -> "DeepSeek 额度不足或被限流，稍后再试"
        FailureReason.FORMAT -> "生成结果格式异常，点「重试」再生成一次"
        FailureReason.UNKNOWN -> raw.ifBlank { "生成失败，请重试" }
    }

    fun summaryLines(params: WizardParams): List<String> = listOf(
        "目标：${Goal.label(params.goal)}",
        "经验：${Experience.label(params.experience)}",
        "器械：${Equipment.label(params.equipment)}",
        "频率：每周 ${params.weeklyDays} 天，每次 ${params.sessionMinutes} 分钟",
        "伤病：${if (params.injuries.isEmpty()) "无" else params.injuries.joinToString("、")}"
    )
}