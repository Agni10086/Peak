package com.peak.fitness.ui.wizard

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.peak.fitness.PeakApp
import com.peak.fitness.data.SettingsStore
import com.peak.fitness.domain.Equipment
import com.peak.fitness.domain.Experience
import com.peak.fitness.domain.Goal
import java.time.LocalDate

@Composable
fun WizardScreen(
    date: String,
    onClose: () -> Unit,
    onAdopted: () -> Unit
) {
    val app = LocalContext.current.applicationContext as PeakApp
    val vm: WizardViewModel = viewModel(
        key = "wizard-$date",
        factory = viewModelFactory {
            initializer {
                WizardViewModel(
                    date = date,
                    plans = app.container.planRepository,
                    profiles = app.container.profileRepository,
                    settings = SettingsStore(app),
                    client = app.container.deepSeekClient
                )
            }
        }
    )
    val state by vm.state.collectAsStateWithLifecycle()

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
            Text("←  关闭", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { onClose() })
            Text(
                text = "第 ${stepIndex(state.step)}/3 步",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(14.dp))
        when (state.step) {
            WizardStep.GOAL -> GoalStep(state) { vm.updateParams(it) }
            WizardStep.BODY -> BodyStep(state) { vm.updateParams(it) }
            WizardStep.CONFIRM -> ConfirmStep(
                state = state,
                onGenerate = { vm.generate() },
                onAdopt = { vm.adopt(onAdopted) }
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.canGoBack) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(13.dp))
                        .clickable { vm.back() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("上一步", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!state.isLastStep) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(13.dp))
                        .clickable { vm.next() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("下一步", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

private fun stepIndex(step: WizardStep): Int = when (step) {
    WizardStep.GOAL -> 1
    WizardStep.BODY -> 2
    WizardStep.CONFIRM -> 3
}

@Composable
private fun GoalStep(state: WizardUiState, update: ((WizardParams) -> WizardParams) -> Unit) {
    SectionTitle("想练成什么样")
    OptionRow(
        options = Goal.all.map { it to Goal.label(it) },
        selected = state.params.goal,
        onSelect = { v -> update { it.copy(goal = v) } }
    )
    Spacer(Modifier.height(18.dp))
    SectionTitle("每周能练几天")
    Stepper(
        value = state.params.weeklyDays,
        suffix = " 天",
        onMinus = { update { p -> p.copy(weeklyDays = WizardLogic.clampDays(p.weeklyDays - 1)) } },
        onPlus = { update { p -> p.copy(weeklyDays = WizardLogic.clampDays(p.weeklyDays + 1)) } }
    )
    Spacer(Modifier.height(18.dp))
    SectionTitle("每次能练多久")
    Stepper(
        value = state.params.sessionMinutes,
        suffix = " 分钟",
        onMinus = { update { p -> p.copy(sessionMinutes = WizardLogic.clampMinutes(p.sessionMinutes - 5)) } },
        onPlus = { update { p -> p.copy(sessionMinutes = WizardLogic.clampMinutes(p.sessionMinutes + 5)) } }
    )
}

@Composable
private fun BodyStep(state: WizardUiState, update: ((WizardParams) -> WizardParams) -> Unit) {
    SectionTitle("训练经验")
    OptionRow(
        options = Experience.all.map { it to Experience.label(it) },
        selected = state.params.experience,
        onSelect = { v -> update { it.copy(experience = v) } }
    )
    Spacer(Modifier.height(18.dp))
    SectionTitle("场地器械")
    OptionRow(
        options = Equipment.all.map { it to Equipment.label(it) },
        selected = state.params.equipment,
        onSelect = { v -> update { it.copy(equipment = v) } }
    )
    Spacer(Modifier.height(18.dp))
    SectionTitle("需要避开的部位（可多选）")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WizardLogic.injuryOptions.forEach { injury ->
            val active = state.params.injuries.contains(injury)
            Box(
                modifier = Modifier
                    .background(
                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { update { WizardLogic.toggleInjury(it, injury) } }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    injury,
                    fontSize = 13.sp,
                    color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    Spacer(Modifier.height(18.dp))
    SectionTitle("补充说明（可不填）")
    OutlinedTextField(
        value = state.params.note,
        onValueChange = { v -> update { it.copy(note = v.take(120)) } },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("例如：最近睡眠一般、只能晚上练") },
        singleLine = false,
        minLines = 2
    )
}

@Composable
private fun ConfirmStep(
    state: WizardUiState,
    onGenerate: () -> Unit,
    onAdopt: () -> Unit
) {
    SectionTitle("确认条件")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        WizardLogic.summaryLines(state.params).forEach { line ->
            Text(line, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
    Spacer(Modifier.height(14.dp))

    when {
        state.loading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("正在按你的条件排计划…", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        state.preview == null -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(13.dp))
                    .clickable { onGenerate() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.error == null) "生成计划" else "重试",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }

        else -> {
            val preview = state.preview
            SectionTitle("生成结果：${preview.title}")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${preview.exercises.size} 个动作 · 约 ${preview.estimatedMinutes} 分钟",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                preview.exercises.forEach { ex ->
                    Column {
                        Text(
                            text = ex.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${ex.sets} 组 × ${ex.reps} 次 · 歇 ${ex.restSec}s · " +
                                ex.primaryMuscles.joinToString("、") { it.cnName },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(13.dp))
                    .clickable { onAdopt() },
                contentAlignment = Alignment.Center
            ) {
                Text("采用并保存", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(13.dp))
                    .clickable { onGenerate() },
                contentAlignment = Alignment.Center
            ) {
                Text("换一套", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    state.error?.let { message ->
        Spacer(Modifier.height(10.dp))
        Text(
            text = message,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun OptionRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(11.dp)
                    )
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Stepper(
    value: Int,
    suffix: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StepButton("−", onMinus)
        Text(
            text = "$value$suffix",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        StepButton("+", onPlus)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}