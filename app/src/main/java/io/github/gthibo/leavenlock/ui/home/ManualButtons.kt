package io.github.gthibo.leavenlock.ui.home

import io.github.gthibo.leavenlock.data.bluelink.model.LockState
import io.github.gthibo.leavenlock.domain.ManualCommand
import io.github.gthibo.leavenlock.domain.usecase.LockPolicy

/** What Home's Lock button says. */
enum class LockAction { LOCK_NOW, LOCK_AGAIN, LOCKING }

/** What Home's Unlock button says. */
enum class UnlockAction { UNLOCK, UNLOCKING }

/** Home's Lock / Unlock pair: each button's label and whether it can be tapped. */
data class ManualButtons(
    val lock: LockAction,
    val lockEnabled: Boolean,
    val unlock: UnlockAction,
    val unlockEnabled: Boolean,
)

/**
 * Home's steady Lock / Unlock pair (UI refresh spec 5.4). Both buttons always show:
 * - A command in flight disables both; the running one shows LOCKING / UNLOCKING.
 * - "Fresh" = [statusAsOfEpochMs] known, not in the future and at most
 *   [LockPolicy.MAX_STATUS_AGE_MS] old (the auto-lock rule).
 * - Lock says LOCK_AGAIN only for a fresh LOCKED status; otherwise LOCK_NOW. It is never
 *   disabled by the status, so an old or wrong LOCKED can't stop a manual lock.
 * - Unlock is disabled only when a fresh status says UNLOCKED.
 */
fun manualButtons(
    lockState: LockState?,
    statusAsOfEpochMs: Long?,
    nowEpochMs: Long,
    inFlight: ManualCommand?,
): ManualButtons {
    when (inFlight) {
        ManualCommand.LOCK -> return ManualButtons(LockAction.LOCKING, false, UnlockAction.UNLOCK, false)
        ManualCommand.UNLOCK -> return ManualButtons(LockAction.LOCK_NOW, false, UnlockAction.UNLOCKING, false)
        null -> Unit
    }
    val fresh = statusAsOfEpochMs != null &&
        statusAsOfEpochMs <= nowEpochMs &&
        nowEpochMs - statusAsOfEpochMs <= LockPolicy.MAX_STATUS_AGE_MS
    return ManualButtons(
        lock = if (fresh && lockState == LockState.LOCKED) LockAction.LOCK_AGAIN else LockAction.LOCK_NOW,
        lockEnabled = true,
        unlock = UnlockAction.UNLOCK,
        unlockEnabled = !(fresh && lockState == LockState.UNLOCKED),
    )
}
