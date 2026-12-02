package io.github.gthibo.leavenlock.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import io.github.gthibo.leavenlock.data.settings.ThemeMode
import io.github.gthibo.leavenlock.ui.components.ButtonVariant
import io.github.gthibo.leavenlock.ui.components.PgButton
import io.github.gthibo.leavenlock.ui.components.PgChoiceRow
import io.github.gthibo.leavenlock.ui.components.PgRadio
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.permissions.openAppInfo
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText

/** Settings › App: theme, status updates, demo mode, keeping it running, backup. */
@Composable
fun AppSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel) {
    SettingsNotices(viewModel)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Backup: pick a destination file (export) / a file to restore.
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportToUri)
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::restoreFromUri)
    }

    SettingsPageScaffold(stringResource(R.string.settings_cat_app), onBack) {
        Section(stringResource(R.string.sec_appearance)) {
            GroupTitle(stringResource(R.string.set_theme))
            ThemeMode.entries.forEach { mode ->
                PgRadio(
                    label = stringResource(
                        when (mode) {
                            ThemeMode.SYSTEM -> R.string.set_theme_system
                            ThemeMode.LIGHT -> R.string.set_theme_light
                            ThemeMode.DARK -> R.string.set_theme_dark
                        },
                    ),
                    selected = settings.themeMode == mode,
                    onClick = { viewModel.setThemeMode(mode) },
                )
            }
        }

        Section(stringResource(R.string.sec_status_updates)) {
            RowToggle(
                stringResource(R.string.set_auto_refresh_open_title),
                stringResource(R.string.set_auto_refresh_open_sub),
                settings.autoRefreshOnOpen,
                viewModel::setAutoRefreshOnOpen,
                first = true,
            )
            GroupTitle(stringResource(R.string.set_bg_check_title), stringResource(R.string.set_bg_check_sub))
            PgChoiceRow(
                options = listOf(
                    0 to stringResource(R.string.set_off),
                    15 to stringResource(R.string.set_15m),
                    30 to stringResource(R.string.set_30m),
                    60 to stringResource(R.string.set_60m),
                ),
                selected = settings.autoRefreshIntervalMinutes,
                onSelect = viewModel::setAutoRefreshInterval,
            )
        }

        Section(stringResource(R.string.sec_demo)) {
            RowToggle(
                title = stringResource(R.string.set_demo_title),
                subtitle = stringResource(R.string.set_demo_sub),
                checked = settings.demoMode,
                onCheckedChange = viewModel::setDemoMode,
                first = true,
            )
        }

        Section(stringResource(R.string.sec_keep_running)) {
            Text(stringResource(R.string.set_keep_intro), style = PorcelainText.body)
            Text(stringResource(R.string.set_keep_tips), style = PorcelainText.bodySm, color = mutedText)
            Row(horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s2)) {
                PgButton(stringResource(R.string.set_battery_settings), { openBatterySettings(context) }, Modifier.weight(1f), ButtonVariant.Tonal)
                PgButton(stringResource(R.string.set_app_info), { openAppInfo(context) }, Modifier.weight(1f), ButtonVariant.Secondary)
            }
        }

        Section(stringResource(R.string.sec_backup)) {
            Text(stringResource(R.string.set_backup_intro), style = PorcelainText.body)
            PgButton(stringResource(R.string.set_backup_export_app), viewModel::exportToAppFolder, Modifier.fillMaxWidth(), ButtonVariant.Tonal)
            PgButton(
                stringResource(R.string.set_backup_export_custom),
                { exportPicker.launch(viewModel.suggestedBackupFileName()) },
                Modifier.fillMaxWidth(),
                ButtonVariant.Secondary,
            )
            PgButton(
                stringResource(R.string.set_backup_restore),
                { restorePicker.launch(arrayOf("application/json", "application/octet-stream", "text/*")) },
                Modifier.fillMaxWidth(),
                ButtonVariant.Secondary,
            )
        }
    }
}
