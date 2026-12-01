package io.github.gthibo.leavenlock.ui.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.github.gthibo.leavenlock.R

/**
 * The runtime permissions LEAVE/LOCK asks for, each with the reason shown on its welcome page.
 * Nothing blocks the app when one is missing: Home warns about [required] / [recommended] ones,
 * and Settings asks for location / physical activity when a feature that needs them is on.
 * Both are "Recommended": they confirm you walked away (on by default for new installs), and
 * with "Require walk-away confirmation" on, nothing locks without one of them.
 * "Allow all the time" location is not here: Settings asks for it with the parked spot / geofence.
 */
enum class AppPermission(
    val permission: String,
    /** First Android version that has this runtime permission; older ones grant it at install. */
    val minSdk: Int,
    val iconRes: Int,
    val titleRes: Int,
    val bodyRes: Int,
    val needRes: Int,
) {
    BLUETOOTH(
        Manifest.permission.BLUETOOTH_CONNECT, Build.VERSION_CODES.S,
        R.drawable.ic_pg_bluetooth, R.string.perm_bt_title, R.string.perm_bt_body, R.string.perm_need_required,
    ),
    NOTIFICATIONS(
        Manifest.permission.POST_NOTIFICATIONS, Build.VERSION_CODES.TIRAMISU,
        R.drawable.ic_pg_lock, R.string.perm_notif_title, R.string.perm_notif_body, R.string.perm_need_recommended,
    ),
    LOCATION(
        Manifest.permission.ACCESS_FINE_LOCATION, Build.VERSION_CODES.M,
        R.drawable.ic_pg_pin, R.string.perm_loc_title, R.string.perm_loc_body, R.string.perm_need_recommended,
    ),
    ACTIVITY(
        Manifest.permission.ACTIVITY_RECOGNITION, Build.VERSION_CODES.Q,
        R.drawable.ic_pg_route, R.string.perm_activity_title, R.string.perm_activity_body, R.string.perm_need_recommended,
    ),
    ;

    /** Home warns while one of these is missing (auto-lock can't work, or works blind). */
    val warnOnHome: Boolean get() = this == BLUETOOTH || this == NOTIFICATIONS

    companion object {
        /** The permissions this Android version asks for at runtime, in welcome-page order. */
        fun applicable(sdk: Int = Build.VERSION.SDK_INT): List<AppPermission> = entries.filter { sdk >= it.minSdk }
    }
}

/** Opens this app's system settings page, the way back after Android stops showing a request. */
fun openAppInfo(context: Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
