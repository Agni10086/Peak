package com.peak.fitness.ui.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.peak.fitness.data.SettingsStore
import com.peak.fitness.data.backup.BackupCodec
import com.peak.fitness.data.backup.BackupFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DataScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PeakApp
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<BackupFile?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var clearText by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = app.container.backupRepository.exportJson(BuildConfig.VERSION_NAME)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入所选位置")
                }
            }.onSuccess {
                message = "已导出备份文件"
            }.onFailure {
                message = "导出失败：${it.message}"
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }
            runCatching { BackupCodec.decode(text) }
                .onSuccess { pending = it; message = null }
                .onFailure { message = "恢复失败：${it.message}" }
        }
    }

    val backup = pending
    if (backup != null) {
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("确认恢复？") },
            text = {
                Text(
                    "将恢复 ${backup.plans.size} 天计划、${backup.sessions.size} 条训练记录。" +
                        "当前手机上的数据会被覆盖，无法撤销。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        runCatching { app.container.backupRepository.restore(backup) }
                            .onSuccess { message = "已恢复 ${it.planCount} 天计划、${it.sessionCount} 条记录" }
                            .onFailure { message = "恢复失败：${it.message}" }
                    }
                }) { Text("覆盖恢复") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("取消") }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false; clearText = "" },
            title = { Text("清空所有数据？") },
            text = {
                Column {
                    Text("计划、打卡、训练记录与 DeepSeek Key 都会删除，且无法恢复。")
                    Spacer(Modifier.height(10.dp))
                    Text("输入「清空数据」四个字确认：", fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = clearText,
                        onValueChange = { clearText = it.trim() },
                        singleLine = true,
                        placeholder = { Text("清空数据") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = clearText == "清空数据",
                    onClick = {
                        confirmClear = false
                        clearText = ""
                        scope.launch {
                            app.container.backupRepository.clearAll()
                            SettingsStore(app).clearAll()
                            message = "已清空所有数据"
                        }
                    }
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false; clearText = "" }) { Text("取消") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("←  数据与备份", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onBack() })
        Spacer(Modifier.height(16.dp))

        Text("数据只存在这台手机上", fontSize = 15.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "卸载重装或换手机会一起没了。导出备份文件，换机后再恢复。备份是明文 JSON，" +
                "里面没有 DeepSeek Key，可以放心存，但别随手分享。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(18.dp))
        ActionButton("导出备份", enabled = true) {
            val stamp = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
            exportLauncher.launch("peak-backup-$stamp.json")
        }
        Spacer(Modifier.height(10.dp))
        ActionButton("从备份恢复", enabled = true) {
            importLauncher.launch(arrayOf("application/json", "*/*"))
        }
        Spacer(Modifier.height(10.dp))
        ActionButton("清空所有数据", enabled = true, danger = true) {
            confirmClear = true
        }

        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ActionButton(
    label: String,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(
                if (danger) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(13.dp)
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}