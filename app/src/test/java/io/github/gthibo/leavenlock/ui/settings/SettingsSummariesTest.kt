package io.github.gthibo.leavenlock.ui.settings

import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.data.settings.AppSettings
import io.github.gthibo.leavenlock.data.settings.RunMode
import io.github.gthibo.leavenlock.data.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSummariesTest {
    private fun p(res: Int, vararg args: Any) = SummaryPart(res, args.toList())

    private val carSet = AppSettings(
        accountEmail = "x", vehicleId = "v", vehicleNickname = "2027 IONIQ 5", carBluetoothMac = "m",
    )

    @Test fun autoLock_defaults() = assertEquals(
        listOf(p(R.string.sum_signals_both), p(R.string.sum_grace, 45), p(R.string.sum_all_day)),
        autoLockSummary(AppSettings()),
    )

    @Test fun autoLock_walkingOnly() =
        assertEquals(p(R.string.sum_signals_walking), autoLockSummary(AppSettings(useGeofence = false)).first())

    @Test fun autoLock_geofenceOnly() =
        assertEquals(p(R.string.sum_signals_geofence), autoLockSummary(AppSettings(useActivityRecognition = false)).first())

    @Test fun autoLock_btOnly() = assertEquals(
        p(R.string.sum_signals_bt_only),
        autoLockSummary(
            AppSettings(useActivityRecognition = false, useGeofence = false, requireWalkAwayConfirmation = false),
        ).first(),
    )

    @Test fun autoLock_requiredNoSignal() = assertEquals(
        listOf(p(R.string.sum_no_signal)),
        autoLockSummary(AppSettings(useActivityRecognition = false, useGeofence = false)),
    )

    @Test fun autoLock_btTriggerOff() =
        assertEquals(p(R.string.sum_bt_trigger_off), autoLockSummary(AppSettings(useBluetoothTrigger = false)).first())

    @Test fun autoLock_setHours() =
        assertEquals(p(R.string.sum_set_hours), autoLockSummary(AppSettings(scheduleEnabled = true)).last())

    @Test fun car_allSet() = assertEquals(
        listOf(p(R.string.sum_plain, "2027 IONIQ 5"), p(R.string.sum_all_set)),
        carAccountSummary(carSet, signedIn = true),
    )

    @Test fun car_noNickname() = assertEquals(
        listOf(p(R.string.sum_car_selected), p(R.string.sum_all_set)),
        carAccountSummary(carSet.copy(vehicleNickname = null), signedIn = true),
    )

    @Test fun car_notSignedIn() = assertEquals(
        listOf(p(R.string.sum_not_signed_in), p(R.string.sum_pick_bt)),
        carAccountSummary(AppSettings(), signedIn = false),
    )

    @Test fun car_signedInNoCar() = assertEquals(
        listOf(p(R.string.sum_no_car)),
        carAccountSummary(carSet.copy(vehicleId = null), signedIn = true),
    )

    @Test fun notif_defaults() = assertEquals(
        listOf(p(R.string.sum_pinned), p(R.string.sum_sound_off), p(R.string.sum_vibrate_on)),
        notificationsSummary(AppSettings(), true),
    )

    @Test fun notif_blocked() =
        assertEquals(listOf(p(R.string.sum_notif_blocked)), notificationsSummary(AppSettings(), false))

    @Test fun app_defaults() = assertEquals(
        listOf(p(R.string.sum_theme_system), p(R.string.sum_autocheck_off)),
        appSummary(AppSettings()),
    )

    @Test fun app_darkEvery30() = assertEquals(
        listOf(p(R.string.sum_theme_dark), p(R.string.sum_autocheck, 30)),
        appSummary(AppSettings(themeMode = ThemeMode.DARK, autoRefreshIntervalMinutes = 30)),
    )

    @Test fun app_demo() = assertEquals(
        listOf(p(R.string.sum_demo_on), p(R.string.sum_theme_light)),
        appSummary(AppSettings(demoMode = true, themeMode = ThemeMode.LIGHT)),
    )

    @Test fun mode_armed() = assertEquals(
        ModeStrip(R.string.set_armed, R.string.settings_mode_armed_sub), modeStrip(RunMode.ARMED, demoMode = false),
    )

    @Test fun mode_dryRun() = assertEquals(
        ModeStrip(R.string.set_dry_run, R.string.settings_mode_dry_sub), modeStrip(RunMode.DRY_RUN, demoMode = false),
    )

    @Test fun mode_armed_demo() = assertEquals(
        ModeStrip(R.string.set_armed, R.string.settings_mode_demo_sub), modeStrip(RunMode.ARMED, demoMode = true),
    )

    @Test fun mode_dryRun_demo() = assertEquals(
        ModeStrip(R.string.set_dry_run, R.string.settings_mode_demo_sub), modeStrip(RunMode.DRY_RUN, demoMode = true),
    )

    @Test fun atMostThreeParts() {
        val lists = listOf(
            autoLockSummary(AppSettings()),
            autoLockSummary(AppSettings(scheduleEnabled = true, useBluetoothTrigger = false)),
            carAccountSummary(carSet, true),
            carAccountSummary(AppSettings(), false),
            carAccountSummary(carSet.copy(vehicleId = null, carBluetoothMac = null), true),
            notificationsSummary(AppSettings(), true),
            notificationsSummary(AppSettings(), false),
            appSummary(AppSettings()),
            appSummary(AppSettings(demoMode = true)),
        )
        lists.forEach { assertTrue(it.size <= 3) }
    }
}
