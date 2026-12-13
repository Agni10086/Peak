package com.peak.fitness.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PRD 附录 A：19 项固定肌群编码表的结构约束。 */
class MuscleGroupTest {

    @Test
    fun hasExactly19Groups() {
        assertEquals(19, MuscleGroup.entries.size)
        assertEquals(19, MuscleGroup.allCodes().size)
    }

    @Test
    fun codesAreUnique() {
        val codes = MuscleGroup.allCodes()
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun everyGroupHasChineseName() {
        MuscleGroup.entries.forEach { g ->
            assertTrue("编码 ${g.code} 缺中文名", g.cnName.isNotBlank())
        }
    }

    @Test
    fun everyCodeRoundTrips() {
        MuscleGroup.allCodes().forEach { code ->
            assertNotNull("编码 $code 无法解析", MuscleGroup.fromCode(code))
            assertTrue(MuscleGroup.isValid(code))
        }
    }

    @Test
    fun unknownCodeIsRejected() {
        assertNull(MuscleGroup.fromCode("chest_lower"))
        assertNull(MuscleGroup.fromCode(""))
        assertTrue(!MuscleGroup.isValid("胸大肌X"))
    }

    @Test
    fun resolvesChineseNameAndCode() {
        assertEquals(MuscleGroup.CHEST_MAJOR, MuscleGroup.resolve("胸大肌"))
        assertEquals(MuscleGroup.LATISSIMUS, MuscleGroup.resolve("latissimus"))
        assertNull(MuscleGroup.resolve("不存在的肌肉"))
    }

    @Test
    fun viewsCoverBothSides() {
        val front = MuscleGroup.entries.filter { it.view == MuscleView.FRONT || it.view == MuscleView.BOTH }
        val back = MuscleGroup.entries.filter { it.view == MuscleView.BACK || it.view == MuscleView.BOTH }
        assertTrue("正面肌群至少 8 个", front.size >= 8)
        assertTrue("背面肌群至少 8 个", back.size >= 8)
    }
}