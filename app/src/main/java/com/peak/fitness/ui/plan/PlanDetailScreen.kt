package com.peak.fitness.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.peak.fitness.PeakApp
import com.peak.fitness.domain.ExerciseView
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView
import com.peak.fitness.ui.components.MuscleMapView
import kotlin.math.abs

private val RowHeight = 84.dp

@Composable
fun PlanDetailScreen(
    date: String,
    onBack: () -> Unit,
    onStartWorkout: () -> Unit,
    onRegenerate: () -> Unit,
    onOpenMuscleFull: () -> Unit = {}
) {
    val app = LocalContext.current.applicationContext as PeakApp
    val vm: PlanDetailViewModel = viewModel(
        key = date,
        factory = viewModelFactory {
            initializer {
                PlanDetailViewModel(date, app.container.planRepository, app.container.workoutRepository)
            }
        }
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val rowHeightPx = with(density) { RowHeight.toPx() }

    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        // 顶栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "←  ${if (state.date.isNotEmpty()) state.date else date}",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onBack() }
            )
            Text(
                text = if (state.isFiltering) "已筛选" else "",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 肌肉图卡
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("今日目标肌群", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (state.muscleView == MuscleView.FRONT) "正面 ⇄ 背面" else "背面 ⇄ 正面",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { vm.switchView() }
                )
            }
            Spacer(Modifier.height(8.dp))
            MuscleMapView(
                view = state.muscleView,
                highlight = state.highlight,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                onMuscleClick = { group -> vm.toggleMuscle(group) }
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MuscleChip(
                    label = if (state.isFiltering) "全部动作" else "点肌群筛选",
                    active = state.isFiltering,
                    onClick = { if (state.isFiltering) vm.clearFilter() }
                )
                if (state.targetMuscles.isNotEmpty()) {
                    MuscleChip(
                        label = state.targetMuscles.first().cnName,
                        active = state.selectedMuscles.contains(state.targetMuscles.first()),
                        onClick = { vm.toggleMuscle(state.targetMuscles.first()) }
                    )
                }
                MuscleChip(label = "全屏查看", active = false, onClick = onOpenMuscleFull)
            }
        }

        Spacer(Modifier.height(14.dp))

        // 动作清单
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${state.visibleExercises.size} 个动作 · 约 ${state.estimatedMinutes} 分钟",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${state.doneSets}/${state.totalSets} 组",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))

        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
            if (state.empty) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.hasPlan) "这个肌群下没有动作" else "今天还没有计划",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            state.visibleExercises.forEachIndexed { index, exercise ->
                ExerciseRow(
                    exercise = exercise,
                    order = index + 1,
                    dragging = draggingId == exercise.id,
                    dragOffset = if (draggingId == exercise.id) dragOffset else 0f,
                    rowHeightPx = rowHeightPx,
                    onDragStart = {
                        draggingId = exercise.id
                        dragOffset = 0f
                    },
                    onDrag = { dy ->
                        dragOffset += dy
                        if (abs(dragOffset) >= rowHeightPx) {
                            val step = if (dragOffset > 0) 1 else -1
                            vm.move(exercise.id, step)
                            dragOffset -= step * rowHeightPx
                        }
                    },
                    onDragEnd = {
                        draggingId = null
                        dragOffset = 0f
                    }
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .height(56.dp)
                .background(
                    if (state.hasPlan) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(14.dp)
                )
                .clickable(enabled = state.hasPlan) { onStartWorkout() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (state.hasPlan) "开始训练" else "先生成今天的计划",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = if (state.hasPlan) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "重新生成这天",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { onRegenerate() }
            )
            Text(
                text = "删除这天",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clickable { vm.deletePlan() }
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun MuscleChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(
                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ExerciseRow(
    exercise: ExerciseView,
    order: Int,
    dragging: Boolean,
    dragOffset: Float,
    rowHeightPx: Float,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeight)
            .graphicsLayer {
                translationY = if (dragging) dragOffset else 0f
                shadowElevation = if (dragging) 12f else 0f
            }
            .zIndex(if (dragging) 1f else 0f)
            .background(
                if (dragging) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                shape
            )
            .pointerInput(exercise.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onDrag = { change, amount ->
                        change.consume()
                        onDrag(amount.y)
                    }
                )
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$order",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 10.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = exercise.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = muscleLine(exercise.primaryMuscles),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${exercise.sets} 组 × ${exercise.reps} 次",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (exercise.isDone) "已完成" else "歇 ${exercise.restSec}s",
                fontSize = 12.sp,
                color = if (exercise.isDone) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun muscleLine(muscles: List<MuscleGroup>): String =
    if (muscles.isEmpty()) "—" else muscles.joinToString(" · ") { it.cnName }