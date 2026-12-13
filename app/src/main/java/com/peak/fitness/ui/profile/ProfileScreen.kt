package com.peak.fitness.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import com.peak.fitness.BuildConfig
import com.peak.fitness.PeakApp
import com.peak.fitness.data.SettingsStore
import com.peak.fitness.data.local.ProfileEntity
import com.peak.fitness.domain.Equipment
import com.peak.fitness.domain.Experience
import com.peak.fitness.domain.Goal

/**
 * 我的（PRD 2.1 / F18）：五个入口，各自进自己的页面，不做成同一张表的复读。
 */
@Composable
fun ProfileScreen(
    onOpenBodyProfile: () -> Unit,
    onOpenTrainingCondition: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenData: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val app = LocalContext.current.applicationContext as PeakApp
    var profile by remember { mutableStateOf<ProfileEntity?>(null) }
    var hasKey by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        app.container.profileRepository.ensureSeeded()
        profile = app.container.profileRepository.get()
        hasKey = SettingsStore(app).hasApiKey()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("我的", fontSize = 22.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(14.dp))

        val p = profile
        if (p != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("当前档案", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${Goal.label(p.goal)} · ${Experience.label(p.experience)} · ${Equipment.label(p.equipment)}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${p.heightCm}cm · ${p.weightKg}kg · 每周 ${p.weeklyDays} 天 · 每次 ${p.sessionMinutes} 分钟" +
                            if (p.injuries.isEmpty()) "" else " · 避开 ${p.injuries.joinToString("、")}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        EntryRow("身体档案", "目标、身高体重、经验、伤病", onOpenBodyProfile)
        Spacer(Modifier.height(8.dp))
        EntryRow("训练条件", "器械、每周天数、单次时长", onOpenTrainingCondition)
        Spacer(Modifier.height(8.dp))
        EntryRow("AI 设置", if (hasKey) "已配置 DeepSeek Key" else "未配置 Key", onOpenSettings)
        Spacer(Modifier.height(8.dp))
        EntryRow("数据与备份", "导出、恢复、清空", onOpenData)
        Spacer(Modifier.height(8.dp))
        EntryRow("关于", "Peak v${BuildConfig.VERSION_NAME} · 检查更新", onOpenAbout)

        Spacer(Modifier.height(20.dp))
        Text(
            text = "数据只存在这台手机上；卸载重装会一起清空，换机前请先导出备份。",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun EntryRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}