package io.github.gthibo.leavenlock.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

enum class LogLevel { INFO, SUCCESS, WARN, ERROR }

/**
 * One activity line. [runId] ties the steps of one auto-lock run together (null = a line of its
 * own, such as a manual lock or sign-out); [outcome] marks the line that says how the run ended.
 * [prelude] marks a line outside any run that leads into the next one (arriving at the car):
 * Home shows it as that run's first step.
 */
data class LogEntry(
    val timestamp: Long,
    val level: LogLevel,
    val message: String,
    val runId: Long? = null,
    val outcome: Boolean = false,
    val prelude: Boolean = false,
)

/** In-memory ring buffer of recent activity, newest first, surfaced in the UI. */
@Singleton
class ActivityLog @Inject constructor() {
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries

    fun add(
        level: LogLevel,
        message: String,
        runId: Long? = null,
        outcome: Boolean = false,
        prelude: Boolean = false,
    ) {
        _entries.update { prev ->
            (listOf(LogEntry(System.currentTimeMillis(), level, message, runId, outcome, prelude)) + prev).take(MAX)
        }
    }

    fun clear() = _entries.update { emptyList() }

    private companion object { const val MAX = 100 }
}
