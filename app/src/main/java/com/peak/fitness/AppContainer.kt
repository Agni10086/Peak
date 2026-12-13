package com.peak.fitness

import android.content.Context
import com.peak.fitness.data.PlanRepository
import com.peak.fitness.data.ProfileRepository
import com.peak.fitness.data.SettingsStore
import com.peak.fitness.data.WorkoutRepository
import com.peak.fitness.data.ai.DeepSeekClient
import com.peak.fitness.data.backup.BackupRepository
import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.data.update.UpdateChecker

/** 手工依赖注入（不引入 Hilt，见开发计划 0.2）。 */
class AppContainer(context: Context) {

    val database: PeakDatabase = PeakDatabase.build(context.applicationContext)

    val planRepository: PlanRepository = PlanRepository(database)
    val workoutRepository: WorkoutRepository = WorkoutRepository(database)
    val profileRepository: ProfileRepository = ProfileRepository(database)
    val backupRepository: BackupRepository = BackupRepository(database)

    val settingsStore: SettingsStore = SettingsStore(context.applicationContext)

    /**
     * 更新检查器。声明成 var 是为了让设备测试能注入假数据源，
     * 否则启动检查只能连真实网络，无法稳定断言。
     */
    var updateChecker: UpdateChecker = UpdateChecker.default()

    val deepSeekClient: DeepSeekClient = DeepSeekClient()
}