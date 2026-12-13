package com.peak.fitness

import android.content.Context
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.ProfileRepository
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.data.ai.DeepSeekClient
import com.peak.fitness.data.backup.BackupRepository
import com.peak.fitness.data.local.PeakDatabase

/** 手工依赖注入（不引入 Hilt，见开发计划 0.2）。 */
class AppContainer(context: Context) {

    val database: PeakDatabase = PeakDatabase.build(context.applicationContext)

    val planRepository: PlanRepository = PlanRepository(database)
    val workoutRepository: WorkoutRepository = WorkoutRepository(database)
    val profileRepository: ProfileRepository = ProfileRepository(database)
    val backupRepository: BackupRepository = BackupRepository(database)

    val deepSeekClient: DeepSeekClient = DeepSeekClient()
}