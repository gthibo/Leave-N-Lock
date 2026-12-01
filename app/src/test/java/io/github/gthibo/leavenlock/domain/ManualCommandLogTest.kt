package io.github.gthibo.leavenlock.domain

import io.github.gthibo.leavenlock.data.bluelink.model.CommandResult
import org.junit.Assert.assertEquals
import org.junit.Test

/** Activity-log lines for lock/unlock pressed on the Home screen. */
class ManualCommandLogTest {

    private fun line(command: ManualCommand, outcome: ManualOutcome) =
        manualCommandLogLine(command, outcome)

    @Test
    fun successIsLoggedAsSuccess() {
        assertEquals(
            ManualLogLine(LogLevel.SUCCESS, "Locked from the app.", "Locked", "From the app"),
            line(ManualCommand.LOCK, ManualOutcome.Sent(CommandResult.Success("ok"))),
        )
        assertEquals(
            ManualLogLine(LogLevel.SUCCESS, "Unlocked from the app.", "Unlocked", "From the app"),
            line(ManualCommand.UNLOCK, ManualOutcome.Sent(CommandResult.Success("ok"))),
        )
    }

    @Test
    fun failureCarriesTheReason() {
        assertEquals(
            ManualLogLine(
                LogLevel.ERROR, "Unlock from the app failed: timeout.",
                "Unlock from the app failed", "Timeout",
            ),
            line(ManualCommand.UNLOCK, ManualOutcome.Sent(CommandResult.Failure("timeout"))),
        )
    }

    @Test
    fun rateLimitAndSignInProblemsAreWarnings() {
        assertEquals(
            ManualLogLine(
                LogLevel.WARN, "Lock from the app rate-limited by Hyundai.",
                "Lock from the app refused", "Rate-limited by Hyundai",
            ),
            line(ManualCommand.LOCK, ManualOutcome.Sent(CommandResult.RateLimited)),
        )
        assertEquals(
            ManualLogLine(
                LogLevel.WARN, "Lock from the app failed: not signed in.",
                "Lock from the app refused", "Not signed in",
            ),
            line(ManualCommand.LOCK, ManualOutcome.Sent(CommandResult.NotAuthenticated)),
        )
        assertEquals(
            ManualLogLine(
                LogLevel.WARN, "Unlock from the app not sent: session expired.",
                "Unlock from the app refused", "Session expired",
            ),
            line(ManualCommand.UNLOCK, ManualOutcome.SessionExpired),
        )
    }

    @Test
    fun refusalsBeforeSendingAreLogged() {
        assertEquals(
            ManualLogLine(
                LogLevel.WARN, "Unlock from the app refused: incorrect PIN.",
                "Unlock from the app refused", "Incorrect PIN",
            ),
            line(ManualCommand.UNLOCK, ManualOutcome.WrongPin),
        )
        assertEquals(
            ManualLogLine(
                LogLevel.WARN, "Lock from the app not sent: no vehicle selected.",
                "Lock from the app refused", "No vehicle selected",
            ),
            line(ManualCommand.LOCK, ManualOutcome.NoVehicle),
        )
        assertEquals(
            ManualLogLine(
                LogLevel.INFO, "Dry run — unlock from the app not sent.",
                "Dry run", "Unlock from the app not sent",
            ),
            line(ManualCommand.UNLOCK, ManualOutcome.DryRun),
        )
    }
}
