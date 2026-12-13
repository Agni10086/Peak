package com.peak.fitness.data.update

/**
 * 版本号比较（PRD F21/F22）。
 * 支持 "v1.0.1"、"1.0.1"、"1.1" 等写法；非数字段按 0 处理，不会因为脏 tag 崩溃。
 */
object VersionLogic {

    fun normalized(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        val parts = cleaned.split('.', '-', '+')

        // 去掉 "release" 这类纯文字前缀与 "beta" 这类纯文字后缀，只保留版本数字段
        val firstDigit = parts.indexOfFirst { part -> part.any { it.isDigit() } }
        val slice = if (firstDigit >= 0) parts.drop(firstDigit) else parts
        val trimmed = slice.dropLastWhile { part -> part.none { c -> c.isDigit() } }

        return trimmed.map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    }

    fun isNewer(remote: String, local: String): Boolean {
        val r = normalized(remote)
        val l = normalized(local)
        val size = maxOf(r.size, l.size)
        for (i in 0 until size) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}