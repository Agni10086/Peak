package com.peak.fitness.ui.workout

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
import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.MuscleView
import com.peak.fitness.domain.WorkoutLogic
import com.peak.fitness.domain.body.MuscleHeatPlan
import com.peak.fitness.ui.components.MuscleMapView

data class SummaryData(
    val durationSec: Int,
    val exerciseCount: Int,
    val doneExercises: Int,
    val doneSets: Int,
    val totalSets: Int,
    val volumeKg: Float,
    val muscles: List<MuscleGroup>,
    val heat: Map<MuscleGroup, Int>
)

@Composable
fun SummaryScreen(
    date: String,
    onBackHome: () -> Unit
) {
    val app = LocalContext.current.applicationContext as PeakApp
    var data by remember { mutableStateOf<SummaryData?>(null) }

    LaunchedEffect(date) {
        val plan = app.container.planRepository.getDay(date)
        val session = app.container.workoutRepository.finishedSessions()
            .firstOrNull { it.date == date }
        val sets = plan?.exercises?.flatMap { ex ->
            app.container.workoutRepository.setLogsOf(ex.id)
                .filter { it.done }
                .map { it.weightKg to it.reps }
        }.orEmpty()

        data = SummaryData(
            durationSec = session?.durationSec ?: 0,
            exerciseCount = plan?.exerciseCount ?: 0,
            doneExercises = plan?.doneExerciseCount ?: 0,
            doneSets = plan?.doneSets ?: 0,
            totalSets = plan?.totalSets ?: 0,
            volumeKg = WorkoutLogic.totalVolume(sets),
            muscles = plan?.targetMuscles.orEmpty(),
            heat = plan?.let { MuscleHeatPlan.levels(it, doneOnly = true) }.orEmpty()
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(48.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("✓ 完成", fontSize = 30.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(10.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("今天的训练记下来了", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(22.dp))
        val s = data
        if (s != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Metric(WorkoutLogic.formatDurationLong(s.durationSec), "时长")
                Metric("${s.doneExercises}/${s.exerciseCount}", "动作")
                Metric("${s.doneSets}/${s.totalSets}", "组数")
                Metric("${s.volumeKg.toInt()}", "总重量kg")
            }

            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Text("今天练到的部位", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                MuscleMapView(
                    view = MuscleView.FRONT,
                    highlight = s.muscles.toSet(),
                    intensity = s.heat,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (s.muscles.isEmpty()) "—" else s.muscles.joinToString("、") { it.cnName },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                .clickable { onBackHome() },
            contentAlignment = Alignment.Center
        ) {
            Text("返回首页", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary)
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun Metric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}