package com.peak.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 出口验证：工程骨架的固定参数必须与 PRD 5.1 / 开发计划 0.2 一致。
 */
class P0SmokeTest {

    @Test
    fun applicationId_isPeak() {
        assertEquals("com.peak.fitness", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun versionName_is100() {
        assertEquals("1.0.0", BuildConfig.VERSION_NAME)
    }

    @Test
    fun versionCode_is1() {
        assertEquals(1, BuildConfig.VERSION_CODE)
    }

    @Test
    fun buildType_isDebug() {
        assertEquals("debug", BuildConfig.BUILD_TYPE)
        assertTrue(BuildConfig.DEBUG)
    }
}