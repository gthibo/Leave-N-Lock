package io.github.gthibo.leavenlock.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Watching needs Nearby devices (`BLUETOOTH_CONNECT`, a runtime permission from Android 12): the
 * car-disconnect trigger can't be heard without it, and on Android 14+ a `connectedDevice`
 * foreground service may not start without it (`startForeground` throws a SecurityException
 * inside the service, which crashes the app).
 */
fun canWatch(sdkInt: Int, nearbyDevicesGranted: Boolean): Boolean =
    sdkInt < Build.VERSION_CODES.S || nearbyDevicesGranted

/** What [AutoLockService]'s starters may do for one intent. */
enum class ServiceStart {
    /** `startForegroundService`, as before. */
    FOREGROUND,

    /** Plain `stopService`: a stop must never become a foreground start. */
    STOP_ONLY,

    /** Don't start anything: the service couldn't go foreground. The user's choice is kept. */
    SKIP,
}

fun serviceStart(action: String?, sdkInt: Int, nearbyDevicesGranted: Boolean): ServiceStart = when {
    canWatch(sdkInt, nearbyDevicesGranted) -> ServiceStart.FOREGROUND
    action == AutoLockService.ACTION_STOP_WATCH -> ServiceStart.STOP_ONLY
    else -> ServiceStart.SKIP
}

fun Context.nearbyDevicesGranted(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

/** True when auto-lock can watch on this phone right now (see [canWatch]). */
fun Context.canWatch(): Boolean = canWatch(Build.VERSION.SDK_INT, nearbyDevicesGranted())
