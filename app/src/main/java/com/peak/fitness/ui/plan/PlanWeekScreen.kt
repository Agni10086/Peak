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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.peak.fitness.PeakApp
import com.peak.fitness.domain.DayPlan
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class WeekDay(val date: String, val plan: DayPlan?)

/**
 * 计划 Tab：本周视图（PRD 2.2 / F2）。
 * 只负责「往后看排期」，不做历史检索（那是记录 Tab 的事）。
 */
@Composable
fun PlanWeekScreen(
    onOpenDetail: (String) -> Unit,
    onGenerate: (String) -> Unit
) {
    val app = LocalContext.current.applicationContext as PeakApp
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var weekOffset by remember { mutableIntStateOf(0) }
    var days by remember { mutableStateOf<List<WeekDay>>(emptyList()) }
    var reloadTick by remember { mutableIntStateOf(0) }

    val today = remember { LocalDate.now().toString() }
    val monday = remember(weekOffset) {
        val base = LocalDate.now()
        base.minusDays((base.dayOfWeek.value - 1).toLong()).plusWeeks(weekOffset.toLong())
    }

    LaunchedEffect(monday, reloadTick) {
        val list = (0L..6L).map { offset ->
            val date = monday.plusDays(offset).toString()
            WeekDay(date, app.container.planRepository.getDay(date))
        }
        days = list
    }

    // 从详情页/向导返回时刷新（AC-04 一致性：任何页面返回都能看到最新状态）
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) reloadTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val plannedCount = days.count { it.plan != null }
    val totalDays = days.size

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
            Text("计划", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = if (weekOffset == 0) "本周" else if (weekOffset > 0) "后 ${weekOffset} 周" else "前 ${-weekOffset} 周",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            WeekNav("‹ 上一周") { weekOffset -= 1 }
            Text(
                text = "${monday.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA))} - " +
                    "${monday.plusDays(6).format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA))}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            WeekNav("下一周 ›") { weekOffset += 1 }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "本周已排 $plannedCount/$totalDays 天",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "点某一天查看动作，空的那天可以直接让 AI 排",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        days.forEach { day ->
            DayRow(
                day = day,
                isToday = day.date == today,
                onClick = {
                    if (day.plan != null) onOpenDetail(day.date) else onGenerate(day.date)
                },
                onGenerate = { onGenerate(day.date) }
            )
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                .clickable { onGenerate(today) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "生成今日计划",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun WeekNav(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clickable { onClick() }
            .padding(vertical = 6.dp)
    )
}

@Composable
private fun DayRow(
    day: WeekDay,
    isToday: Boolean,
    onClick: () -> Unit,
    onGenerate: () -> Unit
) {
    val date = runCatching { LocalDate.parse(day.date) }.getOrNull()
    val weekday = when (date?.dayOfWeek?.value) {
        1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; 7 -> "周日"
        else -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isToday) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.surface,
                RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(0.28f)) {
            Text(
                text = if (isToday) "今天" else weekday,
                fontSize = 13.sp,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = day.date.takeLast(5),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            val plan = day.plan
            if (plan != null) {
                Text(
                    text = plan.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${plan.exerciseCount} 个动作 · ${plan.doneSets}/${plan.totalSets} 组 · 约 ${plan.estimatedMinutes} 分钟",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "还没排",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = if (day.plan != null) "查看 ›" else "生成 ›",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary
        )
    }
}