package com.peak.fitness.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView
import com.peak.fitness.ui.components.MuscleMapView

@Composable
fun HomeScreen(
    onStartWorkout: () -> Unit,
    onOpenPlanDetail: () -> Unit,
    onGenerate: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMuscleFull: () -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Peak",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = HomeStateBuilder.dateLabel(state.date),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(16.dp))
        TodayPlanCard(state = state, onClick = onOpenPlanDetail)
        Spacer(Modifier.height(12.dp))
        MuscleCard(state = state, onOpenFull = onOpenMuscleFull)
        Spacer(Modifier.height(16.dp))
        PrimaryActionButton(
            label = state.primaryActionLabel,
            enabled = true,
            highlight = state.mode != HomeMode.EMPTY_NO_KEY,
            onClick = {
                when (state.mode) {
                    HomeMode.EMPTY_NO_KEY -> onOpenSettings()
                    HomeMode.EMPTY -> onGenerate()
                    HomeMode.COMPLETED -> onOpenPlanDetail()
                    else -> onStartWorkout()
                }
            }
        )
        Spacer(Modifier.height(14.dp))
        StatsBar(state = state)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TodayPlanCard(state: HomeUiState, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .clickable(enabled = state.hasPlan) { onClick() }
            .padding(16.dp)
    ) {
        Text(
            text = "今日计划",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        if (state.hasPlan) {
            Text(
                text = state.title ?: "",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${state.exerciseCount} 个动作 · 约 ${state.estimatedMinutes} 分钟",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            ProgressBar(fraction = state.progressFraction)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "已练 ${state.doneSets}/${state.totalSets} 组",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "今天还没排计划",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.mode == HomeMode.EMPTY_NO_KEY) {
                    "先在「我的 → AI 设置」里填好 DeepSeek Key"
                } else {
                    "点下面的按钮，让 AI 按你的状态排一套"
                },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(3.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(6.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun MuscleCard(state: HomeUiState, onOpenFull: () -> Unit) {
    var view by remember { mutableStateOf(MuscleView.FRONT) }
    val highlight = state.targetMuscles.toSet()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("今日目标肌群", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = if (view == MuscleView.FRONT) "正面 ⇄ 背面" else "背面 ⇄ 正面",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    view = if (view == MuscleView.FRONT) MuscleView.BACK else MuscleView.FRONT
                }
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MuscleMapView(
                view = view,
                highlight = highlight,
                intensity = state.heat,
                modifier = Modifier
                    .size(width = 108.dp, height = 168.dp)
                    .clickable { onOpenFull() }
            )
            Spacer(Modifier.size(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.targetMuscles.isEmpty()) {
                    Text(
                        text = "还没有目标肌群\n生成计划后这里会亮起来",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.targetMuscles.take(5).forEach { m ->
                        MuscleLine(m)
                    }
                    if (state.targetMuscles.size > 5) {
                        Text(
                            text = "还有 ${state.targetMuscles.size - 5} 个部位",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "点图放大查看 ›",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onOpenFull() }
                )
            }
        }
    }
}

@Composable
private fun MuscleLine(muscle: MuscleGroup) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = muscle.cnName,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun PrimaryActionButton(
    label: String,
    enabled: Boolean,
    highlight: Boolean,
    onClick: () -> Unit
) {
    val bg = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (highlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(bg, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun StatsBar(state: HomeUiState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        StatItem("连续", "${state.streakDays} 天")
        StatItem("本周", "${state.weekCount} 次")
        StatItem("累计", "${state.totalCount} 次")
    }
}

@Composable
private fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}