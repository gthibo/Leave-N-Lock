package io.github.gthibo.leavenlock.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.gthibo.leavenlock.BuildConfig
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.ui.components.CardTone
import io.github.gthibo.leavenlock.ui.components.Eyebrow
import io.github.gthibo.leavenlock.ui.components.NavRow
import io.github.gthibo.leavenlock.ui.components.PgCard
import io.github.gthibo.leavenlock.ui.components.PgIcon
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.permissions.AppPermission
import io.github.gthibo.leavenlock.ui.permissions.rememberMissingPermissions
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText

/** Settings overview: the run mode, the four categories with one-line summaries, and More. */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAutoLock: () -> Unit,
    onOpenCar: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenApp: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit,
    viewModel: SettingsViewModel,
) {
    SettingsNotices(viewModel)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    // Same rules as the Account section and Home's permission card.
    val signedIn = extras.signedIn || settings.accountEmail != null
    val notificationsAllowed = AppPermission.NOTIFICATIONS !in rememberMissingPermissions().missing

    SettingsPageScaffold(stringResource(R.string.settings_title), onBack) {
        val mode = modeStrip(settings.runMode, settings.demoMode)
        PgCard(tone = CardTone.Hero, cut = 24.dp) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onOpenAutoLock),
                horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(mode.title), style = PorcelainText.heading2)
                    Text(stringResource(mode.subtitle), style = PorcelainText.bodySm, color = mutedText)
                }
                Text(stringResource(R.string.settings_mode_change), style = PorcelainText.bodyStrong)
                PgIcon(R.drawable.ic_pg_arrow_right, null, size = 16.dp)
            }
        }

        Eyebrow(stringResource(R.string.settings_title))
        PgCard(contentPadding = PaddingValues(horizontal = PorcelainSpace.s5), spacing = 0.dp) {
            NavRow(
                stringResource(R.string.settings_cat_auto_lock),
                onOpenAutoLock,
                summary = summaryText(autoLockSummary(settings)),
                icon = R.drawable.ic_pg_lock,
                divider = false,
            )
            NavRow(
                stringResource(R.string.settings_cat_car),
                onOpenCar,
                summary = summaryText(carAccountSummary(settings, signedIn)),
                icon = R.drawable.ic_pg_car,
            )
            NavRow(
                stringResource(R.string.settings_cat_notifications),
                onOpenNotifications,
                summary = summaryText(notificationsSummary(settings, notificationsAllowed)),
                icon = R.drawable.ic_pg_bolt,
            )
            NavRow(
                stringResource(R.string.settings_cat_app),
                onOpenApp,
                summary = summaryText(appSummary(settings)),
                icon = R.drawable.ic_pg_sliders,
            )
        }

        Eyebrow(stringResource(R.string.settings_group_more))
        PgCard(contentPadding = PaddingValues(horizontal = PorcelainSpace.s5), spacing = 0.dp) {
            NavRow(stringResource(R.string.activity_title), onOpenActivity, divider = false)
            NavRow(stringResource(R.string.stats_title), onOpenDiagnostics, summary = stringResource(R.string.settings_more_diag_sub))
            NavRow(stringResource(R.string.sec_help), onOpenHelp)
            NavRow(
                stringResource(R.string.sec_about),
                onOpenAbout,
                summary = stringResource(R.string.settings_more_about_sub, BuildConfig.VERSION_NAME),
            )
        }
    }
}
