package com.peak.fitness.domain

/**
 * 人体肌肉图的几何定义（归一化坐标 0..1，左上为原点）。
 *
 * 每个肌群用一组多边形近似表示，正/背两个视图各自定义。
 * 这张表是"高亮"和"点击命中"的唯一依据：19 个编码必须全部被覆盖，
 * 否则 AI 生成的肌群会出现"图上找不到位置"的情况（PRD AC-13/AC-14）。
 */
data class MuscleRegion(
    val group: MuscleGroup,
    val view: MuscleView,
    val points: List<Pair<Float, Float>>
)

object MuscleBody {

    private fun r(group: MuscleGroup, view: MuscleView, vararg xy: Float): MuscleRegion {
        require(xy.size % 2 == 0) { "坐标必须成对" }
        val pts = ArrayList<Pair<Float, Float>>(xy.size / 2)
        var i = 0
        while (i < xy.size) {
            pts.add(xy[i] to xy[i + 1])
            i += 2
        }
        return MuscleRegion(group, view, pts)
    }

    /** 正面肌群（8 个正面专属 + 前臂）。 */
    val frontRegions: List<MuscleRegion> = listOf(
        r(MuscleGroup.CHEST_MAJOR, MuscleView.FRONT, 0.34f, 0.20f, 0.66f, 0.20f, 0.63f, 0.31f, 0.50f, 0.34f, 0.37f, 0.31f),
        r(MuscleGroup.DELTOID_FRONT, MuscleView.FRONT, 0.25f, 0.18f, 0.34f, 0.19f, 0.35f, 0.26f, 0.26f, 0.25f),
        r(MuscleGroup.DELTOID_FRONT, MuscleView.FRONT, 0.75f, 0.18f, 0.66f, 0.19f, 0.65f, 0.26f, 0.74f, 0.25f),
        r(MuscleGroup.DELTOID_SIDE, MuscleView.FRONT, 0.20f, 0.20f, 0.25f, 0.19f, 0.26f, 0.27f, 0.21f, 0.27f),
        r(MuscleGroup.DELTOID_SIDE, MuscleView.FRONT, 0.80f, 0.20f, 0.75f, 0.19f, 0.74f, 0.27f, 0.79f, 0.27f),
        r(MuscleGroup.BICEPS, MuscleView.FRONT, 0.21f, 0.28f, 0.28f, 0.29f, 0.27f, 0.38f, 0.22f, 0.37f),
        r(MuscleGroup.BICEPS, MuscleView.FRONT, 0.79f, 0.28f, 0.72f, 0.29f, 0.73f, 0.38f, 0.78f, 0.37f),
        r(MuscleGroup.FOREARM, MuscleView.FRONT, 0.19f, 0.39f, 0.26f, 0.40f, 0.24f, 0.52f, 0.18f, 0.51f),
        r(MuscleGroup.FOREARM, MuscleView.FRONT, 0.81f, 0.39f, 0.74f, 0.40f, 0.76f, 0.52f, 0.82f, 0.51f),
        r(MuscleGroup.ABS, MuscleView.FRONT, 0.43f, 0.35f, 0.57f, 0.35f, 0.56f, 0.48f, 0.44f, 0.48f),
        r(MuscleGroup.OBLIQUES, MuscleView.FRONT, 0.35f, 0.36f, 0.42f, 0.36f, 0.42f, 0.48f, 0.34f, 0.46f),
        r(MuscleGroup.OBLIQUES, MuscleView.FRONT, 0.65f, 0.36f, 0.58f, 0.36f, 0.58f, 0.48f, 0.66f, 0.46f),
        r(MuscleGroup.QUADRICEPS, MuscleView.FRONT, 0.37f, 0.52f, 0.47f, 0.52f, 0.46f, 0.70f, 0.38f, 0.70f),
        r(MuscleGroup.QUADRICEPS, MuscleView.FRONT, 0.63f, 0.52f, 0.53f, 0.52f, 0.54f, 0.70f, 0.62f, 0.70f),
        r(MuscleGroup.ADDUCTORS, MuscleView.FRONT, 0.47f, 0.52f, 0.53f, 0.52f, 0.53f, 0.62f, 0.47f, 0.62f)
    )

    /** 背面肌群（10 个背面专属 + 前臂）。 */
    val backRegions: List<MuscleRegion> = listOf(
        r(MuscleGroup.TRAPEZIUS, MuscleView.BACK, 0.40f, 0.17f, 0.60f, 0.17f, 0.575f, 0.27f, 0.425f, 0.27f),
        r(MuscleGroup.DELTOID_REAR, MuscleView.BACK, 0.25f, 0.18f, 0.34f, 0.19f, 0.35f, 0.26f, 0.26f, 0.25f),
        r(MuscleGroup.DELTOID_REAR, MuscleView.BACK, 0.75f, 0.18f, 0.66f, 0.19f, 0.65f, 0.26f, 0.74f, 0.25f),
        r(MuscleGroup.RHOMBOID, MuscleView.BACK, 0.44f, 0.27f, 0.56f, 0.27f, 0.55f, 0.33f, 0.45f, 0.33f),
        r(MuscleGroup.LATISSIMUS, MuscleView.BACK, 0.34f, 0.28f, 0.66f, 0.28f, 0.62f, 0.41f, 0.50f, 0.44f, 0.38f, 0.41f),
        r(MuscleGroup.ERECTOR_SPINAE, MuscleView.BACK, 0.46f, 0.27f, 0.54f, 0.27f, 0.54f, 0.47f, 0.46f, 0.47f),
        r(MuscleGroup.TRICEPS, MuscleView.BACK, 0.21f, 0.28f, 0.28f, 0.29f, 0.27f, 0.39f, 0.22f, 0.38f),
        r(MuscleGroup.TRICEPS, MuscleView.BACK, 0.79f, 0.28f, 0.72f, 0.29f, 0.73f, 0.39f, 0.78f, 0.38f),
        r(MuscleGroup.FOREARM, MuscleView.BACK, 0.19f, 0.39f, 0.26f, 0.40f, 0.24f, 0.52f, 0.18f, 0.51f),
        r(MuscleGroup.FOREARM, MuscleView.BACK, 0.81f, 0.39f, 0.74f, 0.40f, 0.76f, 0.52f, 0.82f, 0.51f),
        r(MuscleGroup.GLUTEUS, MuscleView.BACK, 0.36f, 0.47f, 0.64f, 0.47f, 0.62f, 0.57f, 0.50f, 0.59f, 0.38f, 0.57f),
        r(MuscleGroup.HAMSTRINGS, MuscleView.BACK, 0.37f, 0.58f, 0.47f, 0.58f, 0.46f, 0.73f, 0.38f, 0.73f),
        r(MuscleGroup.HAMSTRINGS, MuscleView.BACK, 0.63f, 0.58f, 0.53f, 0.58f, 0.54f, 0.73f, 0.62f, 0.73f),
        r(MuscleGroup.CALF, MuscleView.BACK, 0.38f, 0.74f, 0.46f, 0.74f, 0.45f, 0.86f, 0.39f, 0.86f),
        r(MuscleGroup.CALF, MuscleView.BACK, 0.62f, 0.74f, 0.54f, 0.74f, 0.55f, 0.86f, 0.61f, 0.86f),
        r(MuscleGroup.SOLEUS, MuscleView.BACK, 0.39f, 0.86f, 0.45f, 0.86f, 0.44f, 0.92f, 0.40f, 0.92f),
        r(MuscleGroup.SOLEUS, MuscleView.BACK, 0.61f, 0.86f, 0.55f, 0.86f, 0.56f, 0.92f, 0.60f, 0.92f)
    )

    fun regionsFor(view: MuscleView): List<MuscleRegion> = when (view) {
        MuscleView.FRONT -> frontRegions
        MuscleView.BACK -> backRegions
        MuscleView.BOTH -> frontRegions + backRegions
    }

    fun groupsIn(view: MuscleView): Set<MuscleGroup> = regionsFor(view).map { it.group }.toSet()

    /** 图上能定位到的全部肌群，必须等于 19 项。 */
    fun coveredGroups(): Set<MuscleGroup> = (frontRegions + backRegions).map { it.group }.toSet()

    fun isCovered(group: MuscleGroup): Boolean = coveredGroups().contains(group)

    /** 点是否落在该肌群多边形内（归一化坐标，射线法）。用于点击命中。 */
    fun contains(region: MuscleRegion, nx: Float, ny: Float): Boolean {
        val pts = region.points
        if (pts.size < 3) return false
        var inside = false
        var j = pts.size - 1
        for (i in pts.indices) {
            val (xi, yi) = pts[i]
            val (xj, yj) = pts[j]
            if ((yi > ny) != (yj > ny) && nx < (xj - xi) * (ny - yi) / (yj - yi) + xi) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    /** 命中测试：返回该点所在的最上层肌群（后定义的多边形优先）。 */
    fun hitTest(view: MuscleView, nx: Float, ny: Float): MuscleGroup? =
        regionsFor(view).lastOrNull { contains(it, nx, ny) }?.group
}