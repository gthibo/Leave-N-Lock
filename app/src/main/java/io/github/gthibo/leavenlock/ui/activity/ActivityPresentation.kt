package io.github.gthibo.leavenlock.ui.activity

import io.github.gthibo.leavenlock.domain.ActivityItem
import io.github.gthibo.leavenlock.domain.LogLevel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What a compact activity row says. */
data class RowText(
    val headline: String,
    val detail: String?,
    val level: LogLevel,         // dot colour
    val pendingArrival: Boolean, // quiet row: hollow dot, no chevron
    val manual: Boolean,         // APP tag, no steps
    val hasSteps: Boolean,       // chevron + expandable
)

fun rowText(item: ActivityItem): RowText = when (item) {
    is ActivityItem.Run -> {
        val outcome = item.outcome
        if (outcome != null) {
            RowText(outcome.headline ?: outcome.message, outcome.detail, outcome.level, false, false, true)
        } else {
            RowText(item.steps.lastOrNull()?.message.orEmpty(), null, LogLevel.INFO, false, false, true)
        }
    }
    is ActivityItem.Single -> {
        val e = item.entry
        RowText(e.headline ?: e.message, e.detail, e.level, e.prelude, e.manual, false)
    }
}

sealed interface ActivityWhen {
    data object Today : ActivityWhen
    data object Yesterday : ActivityWhen
    data class Earlier(val date: LocalDate) : ActivityWhen
}

fun activityWhen(epochMs: Long, nowEpochMs: Long, zone: ZoneId): ActivityWhen {
    val day = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
    return when (day) {
        today -> ActivityWhen.Today
        today.minusDays(1) -> ActivityWhen.Yesterday
        else -> ActivityWhen.Earlier(day)
    }
}

data class DayGroup(
    val day: ActivityWhen,
    val items: List<ActivityItem>,       // newest first
    val counts: List<Pair<String, Int>>, // headline -> runs, most common first, at most 3
)

fun dayGroups(items: List<ActivityItem>, nowEpochMs: Long, zone: ZoneId): List<DayGroup> {
    fun dayOf(item: ActivityItem) = Instant.ofEpochMilli(item.timestamp).atZone(zone).toLocalDate()
    return items.sortedByDescending { it.timestamp }
        .groupBy { dayOf(it) }
        .entries.sortedByDescending { it.key }
        .map { (_, dayItems) ->
            val counts = dayItems.filterIsInstance<ActivityItem.Run>()
                .mapNotNull { run -> run.outcome?.let { it.headline ?: it.message } }
                .groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value } // stable: ties keep first-seen order
                .take(3).map { it.key to it.value }
            DayGroup(activityWhen(dayItems.first().timestamp, nowEpochMs, zone), dayItems, counts)
        }
}
