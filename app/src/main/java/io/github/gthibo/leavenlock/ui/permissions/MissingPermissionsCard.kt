package io.github.gthibo.leavenlock.ui.permissions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.ui.components.ButtonVariant
import io.github.gthibo.leavenlock.ui.components.PgButton
import io.github.gthibo.leavenlock.ui.components.PgCard
import io.github.gthibo.leavenlock.ui.components.PgIcon
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.theme.porcelain.Porcelain
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText

/** The Home-warning permissions ([AppPermission.warnOnHome]) that are off, and a way to ask again. */
class MissingPermissions(val missing: List<AppPermission>, val request: () -> Unit)

/** Tracks Nearby devices + Notifications; updates when the user returns from a dialog or App info. */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun rememberMissingPermissions(): MissingPermissions {
    val watched = AppPermission.applicable().filter { it.warnOnHome }
    val state = rememberMultiplePermissionsState(watched.map { it.permission })
    val missing = watched.filter { p -> state.permissions.none { it.permission == p.permission && it.status.isGranted } }
    return MissingPermissions(missing) { state.launchMultiplePermissionRequest() }
}

/**
 * Home's warning while Nearby devices (Bluetooth) or Notifications is off: says what breaks and
 * asks again. "Open App info" covers the case where Android has stopped showing the request.
 */
@Composable
fun MissingPermissionsCard(state: MissingPermissions) {
    val context = LocalContext.current
    PgCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s3)) {
            PgIcon(state.missing.first().iconRes, contentDescription = null, tint = Porcelain.colors.warn)
            Text(stringResource(R.string.home_perm_missing_title), style = PorcelainText.heading3, modifier = Modifier.weight(1f))
        }
        state.missing.forEach { p ->
            Text(
                stringResource(if (p == AppPermission.BLUETOOTH) R.string.home_perm_missing_bt else R.string.home_perm_missing_notif),
                style = PorcelainText.body,
                color = mutedText,
            )
        }
        PgButton(stringResource(R.string.perm_allow), state.request, Modifier.fillMaxWidth())
        PgButton(stringResource(R.string.perm_app_info), { openAppInfo(context) }, Modifier.fillMaxWidth(), ButtonVariant.Ghost)
    }
}
