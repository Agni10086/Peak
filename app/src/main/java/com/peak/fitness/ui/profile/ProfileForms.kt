package com.peak.fitness.ui.profile

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peak.fitness.PeakApp
import com.peak.fitness.data.local.ProfileEntity
import com.peak.fitness.domain.Experience
import com.peak.fitness.domain.Goal
import com.peak.fitness.ui.wizard.WizardLogic
import kotlinx.coroutines.launch

/** 表单页共用的「有改动」标记与离开确认（PRD P6：改完不保存退出要提示放弃）。 */
private data class FormGuard(val dirty: Boolean)

@Composable
private fun BackGuard(dirty: Boolean, onBack: () -> Unit, content: @Composable (requestBack: () -> Unit) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("没保存就离开？") },
            text = { Text("刚才改的内容会丢掉。") },
            confirmButton = {
                TextButton(onClick = { confirm = false; onBack() }) { Text("放弃修改") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text("继续编辑") }
            }
        )
    }
    BackHandler(enabled = dirty) { confirm = true }
    content { if (dirty) confirm = true else onBack() }
}

/**
 * 身体档案（PRD F18 / 5.1）：目标、身高体重、经验、伤病多选，显式保存。
 */
@Composable
fun BodyProfileScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as PeakApp
    val scope = rememberCoroutineScope()
    var original by remember { mutableStateOf<ProfileEntity?>(null) }
    var draft by remember { mutableStateOf<ProfileEntity?>(null) }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val p = app.container.profileRepository.get()
        original = p
        draft = p
    }

    val current = draft
    val dirty = current != null && current != original

    BackGuard(dirty = dirty, onBack = onBack) { requestBack ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text("←  身体档案", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { requestBack() })
            Spacer(Modifier.height(16.dp))

            if (current != null) {
                SectionLabel("目标")
                OptionRow(Goal.all.map { it to Goal.label(it) }, current.goal) {
                    draft = current.copy(goal = it); saved = false
                }

                Spacer(Modifier.height(14.dp))
                SectionLabel("身高")
                StepperRow("${current.heightCm} cm",
                    onMinus = { draft = current.copy(heightCm = (current.heightCm - 1).coerceIn(120, 230)); saved = false },
                    onPlus = { draft = current.copy(heightCm = (current.heightCm + 1).coerceIn(120, 230)); saved = false })

                Spacer(Modifier.height(10.dp))
                SectionLabel("体重")
                StepperRow(String.format("%.1f kg", current.weightKg),
                    onMinus = { draft = current.copy(weightKg = (current.weightKg - 0.5f).coerceIn(30f, 250f)); saved = false },
                    onPlus = { draft = current.copy(weightKg = (current.weightKg + 0.5f).coerceIn(30f, 250f)); saved = false })

                Spacer(Modifier.height(14.dp))
                SectionLabel("训练经验")
                OptionRow(Experience.all.map { it to Experience.label(it) }, current.experience) {
                    draft = current.copy(experience = it); saved = false
                }

                Spacer(Modifier.height(14.dp))
                SectionLabel("伤病（可多选，排计划时会避开）")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WizardLogic.injuryOptions.forEach { injury ->
                        val active = current.injuries.contains(injury)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    draft = current.copy(
                                        injuries = if (active) current.injuries - injury
                                        else current.injuries + injury
                                    )
                                    saved = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(injury, fontSize = 12.sp,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                SaveButton(saved = saved) {
                    scope.launch {
                        val p = draft ?: return@launch
                        app.container.profileRepository.save(p)
                        original = app.container.profileRepository.get()
                        saved = true
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/**
 * 训练条件（PRD F18）：器械、每周天数、单次时长，显式保存。
 */
@Composable
fun TrainingConditionScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as PeakApp
    val scope = rememberCoroutineScope()
    var original by remember { mutableStateOf<ProfileEntity?>(null) }
    var draft by remember { mutableStateOf<ProfileEntity?>(null) }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val p = app.container.profileRepository.get()
        original = p
        draft = p
    }

    val current = draft
    val dirty = current != null && current != original

    BackGuard(dirty = dirty, onBack = onBack) { requestBack ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text("←  训练条件", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { requestBack() })
            Spacer(Modifier.height(16.dp))

            if (current != null) {
                SectionLabel("器械")
                OptionRow(com.peak.fitness.domain.Equipment.all.map { it to com.peak.fitness.domain.Equipment.label(it) },
                    current.equipment) { draft = current.copy(equipment = it); saved = false }

                Spacer(Modifier.height(14.dp))
                SectionLabel("每周练几天")
                StepperRow("${current.weeklyDays} 天",
                    onMinus = { draft = current.copy(weeklyDays = (current.weeklyDays - 1).coerceIn(1, 7)); saved = false },
                    onPlus = { draft = current.copy(weeklyDays = (current.weeklyDays + 1).coerceIn(1, 7)); saved = false })

                Spacer(Modifier.height(10.dp))
                SectionLabel("每次多久")
                StepperRow("${current.sessionMinutes} 分钟",
                    onMinus = { draft = current.copy(sessionMinutes = (current.sessionMinutes - 5).coerceIn(20, 120)); saved = false },
                    onPlus = { draft = current.copy(sessionMinutes = (current.sessionMinutes + 5).coerceIn(20, 120)); saved = false })

                Spacer(Modifier.height(18.dp))
                SaveButton(saved = saved) {
                    scope.launch {
                        val p = draft ?: return@launch
                        app.container.profileRepository.save(p)
                        original = app.container.profileRepository.get()
                        saved = true
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SaveButton(saved: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(
                if (saved) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.primary,
                RoundedCornerShape(13.dp)
            )
            .clickable(enabled = !saved) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (saved) "已保存" else "保存",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = if (saved) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onPrimary
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun OptionRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, fontSize = 12.sp,
                    color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StepperRow(value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("−", fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clickable { onMinus() }.padding(horizontal = 10.dp))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
        Text("+", fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clickable { onPlus() }.padding(horizontal = 10.dp))
    }
}