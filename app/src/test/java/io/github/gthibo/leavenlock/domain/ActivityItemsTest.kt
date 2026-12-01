package io.github.gthibo.leavenlock.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityItemsTest {

    private fun e(t: Long, msg: String, run: Long? = null, outcome: Boolean = false, level: LogLevel = LogLevel.INFO) =
        LogEntry(t, level, msg, run, outcome)

    @Test
    fun emptyLogHasNoItems() {
        assertTrue(activityItems(emptyList()).isEmpty())
    }

    @Test
    fun runStepsCollapseIntoOneItemOldestFirstWithItsOutcome() {
        // ActivityLog keeps entries newest first.
        val log = listOf(
            e(40, "Locked. Hyundai confirmed it.", run = 10, outcome = true, level = LogLevel.SUCCESS),
            e(30, "Lock sent.", run = 10),
            e(10, "Car Bluetooth disconnected.", run = 10),
        )

        val items = activityItems(log)

        assertEquals(1, items.size)
        val run = items.single() as ActivityItem.Run
        assertEquals(listOf("Car Bluetooth disconnected.", "Lock sent.", "Locked. Hyundai confirmed it."), run.steps.map { it.message })
        assertEquals("Locked. Hyundai confirmed it.", run.outcome?.message)
        assertEquals(10L, run.timestamp)
    }

    @Test
    fun runsAndSingleLinesInterleaveNewestFirst() {
        val log = listOf(
            e(50, "Signed out."),
            e(45, "Not locked: a door is open.", run = 2, outcome = true),
            e(41, "Car Bluetooth disconnected.", run = 2),
            e(30, "Manual lock sent."),
            e(25, "Dry run: would have locked now.", run = 1, outcome = true),
            e(20, "Car Bluetooth disconnected.", run = 1),
        )

        val items = activityItems(log)

        assertEquals(4, items.size)
        assertEquals("Signed out.", (items[0] as ActivityItem.Single).entry.message)
        assertEquals(2L, (items[1] as ActivityItem.Run).id)
        assertEquals("Manual lock sent.", (items[2] as ActivityItem.Single).entry.message)
        assertEquals(1L, (items[3] as ActivityItem.Run).id)
    }

    @Test
    fun aLateStepDoesNotMoveTheRunAboveNewerLines() {
        // The parked spot can be logged after a later line from outside the run.
        val log = listOf(
            e(60, "Parked near Main St.", run = 1),
            e(55, "Signed out."),
            e(20, "Car Bluetooth disconnected.", run = 1),
        )

        val items = activityItems(log)

        assertTrue(items[0] is ActivityItem.Single)
        assertTrue(items[1] is ActivityItem.Run)
    }

    @Test
    fun runWithoutAnOutcomeHasNullOutcome() {
        val log = listOf(
            e(12, "Waiting for you to confirm the lock…", run = 3),
            e(10, "Car Bluetooth disconnected.", run = 3),
        )

        val run = activityItems(log).single() as ActivityItem.Run

        assertNull(run.outcome)
        assertEquals(2, run.steps.size)
    }

    @Test
    fun stepsWithTheSameTimestampKeepTheirOrder() {
        val log = listOf(
            e(10, "third", run = 1),
            e(10, "second", run = 1),
            e(10, "first", run = 1),
        )

        val run = activityItems(log).single() as ActivityItem.Run

        assertEquals(listOf("first", "second", "third"), run.steps.map { it.message })
    }
}
