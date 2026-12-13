package com.peak.fitness.ui.wizard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.ProfileRepository
import com.peak.fitness.data.SettingsStore
import com.peak.fitness.data.ai.DeepSeekClient
import com.peak.fitness.data.ai.GenerationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class WizardViewModel(
    private val date: String,
    private val plans: PlanRepository,
    private val profiles: ProfileRepository,
    private val settings: SettingsStore,
    private val client: DeepSeekClient
) : ViewModel() {

    private val _state = MutableStateFlow(WizardUiState(savedDate = date))
    val state: StateFlow<WizardUiState> = _state

    init {
        viewModelScope.launch {
            val profile = profiles.get()
            _state.value = _state.value.copy(
                params = WizardParams(
                    goal = profile.goal,
                    experience = profile.experience,
                    equipment = profile.equipment,
                    weeklyDays = profile.weeklyDays,
                    sessionMinutes = profile.sessionMinutes,
                    injuries = profile.injuries.toSet()
                )
            )
        }
    }

    fun updateParams(block: (WizardParams) -> WizardParams) {
        _state.value = _state.value.copy(params = block(_state.value.params), error = null, errorReason = null)
    }

    fun next() {
        _state.value = WizardLogic.next(_state.value)
    }

    fun back() {
        _state.value = WizardLogic.back(_state.value)
    }

    /** 生成计划；失败按原因给出可执行提示，绝不写入数据库。 */
    fun generate() {
        val current = _state.value
        if (current.loading) return
        val key = settings.apiKey()
        if (key == null) {
            _state.value = current.copy(
                loading = false,
                error = "还没有填 DeepSeek Key，先去「我的 → AI 设置」",
                errorReason = com.peak.fitness.data.ai.FailureReason.AUTH
            )
            return
        }
        _state.value = current.copy(loading = true, error = null, errorReason = null, preview = null)
        viewModelScope.launch {
            when (val result = client.generate(key, current.params.toRequest(date))) {
                is GenerationResult.Success ->
                    _state.value = _state.value.copy(loading = false, preview = result.plan, error = null)

                is GenerationResult.Failure ->
                    _state.value = _state.value.copy(
                        loading = false,
                        error = WizardLogic.errorMessage(result.reason, result.message),
                        errorReason = result.reason
                    )
            }
        }
    }

    /** 采用并保存：整日覆盖写入。 */
    fun adopt(onDone: () -> Unit) {
        val plan = _state.value.preview ?: return
        val params = _state.value.params
        viewModelScope.launch {
            plans.saveGeneratedPlan(
                date = date,
                title = plan.title,
                estimatedMinutes = plan.estimatedMinutes,
                promptSnapshot = params.toString(),
                modelName = "deepseek-chat",
                drafts = plan.exercises
            )
            _state.value = _state.value.copy(saved = true)
            onDone()
        }
    }
}