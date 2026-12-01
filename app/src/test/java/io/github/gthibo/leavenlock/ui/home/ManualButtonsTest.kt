package io.github.gthibo.leavenlock.ui.home

import io.github.gthibo.leavenlock.data.bluelink.model.LockState
import io.github.gthibo.leavenlock.domain.ManualCommand
import io.github.gthibo.leavenlock.domain.usecase.LockPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class ManualButtonsTest {

    private val now = 1_000_000_000L
    private val minute = 60_000L
    private val fiveMin = LockPolicy.MAX_STATUS_AGE_MS

    @Test
    fun lockedAndFresh_offersLockAgain() {
        assertEquals(
            ManualButtons(LockAction.LOCK_AGAIN, true, UnlockAction.UNLOCK, true),
            manualButtons(LockState.LOCKED, now - 2 * minute, now, null),
        )
    }

    @Test
    fun lockedButStale_offersLockNow() {
        assertEquals(
            ManualButtons(LockAction.LOCK_NOW, true, UnlockAction.UNLOCK, true),
            manualButtons(LockState.LOCKED, now - 29 * minute, now, null),
        )
    }

    @Test
    fun lockedExactlyFiveMinutesOld_isFresh() {
        assertEquals(
            ManualButtons(LockAction.LOCK_AGAIN, true, UnlockAction.UNLOCK, true),
            manualButtons(LockState.LOCKED, now - fiveMin, now, null),
        )
    }

    @Test
    fun lockedWithNoStatusTime_offersLockNow() {
        assertEquals(
            ManualButtons(LockAction.LOCK_NOW, true, UnlockAction.UNLOCK, true),
            manualButtons(LockState.LOCKED, null, now, null),
        )
    }

    @Test
    fun statusFromTheFuture_isNotFresh() {
        assertEquals(
            ManualButtons(LockAction.LOCK_NOW, true, UnlockAction.UNLOCK, true),
            manualButtons(LockState.LOCKED, now + minute, now, null),
        )
    }

    @Test
    fun unlockedAndFresh_disablesUnlock() {
        assertEquals(
            ManualButtons(LockAction.LOCK_NOW, true, UnlockAction.UNLOCK, false),
            manualButtons(LockState.UNLOCKED, now - minute, now, null),
        )
    }

    @Test
    fun unlockedButStale_keepsUnlock() {
        assertEquals(
            ManualButtons(LockAction.LOCK_NOW, true, UnlockAction.UNLOCK, true),
            manualButtons(LockState.UNLOCKED, now - 29 * minute, now, null),
        )
    }

    @Test
    fun unknownState_offersBoth() {
        assertEquals(
            ManualButtons(LockAction.LOCK_NOW, true, UnlockAction.UNLOCK, true),
            manualButtons(LockState.UNKNOWN, now - minute, now, null),
        )
    }

    @Test
    fun noStatus_offersBoth() {
        assertEquals(
            ManualButtons(LockAction.LOCK_NOW, true, UnlockAction.UNLOCK, true),
            manualButtons(null, null, now, null),
        )
    }

    @Test
    fun lockInFlight_showsLockingAndBlocksUnlock() {
        assertEquals(
            ManualButtons(LockAction.LOCKING, false, UnlockAction.UNLOCK, false),
            manualButtons(LockState.UNLOCKED, now - minute, now, ManualCommand.LOCK),
        )
    }

    @Test
    fun unlockInFlight_showsUnlockingAndBlocksLock() {
        assertEquals(
            ManualButtons(LockAction.LOCK_NOW, false, UnlockAction.UNLOCKING, false),
            manualButtons(LockState.LOCKED, now - minute, now, ManualCommand.UNLOCK),
        )
    }
}
