package io.github.gthibo.leavenlock.domain

/** Where the Activity log is kept between launches. Never holds credentials (see CLAUDE.md 5b). */
interface ActivityLogStore {
    /** Newest first; empty when missing or unreadable. */
    suspend fun load(): List<LogEntry>
    suspend fun save(entries: List<LogEntry>)
    suspend fun clear()
}
