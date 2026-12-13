package com.peak.fitness.domain.body

import com.peak.fitness.domain.DayPlan
import com.peak.fitness.domain.MuscleGroup

/**
 * 计划 / 打卡数据 → 各肌群的训练量（组数）与热力等级（0–10）。
 *
 * 与 [BodyHeat] 的分工：这里只负责「这个肌群摊到几组」，组数怎么变色由 [BodyHeat] 定义。
 * 抽成纯函数是为了能单测，渲染层不参与任何计算。
 *
 * 组数口径：
 * - 动作的主发力肌群，每组记满一份；
 * - 次要发力肌群，每组记半份（同一动作里同时列在主/次时只按主发力记一次），
 *   这样次要部位会浅一点，不会和主攻部位抢颜色。
 */
object MuscleHeatPlan {

    /** 主发力肌群权重：一组记 2 份（分母也是 2，等价于一份）。 */
    const val PRIMARY_WEIGHT = 2

    /** 次要发力肌群权重：一组记 1 份，即主发力的一半。 */
    const val SECONDARY_WEIGHT = 1

    private const val FULL_WEIGHT = PRIMARY_WEIGHT

    /**
     * 各肌群组数。
     *
     * @param doneOnly true 用已完成组数（总结/回看），false 用计划组数（今天要练多少）
     */
    fun setsByMuscle(plan: DayPlan?, doneOnly: Boolean = false): Map<MuscleGroup, Int> {
        if (plan == null || plan.exercises.isEmpty()) return emptyMap()
        val weighted = HashMap<MuscleGroup, Int>()
        plan.exercises.forEach { ex ->
            val sets = if (doneOnly) ex.doneSets else ex.sets
            if (sets <= 0) return@forEach
            ex.primaryMuscles.forEach { group ->
                weighted[group] = (weighted[group] ?: 0) + sets * PRIMARY_WEIGHT
            }
            ex.secondaryMuscles.forEach { group ->
                if (group in ex.primaryMuscles) return@forEach
                weighted[group] = (weighted[group] ?: 0) + sets * SECONDARY_WEIGHT
            }
        }
        return weighted.mapValues { (_, weight) ->
            Math.round(weight.toFloat() / FULL_WEIGHT)
        }
    }

    /**
     * 各肌群热力等级（0–10），直接给肌肉图着色用。
     *
     * @param fullAtSets 达到多少组算最红，默认 12 组（大致是一次练透一个部位的组数）
     */
    fun levels(
        plan: DayPlan?,
        doneOnly: Boolean = false,
        fullAtSets: Int = DEFAULT_FULL_AT_SETS
    ): Map<MuscleGroup, Int> = setsByMuscle(plan, doneOnly)
        .mapValues { (_, sets) -> BodyHeat.levelOf(sets, fullAtSets) }

    const val DEFAULT_FULL_AT_SETS = 12
}