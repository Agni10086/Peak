package com.peak.fitness.data

import android.content.Context
import com.peak.fitness.data.update.UpdateCheckRecord

/**
 * 本地轻量设置。API Key 只存在手机本地私有目录，不进代码、不进仓库、不进备份。
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("peak_settings", Context.MODE_PRIVATE)

    fun apiKey(): String? = prefs.getString(KEY_API_KEY, null)?.takeIf { it.isNotBlank() }

    fun hasApiKey(): Boolean = apiKey() != null

    fun setApiKey(value: String?) {
        prefs.edit().apply {
            if (value.isNullOrBlank()) remove(KEY_API_KEY) else putString(KEY_API_KEY, value.trim())
        }.apply()
    }

    /** 最近一次（启动或手动）更新检查的结果，用于「关于」页自证。 */
    fun lastUpdateCheck(): UpdateCheckRecord? =
        UpdateCheckRecord.parse(prefs.getString(KEY_LAST_UPDATE_CHECK, null))

    fun setLastUpdateCheck(record: UpdateCheckRecord) {
        prefs.edit().putString(KEY_LAST_UPDATE_CHECK, record.toStorage()).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_API_KEY = "deepseek_api_key"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check"
    }
}