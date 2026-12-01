package io.github.gthibo.leavenlock.domain

/** What Home's Recent activity shows: one row per auto-lock run, or a line of its own. */
sealed interface ActivityItem {
    val timestamp: Long

    /** A line outside any run (manual lock/unlock, sign-out, geofence armed, …). */
    data class Single(val entry: LogEntry) : ActivityItem {
        override val timestamp get() = entry.timestamp
    }

    /**
     * One auto-lock run. [steps] are oldest first (read top to bottom); [outcome] is the line that
     * says how it ended, or null while the run is still going (or ended without one).
     */
    data class Run(val id: Long, val steps: List<LogEntry>, val outcome: LogEntry?) : ActivityItem {
        override val timestamp get() = steps.first().timestamp
    }
}

/**
 * Groups [entries] (newest first, as [ActivityLog] keeps them) into [ActivityItem]s, newest first.
 * A run is placed by its first step, so a late step (e.g. the parked spot) doesn't move it.
 */
fun activityItems(entries: List<LogEntry>): List<ActivityItem> {
    val runs = entries.filter { it.runId != null }.groupBy { it.runId!! }
    val items = mutableListOf<ActivityItem>()
    entries.filter { it.runId == null }.forEach { items += ActivityItem.Single(it) }
    runs.forEach { (id, newestFirst) ->
        val steps = newestFirst.asReversed()
        items += ActivityItem.Run(id, steps, steps.lastOrNull { it.outcome })
    }
    return items.sortedByDescending { it.timestamp }
}
