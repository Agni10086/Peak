package com.peak.fitness.domain.body

/**
 * 训练量 → 肌肉热力等级（0–10）与色阶索引。
 *
 * 抽成纯函数是为了能单测：渲染层只负责把颜色画上去，等级怎么算由这里定义。
 */
object BodyHeat {

    const val MAX_LEVEL = 10

    /** 把「当天该肌群的组数」映射到 0–10。0 组 → 0；达到或超过 [fullAtSets] 组 → 10。 */
    fun levelOf(sets: Int, fullAtSets: Int = 12): Int {
        if (sets <= 0) return 0
        if (fullAtSets <= 0) return MAX_LEVEL
        val level = Math.round(sets.toFloat() / fullAtSets * MAX_LEVEL)
        return level.coerceIn(1, MAX_LEVEL)
    }

    /**
     * 等级 → 色阶下标。渲染时通常 [colorCount] = 11（色阶正好 0–10）。
     * 越界输入一律钳制，不让调用方因脏数据崩掉。
     */
    fun colorIndex(level: Int, colorCount: Int): Int {
        if (colorCount <= 0) return 0
        val clamped = level.coerceIn(0, MAX_LEVEL)
        if (colorCount == 1) return 0
        return Math.round(clamped.toFloat() / MAX_LEVEL * (colorCount - 1)).coerceIn(0, colorCount - 1)
    }
}