package com.peak.fitness

import com.peak.fitness.data.update.CheckOutcome
import com.peak.fitness.data.update.UpdateCheckKind
import com.peak.fitness.data.update.UpdateCheckRecord
import com.peak.fitness.data.update.UpdateChecker
import com.peak.fitness.data.update.UpdateInfo
import com.peak.fitness.data.update.UpdatePromptPolicy
import com.peak.fitness.data.update.VersionLogic
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 版本号比较（PRD F21/F22）。 */
class VersionLogicTest {

    @Test
    fun multiDigitSegmentsCompareNumerically() {
        assertTrue("1.0.10 应大于 1.0.9", VersionLogic.isNewer("v1.0.10", "1.0.9"))
        assertFalse("1.0.9 不应大于 1.0.10", VersionLogic.isNewer("1.0.9", "v1.0.10"))
        assertTrue(VersionLogic.isNewer("1.1", "1.0.9"))
        assertFalse(VersionLogic.isNewer("1.0.0", "1.0.0"))
    }

    @Test
    fun normalizesPrefixSuffixAndDirtyTags() {
        assertEquals(listOf(1, 2, 3), VersionLogic.normalized("v1.2.3"))
        assertEquals(listOf(1, 2, 3), VersionLogic.normalized("V1.2.3-beta"))
        assertEquals(listOf(1, 2), VersionLogic.normalized("release-1.2"))
        assertEquals(emptyList<Int>(), VersionLogic.normalized(""))
        // 脏 tag 不能崩，也不能被当成新版本
        assertFalse(VersionLogic.isNewer("latest", "1.0.0"))
    }
}

/** 启动弹窗决策：新版本且没被"稍后再说"过才弹。 */
class UpdatePromptPolicyTest {

    private val info = UpdateInfo("v2.0.0", "https://example.com/a.apk", "")

    @Test
    fun promptsWhenNewerAndNeverSeen() {
        assertTrue(UpdatePromptPolicy.shouldPrompt(info, null))
        assertTrue(UpdatePromptPolicy.shouldPrompt(info, "v1.9.0"))
    }

    @Test
    fun doesNotPromptWhenAlreadySeen() {
        assertFalse(UpdatePromptPolicy.shouldPrompt(info, "v2.0.0"))
    }

    @Test
    fun doesNotPromptWithoutInfoOrTag() {
        assertFalse(UpdatePromptPolicy.shouldPrompt(null, null))
        assertFalse(UpdatePromptPolicy.shouldPrompt(UpdateInfo("", "u", ""), null))
    }
}

/** 检查结果记录：要能落盘再读回来，失败原因里带分隔符也不能串行。 */
class UpdateCheckRecordTest {

    @Test
    fun roundTripsThroughStorage() {
        val record = UpdateCheckRecord(UpdateCheckKind.NEW_VERSION, "v2.0.0", "", 1_700_000_000_000)
        assertEquals(record, UpdateCheckRecord.parse(record.toStorage()))
    }

    @Test
    fun keepsPipesAndUnknownTextInDetail() {
        val record = UpdateCheckRecord(UpdateCheckKind.FAILED, "", "服务返回 403|限流", 42)
        val parsed = UpdateCheckRecord.parse(record.toStorage())
        assertEquals("服务返回 403|限流", parsed?.detail)
    }

    @Test
    fun rejectsGarbage() {
        assertNull(UpdateCheckRecord.parse(null))
        assertNull(UpdateCheckRecord.parse(""))
        assertNull(UpdateCheckRecord.parse("NOT_A_KIND|v1| |1"))
        assertNull(UpdateCheckRecord.parse("NEW_VERSION|v1| |不是数字"))
        assertNull(UpdateCheckRecord.parse("NEW_VERSION|v1"))
        assertEquals(
            UpdateCheckKind.UP_TO_DATE,
            UpdateCheckRecord.from(CheckOutcome.UpToDate, 1).kind
        )
    }
}

/** 真实 HTTP 语义：有新版 / 已最新 / 仓库没发版 / 网络不可用。 */
class UpdateCheckerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun checker(baseUrl: String = server.url("/").toString().trimEnd('/')) =
        UpdateChecker("owner/Peak", baseUrl = baseUrl)

    @Test
    fun returnsNewVersionWithApkDownloadUrl() = runBlocking {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json").setBody(
                """{"tag_name":"v2.0.0","body":"notes","html_url":"https://github.com/o/P/releases/tag/v2.0.0",
                   "assets":[{"name":"Peak-v2.0.0-release.apk","browser_download_url":"https://example.com/Peak.apk"}]}"""
            )
        )
        val outcome = checker().checkDetailed("1.0.0")
        assertTrue(outcome is CheckOutcome.NewVersion)
        val info = (outcome as CheckOutcome.NewVersion).info
        assertEquals("v2.0.0", info.tag)
        assertEquals("https://example.com/Peak.apk", info.downloadUrl)
        assertTrue(server.takeRequest().path!!.endsWith("/repos/owner/Peak/releases/latest"))
    }

    @Test
    fun sameVersionIsUpToDate() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"tag_name":"v1.0.0"}"""))
        assertEquals(CheckOutcome.UpToDate, checker().checkDetailed("1.0.0"))
    }

    @Test
    fun missingReleaseIsReportedAsFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        val outcome = checker().checkDetailed("1.0.0")
        assertTrue(outcome is CheckOutcome.Failed)
        assertTrue((outcome as CheckOutcome.Failed).message.contains("还没有发布版本"))
    }

    @Test
    fun unreachableHostIsReportedAsNetworkFailure() = runBlocking {
        val outcome = checker(baseUrl = "http://127.0.0.1:1").checkDetailed("1.0.0")
        assertEquals(CheckOutcome.Failed("网络不可用"), outcome)
    }

    @Test
    fun startupCheckStaysSilentUnlessNewer() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"tag_name":"v1.0.0"}"""))
        assertNull(checker().check("1.0.0"))

        server.enqueue(MockResponse().setBody("""{"tag_name":"v2.0.0","html_url":"https://example.com/release"}"""))
        assertEquals("v2.0.0", checker().check("1.0.0")?.tag)
    }
}