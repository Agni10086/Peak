package com.peak.fitness.domain

/**
 * 训练过程中的推进规则（PRD 5.4）。
 * 全部为纯函数，便于验证"练到一半、跳过某个动作、全部练完"等边界。
 */
object WorkoutLogic {

    /** 从 from 之后找下一个未完成的动作；绕一圈都没有则返回 -1。 */
    fun nextPendingIndex(exercises: List<ExerciseView>, from: Int): Int {
        if (exercises.isEmpty()) return -1
        for (offset in 1..exercises.size) {
            val index = (from + offset) % exercises.size
            if (!exercises[index].isDone) return index
        }
        return -1
    }

    /** 当前动作练完后应该停在哪：还有未完成就跳过去，全部完成返回 -1。 */
    fun indexAfterExerciseDone(exercises: List<ExerciseView>, finishedIndex: Int): Int =
        nextPendingIndex(exercises, finishedIndex)

    /** 总容量（公斤）：Σ 重量 × 次数，只算练完的组。 */
    fun totalVolume(sets: List<Pair<Float, Int>>): Float =
        sets.sumOf { (weight, reps) -> weight.toDouble() * reps }.toFloat()

    /** 计时显示 mm:ss。 */
    fun formatDuration(totalSec: Int): String {
        val safe = totalSec.coerceAtLeast(0)
        return "%02d:%02d".format(safe / 60, safe % 60)
    }

    /** 总结页的长格式：45分12秒 / 42秒。 */
    fun formatDurationLong(totalSec: Int): String {
        val safe = totalSec.coerceAtLeast(0)
        val minutes = safe / 60
        val seconds = safe % 60
        return if (minutes <= 0) "${seconds}秒" else "${minutes}分${seconds}秒"
    }

    /** 休息秒数限制在 0..300，避免误触把倒计时设成负数或过长。 */
    fun clampRest(seconds: Int): Int = seconds.coerceIn(0, 300)

    /** 训练进度 0..1。 */
    fun progress(doneSets: Int, totalSets: Int): Float =
        if (totalSets <= 0) 0f else (doneSets.toFloat() / totalSets).coerceIn(0f, 1f)
}