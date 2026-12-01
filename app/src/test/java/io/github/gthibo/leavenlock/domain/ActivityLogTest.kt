package io.github.gthibo.leavenlock.domain

import io.github.gthibo.leavenlock.testutil.FakeActivityLogStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityLogTest {

    private fun entry(ts: Long, msg: String = "e$ts") = LogEntry(ts, LogLevel.INFO, msg)

    private fun TestScope.log(store: FakeActivityLogStore) =
        ActivityLog(store, TestScope(StandardTestDispatcher(testScheduler)))

    @Test
    fun restoresSavedEntriesOnStart() = runTest {
        val store = FakeActivityLogStore(listOf(entry(20), entry(10)))
        val log = log(store)
        advanceUntilIdle()
        assertEquals(listOf(entry(20), entry(10)), log.entries.value)
    }

    @Test
    fun linesAddedBeforeRestoreAreKept() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = FakeActivityLogStore(listOf(entry(10), entry(5))).also { it.loadGate = gate }
        val log = log(store)
        advanceUntilIdle() // restore is now blocked inside load()
        log.add(LogLevel.INFO, "live")
        advanceUntilIdle()
        assertEquals(0, store.saveCount) // the save waits for the restore, so it can't overwrite it
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(3, log.entries.value.size)
        assertEquals("live", log.entries.value.first().message)
        assertEquals(3, store.stored.size)
    }

    @Test
    fun eachAddIsSaved() = runTest {
        val store = FakeActivityLogStore()
        val log = log(store)
        advanceUntilIdle()
        log.add(LogLevel.INFO, "a")
        log.add(LogLevel.INFO, "b")
        advanceUntilIdle()
        assertEquals(2, store.saveCount)
        assertEquals(2, store.stored.size)
    }

    @Test
    fun keepsOnlyTheNewest500() = runTest {
        val store = FakeActivityLogStore()
        val log = log(store)
        advanceUntilIdle()
        repeat(ActivityLog.MAX + 1) { log.add(LogLevel.INFO, "m$it") }
        advanceUntilIdle()
        assertEquals(ActivityLog.MAX, log.entries.value.size)
        assertEquals("m${ActivityLog.MAX}", log.entries.value.first().message)
        assertTrue(log.entries.value.none { it.message == "m0" })
        assertEquals(ActivityLog.MAX, store.stored.size)
    }

    @Test
    fun clearAfterAddLeavesStoreEmpty() = runTest {
        val store = FakeActivityLogStore()
        val log = log(store)
        log.add(LogLevel.INFO, "a")
        log.clear()
        advanceUntilIdle()
        assertTrue(store.stored.isEmpty())
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun aFailingStoreDoesNotBreakLogging() = runTest {
        val store = FakeActivityLogStore(failing = true)
        val log = log(store)
        log.add(LogLevel.INFO, "a")
        advanceUntilIdle()
        log.add(LogLevel.INFO, "b")
        advanceUntilIdle()
        assertEquals(2, log.entries.value.size)
    }
}
