package io.github.gthibo.leavenlock.testutil

import io.github.gthibo.leavenlock.domain.ActivityLog
import io.github.gthibo.leavenlock.domain.ActivityLogStore
import io.github.gthibo.leavenlock.domain.LogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers

/** In-memory [ActivityLogStore] that counts saves; can be told to throw. */
class FakeActivityLogStore(
    var stored: List<LogEntry> = emptyList(),
    var failing: Boolean = false,
) : ActivityLogStore {
    /** When set, [load] waits for it, so a test can add lines while the restore is still running. */
    var loadGate: CompletableDeferred<Unit>? = null
    var saveCount = 0
        private set

    override suspend fun load(): List<LogEntry> {
        loadGate?.await()
        if (failing) throw IllegalStateException("load failed")
        return stored
    }

    override suspend fun save(entries: List<LogEntry>) {
        if (failing) throw IllegalStateException("save failed")
        saveCount++
        stored = entries
    }

    override suspend fun clear() {
        if (failing) throw IllegalStateException("clear failed")
        stored = emptyList()
    }
}

fun testActivityLog(scope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined)) =
    ActivityLog(FakeActivityLogStore(), scope)
