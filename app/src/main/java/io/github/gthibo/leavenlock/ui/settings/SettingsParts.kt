package io.github.gthibo.leavenlock.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.service.AutoLockService
import io.github.gthibo.leavenlock.ui.components.ButtonVariant
import io.github.gthibo.leavenlock.ui.components.PgButton
import io.github.gthibo.leavenlock.ui.components.PgCard
import io.github.gthibo.leavenlock.ui.components.PgRadio
import io.github.gthibo.leavenlock.ui.components.PgTopBar
import io.github.gthibo.leavenlock.ui.components.SwitchRow
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.permissions.AppPermission
import io.github.gthibo.leavenlock.ui.permissions.openAppInfo
import io.github.gthibo.leavenlock.ui.theme.porcelain.Porcelain
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText

/** One Settings page: top bar with back, then a scrolling column of sections. */
@Composable
internal fun SettingsPageScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Porcelain.colors.surface,
        topBar = { PgTopBar(title = title, onBack = onBack) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = PorcelainSpace.screenMargin, end = PorcelainSpace.screenMargin, top = PorcelainSpace.s1, bottom = PorcelainSpace.s6),
            verticalArrangement = Arrangement.spacedBy(PorcelainSpace.s4),
            content = content,
        )
    }
}

/** Shows the ViewModel's one-off notices as toasts. Call once per page; only the visible page collects. */
@Composable
internal fun SettingsNotices(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    LaunchedEffect(notice) {
        notice?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            viewModel.clearNotice()
        }
    }
}

/** Whether a runtime permission is usable (or not needed on this Android version), and how to ask for it. */
internal class PermissionAccess(val granted: Boolean, val request: () -> Unit)

@OptIn(ExperimentalPermissionsApi::class)
@Composable
internal fun rememberLocationAccess(): PermissionAccess {
    // Background location ("Allow all the time"): the parked-spot save and the geofence check run
    // when the car's Bluetooth drops, with the app in the background. Before Android 10 the
    // foreground location grant covers that.
    // Android only offers "all the time" after the plain location grant, so ask for that first
    // (it may have been skipped in the welcome flow).
    val backgroundLocation = rememberPermissionState(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    val fineLocation = rememberPermissionState(Manifest.permission.ACCESS_FINE_LOCATION)
    val hasBackgroundLocation = fineLocation.status.isGranted &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || backgroundLocation.status.isGranted)
    val requestBackgroundLocation: () -> Unit = {
        when {
            !fineLocation.status.isGranted -> fineLocation.launchPermissionRequest()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> backgroundLocation.launchPermissionRequest()
        }
    }
    return PermissionAccess(hasBackgroundLocation, requestBackgroundLocation)
}

/**
 * Physical activity (walking detection) for "Activity confirmation". Transitions are registered
 * when watching starts, so a grant re-starts watching while auto-lock is [enabled].
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
internal fun rememberActivityPermission(enabled: Boolean): PermissionAccess {
    val context = LocalContext.current
    val activity = rememberPermissionState(AppPermission.ACTIVITY.permission) { granted ->
        if (granted && enabled) AutoLockService.startWatching(context)
    }
    val hasActivity = Build.VERSION.SDK_INT < AppPermission.ACTIVITY.minSdk || activity.status.isGranted
    return PermissionAccess(hasActivity) { activity.launchPermissionRequest() }
}

/** Notifications (Android 13+): without them the auto-lock runs and the lock sound are silent. */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
internal fun rememberNotificationPermission(enabled: Boolean): PermissionAccess {
    val context = LocalContext.current
    val notifications = rememberPermissionState(AppPermission.NOTIFICATIONS.permission) { granted ->
        // Re-posts the watching notification.
        if (granted && enabled) AutoLockService.startWatching(context)
    }
    val hasNotifications = Build.VERSION.SDK_INT < AppPermission.NOTIFICATIONS.minSdk || notifications.status.isGranted
    return PermissionAccess(hasNotifications) { notifications.launchPermissionRequest() }
}

/** Nearby devices, to list the paired car (and to notice it disconnecting). */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
internal fun rememberBluetoothPermission(viewModel: SettingsViewModel, enabled: Boolean): PermissionAccess {
    val context = LocalContext.current
    val bluetooth = rememberPermissionState(AppPermission.BLUETOOTH.permission) { granted ->
        if (granted) viewModel.refreshDevices()
        // Watching couldn't start without it; start it now if auto-lock is on.
        if (granted && enabled) AutoLockService.startWatching(context)
    }
    val hasBluetooth = Build.VERSION.SDK_INT < AppPermission.BLUETOOTH.minSdk || bluetooth.status.isGranted
    return PermissionAccess(hasBluetooth) { bluetooth.launchPermissionRequest() }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    PgCard(title = title, spacing = PorcelainSpace.s2) { content() }
}

/** A bold sub-heading inside a section, with an optional muted line under it. */
@Composable
internal fun GroupTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = PorcelainSpace.s2)) {
        Text(title, style = PorcelainText.bodyStrong)
        subtitle?.let { Text(it, style = PorcelainText.body.copy(fontSize = 14.sp, lineHeight = 20.sp), color = mutedText) }
    }
}

internal fun formatMinutes(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

/** Opens the system battery-optimization list so the user can exempt LEAVE/LOCK. */
internal fun openBatterySettings(context: Context) {
    val opened = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
    if (!opened) openAppInfo(context)
}

/**
 * Shown under a feature that's on while the permission it needs is missing (e.g. location without
 * "Allow all the time": Android gives no location when the car's Bluetooth drops).
 * "App info" is the way out if Android stops showing the request after repeated denials.
 */
@Composable
internal fun PermissionNotice(text: String, allowLabel: String, onAllow: () -> Unit, onAppInfo: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PorcelainSpace.s2)) {
        Text(text, style = PorcelainText.bodySm, color = Porcelain.colors.danger)
        // Stacked, full width: side by side, "Allow all the time" wrapped onto two cramped lines.
        Column(verticalArrangement = Arrangement.spacedBy(PorcelainSpace.s2)) {
            PgButton(allowLabel, onAllow, Modifier.fillMaxWidth(), ButtonVariant.Tonal)
            PgButton(stringResource(R.string.set_app_info), onAppInfo, Modifier.fillMaxWidth(), ButtonVariant.Secondary)
        }
    }
}

@Composable
internal fun RowToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    first: Boolean = false,
) {
    SwitchRow(title, subtitle, checked, onCheckedChange, divider = !first)
}

@Composable
internal fun SelectableRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    PgRadio(label = title, hint = subtitle, selected = selected, onClick = onClick)
}
