package com.peak.fitness.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peak.fitness.PeakApp
import com.peak.fitness.domain.WorkoutLogic
import kotlinx.coroutines.launch

private data class DetailRow(val name: String, val sets: String, val muscle: String)

@Composable
fun HistoryDetailScreen(
    sessionId: Long,
    onBack: () -> Unit,
    onDeleted: () -> Unit
) {
    val app = LocalContext.current.applicationContext as PeakApp
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("训练记录") }
    var date by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf(0) }
    var rows by remember { mutableStateOf(listOf<DetailRow>()) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(sessionId) {
        val session = app.container.workoutRepository.getSession(sessionId) ?: return@LaunchedEffect
        date = session.date
        duration = session.durationSec
        val plan = app.container.planRepository.getDay(session.date)
        title = plan?.title ?: "自由训练"
        rows = plan?.exercises?.map { ex ->
            val logs = app.container.workoutRepository.setLogsOf(ex.id).filter { it.done }
            DetailRow(
                name = ex.name,
                sets = if (logs.isEmpty()) "未练"
                else logs.joinToString(" / ") { l -> "${l.weightKg.toInt()}kg×${l.reps}" },
                muscle = ex.primaryMuscles.joinToString("、") { it.cnName }
            )
        }.orEmpty()
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这条记录？") },
            text = { Text("删除后无法恢复，训练历史里就查不到了。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        app.container.workoutRepository.deleteSession(sessionId)
                        onDeleted()
                    }
                }) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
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
        Text("←  返回", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onBack() })
        Spacer(Modifier.height(14.dp))
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "$date · ${WorkoutLogic.formatDurationLong(duration)}",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(16.dp))
        rows.forEach { row ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Text(row.name, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text(row.muscle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text(row.sets, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "删除这次记录",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clickable { confirmDelete = true }
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}