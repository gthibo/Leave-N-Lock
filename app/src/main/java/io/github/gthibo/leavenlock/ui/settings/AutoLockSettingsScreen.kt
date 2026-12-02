package io.github.gthibo.leavenlock.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.data.settings.RunMode
import io.github.gthibo.leavenlock.data.settings.feetToGeofenceMeters
import io.github.gthibo.leavenlock.data.settings.metersToDisplayFeet
import io.github.gthibo.leavenlock.ui.components.PgRadio
import io.github.gthibo.leavenlock.ui.components.PgSlider
import io.github.gthibo.leavenlock.ui.permissions.openAppInfo
import io.github.gthibo.leavenlock.ui.theme.porcelain.Porcelain
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText

/** Settings › Auto-lock: run mode, how it knows you left, timing and active hours. */
@Composable
fun AutoLockSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel) {
    SettingsNotices(viewModel)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val location = rememberLocationAccess()
    val activity = rememberActivityPermission(settings.enabled)

    SettingsPageScaffold(stringResource(R.string.settings_cat_auto_lock), onBack) {
        Section(stringResource(R.string.sec_locking)) {
            PgRadio(
                label = stringResource(R.string.set_dry_run),
                hint = stringResource(R.string.set_dry_run_hint),
                selected = settings.runMode == RunMode.DRY_RUN,
                onClick = { viewModel.setRunMode(RunMode.DRY_RUN) },
            )
            PgRadio(
                label = stringResource(R.string.set_armed),
                hint = stringResource(R.string.set_armed_hint),
                selected = settings.runMode == RunMode.ARMED,
                onClick = { viewModel.setRunMode(RunMode.ARMED) },
            )
            RowToggle(
                title = stringResource(R.string.set_confirm_title),
                subtitle = stringResource(R.string.set_confirm_sub),
                checked = settings.requireConfirmationBeforeLock,
                onCheckedChange = viewModel::setRequireConfirmation,
            )
        }

        Section(stringResource(R.string.sec_how_left)) {
            RowToggle(
                stringResource(R.string.set_det_bt_title),
                stringResource(R.string.set_det_bt_sub),
                settings.useBluetoothTrigger,
                viewModel::setUseBluetooth,
                first = true,
            )
            RowToggle(
                stringResource(R.string.set_det_activity_title),
                stringResource(R.string.set_det_activity_sub),
                settings.useActivityRecognition,
                { on ->
                    viewModel.setUseActivity(on)
                    if (on && !activity.granted) activity.request()
                },
            )
            if (settings.useActivityRecognition && !activity.granted) {
                PermissionNotice(
                    stringResource(R.string.set_activity_perm_needed),
                    stringResource(R.string.perm_allow),
                    activity.request,
                    { openAppInfo(context) },
                )
            }
            RowToggle(
                stringResource(R.string.set_det_geo_title),
                stringResource(R.string.set_det_geo_sub),
                settings.useGeofence,
                { on ->
                    viewModel.setUseGeofence(on)
                    if (on && !location.granted) location.request()
                },
            )
            if (settings.useGeofence && !location.granted) {
                PermissionNotice(
                    stringResource(R.string.set_bg_location_needed),
                    stringResource(R.string.set_bg_location_allow),
                    location.request,
                    { openAppInfo(context) },
                )
            }
            if (settings.useGeofence) {
                // Shown in feet, 50-250 ft in 10 ft steps; stored in metres.
                val feet = metersToDisplayFeet(settings.geofenceRadiusMeters)
                PgSlider(
                    label = stringResource(R.string.set_geo_radius, feet),
                    value = feet.toFloat(),
                    onValueChange = { viewModel.setGeofenceRadius(feetToGeofenceMeters(Math.round(it / 10f) * 10)) },
                    valueRange = 50f..250f,
                    steps = 19,
                    description = stringResource(R.string.set_geo_radius_hint),
                )
            }
            RowToggle(
                stringResource(R.string.set_require_walkaway_title),
                stringResource(R.string.set_require_walkaway_sub),
                settings.requireWalkAwayConfirmation,
                viewModel::setRequireWalkAway,
            )
            if (settings.requireWalkAwayConfirmation && !settings.useActivityRecognition && !settings.useGeofence) {
                Text(
                    stringResource(R.string.set_require_walkaway_no_signal),
                    style = PorcelainText.bodySm,
                    color = Porcelain.colors.danger,
                )
            }
        }

        Section(stringResource(R.string.sec_before_after)) {
            PgSlider(
                label = stringResource(R.string.set_grace, settings.graceSeconds),
                value = settings.graceSeconds.toFloat(),
                onValueChange = { viewModel.setGrace(it.toInt()) },
                valueRange = 5f..180f,
            )
            RowToggle(
                stringResource(R.string.set_dont_lock_open_title),
                stringResource(R.string.set_dont_lock_open_sub),
                settings.dontLockIfOpen,
                viewModel::setDontLockIfOpen,
            )
            RowToggle(
                stringResource(R.string.set_verify_lock_title),
                stringResource(R.string.set_verify_lock_sub),
                settings.verifyLock,
                viewModel::setVerifyLock,
            )
            PgSlider(
                label = if (settings.retryWindowMinutes == 0) {
                    stringResource(R.string.set_retry_window_off)
                } else {
                    stringResource(R.string.set_retry_window_value, settings.retryWindowMinutes)
                },
                description = stringResource(R.string.set_retry_window_sub),
                value = settings.retryWindowMinutes.toFloat(),
                onValueChange = { viewModel.setRetryWindowMinutes(it.toInt()) },
                valueRange = 0f..15f,
                steps = 14,
            )
        }

        Section(stringResource(R.string.sec_when_runs)) {
            RowToggle(
                stringResource(R.string.schedule_enabled_title),
                stringResource(R.string.schedule_enabled_sub),
                settings.scheduleEnabled,
                viewModel::setScheduleEnabled,
                first = true,
            )
            if (settings.scheduleEnabled) {
                PgSlider(
                    label = stringResource(R.string.schedule_from, formatMinutes(settings.scheduleStartMinutes)),
                    value = settings.scheduleStartMinutes.toFloat(),
                    onValueChange = { viewModel.setScheduleStart((it / 15).toInt() * 15) },
                    valueRange = 0f..1425f,
                )
                PgSlider(
                    label = stringResource(R.string.schedule_until, formatMinutes(settings.scheduleEndMinutes)),
                    value = settings.scheduleEndMinutes.toFloat(),
                    onValueChange = { viewModel.setScheduleEnd((it / 15).toInt() * 15) },
                    valueRange = 0f..1425f,
                )
            }
        }
    }
}
