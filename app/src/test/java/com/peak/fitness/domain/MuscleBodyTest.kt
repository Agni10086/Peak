package com.peak.fitness.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PRD AC-13/AC-14 的数据前提：19 个编码都能在图上定位。 */
class MuscleBodyTest {

    @Test
    fun everyMuscleGroupHasGeometry() {
        val covered = MuscleBody.coveredGroups()
        assertEquals(19, covered.size)
        MuscleGroup.entries.forEach { g ->
            assertTrue("肌群 ${g.code} 在图上没有对应区域", covered.contains(g))
        }
    }

    @Test
    fun frontViewCoversAllFrontGroupsPlusForearm() {
        val groups = MuscleBody.groupsIn(MuscleView.FRONT)
        val expected = MuscleGroup.entries
            .filter { it.view == MuscleView.FRONT || it.view == MuscleView.BOTH }
            .toSet()
        assertEquals(expected, groups)
    }

    @Test
    fun backViewCoversAllBackGroupsPlusForearm() {
        val groups = MuscleBody.groupsIn(MuscleView.BACK)
        val expected = MuscleGroup.entries
            .filter { it.view == MuscleView.BACK || it.view == MuscleView.BOTH }
            .toSet()
        assertEquals(expected, groups)
    }

    @Test
    fun frontAndBackDoNotOverlapExceptBothViewGroups() {
        val front = MuscleBody.groupsIn(MuscleView.FRONT)
        val back = MuscleBody.groupsIn(MuscleView.BACK)
        val overlap = front intersect back
        assertEquals(setOf(MuscleGroup.FOREARM), overlap)
    }

    @Test
    fun everyRegionIsAValidPolygonInsideCanvas() {
        (MuscleBody.frontRegions + MuscleBody.backRegions).forEach { region ->
            assertTrue("${region.group.code} 多边形点数不足 3", region.points.size >= 3)
            region.points.forEach { (x, y) ->
                assertTrue("${region.group.code} x 越界: $x", x in 0f..1f)
                assertTrue("${region.group.code} y 越界: $y", y in 0f..1f)
            }
        }
    }

    @Test
    fun hitTestFindsChestInTheMiddleOfChestShape() {
        // 胸大肌多边形中心约 (0.50, 0.26)
        val hit = MuscleBody.hitTest(MuscleView.FRONT, 0.50f, 0.26f)
        assertEquals(MuscleGroup.CHEST_MAJOR, hit)
    }

    @Test
    fun hitTestFindsLatissimusOnBackView() {
        // (0.38, 0.36) 只落在背阔肌多边形内，避开竖脊肌与菱形肌
        val hit = MuscleBody.hitTest(MuscleView.BACK, 0.38f, 0.36f)
        assertEquals(MuscleGroup.LATISSIMUS, hit)
    }

    @Test
    fun hitTestReturnsNullOutsideBody() {
        assertEquals(null, MuscleBody.hitTest(MuscleView.FRONT, 0.02f, 0.02f))
    }

    @Test
    fun noGroupAppearsInWrongView() {
        MuscleBody.frontRegions.forEach { region ->
            assertTrue(
                "${region.group.code} 属于背面肌群，却出现在正面图",
                region.group.view == MuscleView.FRONT || region.group.view == MuscleView.BOTH
            )
        }
        MuscleBody.backRegions.forEach { region ->
            assertTrue(
                "${region.group.code} 属于正面肌群，却出现在背面图",
                region.group.view == MuscleView.BACK || region.group.view == MuscleView.BOTH
            )
        }
    }
}