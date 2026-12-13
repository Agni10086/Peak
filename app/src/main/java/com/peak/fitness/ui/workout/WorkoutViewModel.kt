package com.peak.fitness.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.domain.DayPlan
import com.peak.fitness.domain.ExerciseView
import com.peak.fitness.domain.WorkoutLogic
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

data class WorkoutUiState(
    val loading: Boolean = true,
    val date: String = "",
    val plan: DayPlan? = null,
    val currentIndex: Int = 0,
    val restRemaining: Int = 0,
    val elapsedSec: Int = 0,
    val finishedSets: Int = 0,
    val totalSets: Int = 0,
    val weightKg: Float = 0f,
    val reps: Int = 0,
    val empty: Boolean = false
) {
    val current: ExerciseView? get() = plan?.exercises?.getOrNull(currentIndex)
    val currentSetIndex: Int get() = ((current?.doneSets ?: 0) + 1).coerceAtMost(current?.sets ?: 1)
    val progress: Float get() = WorkoutLogic.progress(finishedSets, totalSets)
    val restLabel: String get() = WorkoutLogic.formatDuration(restRemaining)
    val elapsedLabel: String get() = WorkoutLogic.formatDuration(elapsedSec)
}

/**
 * 训练中状态机：每次操作先落库再刷新快照。
 * 杀进程后重新进入，按数据库里已完成的组恢复位置（断点续训）。
 */
class WorkoutViewModel(
    private val date: String,
    private val plans: PlanRepository,
    private val workouts: WorkoutRepository
) : ViewModel() {

    private val _state = MutableStateFlow(WorkoutUiState(date = date))
    val state: StateFlow<WorkoutUiState> = _state

    /** 休息倒计时结束事件：页面收到后震动提醒（PRD F12）。 */
    private val _restFinished = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val restFinished: SharedFlow<Unit> = _restFinished.asSharedFlow()

    private var sessionId: Long = 0L
    private var startedAt: Long = 0L
    private var ticker: Job? = null

    init {
        viewModelScope.launch {
            val plan = plans.getDay(date)
            if (plan == null) {
                _state.value = _state.value.copy(loading = false, empty = true)
                return@launch
            }
            val session = workouts.activeSession() ?: workouts.startSession(date)
            sessionId = session.id
            startedAt = session.startedAt
            refresh(plan)
            startTicker()
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                val elapsed = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                _state.value = _state.value.copy(elapsedSec = elapsed.coerceAtLeast(0))
                if (_state.value.restRemaining > 0) {
                    val next = _state.value.restRemaining - 1
                    _state.value = _state.value.copy(restRemaining = next)
                    if (next == 0) _restFinished.tryEmit(Unit)
                }
                delay(1_000)
            }
        }
    }

    private suspend fun refresh(planOverride: DayPlan? = null, keepIndex: Boolean = true) {
        val plan = planOverride ?: plans.getDay(date) ?: return
        val previous = _state.value
        val index = if (keepIndex) {
            previous.currentIndex.takeIf { it in plan.exercises.indices && !plan.exercises[it].isDone }
                ?: plan.exercises.indexOfFirst { !it.isDone }
        } else {
            plan.exercises.indexOfFirst { !it.isDone }
        }
        val safeIndex = if (index < 0) 0 else index
        val current = plan.exercises.getOrNull(safeIndex)
        val logs = current?.let { workouts.setLogsOf(it.id) }.orEmpty()
        val nextSet = (current?.doneSets ?: 0) + 1
        val existing = logs.firstOrNull { it.setIndex == nextSet }

        _state.value = previous.copy(
            loading = false,
            plan = plan,
            currentIndex = safeIndex,
            finishedSets = plan.doneSets,
            totalSets = plan.totalSets,
            weightKg = existing?.weightKg ?: (current?.targetWeightKg ?: 0f),
            reps = existing?.reps ?: (current?.reps ?: 0),
            empty = plan.exercises.isEmpty()
        )
    }

    fun adjustWeight(delta: Float) {
        _state.value = _state.value.copy(weightKg = (_state.value.weightKg + delta).coerceIn(0f, 500f))
    }

    fun adjustReps(delta: Int) {
        _state.value = _state.value.copy(reps = (_state.value.reps + delta).coerceIn(1, 100))
    }

    /** 完成当前组：写库 → 该动作练完则自动跳到下一个未完成动作 → 起休息倒计时。 */
    fun completeCurrentSet() {
        val current = _state.value.current ?: return
        val setIndex = _state.value.currentSetIndex
        viewModelScope.launch {
            workouts.completeSet(current.id, setIndex, _state.value.weightKg, _state.value.reps)
            val plan = plans.getDay(date) ?: return@launch
            val finishedExercise = plan.exercises.firstOrNull { it.id == current.id }
            _state.value = _state.value.copy(restRemaining = WorkoutLogic.clampRest(current.restSec))
            if (finishedExercise != null && finishedExercise.isDone) {
                val next = WorkoutLogic.nextPendingIndex(plan.exercises, plan.exercises.indexOf(finishedExercise))
                if (next < 0) {
                    refresh(plan)
                } else {
                    _state.value = _state.value.copy(currentIndex = next)
                    refresh(plan)
                }
            } else {
                refresh(plan)
            }
        }
    }

    fun undoCurrentExerciseLastSet() {
        val current = _state.value.current ?: return
        val lastDone = (current.doneSets).coerceAtLeast(1)
        viewModelScope.launch {
            workouts.undoSet(current.id, lastDone)
            refresh()
        }
    }

    fun skipCurrentExercise() {
        val plan = _state.value.plan ?: return
        val next = WorkoutLogic.nextPendingIndex(plan.exercises, _state.value.currentIndex)
        if (next >= 0 && next != _state.value.currentIndex) {
            _state.value = _state.value.copy(currentIndex = next)
        }
    }

    fun selectExercise(index: Int) {
        val plan = _state.value.plan ?: return
        if (index in plan.exercises.indices) _state.value = _state.value.copy(currentIndex = index)
    }

    fun skipRest() {
        _state.value = _state.value.copy(restRemaining = 0)
    }

    fun adjustRest(delta: Int) {
        _state.value = _state.value.copy(
            restRemaining = WorkoutLogic.clampRest(_state.value.restRemaining + delta)
        )
    }

    /** 结束训练：写入时长与完成组数，返回是否全部完成供页面决定跳转。 */
    fun finish(onDone: (allDone: Boolean) -> Unit) {
        viewModelScope.launch {
            val plan = plans.getDay(date)
            val duration = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
            workouts.finishSession(sessionId, date, duration)
            ticker?.cancel()
            onDone(plan != null && plan.totalSets > 0 && plan.doneSets >= plan.totalSets)
        }
    }

    override fun onCleared() {
        ticker?.cancel()
        super.onCleared()
    }
}