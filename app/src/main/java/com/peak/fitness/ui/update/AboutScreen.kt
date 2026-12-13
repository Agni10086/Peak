package com.peak.fitness.ui.update

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.peak.fitness.BuildConfig
import com.peak.fitness.PeakApp
import com.peak.fitness.data.update.CheckOutcome
import com.peak.fitness.data.update.UpdateCheckKind
import com.peak.fitness.data.update.UpdateCheckRecord
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PeakApp
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var updateUrl by remember { mutableStateOf<String?>(null) }
    // 启动时静默检查的结果，用来回答"到底查过没有、结果是什么"
    var lastCheck by remember { mutableStateOf(app.container.settingsStore.lastUpdateCheck()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("←  关于", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onBack() })
        Spacer(Modifier.height(18.dp))
        Text("Peak", fontSize = 26.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text("v${BuildConfig.VERSION_NAME}", fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text("只给自己用的健身规划工具，数据全部存在本机。", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Spacer(Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(13.dp))
                .clickable(enabled = !checking) {
                    checking = true
                    result = null
                    updateUrl = null
                    scope.launch {
                        val outcome = app.container.updateChecker.checkDetailed(BuildConfig.VERSION_NAME)
                        app.container.settingsStore.setLastUpdateCheck(
                            UpdateCheckRecord.from(outcome, System.currentTimeMillis())
                        )
                        lastCheck = app.container.settingsStore.lastUpdateCheck()
                        checking = false
                        when (outcome) {
                            is CheckOutcome.NewVersion -> {
                                result = "发现新版本 ${outcome.info.tag}，点这里去下载"
                                updateUrl = outcome.info.downloadUrl
                            }
                            CheckOutcome.UpToDate -> result = "已经是最新版本（v${BuildConfig.VERSION_NAME}）"
                            is CheckOutcome.Failed -> result = "检查失败：${outcome.message}"
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checking) "正在检查…" else "检查更新",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        result?.let { text ->
            Spacer(Modifier.height(10.dp))
            Text(
                text = text,
                fontSize = 13.sp,
                color = if (updateUrl != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(enabled = updateUrl != null) {
                    updateUrl?.let { url ->
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
            )
        }

        // 上次（启动或手动）检查留痕：让"没弹窗"这件事可被解释
        lastCheck?.let { record ->
            Spacer(Modifier.height(10.dp))
            Text(
                text = describe(record),
                fontSize = 12.sp,
                color = if (record.kind == UpdateCheckKind.FAILED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(20.dp))
        Text("肌肉图数据", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Body Muscles © 2024 Ivan Vulović（Apache-2.0）\n" +
                "github.com/vulovix/body-muscles · 维护版 github.com/emmorts/body-muscles",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(20.dp))
        Text("源码仓库", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "github.com/${BuildConfig.UPDATE_REPO}",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(28.dp))
    }
}

private fun describe(record: UpdateCheckRecord): String {
    val at = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(record.checkedAtMillis))
    return when (record.kind) {
        UpdateCheckKind.NEW_VERSION -> "上次检查（$at）：发现新版本 ${record.tag}"
        UpdateCheckKind.UP_TO_DATE -> "上次检查（$at）：已是最新"
        UpdateCheckKind.FAILED -> "上次检查（$at）：失败 — ${record.detail}"
    }
}