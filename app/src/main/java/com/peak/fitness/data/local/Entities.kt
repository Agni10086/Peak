package com.peak.fitness.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = 1,
    val heightCm: Int = 175,
    val weightKg: Float = 70f,
    val goal: String = "muscle_gain",
    val experience: String = "beginner",
    val injuries: List<String> = emptyList(),
    val equipment: String = "gym",
    val weeklyDays: Int = 3,
    val sessionMinutes: Int = 45,
    val updatedAt: Long = 0L
)

@Entity(tableName = "plan_day")
data class PlanDayEntity(
    @PrimaryKey val date: String,
    val title: String,
    val status: String,
    val estimatedMinutes: Int,
    val generatedAt: Long,
    val modelName: String,
    val promptSnapshot: String
)

@Entity(
    tableName = "exercise",
    foreignKeys = [
        ForeignKey(
            entity = PlanDayEntity::class,
            parentColumns = ["date"],
            childColumns = ["planDate"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("planDate")]
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planDate: String,
    val orderIndex: Int,
    val name: String,
    val primaryMuscles: List<String>,
    val secondaryMuscles: List<String>,
    val sets: Int,
    val reps: Int,
    val restSec: Int,
    val targetWeightKg: Float,
    val note: String
)

@Entity(
    tableName = "set_log",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("exerciseId")]
)
data class SetLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: Long,
    val setIndex: Int,
    val weightKg: Float,
    val reps: Int,
    val done: Boolean,
    val doneAt: Long? = null
)

@Entity(tableName = "session", indices = [Index("date")])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val durationSec: Int = 0,
    val plannedSets: Int = 0,
    val doneSets: Int = 0,
    val status: String,
    val note: String = ""
)

@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val key: String,
    val value: String
)