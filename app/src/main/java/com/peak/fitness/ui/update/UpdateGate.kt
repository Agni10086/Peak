package com.peak.fitness.ui.update

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.peak.fitness.BuildConfig
import com.peak.fitness.PeakApp
import com.peak.fitness.data.update.CheckOutcome
import com.peak.fitness.data.update.UpdateCheckRecord
import com.peak.fitness.data.update.UpdateInfo
import com.peak.fitness.data.update.UpdatePromptPolicy
import kotlinx.coroutines.launch

/**
 * 启动检查（PRD F21/F22）：静默查一次，有新版本才弹窗；同一版本只提醒一次。
 *
 * 与旧实现的区别：**不管结果如何都落一条检查记录**（已是最新 / 有新版 / 失败原因），
 * 「关于」页据此显示「上次启动检查」。这样用户看到"没弹窗"时能分清是已是最新
 * 还是检查出了故障，而不是只能怀疑功能坏了。
 */
@Composable
fun UpdateGate() {
    val context = LocalContext.current
    val app = context.applicationContext as PeakApp
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<UpdateInfo?>(null) }

    LaunchedEffect(Unit) {
        val container = app.container
        val outcome = runCatching { container.updateChecker.checkDetailed(BuildConfig.VERSION_NAME) }
            .getOrElse { CheckOutcome.Failed(it.message ?: "未知错误") }

        container.settingsStore.setLastUpdateCheck(
            UpdateCheckRecord.from(outcome, System.currentTimeMillis())
        )

        val lastSeen = container.profileRepository.lastSeenReleaseTag()
        if (outcome is CheckOutcome.NewVersion &&
            UpdatePromptPolicy.shouldPrompt(outcome.info, lastSeen)
        ) {
            info = outcome.info
        }
    }

    val update = info
    if (update != null) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("发现新版本 ${update.tag}") },
            text = {
                Text(
                    text = buildString {
                        appendLine("当前版本 v${BuildConfig.VERSION_NAME}")
                        appendLine()
                        if (update.notes.isNotBlank()) append(update.notes.take(200))
                    }.trim()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    info = null
                    scope.launch { app.container.profileRepository.setLastSeenReleaseTag(update.tag) }
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text("去下载") }
            },
            dismissButton = {
                TextButton(onClick = {
                    info = null
                    scope.launch { app.container.profileRepository.setLastSeenReleaseTag(update.tag) }
                }) { Text("稍后再说") }
            }
        )
    }
}