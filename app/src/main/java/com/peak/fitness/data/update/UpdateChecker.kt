package com.peak.fitness.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val tag: String,
    val downloadUrl: String,
    val notes: String
)

/** 手动检查的三态结果（AC-33）：有新版 / 已是最新 / 检查失败。 */
sealed interface CheckOutcome {
    data class NewVersion(val info: UpdateInfo) : CheckOutcome
    data object UpToDate : CheckOutcome
    data class Failed(val message: String) : CheckOutcome
}

@Serializable
private data class ReleaseAsset(
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val name: String = ""
)

@Serializable
private data class Release(
    @SerialName("tag_name") val tagName: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<ReleaseAsset> = emptyList()
)

/**
 * 检查 GitHub 最新 Release。
 * 启动检查用 [check]：断网、404、仓库没发过版都返回 null（静默，PRD F22）。
 * 手动检查用 [checkDetailed]：把「已是最新」和「检查失败」分开，页面能说清结果（AC-33）。
 *
 * 声明为 open 是为了让设备测试注入假实现（启动路径必须可稳定断言）。
 */
open class UpdateChecker(
    private val repo: String,
    private val baseUrl: String = "https://api.github.com",
    client: OkHttpClient? = null
) {

    private val http: OkHttpClient = client ?: OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /** 启动检查：只要不是「有新版」就返回 null，绝不打扰用户。 */
    open suspend fun check(localVersion: String): UpdateInfo? =
        when (val outcome = checkDetailed(localVersion)) {
            is CheckOutcome.NewVersion -> outcome.info
            else -> null
        }

    open suspend fun checkDetailed(localVersion: String): CheckOutcome = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/repos/$repo/releases/latest")
            .addHeader("Accept", "application/vnd.github+json")
            .get()
            .build()

        try {
            http.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@use CheckOutcome.Failed("仓库还没有发布版本")
                }
                if (!response.isSuccessful) {
                    return@use CheckOutcome.Failed("服务返回 ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val release = runCatching {
                    json.decodeFromString(Release.serializer(), body)
                }.getOrNull() ?: return@use CheckOutcome.Failed("返回内容无法识别")

                if (release.tagName.isBlank()) return@use CheckOutcome.Failed("最新版本没有 tag")
                if (!VersionLogic.isNewer(release.tagName, localVersion)) return@use CheckOutcome.UpToDate

                val apk = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                val url = apk?.downloadUrl?.takeIf { it.isNotBlank() }
                    ?: release.htmlUrl.takeIf { it.isNotBlank() }
                    ?: return@use CheckOutcome.Failed("没有可下载的地址")

                CheckOutcome.NewVersion(
                    UpdateInfo(tag = release.tagName, downloadUrl = url, notes = release.body)
                )
            }
        } catch (e: IOException) {
            CheckOutcome.Failed("网络不可用")
        } catch (e: Exception) {
            CheckOutcome.Failed(e.message ?: "未知错误")
        }
    }

    companion object {
        /** 启动检查：没有新版本、检查失败，都返回 null。 */
        fun default(repo: String = com.peak.fitness.BuildConfig.UPDATE_REPO): UpdateChecker =
            UpdateChecker(repo)
    }
}