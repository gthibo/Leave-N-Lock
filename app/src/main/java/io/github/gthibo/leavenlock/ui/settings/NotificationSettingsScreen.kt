package io.github.gthibo.leavenlock.ui.settings

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.data.settings.NotificationField
import io.github.gthibo.leavenlock.ui.components.ButtonVariant
import io.github.gthibo.leavenlock.ui.components.PgButton
import io.github.gthibo.leavenlock.ui.components.SwitchRow
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.permissions.openAppInfo
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText

/** Settings › Notifications & sounds: the status notification and what happens after a lock. */
@Composable
fun NotificationSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel) {
    SettingsNotices(viewModel)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notifications = rememberNotificationPermission(settings.enabled)

    // Ringtone/sound picker for the custom lock sound.
    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            viewModel.setCustomLockSoundUri(uri?.toString())
        }
    }

    SettingsPageScaffold(stringResource(R.string.settings_cat_notifications), onBack) {
        if (!notifications.granted) {
            PermissionNotice(
                stringResource(R.string.set_notif_perm_needed),
                stringResource(R.string.perm_allow),
                notifications.request,
                { openAppInfo(context) },
            )
        }
        Section(stringResource(R.string.sec_notification)) {
            RowToggle(
                title = stringResource(R.string.set_pin_title),
                subtitle = stringResource(R.string.set_pin_sub),
                checked = settings.pinNotification,
                onCheckedChange = viewModel::setPinNotification,
                first = true,
            )
            RowToggle(
                title = stringResource(R.string.set_badge_title),
                subtitle = stringResource(R.string.set_badge_sub),
                checked = settings.showAppBadge,
                onCheckedChange = viewModel::setShowAppBadge,
            )
            RowToggle(
                title = stringResource(R.string.set_notif_icon_title),
                subtitle = stringResource(R.string.set_notif_icon_sub),
                checked = settings.showNotificationIcon,
                onCheckedChange = viewModel::setShowNotificationIcon,
            )
            RowToggle(
                title = stringResource(R.string.set_locknow_title),
                subtitle = stringResource(R.string.set_locknow_sub),
                checked = settings.showLockNowAction,
                onCheckedChange = viewModel::setShowLockNowAction,
            )
            RowToggle(
                title = stringResource(R.string.set_showstatus_title),
                subtitle = stringResource(R.string.set_showstatus_sub),
                checked = settings.showStatusInNotification,
                onCheckedChange = viewModel::setShowStatusInNotification,
            )
            // Always shown: Home and the widget use these details even with the notification line off.
            GroupTitle(
                stringResource(R.string.set_show_details),
                subtitle = stringResource(R.string.set_show_details_sub),
            )
            NotificationField.entries.forEach { field ->
                SwitchRow(
                    title = stringResource(field.labelRes),
                    description = field.descriptionRes?.let { stringResource(it) },
                    checked = field in settings.notificationFields,
                    onCheckedChange = { viewModel.toggleNotificationField(field, it) },
                )
            }
        }

        Section(stringResource(R.string.sec_after_lock)) {
            RowToggle(
                stringResource(R.string.set_departure_title),
                stringResource(R.string.set_departure_sub),
                settings.departureSummary,
                viewModel::setDepartureSummary,
                first = true,
            )
            RowToggle(
                stringResource(R.string.set_vibrate_title),
                stringResource(R.string.set_vibrate_sub),
                settings.hapticOnLock,
                viewModel::setHapticOnLock,
            )
            RowToggle(
                stringResource(R.string.set_sound_title),
                stringResource(R.string.set_sound_sub),
                settings.soundOnLock,
                viewModel::setSoundOnLock,
            )
            if (settings.soundOnLock) {
                val soundLabel = remember(settings.customLockSoundUri) {
                    settings.customLockSoundUri?.let { uriStr ->
                        runCatching {
                            RingtoneManager.getRingtone(context, Uri.parse(uriStr))?.getTitle(context)
                        }.getOrNull()
                    }
                }
                Text(
                    stringResource(R.string.set_sound_current, soundLabel ?: stringResource(R.string.set_sound_default)),
                    style = PorcelainText.bodySm,
                    color = mutedText,
                )
                val pickTitle = stringResource(R.string.set_sound_pick_title)
                Row(horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s2)) {
                    PgButton(stringResource(R.string.set_sound_choose), modifier = Modifier.weight(1f), variant = ButtonVariant.Tonal, onClick = {
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, pickTitle)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            settings.customLockSoundUri?.let {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it))
                            }
                        }
                        soundPicker.launch(intent)
                    })
                    if (settings.customLockSoundUri != null) {
                        PgButton(stringResource(R.string.set_sound_use_default), { viewModel.setCustomLockSoundUri(null) }, Modifier.weight(1f), ButtonVariant.Secondary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s2)) {
                    PgButton(stringResource(R.string.set_sound_test), { viewModel.testLockSound() }, Modifier.weight(1f), ButtonVariant.Tonal)
                    PgButton(stringResource(R.string.set_sound_play_default), { viewModel.playDefaultSound() }, Modifier.weight(1f), ButtonVariant.Secondary)
                }
            }
        }
    }
}
