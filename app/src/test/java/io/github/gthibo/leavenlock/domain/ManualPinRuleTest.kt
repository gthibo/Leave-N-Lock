package io.github.gthibo.leavenlock.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only unlock asks for the PIN; Lock is one tap everywhere (Home, widget, notification, auto-lock). */
class ManualPinRuleTest {

    @Test
    fun lockNeverAsksForThePin() {
        assertFalse(pinRefused(ManualCommand.LOCK, storedPin = "1234", enteredPin = null))
        assertFalse(pinRefused(ManualCommand.LOCK, storedPin = "1234", enteredPin = "9999"))
        assertFalse(pinRefused(ManualCommand.LOCK, storedPin = null, enteredPin = null))
    }

    @Test
    fun unlockNeedsTheSavedPin() {
        assertTrue(pinRefused(ManualCommand.UNLOCK, storedPin = "1234", enteredPin = null))
        assertTrue(pinRefused(ManualCommand.UNLOCK, storedPin = "1234", enteredPin = "9999"))
        assertFalse(pinRefused(ManualCommand.UNLOCK, storedPin = "1234", enteredPin = "1234"))
    }

    @Test
    fun unlockWithNoSavedPinHasNothingToCheck() {
        assertFalse(pinRefused(ManualCommand.UNLOCK, storedPin = null, enteredPin = null))
    }
}
