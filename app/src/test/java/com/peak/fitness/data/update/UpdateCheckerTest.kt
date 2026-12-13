package com.peak.fitness.data.update

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 手动检查的三态（AC-33）与启动静默互不影响；静默行为另见 VersionLogicTest.kt 中的 UpdateCheckerTest。 */
class UpdateCheckerDetailedTest {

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

    private fun checker() = UpdateChecker(
        repo = "peak-user/Peak",
        baseUrl = server.url("/").toString(),
        client = OkHttpClient()
    )

    private fun releaseJson(tag: String, apkUrl: String? = "https://example.com/peak.apk"): String {
        val assets = if (apkUrl == null) "[]" else
            """[{"name":"peak-$tag.apk","browser_download_url":"$apkUrl"}]"""
        return """{"tag_name":"$tag","body":"修复若干问题","html_url":"https://github.com/peak-user/Peak/releases/tag/$tag","assets":$assets}"""
    }

    @Test
    fun newerReleaseReturnsDownloadUrl() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseJson("v1.1.0")))
        val info = checker().check("1.0.0")
        assertTrue(info != null)
        assertEquals("v1.1.0", info!!.tag)
        assertEquals("https://example.com/peak.apk", info.downloadUrl)
        assertEquals("修复若干问题", info.notes)
    }

    @Test
    fun sameVersionIsNotAnUpdate() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseJson("v1.0.0")))
        assertNull(checker().check("1.0.0"))
    }

    @Test
    fun sameVersionReportsUpToDateForManualCheck() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseJson("v1.0.0")))
        assertEquals(CheckOutcome.UpToDate, checker().checkDetailed("1.0.0"))
    }

    @Test
    fun noReleaseReturnsSilentNullForStartup() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        assertNull(checker().check("1.0.0"))
    }

    @Test
    fun noReleaseReportsFailureForManualCheck() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        val outcome = checker().checkDetailed("1.0.0")
        assertTrue(outcome is CheckOutcome.Failed)
        assertEquals("仓库还没有发布版本", (outcome as CheckOutcome.Failed).message)
    }

    @Test
    fun serverErrorReportsFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))
        assertTrue(checker().checkDetailed("1.0.0") is CheckOutcome.Failed)
    }

    @Test
    fun fallsBackToReleasePageWhenNoApkAsset() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseJson("v2.0.0", apkUrl = null)))
        val info = checker().check("1.0.0")
        assertEquals("https://github.com/peak-user/Peak/releases/tag/v2.0.0", info?.downloadUrl)
    }

    @Test
    fun brokenJsonDoesNotCrash() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("not json"))
        assertNull(checker().check("1.0.0"))
        assertTrue(checker().checkDetailed("1.0.0") is CheckOutcome.Failed)
    }

    @Test
    fun networkFailureIsSilentAtStartup() = runBlocking {
        server.shutdown()
        assertNull(checker().check("1.0.0"))
        val outcome = checker().checkDetailed("1.0.0")
        assertTrue(outcome is CheckOutcome.Failed)
        assertEquals("网络不可用", (outcome as CheckOutcome.Failed).message)
    }
}