package io.github.gthibo.leavenlock.domain

import io.github.gthibo.leavenlock.data.bluelink.model.CommandResult

/** A lock or unlock the user pressed on the Home screen (not an auto-lock run). */
enum class ManualCommand(val noun: String, val pastTense: String) {
    LOCK("lock", "Locked"),
    UNLOCK("unlock", "Unlocked"),
}

/**
 * Whether a manual command is refused for a wrong PIN. Only unlock asks for the PIN: Lock is one
 * tap on Home, the widget and the notification, the same as auto-lock (the app sends the saved
 * PIN to Hyundai itself). No PIN saved means there is nothing to check against.
 */
fun pinRefused(command: ManualCommand, storedPin: String?, enteredPin: String?): Boolean =
    command == ManualCommand.UNLOCK && storedPin != null && enteredPin != storedPin

/** How a manual lock/unlock ended: refused before sending, or Hyundai's answer. */
sealed interface ManualOutcome {
    data object DryRun : ManualOutcome
    data object WrongPin : ManualOutcome
    data object NoVehicle : ManualOutcome
    data object SessionExpired : ManualOutcome
    data class Sent(val result: CommandResult) : ManualOutcome
}

/** One manual Activity-log line: the full [message] plus the short [headline] / [detail] for compact rows. */
data class ManualLogLine(val level: LogLevel, val message: String, val headline: String, val detail: String)

/**
 * The Activity-log line for a manual lock/unlock. Never includes the PIN or credentials;
 * a failure reason is the client's own message, already shown on screen.
 */
fun manualCommandLogLine(command: ManualCommand, outcome: ManualOutcome): ManualLogLine {
    val what = "${command.noun.replaceFirstChar { it.uppercase() }} from the app"
    fun refused(message: String, detail: String) = ManualLogLine(LogLevel.WARN, message, "$what refused", detail)
    return when (outcome) {
        ManualOutcome.DryRun -> ManualLogLine(
            LogLevel.INFO, "Dry run — ${command.noun} from the app not sent.", "Dry run", "$what not sent",
        )
        ManualOutcome.WrongPin -> refused("$what refused: incorrect PIN.", "Incorrect PIN")
        ManualOutcome.NoVehicle -> refused("$what not sent: no vehicle selected.", "No vehicle selected")
        ManualOutcome.SessionExpired -> refused("$what not sent: session expired.", "Session expired")
        is ManualOutcome.Sent -> when (val r = outcome.result) {
            is CommandResult.Success -> ManualLogLine(
                LogLevel.SUCCESS, "${command.pastTense} from the app.", command.pastTense, "From the app",
            )
            is CommandResult.Failure -> {
                val reason = r.reason.trimEnd('.')
                ManualLogLine(
                    LogLevel.ERROR, "$what failed: $reason.", "$what failed",
                    reason.replaceFirstChar { it.uppercase() },
                )
            }
            CommandResult.RateLimited ->
                refused("$what rate-limited by Hyundai.", "Rate-limited by Hyundai")
            CommandResult.NotAuthenticated -> refused("$what failed: not signed in.", "Not signed in")
        }
    }
}
