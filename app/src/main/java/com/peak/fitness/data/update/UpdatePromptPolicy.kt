package com.peak.fitness.data.update

/**
 * 启动弹窗决策（纯逻辑，便于单测）。
 *
 * 原来的规则藏在 Composable 里，无法单独测试；抽出来后可以覆盖
 * 「有新版本 / 同版本已看过 / 无新版本」三类组合。
 */
object UpdatePromptPolicy {

    /** 是否应该在启动时弹窗：必须有新版本，且这个 tag 没被用户"稍后再说"过。 */
    fun shouldPrompt(info: UpdateInfo?, lastSeenTag: String?): Boolean {
        if (info == null) return false
        if (info.tag.isBlank()) return false
        return info.tag != lastSeenTag
    }
}