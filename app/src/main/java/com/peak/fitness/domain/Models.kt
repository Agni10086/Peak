package com.peak.fitness.domain

object PlanStatus {
    const val PLANNED = "planned"
    const val IN_PROGRESS = "in_progress"
    const val COMPLETED = "completed"
    const val SKIPPED = "skipped"
}

object SessionStatus {
    const val IN_PROGRESS = "in_progress"
    const val FINISHED = "finished"
    const val ABANDONED = "abandoned"
}

object Goal {
    const val FAT_LOSS = "fat_loss"
    const val MUSCLE_GAIN = "muscle_gain"
    const val RECOMP = "recomp"
    const val ENDURANCE = "endurance"

    val all = listOf(FAT_LOSS, MUSCLE_GAIN, RECOMP, ENDURANCE)

    fun label(value: String): String = when (value) {
        FAT_LOSS -> "减脂"
        MUSCLE_GAIN -> "增肌"
        RECOMP -> "塑形"
        ENDURANCE -> "体能"
        else -> value
    }
}

object Equipment {
    const val BODYWEIGHT = "bodyweight"
    const val DUMBBELL = "dumbbell"
    const val GYM = "gym"

    val all = listOf(BODYWEIGHT, DUMBBELL, GYM)

    fun label(value: String): String = when (value) {
        BODYWEIGHT -> "徒手"
        DUMBBELL -> "家中哑铃"
        GYM -> "健身房"
        else -> value
    }
}

object Experience {
    const val BEGINNER = "beginner"
    const val INTERMEDIATE = "intermediate"
    const val ADVANCED = "advanced"

    val all = listOf(BEGINNER, INTERMEDIATE, ADVANCED)

    fun label(value: String): String = when (value) {
        BEGINNER -> "初级"
        INTERMEDIATE -> "中级"
        ADVANCED -> "高级"
        else -> value
    }
}

/** AI 返回、尚未落库的动作草稿。 */
data class ExerciseDraft(
    val name: String,
    val primaryMuscles: List<MuscleGroup>,
    val secondaryMuscles: List<MuscleGroup> = emptyList(),
    val sets: Int,
    val reps: Int,
    val restSec: Int,
    val targetWeightKg: Float = 0f,
    val note: String = ""
)

/** 已落库的动作视图，带当日已完成组数。 */
data class ExerciseView(
    val id: Long,
    val orderIndex: Int,
    val name: String,
    val primaryMuscles: List<MuscleGroup>,
    val secondaryMuscles: List<MuscleGroup>,
    val sets: Int,
    val reps: Int,
    val restSec: Int,
    val targetWeightKg: Float,
    val note: String,
    val doneSets: Int = 0
) {
    val isDone: Boolean get() = sets > 0 && doneSets >= sets
}

/** 某一天的完整计划视图。 */
data class DayPlan(
    val date: String,
    val title: String,
    val status: String,
    val estimatedMinutes: Int,
    val modelName: String,
    val exercises: List<ExerciseView>
) {
    val exerciseCount: Int get() = exercises.size
    val totalSets: Int get() = exercises.sumOf { it.sets }
    val doneSets: Int get() = exercises.sumOf { it.doneSets }
    val doneExerciseCount: Int get() = exercises.count { it.isDone }

    /** 当天所有目标肌群（按编码去重、保持出现顺序）。 */
    val targetMuscles: List<MuscleGroup>
        get() {
            val result = LinkedHashSet<MuscleGroup>()
            exercises.forEach { result.addAll(it.primaryMuscles) }
            return result.toList()
        }
}

/** 训练记录视图（历史列表用）。 */
data class SessionView(
    val id: Long,
    val date: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val durationSec: Int,
    val plannedSets: Int,
    val doneSets: Int,
    val status: String,
    val note: String
) {
    val completionRatio: Float
        get() = if (plannedSets <= 0) 0f else doneSets.toFloat() / plannedSets
}