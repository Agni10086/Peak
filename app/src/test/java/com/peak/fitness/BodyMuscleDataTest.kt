package com.peak.fitness

import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.body.BodyHeat
import com.peak.fitness.domain.body.BodyMuscleSet
import com.peak.fitness.domain.body.BodyRegionMapping
import com.peak.fitness.domain.body.BodyView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 肌肉图几何与映射的校验（Q7 的有效测试）。
 *
 * 直接读 assets 里的真实文件，不依赖 Android 运行时：数据一旦被替换或映射写错，
 * 这里会立刻炸，而不是等用户看到"某个肌群永远不高亮"。
 */
class BodyMuscleDataTest {

    private val json: String by lazy {
        File("src/main/assets/body_muscles.json").readText()
    }

    private val set: BodyMuscleSet by lazy { BodyMuscleSet.parse(json) }

    @Test
    fun parsesAllRegionsFromRealAsset() {
        assertEquals(89, set.regions.size)
        assertEquals(40, set.regionsOf(BodyView.FRONT).size)
        assertEquals(49, set.regionsOf(BodyView.BACK).size)
        assertEquals("区域 id 必须唯一", 89, set.regions.map { it.id }.toSet().size)
    }

    @Test
    fun everyPathLooksLikeSvgPath() {
        set.regions.forEach { region ->
            assertTrue("${region.id} 的 path 为空", region.pathData.isNotBlank())
            val head = region.pathData.trim().first()
            assertTrue("${region.id} 的 path 不是 M/m 开头：$head", head == 'M' || head == 'm')
            assertTrue("${region.id} 的 path 太短，可能被截断", region.pathData.length > 100)
        }
    }

    @Test
    fun mappingCoversAllRegionsAndAllMuscleGroups() {
        val problems = BodyRegionMapping.validate(set.regions.map { it.id })
        assertTrue("映射校验不通过：\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun everyMuscleGroupHasAtLeastOneVisibleRegion() {
        MuscleGroup.entries.forEach { group ->
            val regions = BodyRegionMapping.regionsFor(group)
            assertTrue("肌群 ${group.code} 没有任何区域，将永远无法高亮", regions.isNotEmpty())
            regions.forEach { id ->
                assertTrue("肌群 ${group.code} 指向了数据里不存在的区域 $id",
                    set.regions.any { it.id == id })
            }
        }
    }

    @Test
    fun decorativeRegionsNeverBelongToAGroup() {
        BodyRegionMapping.decorativeIds.forEach { id ->
            assertTrue("装饰区域 $id 不在数据里", set.regions.any { it.id == id })
            assertTrue("装饰区域 $id 不应该映射到肌群", BodyRegionMapping.groupsFor(id).isEmpty())
        }
    }

    @Test
    fun chestAndTrapsMapToExpectedGroups() {
        assertEquals(
            setOf("chest-upper-left", "chest-upper-right", "chest-lower-left", "chest-lower-right"),
            BodyRegionMapping.regionsFor(MuscleGroup.CHEST_MAJOR)
        )
        // 斜方肌中束同时是菱形肌的可见区域：一个区域可以归属多个肌群
        assertEquals(
            setOf(MuscleGroup.TRAPEZIUS, MuscleGroup.RHOMBOID),
            BodyRegionMapping.groupsFor("traps-mid-left")
        )
    }

    @Test
    fun intensityPaletteIsUsable() {
        assertEquals(11, set.intensityColors.size)
        set.intensityColors.forEach { hex ->
            assertTrue("色值格式不对：$hex", Regex("^#[0-9a-fA-F]{6}$").matches(hex))
        }
    }

    @Test
    fun malformedJsonFallsBackToEmptyInsteadOfCrashing() {
        val broken = BodyMuscleSet.parse("{ this is not json ")
        assertTrue(broken.regions.isEmpty())
    }
}

/** 训练量 → 热力等级 → 色阶下标。 */
class BodyHeatTest {

    @Test
    fun zeroSetsMeansNoHeat() {
        assertEquals(0, BodyHeat.levelOf(0))
        assertEquals(0, BodyHeat.levelOf(-3))
    }

    @Test
    fun setsMapProportionallyAndClamp() {
        assertEquals(5, BodyHeat.levelOf(6, fullAtSets = 12))
        assertEquals(10, BodyHeat.levelOf(12, fullAtSets = 12))
        assertEquals("超过上限应钳到 10", 10, BodyHeat.levelOf(40, fullAtSets = 12))
        assertEquals("有训练量就不该是 0 档", 1, BodyHeat.levelOf(1, fullAtSets = 30))
    }

    @Test
    fun colorIndexHandlesEdges() {
        assertEquals(0, BodyHeat.colorIndex(0, 11))
        assertEquals(10, BodyHeat.colorIndex(10, 11))
        assertEquals(0, BodyHeat.colorIndex(-5, 11))
        assertEquals(10, BodyHeat.colorIndex(99, 11))
        assertEquals("没有色阶时不应越界", 0, BodyHeat.colorIndex(5, 0))
        assertEquals(0, BodyHeat.colorIndex(5, 1))
    }

    @Test
    fun heatOnlyAppliesWhenPositive() {
        // 渲染层约定：level > 0 才用热力色，0 表示"今天没练"
        assertFalse(BodyHeat.levelOf(0) > 0)
        assertTrue(BodyHeat.levelOf(3) > 0)
    }
}