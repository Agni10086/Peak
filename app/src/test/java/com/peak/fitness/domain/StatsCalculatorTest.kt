package com.peak.fitness.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsCalculatorTest {

    @Test
    fun streakCountsFromTodayWhenTrainedToday() {
        val dates = listOf("2026-12-13", "2026-12-12", "2026-12-11", "2026-12-09")
        assertEquals(3, StatsCalculator.streakDays(dates, "2026-12-13"))
    }

    @Test
    fun streakCountsFromYesterdayWhenNotTrainedToday() {
        val dates = listOf("2026-12-12", "2026-12-11")
        assertEquals(2, StatsCalculator.streakDays(dates, "2026-12-13"))
    }

    @Test
    fun streakIsZeroWithNoHistory() {
        assertEquals(0, StatsCalculator.streakDays(emptyList(), "2026-12-13"))
    }

    @Test
    fun streakBreaksOnGap() {
        val dates = listOf("2026-12-13", "2026-12-10", "2026-12-09")
        assertEquals(1, StatsCalculator.streakDays(dates, "2026-12-13"))
    }

    @Test
    fun monthCountOnlyCountsThatMonth() {
        val dates = listOf("2026-12-13", "2026-12-01", "2026-11-30", "2026-11-02")
        assertEquals(2, StatsCalculator.monthCount(dates, "2026-12"))
        assertEquals(2, StatsCalculator.monthCount(dates, "2026-11"))
    }

    @Test
    fun weekCountUsesMondayToSundayWindow() {
        // 2026-12-13 是周日，所在周为 12-07（周一）~12-13（周日）
        val dates = listOf("2026-12-13", "2026-12-07", "2026-12-06", "2026-12-14")
        assertEquals(2, StatsCalculator.weekCount(dates, "2026-12-13"))
    }

    @Test
    fun averageDurationIgnoresEmptyRecords() {
        assertEquals(0, StatsCalculator.averageDurationSec(emptyList()))
        assertEquals(2700, StatsCalculator.averageDurationSec(listOf(2700, 0, 2700)))
        assertEquals(45, StatsCalculator.averageDurationSec(listOf(30, 60)))
    }
}