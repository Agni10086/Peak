package com.peak.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 出口验证：工程骨架的固定参数必须与 PRD 5.1 / 开发计划 0.2 一致。
 *
 * 版本号断言不再钉死具体数字：应用会随发版升版本（v1.0.1、v1.0.2…），
 * 硬编码会让「每次发版」直接打破单测，因此改为校验格式与下界。
 */
class P0SmokeTest {

    @Test
    fun applicationId_isPeak() {
        assertEquals("com.peak.fitness", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun versionName_isSemantic() {
        val name = BuildConfig.VERSION_NAME
        assertTrue("versionName 应为 x.y.z 形式，实际为 $name", Regex("""^\d+\.\d+\.\d+$""").matches(name))
    }

    @Test
    fun versionCode_isPositive() {
        assertTrue("versionCode 应 >= 1，实际为 ${BuildConfig.VERSION_CODE}", BuildConfig.VERSION_CODE >= 1)
    }

    @Test
    fun buildType_isDebug() {
        assertEquals("debug", BuildConfig.BUILD_TYPE)
        assertTrue(BuildConfig.DEBUG)
    }
}