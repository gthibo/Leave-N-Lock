package io.github.gthibo.leavenlock.ui.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.data.settings.AppSettings
import io.github.gthibo.leavenlock.data.settings.RunMode
import io.github.gthibo.leavenlock.data.settings.ThemeMode

/** One piece of a category's one-line summary: a string resource and its format args. */
data class SummaryPart(@StringRes val res: Int, val args: List<Any> = emptyList())

const val SUMMARY_SEPARATOR = " · "

/** Text for the strip at the top of Settings that shows the run mode. */
data class ModeStrip(@StringRes val title: Int, @StringRes val subtitle: Int)

fun modeStrip(mode: RunMode): ModeStrip = when (mode) {
    RunMode.ARMED -> ModeStrip(R.string.set_armed, R.string.settings_mode_armed_sub)
    RunMode.DRY_RUN -> ModeStrip(R.string.set_dry_run, R.string.settings_mode_dry_sub)
}

/**
 * Up to three parts: walk-away signals, grace wait, schedule. When no walk-away signal is left
 * but one is required, every run skips, so grace and schedule don't matter and only that is shown.
 */
fun autoLockSummary(s: AppSettings): List<SummaryPart> {
    val first = when {
        !s.useBluetoothTrigger -> R.string.sum_bt_trigger_off
        s.requireWalkAwayConfirmation && !s.useActivityRecognition && !s.useGeofence -> R.string.sum_no_signal
        s.useActivityRecognition && s.useGeofence -> R.string.sum_signals_both
        s.useActivityRecognition -> R.string.sum_signals_walking
        s.useGeofence -> R.string.sum_signals_geofence
        else -> R.string.sum_signals_bt_only
    }
    if (first == R.string.sum_no_signal) return listOf(SummaryPart(first))
    return listOf(
        SummaryPart(first),
        SummaryPart(R.string.sum_grace, listOf(s.graceSeconds)),
        SummaryPart(if (s.scheduleEnabled) R.string.sum_set_hours else R.string.sum_all_day),
    )
}

/** Lists what is missing; when nothing is, shows the car (nickname or "Car selected") and "all set". */
fun carAccountSummary(s: AppSettings, signedIn: Boolean): List<SummaryPart> {
    val gaps = buildList {
        if (!signedIn) add(SummaryPart(R.string.sum_not_signed_in))
        if (signedIn && s.vehicleId == null) add(SummaryPart(R.string.sum_no_car))
        if (s.carBluetoothMac == null) add(SummaryPart(R.string.sum_pick_bt))
    }
    if (gaps.isNotEmpty()) return gaps
    val nickname = s.vehicleNickname
    return listOf(
        if (nickname != null) SummaryPart(R.string.sum_plain, listOf(nickname)) else SummaryPart(R.string.sum_car_selected),
        SummaryPart(R.string.sum_all_set),
    )
}

fun notificationsSummary(s: AppSettings, notificationsAllowed: Boolean): List<SummaryPart> {
    if (!notificationsAllowed) return listOf(SummaryPart(R.string.sum_notif_blocked))
    return listOf(
        SummaryPart(if (s.pinNotification) R.string.sum_pinned else R.string.sum_not_pinned),
        SummaryPart(if (s.soundOnLock) R.string.sum_sound_on else R.string.sum_sound_off),
        SummaryPart(if (s.hapticOnLock) R.string.sum_vibrate_on else R.string.sum_vibrate_off),
    )
}

fun appSummary(s: AppSettings): List<SummaryPart> {
    val theme = SummaryPart(
        when (s.themeMode) {
            ThemeMode.SYSTEM -> R.string.sum_theme_system
            ThemeMode.LIGHT -> R.string.sum_theme_light
            ThemeMode.DARK -> R.string.sum_theme_dark
        },
    )
    if (s.demoMode) return listOf(SummaryPart(R.string.sum_demo_on), theme)
    val check = if (s.autoRefreshIntervalMinutes == 0) {
        SummaryPart(R.string.sum_autocheck_off)
    } else {
        SummaryPart(R.string.sum_autocheck, listOf(s.autoRefreshIntervalMinutes))
    }
    return listOf(theme, check)
}

@Composable
fun summaryText(parts: List<SummaryPart>): String =
    parts.map { stringResource(it.res, *it.args.toTypedArray()) }.joinToString(SUMMARY_SEPARATOR)
