package com.peak.fitness

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.peak.fitness.data.update.CheckOutcome
import com.peak.fitness.data.update.UpdateCheckKind
import com.peak.fitness.data.update.UpdateCheckRecord
import com.peak.fitness.data.update.UpdateChecker
import com.peak.fitness.data.update.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 假数据源：让启动检查可稳定断言，不依赖真实网络。 */
private class FakeChecker(private val outcome: CheckOutcome) : UpdateChecker("fake/repo") {
    var calls = 0
        private set

    override suspend fun checkDetailed(localVersion: String): CheckOutcome {
        calls += 1
        return outcome
    }
}

/**
 * 启动路径的真实设备验证（Q4 的有效测试）。
 *
 * 用户抱怨"进软件没弹更新提醒"，但旧的实现不留任何痕迹，谁也说不清检查到底跑没跑。
 * 这个测试启动真实的 MainActivity，断言两件事：
 *   1. 启动确实执行了检查（假数据源被调用）
 *   2. 检查结果被记录下来，「关于」页才有东西可显示
 */
@RunWith(AndroidJUnit4::class)
class UpdateStartupTest {

    @Test
    fun startupRunsCheckAndRecordsResult() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as PeakApp

        val fake = FakeChecker(
            CheckOutcome.NewVersion(UpdateInfo("v9.9.9", "https://example.com/Peak.apk", "release notes"))
        )
        app.container.updateChecker = fake
        // 哨兵记录：证明下面读到的结果确实由本次启动写入，而不是上一次残留
        app.container.settingsStore.setLastUpdateCheck(
            UpdateCheckRecord(UpdateCheckKind.FAILED, "", "sentinel", 0L)
        )

        ActivityScenario.launch(MainActivity::class.java).use {
            val deadline = System.currentTimeMillis() + 15_000
            var record = app.container.settingsStore.lastUpdateCheck()
            while (System.currentTimeMillis() < deadline && record?.tag != "v9.9.9") {
                Thread.sleep(200)
                record = app.container.settingsStore.lastUpdateCheck()
            }
            assertTrue("启动应调用更新检查", fake.calls >= 1)
            assertEquals(UpdateCheckKind.NEW_VERSION, record?.kind)
            assertEquals("v9.9.9", record?.tag)
            assertTrue("记录时间应被刷新", (record?.checkedAtMillis ?: 0L) > 0L)
        }
    }
}