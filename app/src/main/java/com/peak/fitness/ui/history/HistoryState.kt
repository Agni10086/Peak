package com.peak.fitness.ui.history

import com.peak.fitness.domain.MuscleGroup
import com.peak.fitness.domain.SessionView
import com.peak.fitness.domain.StatsCalculator
import java.time.LocalDate

/** 一条历史记录：训练结果 + 当天计划的标题与目标肌群。 */
data class HistoryItem(
    val session: SessionView,
    val title: String,
    val muscles: Set<MuscleGroup>
)

enum class TimeRange(val label: String) {
    THIS_MONTH("本月"),
    THREE_MONTHS("近三月"),
    ALL("全部")
}

enum class StatusFilter(val label: String) {
    ALL("全部"),
    COMPLETED("完成"),
    PARTIAL("部分"),
    SKIPPED("跳过")
}

data class HistoryFilter(
    val range: TimeRange = TimeRange.ALL,
    val muscles: Set<MuscleGroup> = emptySet(),
    val status: StatusFilter = StatusFilter.ALL
) {
    val active: Boolean
        get() = range != TimeRange.ALL || muscles.isNotEmpty() || status != StatusFilter.ALL
}

data class HistoryStats(
    val monthCount: Int,
    val averageDurationSec: Int,
    val streakDays: Int
)

/** 记录页的筛选与统计口径（PRD 6 / F15 / F16），纯函数。 */
object HistoryLogic {

    fun statusOf(session: SessionView): StatusFilter = when {
        session.doneSets <= 0 -> StatusFilter.SKIPPED
        session.plannedSets > 0 && session.doneSets >= session.plannedSets -> StatusFilter.COMPLETED
        else -> StatusFilter.PARTIAL
    }

    fun apply(
        items: List<HistoryItem>,
        filter: HistoryFilter,
        today: String
    ): List<HistoryItem> {
        val boundary = runCatching { LocalDate.parse(today).minusMonths(3).toString() }.getOrNull()
        val month = today.take(7)

        return items.filter { item ->
            val date = item.session.date
            val inRange = when (filter.range) {
                TimeRange.ALL -> true
                TimeRange.THIS_MONTH -> date.startsWith(month)
                TimeRange.THREE_MONTHS -> boundary == null || date >= boundary
            }
            val muscleMatch = filter.muscles.isEmpty() ||
                item.muscles.any { it in filter.muscles }
            val statusMatch = filter.status == StatusFilter.ALL ||
                statusOf(item.session) == filter.status
            inRange && muscleMatch && statusMatch
        }.sortedByDescending { it.session.date }
    }

    fun stats(items: List<HistoryItem>, today: String): HistoryStats {
        val dates = items.map { it.session.date }
        return HistoryStats(
            monthCount = StatsCalculator.monthCount(dates, today.take(7)),
            averageDurationSec = StatsCalculator.averageDurationSec(items.map { it.session.durationSec }),
            streakDays = StatsCalculator.streakDays(dates, today)
        )
    }
}