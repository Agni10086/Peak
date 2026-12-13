package com.peak.fitness.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 备份文件结构（PRD 7.3）。
 * 注意：结构里**没有** API Key 字段，这是刻意设计——备份是明文文件，可能被分享或留在公共目录。
 */
@Serializable
data class BackupFile(
    val schemaVersion: Int = BackupCodec.CURRENT_SCHEMA,
    val appVersion: String = "",
    val exportedAt: String = "",
    val profile: BackupProfile? = null,
    val plans: List<BackupPlan> = emptyList(),
    val sessions: List<BackupSession> = emptyList()
)

@Serializable
data class BackupProfile(
    val heightCm: Int = 0,
    val weightKg: Float = 0f,
    val goal: String = "",
    val experience: String = "",
    val equipment: String = "",
    val weeklyDays: Int = 3,
    val sessionMinutes: Int = 45,
    val injuries: List<String> = emptyList()
)

@Serializable
data class BackupPlan(
    val date: String,
    val title: String = "",
    val status: String = "",
    val estimatedMinutes: Int = 45,
    val generatedAt: Long = 0L,
    val modelName: String = "",
    val promptSnapshot: String = "",
    val exercises: List<BackupExercise> = emptyList()
)

@Serializable
data class BackupExercise(
    val orderIndex: Int = 0,
    val name: String = "",
    val primaryMuscles: List<String> = emptyList(),
    val secondaryMuscles: List<String> = emptyList(),
    val sets: Int = 3,
    val reps: Int = 10,
    val restSec: Int = 90,
    val targetWeightKg: Float = 0f,
    val note: String = "",
    val setLogs: List<BackupSetLog> = emptyList()
)

@Serializable
data class BackupSetLog(
    val setIndex: Int = 0,
    val weightKg: Float = 0f,
    val reps: Int = 0,
    val done: Boolean = false,
    val doneAt: Long? = null
)

@Serializable
data class BackupSession(
    val date: String,
    val startedAt: Long = 0L,
    val finishedAt: Long? = null,
    val durationSec: Int = 0,
    val plannedSets: Int = 0,
    val doneSets: Int = 0,
    val status: String = "",
    val note: String = ""
)

class BackupInvalidException(message: String) : Exception(message)

object BackupCodec {

    const val CURRENT_SCHEMA = 1

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** 解析并校验；任何不合规都抛 [BackupInvalidException]，不做静默修补。 */
    fun decode(text: String): BackupFile {
        if (text.isBlank()) throw BackupInvalidException("文件内容为空")
        val parsed = runCatching { json.decodeFromString(BackupFile.serializer(), text) }
            .getOrElse { throw BackupInvalidException("不是有效的 Peak 备份文件") }

        if (parsed.schemaVersion > CURRENT_SCHEMA) {
            throw BackupInvalidException(
                "备份来自更新版本的 Peak（schema ${parsed.schemaVersion}），请先升级应用"
            )
        }
        if (parsed.profile == null && parsed.plans.isEmpty() && parsed.sessions.isEmpty()) {
            throw BackupInvalidException("备份里没有任何可恢复的数据")
        }
        parsed.plans.forEach { plan ->
            if (!isDate(plan.date)) throw BackupInvalidException("计划日期格式不正确：${plan.date}")
        }
        parsed.sessions.forEach { session ->
            if (!isDate(session.date)) throw BackupInvalidException("记录日期格式不正确：${session.date}")
        }
        return parsed
    }

    private fun isDate(value: String): Boolean =
        Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)
}