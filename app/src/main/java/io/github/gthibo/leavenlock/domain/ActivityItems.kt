package io.github.gthibo.leavenlock.domain

/** What Home's Recent activity shows: one row per auto-lock run, or a line of its own. */
sealed interface ActivityItem {
    val timestamp: Long

    /** A line outside any run (manual lock/unlock, sign-out, …). */
    data class Single(val entry: LogEntry) : ActivityItem {
        override val timestamp get() = entry.timestamp
    }

    /**
     * One auto-lock run. [steps] are oldest first (read top to bottom) and start with any prelude
     * lines that led into it (arriving at the car); [outcome] is the line that says how it ended,
     * or null while the run is still going (or ended without one). [timestamp] is when the run
     * itself started, not its prelude.
     */
    data class Run(
        val id: Long,
        val steps: List<LogEntry>,
        val outcome: LogEntry?,
        override val timestamp: Long,
    ) : ActivityItem
}

/**
 * Groups [entries] (newest first, as [ActivityLog] keeps them) into [ActivityItem]s, newest first.
 * A run is placed by its first own step, so a late step (e.g. the parked spot) doesn't move it.
 * A [LogEntry.prelude] line becomes the first step of the next run that starts at or after it;
 * with no run after it yet (you're still at the car), it stays a line of its own.
 */
fun activityItems(entries: List<LogEntry>): List<ActivityItem> {
    // Oldest first from here on.
    val runs = entries.filter { it.runId != null }.groupBy { it.runId!! }
        .map { (id, newestFirst) -> id to newestFirst.asReversed() }
        .sortedBy { (_, steps) -> steps.first().timestamp }
    val preludes = mutableMapOf<Long, MutableList<LogEntry>>()
    val items = mutableListOf<ActivityItem>()
    entries.filter { it.runId == null }.asReversed().forEach { entry ->
        val next = if (entry.prelude) runs.firstOrNull { (_, steps) -> steps.first().timestamp >= entry.timestamp } else null
        if (next != null) preludes.getOrPut(next.first) { mutableListOf() } += entry
        else items += ActivityItem.Single(entry)
    }
    runs.forEach { (id, steps) ->
        items += ActivityItem.Run(
            id = id,
            steps = preludes[id].orEmpty() + steps,
            outcome = steps.lastOrNull { it.outcome },
            timestamp = steps.first().timestamp,
        )
    }
    return items.sortedByDescending { it.timestamp }
}
