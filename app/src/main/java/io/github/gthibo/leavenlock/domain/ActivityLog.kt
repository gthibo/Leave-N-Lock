package io.github.gthibo.leavenlock.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
enum class LogLevel { INFO, SUCCESS, WARN, ERROR }

/**
 * One activity line. [runId] ties the steps of one auto-lock run together (null = a line of its
 * own, such as a manual lock or sign-out); [outcome] marks the line that says how the run ended.
 * [prelude] marks a line outside any run that leads into the next one (arriving at the car):
 * Home shows it as that run's first step. [headline] and [detail] are the short result shown on
 * compact rows (outcome lines and manual commands); [manual] marks Home's lock/unlock lines.
 */
@Serializable
data class LogEntry(
    val timestamp: Long,
    val level: LogLevel,
    val message: String,
    val runId: Long? = null,
    val outcome: Boolean = false,
    val prelude: Boolean = false,
    val headline: String? = null,
    val detail: String? = null,
    val manual: Boolean = false,
)

/**
 * Recent activity, newest first, surfaced in the UI and kept on the phone through [store].
 * A [Mutex] orders the restore, every save and clear, and a save always writes the latest list,
 * so the file never goes backwards. A failing store never breaks logging.
 */
@Singleton
class ActivityLog(
    private val store: ActivityLogStore,
    private val scope: CoroutineScope,
) {
    @Inject constructor(store: ActivityLogStore) : this(store, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    private val mutex = Mutex()
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries

    init {
        // UNDISPATCHED: take the lock before any add() can, so no save runs ahead of the restore.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            mutex.withLock {
                val restored = safely { store.load() } ?: return@withLock
                _entries.update { live -> (live + restored).sortedByDescending { it.timestamp }.take(MAX) }
            }
        }
    }

    fun add(
        level: LogLevel,
        message: String,
        runId: Long? = null,
        outcome: Boolean = false,
        prelude: Boolean = false,
        headline: String? = null,
        detail: String? = null,
        manual: Boolean = false,
    ) {
        _entries.update { prev ->
            val entry = LogEntry(
                System.currentTimeMillis(), level, message, runId, outcome, prelude, headline, detail, manual,
            )
            (listOf(entry) + prev).take(MAX)
        }
        scope.launch { mutex.withLock { safely { store.save(_entries.value) } } }
    }

    fun clear() {
        _entries.update { emptyList() }
        scope.launch { mutex.withLock { safely { store.clear() } } }
    }

    private suspend fun <T> safely(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    companion object { const val MAX = 500 }
}
