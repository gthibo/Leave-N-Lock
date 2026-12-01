package io.github.gthibo.leavenlock.domain.detection

import io.github.gthibo.leavenlock.data.settings.AppSettings

/**
 * Pure, side-effect-free transition logic. The orchestrator owns timers and I/O;
 * this class only computes the next state so it can be unit tested exhaustively.
 *
 * Confirmation policy: after the Bluetooth disconnect trigger, any one *enabled*
 * corroborating signal (activity or geofence) starts the grace countdown. Either is proof
 * you left: a phone left in the car produces neither. Waiting for both only added delay
 * and another way to miss the lock. With no signal enabled, the disconnect alone counts.
 */
class LockStateMachine(private val settings: AppSettings) {

    private var walkingConfirmed = false
    private var geofenceConfirmed = false

    fun next(current: DetectionState, event: DetectionEvent): DetectionState = when (event) {
        DetectionEvent.Armed -> DetectionState.ARMED

        DetectionEvent.CarBluetoothReconnected,
        DetectionEvent.UserCancelled -> DetectionState.ABORTED

        DetectionEvent.CarBluetoothDisconnected -> {
            if (current == DetectionState.ARMED || current == DetectionState.IDLE) {
                if (allConfirmed()) DetectionState.GRACE else DetectionState.CONFIRMING
            } else current
        }

        DetectionEvent.WalkingConfirmed -> {
            walkingConfirmed = true
            promoteIfConfirming(current)
        }

        DetectionEvent.MovedBeyondGeofence -> {
            geofenceConfirmed = true
            promoteIfConfirming(current)
        }

        DetectionEvent.GraceElapsed ->
            if (current == DetectionState.GRACE) DetectionState.VERIFYING else current
    }

    private fun promoteIfConfirming(current: DetectionState): DetectionState =
        if (current == DetectionState.CONFIRMING && allConfirmed()) DetectionState.GRACE else current

    private fun allConfirmed(): Boolean =
        (!settings.useActivityRecognition && !settings.useGeofence) ||
            (settings.useActivityRecognition && walkingConfirmed) ||
            (settings.useGeofence && geofenceConfirmed)
}
