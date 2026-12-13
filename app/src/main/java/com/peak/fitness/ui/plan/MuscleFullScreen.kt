package com.peak.fitness.ui.plan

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peak.fitness.PeakApp
import com.peak.fitness.domain.DayPlan
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView
import com.peak.fitness.domain.body.MuscleHeatPlan
import com.peak.fitness.ui.components.MuscleMapView

/**
 * 全屏肌肉图（PRD 2.2 页面清单 / F9）：放大查看今日肌群，点肌群看名称。
 */
@Composable
fun MuscleFullScreen(
    date: String,
    onBack: () -> Unit
) {
    val app = LocalContext.current.applicationContext as PeakApp
    var plan by remember { mutableStateOf<DayPlan?>(null) }
    var view by remember { mutableStateOf(MuscleView.FRONT) }
    var selected by remember { mutableStateOf<Set<MuscleGroup>>(emptySet()) }

    LaunchedEffect(date) {
        plan = app.container.planRepository.getDay(date)
    }

    val target = plan?.targetMuscles.orEmpty()
    val highlight = if (selected.isEmpty()) target.toSet() else selected
    val heat = plan?.let { MuscleHeatPlan.levels(it) }.orEmpty()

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
            Text("←  返回", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onBack() })
            Text(
                text = if (view == MuscleView.FRONT) "正面 ⇄ 背面" else "背面 ⇄ 正面",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    view = if (view == MuscleView.FRONT) MuscleView.BACK else MuscleView.FRONT
                }
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = plan?.title ?: "今天还没有计划",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (target.isEmpty()) "生成计划后这里会亮起今天要练的部位"
            else "今天要练：${target.joinToString("、") { it.cnName }}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            MuscleMapView(
                view = view,
                highlight = highlight,
                intensity = heat,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp),
                onMuscleClick = { group ->
                    selected = if (selected.contains(group)) selected - group else selected + group
                }
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (selected.isEmpty()) "点图上的肌群可单独查看" else "已选 ${selected.size} 个肌群",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selected.isNotEmpty()) {
                Text(
                    "恢复全部",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { selected = emptySet() }
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}