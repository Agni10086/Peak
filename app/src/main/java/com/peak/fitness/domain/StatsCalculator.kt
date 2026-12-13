package com.peak.fitness.domain

import java.time.LocalDate

/**
 * 训练统计口径（PRD 6.2 首页统计条 / P6 记录页统计）。
 * 纯函数，便于单测，不依赖数据库。
 */
object StatsCalculator {

    /** 连续训练天数：今天练了从今天算，今天没练从昨天算。 */
    fun streakDays(sessionDates: List<String>, today: String): Int {
        val days = sessionDates.filter { it.isNotBlank() }.toSet()
        if (days.isEmpty()) return 0
        val start = LocalDate.parse(today)
        var cursor = if (days.contains(start.toString())) start else start.minusDays(1)
        var count = 0
        while (days.contains(cursor.toString())) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    /** 指定月份（yyyy-MM）的训练次数。 */
    fun monthCount(sessionDates: List<String>, yearMonth: String): Int =
        sessionDates.count { it.startsWith(yearMonth) }

    /** 同一自然周（周一开始）的训练次数。 */
    fun weekCount(sessionDates: List<String>, today: String): Int {
        val date = LocalDate.parse(today)
        val monday = date.minusDays((date.dayOfWeek.value - 1).toLong())
        val sunday = monday.plusDays(6)
        return sessionDates.count { d ->
            val parsed = runCatching { LocalDate.parse(d) }.getOrNull() ?: return@count false
            !parsed.isBefore(monday) && !parsed.isAfter(sunday)
        }
    }

    /** 平均时长（秒），只统计有完成记录的训练。 */
    fun averageDurationSec(durations: List<Int>): Int {
        val valid = durations.filter { it > 0 }
        if (valid.isEmpty()) return 0
        return valid.sum() / valid.size
    }
}