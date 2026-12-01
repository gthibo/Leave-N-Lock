package io.github.gthibo.leavenlock.domain

import io.github.gthibo.leavenlock.data.bluelink.BlueLinkClient
import io.github.gthibo.leavenlock.data.bluelink.model.LockState
import io.github.gthibo.leavenlock.data.bluelink.model.VehicleStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualStatusReadTest {

    private val now = 1_800_000_000_000L
    private val client = mockk<BlueLinkClient>()

    private fun status(lock: LockState, ageMs: Long) = VehicleStatus(
        lockState = lock,
        engineRunning = false,
        batteryCharging = null,
        timestamp = now - ageMs,
        anyDoorOpen = false,
        anyWindowOpen = false,
    )

    @Test
    fun freshSavedStatusIsShownWithoutWakingTheCar() = runTest {
        val saved = status(LockState.UNLOCKED, ageMs = 60_000L)
        coEvery { client.status("v", false) } returns saved
        var asked = false

        val read = ManualStatusRead.read(client, "v", now = { now }, onAskingCar = { asked = true })

        assertEquals(ManualStatus(saved), read)
        assertFalse(asked)
        coVerify(exactly = 0) { client.status(any(), true) }
    }

    @Test
    fun dayOldSavedStatusAsksTheCar() = runTest {
        coEvery { client.status("v", false) } returns status(LockState.LOCKED, ageMs = 24 * 60 * 60_000L)
        val live = status(LockState.UNLOCKED, ageMs = 2_000L)
        coEvery { client.status("v", true) } returns live
        var asked = false

        val read = ManualStatusRead.read(client, "v", now = { now }, onAskingCar = { asked = true })

        assertEquals(ManualStatus(live, askedCar = true), read)
        assertTrue(asked)
    }

    @Test
    fun carThatDoesNotAnswerKeepsTheSavedStatusAndSaysSo() = runTest {
        val saved = status(LockState.LOCKED, ageMs = 24 * 60 * 60_000L)
        coEvery { client.status("v", false) } returns saved
        coEvery { client.status("v", true) } throws IllegalStateException("temporary 503")

        val read = ManualStatusRead.read(client, "v", now = { now })

        assertEquals(ManualStatus(saved, askedCar = true, carDidNotAnswer = true), read)
    }

    @Test
    fun hungLiveReadIsCutOff() = runTest {
        val saved = status(LockState.LOCKED, ageMs = 24 * 60 * 60_000L)
        coEvery { client.status("v", false) } returns saved
        coEvery { client.status("v", true) } coAnswers { awaitCancellation() }

        val read = ManualStatusRead.read(client, "v", now = { now })

        assertTrue(read.carDidNotAnswer)
        assertEquals(saved, read.status)
    }
}
