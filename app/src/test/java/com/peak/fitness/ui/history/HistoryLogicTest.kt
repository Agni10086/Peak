package com.peak.fitness.ui.history

import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.SessionStatus
import com.peak.fitness.domain.SessionView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryLogicTest {

    private fun session(
        id: Long,
        date: String,
        planned: Int = 16,
        done: Int = 16,
        duration: Int = 2700,
        status: String = if (done == 0) SessionStatus.ABANDONED else SessionStatus.FINISHED
    ) = SessionView(
        id = id,
        date = date,
        startedAt = 0L,
        finishedAt = 1L,
        durationSec = duration,
        plannedSets = planned,
        doneSets = done,
        status = status,
        note = ""
    )

    private fun item(
        id: Long,
        date: String,
        done: Int = 16,
        planned: Int = 16,
        duration: Int = 2700,
        muscles: Set<MuscleGroup> = setOf(MuscleGroup.CHEST_MAJOR)
    ) = HistoryItem(session(id, date, planned, done, duration), "推日", muscles)

    @Test
    fun statusIsSkippedWhenNothingDone() {
        assertEquals(StatusFilter.SKIPPED, HistoryLogic.statusOf(session(1, "2026-12-13", done = 0)))
    }

    @Test
    fun statusIsCompletedWhenAllSetsDone() {
        assertEquals(StatusFilter.COMPLETED, HistoryLogic.statusOf(session(1, "2026-12-13", planned = 16, done = 16)))
    }

    @Test
    fun statusIsPartialWhenSomeSetsDone() {
        assertEquals(StatusFilter.PARTIAL, HistoryLogic.statusOf(session(1, "2026-12-13", planned = 16, done = 5)))
    }

    @Test
    fun thisMonthOnlyKeepsCurrentMonth() {
        val items = listOf(
            item(1, "2026-12-13"),
            item(2, "2026-12-01"),
            item(3, "2026-11-30")
        )
        val result = HistoryLogic.apply(items, HistoryFilter(range = TimeRange.THIS_MONTH), "2026-12-13")
        assertEquals(listOf(1L, 2L), result.map { it.session.id })
    }

    @Test
    fun threeMonthsWindowExcludesOlder() {
        val items = listOf(
            item(1, "2026-12-13"),
            item(2, "2026-10-01"),
            item(3, "2026-08-01")
        )
        val result = HistoryLogic.apply(items, HistoryFilter(range = TimeRange.THREE_MONTHS), "2026-12-13")
        assertEquals(listOf(1L, 2L), result.map { it.session.id })
    }

    @Test
    fun muscleFilterMatchesAnySelectedMuscle() {
        val items = listOf(
            item(1, "2026-12-13", muscles = setOf(MuscleGroup.CHEST_MAJOR)),
            item(2, "2026-12-12", muscles = setOf(MuscleGroup.LATISSIMUS)),
            item(3, "2026-12-11", muscles = setOf(MuscleGroup.QUADRICEPS))
        )
        val result = HistoryLogic.apply(
            items,
            HistoryFilter(muscles = setOf(MuscleGroup.CHEST_MAJOR, MuscleGroup.LATISSIMUS)),
            "2026-12-13"
        )
        assertEquals(listOf(1L, 2L), result.map { it.session.id })
    }

    @Test
    fun statusFilterKeepsOnlyMatching() {
        val items = listOf(
            item(1, "2026-12-13", done = 16, planned = 16),
            item(2, "2026-12-12", done = 5, planned = 16),
            item(3, "2026-12-11", done = 0, planned = 16)
        )
        val partial = HistoryLogic.apply(items, HistoryFilter(status = StatusFilter.PARTIAL), "2026-12-13")
        assertEquals(listOf(2L), partial.map { it.session.id })
    }

    @Test
    fun filtersCombine() {
        val items = listOf(
            item(1, "2026-12-13", done = 16, muscles = setOf(MuscleGroup.CHEST_MAJOR)),
            item(2, "2026-12-12", done = 5, muscles = setOf(MuscleGroup.CHEST_MAJOR)),
            item(3, "2026-11-10", done = 16, muscles = setOf(MuscleGroup.CHEST_MAJOR))
        )
        val result = HistoryLogic.apply(
            items,
            HistoryFilter(
                range = TimeRange.THIS_MONTH,
                muscles = setOf(MuscleGroup.CHEST_MAJOR),
                status = StatusFilter.COMPLETED
            ),
            "2026-12-13"
        )
        assertEquals(listOf(1L), result.map { it.session.id })
    }

    @Test
    fun resultsAreSortedByDateDescending() {
        val items = listOf(item(1, "2026-12-01"), item(2, "2026-12-13"), item(3, "2026-12-07"))
        val result = HistoryLogic.apply(items, HistoryFilter(), "2026-12-13")
        assertEquals(listOf(2L, 3L, 1L), result.map { it.session.id })
    }

    @Test
    fun statsReflectVisibleItems() {
        val items = listOf(
            item(1, "2026-12-13", duration = 2700),
            item(2, "2026-12-12", duration = 1800),
            item(3, "2026-11-01", duration = 3600)
        )
        val stats = HistoryLogic.stats(items, "2026-12-13")
        assertEquals(2, stats.monthCount)
        assertEquals((2700 + 1800 + 3600) / 3, stats.averageDurationSec)
        assertEquals(2, stats.streakDays)
    }

    @Test
    fun activeFlagTracksAnyFilter() {
        assertTrue(!HistoryFilter().active)
        assertTrue(HistoryFilter(status = StatusFilter.PARTIAL).active)
        assertTrue(HistoryFilter(range = TimeRange.THIS_MONTH).active)
        assertTrue(HistoryFilter(muscles = setOf(MuscleGroup.CHEST_MAJOR)).active)
    }
}