package com.peak.fitness.data.update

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

class VersionLogicTest {

    @Test
    fun newerPatchIsDetected() {
        assertTrue(VersionLogic.isNewer("1.0.1", "1.0.0"))
        assertTrue(VersionLogic.isNewer("v1.1.0", "1.0.9"))
        assertTrue(VersionLogic.isNewer("2.0.0", "1.9.9"))
    }

    @Test
    fun sameVersionIsNotNewer() {
        assertFalse(VersionLogic.isNewer("1.0.0", "1.0.0"))
        assertFalse(VersionLogic.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionLogic.isNewer("1.0", "1.0.0"))
    }

    @Test
    fun olderVersionIsNotNewer() {
        assertFalse(VersionLogic.isNewer("1.0.0", "1.0.1"))
        assertFalse(VersionLogic.isNewer("0.9", "1.0.0"))
    }

    @Test
    fun weirdTagsDoNotCrash() {
        assertEquals(listOf(1, 0, 1), VersionLogic.normalized("v1.0.1-beta"))
        assertEquals(listOf(1, 0, 0), VersionLogic.normalized("release-1.0.0"))
        assertFalse(VersionLogic.isNewer("", "1.0.0"))
    }
}

/** PRD F21/F22：有新版本要认出来，没有新版本、404、脏数据都必须静默返回 null。 */
class UpdateCheckerTest {

    private lateinit var server: MockWebServer
    private lateinit var checker: UpdateChecker

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        checker = UpdateChecker(repo = "test/Peak", baseUrl = server.url("").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun releaseBody(tag: String, assetName: String = "Peak-$tag.apk"): String =
        """{"tag_name":"$tag","body":"修复了一些问题","html_url":"https://example.com/release",
           "assets":[{"name":"$assetName","browser_download_url":"https://example.com/$assetName"}]}"""

    @Test
    fun newerReleaseReturnsApkUrl() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseBody("v1.0.1")))

        val info = checker.check("1.0.0")

        assertEquals("v1.0.1", info?.tag)
        assertEquals("https://example.com/Peak-v1.0.1.apk", info?.downloadUrl)
        assertEquals("修复了一些问题", info?.notes)
    }

    @Test
    fun sameVersionReturnsNull() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseBody("v1.0.0")))
        assertNull(checker.check("1.0.0"))
    }

    @Test
    fun olderReleaseReturnsNull() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseBody("v0.9.0")))
        assertNull(checker.check("1.0.0"))
    }

    @Test
    fun missingReleaseReturnsNull() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        assertNull(checker.check("1.0.0"))
    }

    @Test
    fun malformedJsonReturnsNull() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("not json at all"))
        assertNull(checker.check("1.0.0"))
    }

    @Test
    fun fallsBackToReleasePageWhenNoApkAsset() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(releaseBody("v1.0.2", assetName = "notes.txt"))
        )
        val info = checker.check("1.0.0")
        assertEquals("https://example.com/release", info?.downloadUrl)
    }

    @Test
    fun requestHitsLatestReleaseEndpoint() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseBody("v1.0.1")))
        checker.check("1.0.0")
        assertEquals("/repos/test/Peak/releases/latest", server.takeRequest().path)
    }
}