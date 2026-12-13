package com.peak.fitness.ui.settings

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peak.fitness.PeakApp
import com.peak.fitness.data.SettingsStore
import com.peak.fitness.data.ai.FailureReason
import com.peak.fitness.data.ai.GenerationResult
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PeakApp
    val store = remember { SettingsStore(app) }
    val scope = rememberCoroutineScope()

    var key by remember { mutableStateOf(store.apiKey() ?: "") }
    var visible by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var resultOk by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = "←  AI 设置",
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onBack() }
        )
        Spacer(Modifier.height(16.dp))
        Text("DeepSeek API Key", fontSize = 15.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Key 只存在这台手机的本地，不会写进代码、不会上传、也不会进备份文件。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim(); saved = false; result = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("sk-…") },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation()
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = if (visible) "隐藏" else "显示",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { visible = !visible }
            )
            Text(
                text = if (saved) "已保存" else "保存",
                fontSize = 13.sp,
                color = if (saved) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    store.setApiKey(key)
                    saved = true
                }
            )
        }

        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(13.dp))
                .clickable(enabled = !testing && key.isNotBlank()) {
                    testing = true
                    result = null
                    scope.launch {
                        val r = app.container.deepSeekClient.testConnection(key)
                        testing = false
                        resultOk = r is GenerationResult.Success
                        result = when (r) {
                            is GenerationResult.Success -> "连接正常，可以生成计划"
                            is GenerationResult.Failure -> when (r.reason) {
                                FailureReason.AUTH -> "鉴权失败：Key 无效或没有权限"
                                FailureReason.QUOTA -> "Key 可用，但额度不足或被限流"
                                FailureReason.NETWORK -> "网络不可用，检查连接"
                                FailureReason.FORMAT -> "连接正常，但返回格式异常"
                                FailureReason.UNKNOWN -> r.message
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when {
                    testing -> "正在测试…"
                    key.isBlank() -> "先填入 Key"
                    else -> "测试连接"
                },
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        result?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                text = it,
                fontSize = 13.sp,
                color = if (resultOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = "去哪拿 Key",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "到 DeepSeek 开放平台创建一个 API Key，账户里需要有一点余额，生成计划才跑得动。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(28.dp))
    }
}