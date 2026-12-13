package com.peak.fitness.domain.body

import com.peak.fitness.domain.MuscleGroup

/**
 * 89 个解剖区域 → 19 项肌群编码的映射（PRD 附录 A 的编码表不变）。
 *
 * 规则：
 * - 一个区域可以同时属于多个肌群（例如斜方肌中束既是斜方肌，也是菱形肌的可见区域），
 *   因此值是 Set；渲染时取并集决定是否高亮。
 * - 头、脸、颈、手、脚、膝、肘等区域不属任何肌群，列为装饰区域：照常绘制，但不参与高亮与点击。
 * - 19 项肌群必须每一项都至少有一个区域，否则该肌群永远画不出来，由 [validate] 在测试期拦下。
 */
object BodyRegionMapping {

    private val mapping: Map<String, Set<MuscleGroup>> = buildMap {
        fun put(vararg ids: String, groups: Set<MuscleGroup>) {
            ids.forEach { id -> put(id, get(id).orEmpty() + groups) }
        }

        // —— 正面 ——
        put("shoulder-front-left", "shoulder-front-right", groups = setOf(MuscleGroup.DELTOID_FRONT))
        put("shoulder-side-left", "shoulder-side-right", groups = setOf(MuscleGroup.DELTOID_SIDE))
        put("biceps-left", "biceps-right", groups = setOf(MuscleGroup.BICEPS))
        put("forearm-left", "forearm-right", groups = setOf(MuscleGroup.FOREARM))
        put("chest-upper-left", "chest-upper-right", "chest-lower-left", "chest-lower-right",
            groups = setOf(MuscleGroup.CHEST_MAJOR))
        put("abs-upper-left", "abs-upper-right", "abs-lower-left", "abs-lower-right",
            groups = setOf(MuscleGroup.ABS))
        put("obliques-left", "obliques-right", "serratus-anterior-left", "serratus-anterior-right",
            groups = setOf(MuscleGroup.OBLIQUES))
        put("hip-flexor-left", "hip-flexor-right", groups = setOf(MuscleGroup.ADDUCTORS))
        put("quads-left", "quads-right", groups = setOf(MuscleGroup.QUADRICEPS))
        put("adductors-left", "adductors-right", groups = setOf(MuscleGroup.ADDUCTORS))

        // —— 背面 ——
        put("traps-upper-left", "traps-upper-right", "traps-lower-left", "traps-lower-right",
            groups = setOf(MuscleGroup.TRAPEZIUS))
        put("traps-mid-left", "traps-mid-right",
            groups = setOf(MuscleGroup.TRAPEZIUS, MuscleGroup.RHOMBOID))
        put("lats-upper-left", "lats-upper-right", "lats-mid-left", "lats-mid-right",
            "lats-lower-left", "lats-lower-right", groups = setOf(MuscleGroup.LATISSIMUS))
        put("deltoid-rear-left", "deltoid-rear-right", groups = setOf(MuscleGroup.DELTOID_REAR))
        put("triceps-long-left", "triceps-long-right", "triceps-lateral-left", "triceps-lateral-right",
            groups = setOf(MuscleGroup.TRICEPS))
        put("forearm-flexors-left", "forearm-flexors-right", "forearm-extensors-left",
            "forearm-extensors-right", groups = setOf(MuscleGroup.FOREARM))
        put("spine", "lower-back-erectors-left", "lower-back-erectors-right",
            "lower-back-ql-left", "lower-back-ql-right", groups = setOf(MuscleGroup.ERECTOR_SPINAE))
        put("gluteus-medius-left", "gluteus-medius-right", "gluteus-maximus-left", "gluteus-maximus-right",
            groups = setOf(MuscleGroup.GLUTEUS))
        put("hamstrings-medial-left", "hamstrings-medial-right", "hamstrings-lateral-left",
            "hamstrings-lateral-right", groups = setOf(MuscleGroup.HAMSTRINGS))
        put("calves-gastroc-medial-left", "calves-gastroc-medial-right",
            "calves-gastroc-lateral-left", "calves-gastroc-lateral-right",
            groups = setOf(MuscleGroup.CALF))
        put("calves-soleus-left", "calves-soleus-right", groups = setOf(MuscleGroup.SOLEUS))
    }

    /** 不属任何肌群的解剖区域：照常绘制，但不参与高亮与点击。 */
    val decorativeIds: Set<String> = setOf(
        "head", "face", "neck-left", "neck-right",
        "foot-left", "foot-right", "tibialis-anterior-left", "tibialis-anterior-right",
        "knee-left", "knee-right", "elbow-left", "elbow-right", "hand-left", "hand-right",
        "head-back", "nape", "hand-back-left", "hand-back-right",
        "knee-back-left", "knee-back-right", "foot-back-left", "foot-back-right"
    )

    fun groupsFor(regionId: String): Set<MuscleGroup> = mapping[regionId].orEmpty()

    /** 某肌群涉及哪些区域（正面 + 背面）。 */
    fun regionsFor(group: MuscleGroup): Set<String> =
        mapping.filterValues { it.contains(group) }.keys

    /**
     * 测试期校验，返回问题清单（空表示通过）：
     * 1. 数据里出现了既没映射、也不在装饰白名单的区域
     * 2. 映射里写了数据中不存在的区域（拼写错误）
     * 3. 19 项肌群中有一项没有任何区域
     */
    fun validate(regionIds: Collection<String>): List<String> {
        val problems = mutableListOf<String>()
        val known = regionIds.toSet()

        known.filter { it !in mapping && it !in decorativeIds }.forEach {
            problems += "未归属区域：$it（既未映射到肌群，也不在装饰白名单）"
        }
        mapping.keys.filter { it !in known }.forEach {
            problems += "映射指向不存在的区域：$it"
        }
        MuscleGroup.entries.filter { regionsFor(it).isEmpty() }.forEach {
            problems += "肌群没有任何区域，将永远无法高亮：${it.code}"
        }
        return problems
    }
}