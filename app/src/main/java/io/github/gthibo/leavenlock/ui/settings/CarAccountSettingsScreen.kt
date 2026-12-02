package io.github.gthibo.leavenlock.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.ui.components.ButtonVariant
import io.github.gthibo.leavenlock.ui.components.PgButton
import io.github.gthibo.leavenlock.ui.components.PgProgress
import io.github.gthibo.leavenlock.ui.components.PgSlider
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.permissions.openAppInfo
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText

/** Settings › Car & account: sign-in, vehicle, car Bluetooth, parked spot, 12V warning. */
@Composable
fun CarAccountSettingsScreen(onBack: () -> Unit, onLogin: () -> Unit, viewModel: SettingsViewModel) {
    SettingsNotices(viewModel)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val location = rememberLocationAccess()
    val bluetooth = rememberBluetoothPermission(viewModel, settings.enabled)

    SettingsPageScaffold(stringResource(R.string.settings_cat_car), onBack) {
        Section(stringResource(R.string.sec_account)) {
            Text(settings.accountEmail ?: stringResource(R.string.set_not_signed_in), style = PorcelainText.body)
            // Tie the buttons to the same signal as the email above so they never disagree.
            val signedIn = extras.signedIn || settings.accountEmail != null
            if (signedIn) {
                Row(horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s2)) {
                    PgButton(stringResource(R.string.set_sign_out), viewModel::signOut, Modifier.weight(1f), ButtonVariant.Secondary)
                    PgButton(stringResource(R.string.set_reload_vehicles), viewModel::loadVehicles, Modifier.weight(1f), ButtonVariant.Tonal)
                }
                PgButton(
                    stringResource(R.string.set_check_creds),
                    viewModel::checkCredentials,
                    Modifier.fillMaxWidth(),
                    ButtonVariant.Tonal,
                    icon = R.drawable.ic_pg_refresh,
                )
            } else {
                PgButton(stringResource(R.string.action_sign_in), onLogin, Modifier.fillMaxWidth())
            }
        }

        Section(stringResource(R.string.sec_vehicle)) {
            if (extras.loadingVehicles) {
                PgProgress()
            } else if (extras.vehicles.isEmpty()) {
                Text(stringResource(R.string.set_no_vehicles), style = PorcelainText.body, color = mutedText)
                PgButton(stringResource(R.string.set_load_vehicles), viewModel::loadVehicles, Modifier.fillMaxWidth(), ButtonVariant.Tonal, icon = R.drawable.ic_pg_car)
            } else {
                extras.vehicles.forEach { v ->
                    SelectableRow(
                        title = v.nickname,
                        subtitle = v.model,
                        selected = settings.vehicleId == v.id,
                        onClick = { viewModel.selectVehicle(v) },
                    )
                }
            }
        }

        Section(stringResource(R.string.sec_car_bt)) {
            Text(
                settings.carBluetoothName?.let { stringResource(R.string.set_car_bt_selected, it) } ?: stringResource(R.string.set_car_bt_pick),
                style = PorcelainText.body,
            )
            PgButton(
                stringResource(R.string.set_refresh_devices),
                // Without Nearby devices Android returns no paired devices: ask first.
                { if (bluetooth.granted) viewModel.refreshDevices() else bluetooth.request() },
                Modifier.fillMaxWidth(),
                ButtonVariant.Tonal,
                icon = R.drawable.ic_pg_bluetooth,
            )
            if (!bluetooth.granted) {
                PermissionNotice(
                    stringResource(R.string.set_bt_perm_needed),
                    stringResource(R.string.perm_allow),
                    bluetooth.request,
                    { openAppInfo(context) },
                )
            }
            extras.pairedDevices.forEach { d ->
                SelectableRow(
                    title = d.name,
                    subtitle = d.mac,
                    selected = settings.carBluetoothMac == d.mac,
                    onClick = { viewModel.selectCarDevice(d) },
                )
            }
        }

        Section(stringResource(R.string.sec_parked)) {
            RowToggle(
                stringResource(R.string.set_remember_title),
                stringResource(R.string.set_remember_sub),
                settings.rememberParkedLocation,
                { on ->
                    viewModel.setRememberParkedLocation(on)
                    if (on && !location.granted) location.request()
                },
                first = true,
            )
            if (settings.rememberParkedLocation && !location.granted) {
                PermissionNotice(
                    stringResource(R.string.set_bg_location_needed),
                    stringResource(R.string.set_bg_location_allow),
                    location.request,
                    { openAppInfo(context) },
                )
            }
        }

        Section(stringResource(R.string.sec_low_volt)) {
            RowToggle(
                stringResource(R.string.set_low_volt_title),
                stringResource(R.string.set_low_volt_sub),
                settings.lowVoltageAlert,
                viewModel::setLowVoltageAlert,
                first = true,
            )
            if (settings.lowVoltageAlert) {
                PgSlider(
                    label = stringResource(R.string.set_low_volt_threshold, settings.lowVoltageThreshold),
                    value = settings.lowVoltageThreshold.toFloat(),
                    onValueChange = { viewModel.setLowVoltageThreshold(it.toInt()) },
                    valueRange = 10f..90f,
                )
            }
        }
    }
}
