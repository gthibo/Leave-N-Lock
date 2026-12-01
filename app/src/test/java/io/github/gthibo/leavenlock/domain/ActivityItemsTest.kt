package io.github.gthibo.leavenlock.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityItemsTest {

    private fun e(
        t: Long,
        msg: String,
        run: Long? = null,
        outcome: Boolean = false,
        level: LogLevel = LogLevel.INFO,
        prelude: Boolean = false,
    ) = LogEntry(t, level, msg, run, outcome, prelude)

    private val arrived = "Arrived at the car — geofence armed."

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

    @Test
    fun arrivalBecomesTheFirstStepOfTheNextRun() {
        val log = listOf(
            e(40, "Locked. Hyundai confirmed it.", run = 2, outcome = true),
            e(30, "Car Bluetooth disconnected.", run = 2),
            e(10, arrived, prelude = true),
        )

        val items = activityItems(log)

        val run = items.single() as ActivityItem.Run
        assertEquals(listOf(arrived, "Car Bluetooth disconnected.", "Locked. Hyundai confirmed it."), run.steps.map { it.message })
        // Placed and timed by the run itself, not by the arrival.
        assertEquals(30L, run.timestamp)
    }

    @Test
    fun eachArrivalFoldsIntoTheRunAfterItNotTheOneBefore() {
        // Arrive, leave, come back (reconnect cancels and re-arms), leave again.
        val log = listOf(
            e(60, "Locked. Hyundai confirmed it.", run = 2, outcome = true),
            e(50, "Car Bluetooth disconnected.", run = 2),
            e(41, arrived, prelude = true),
            e(40, "Car Bluetooth reconnected — auto-lock cancelled.", run = 1, outcome = true),
            e(20, "Car Bluetooth disconnected.", run = 1),
            e(10, arrived, prelude = true),
        )

        val items = activityItems(log)

        assertEquals(2, items.size)
        val (newer, older) = items.map { it as ActivityItem.Run }
        assertEquals(arrived, newer.steps.first().message)
        assertEquals(41L, newer.steps.first().timestamp)
        assertEquals(arrived, older.steps.first().message)
        assertEquals(10L, older.steps.first().timestamp)
    }

    @Test
    fun arrivalWithNoRunAfterItStaysALineOfItsOwn() {
        val log = listOf(
            e(50, arrived, prelude = true),
            e(40, "Locked. Hyundai confirmed it.", run = 1, outcome = true),
            e(20, "Car Bluetooth disconnected.", run = 1),
        )

        val items = activityItems(log)

        assertEquals(2, items.size)
        assertEquals(arrived, (items[0] as ActivityItem.Single).entry.message)
        assertEquals(2, (items[1] as ActivityItem.Run).steps.size)
    }

    @Test
    fun ordinaryLinesNeverFoldIntoARun() {
        val log = listOf(
            e(30, "Car Bluetooth disconnected.", run = 1),
            e(10, "Signed out."),
        )

        val items = activityItems(log)

        assertEquals(2, items.size)
        assertEquals(1, (items[0] as ActivityItem.Run).steps.size)
    }
}
