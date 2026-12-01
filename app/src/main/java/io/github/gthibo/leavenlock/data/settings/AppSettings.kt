package io.github.gthibo.leavenlock.data.settings

import androidx.annotation.StringRes
import io.github.gthibo.leavenlock.R

/** Whether AutoLock is allowed to actually send lock commands, or just simulate. */
enum class RunMode {
    /** Full flow but NEVER sends a real lock command. Safe for testing. */
    DRY_RUN,
    /** Real lock commands are sent. */
    ARMED,
}

/** Preferred app theme. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** A vehicle previously loaded from the account, cached so the picker survives app restarts. */
data class KnownVehicle(
    val id: String,
    val nickname: String,
    val model: String,
)

/**
 * Pieces of vehicle info the user can show/hide ("Vehicle details"): Home's tiles (see
 * `ui/home/homeTiles`), the widget's status line, and the ongoing notification when "Show vehicle
 * status" is on. [descriptionRes] explains the less obvious ones.
 * ENGINE keeps its name for saved settings and backups; BlueLink's "engine" flag means the car is
 * on (Ready on an EV).
 */
enum class NotificationField(@StringRes val labelRes: Int, @StringRes val descriptionRes: Int? = null) {
    LOCK_STATE(R.string.notif_field_lock_state),
    EV_BATTERY(R.string.notif_field_ev_battery),
    RANGE(R.string.notif_field_range),
    ENGINE(R.string.notif_field_engine, R.string.notif_field_engine_sub),
    TWELVE_VOLT(R.string.notif_field_twelve_volt),
    CLIMATE(R.string.notif_field_climate, R.string.notif_field_climate_sub),
}

/** User-tunable configuration. Persisted via DataStore. */
/**
 * Geofence radius limits. Phone GPS is usually only accurate to about 5-15 m (worse near
 * buildings and in garages), so a smaller radius could "confirm" you left from GPS drift alone.
 * 15 m ≈ 50 ft, 76 m ≈ 250 ft (still reachable on foot inside the 90 s confirm window).
 */
const val GEOFENCE_MIN_M = 15
const val GEOFENCE_MAX_M = 76

/** Metres to feet, rounded to the nearest 10 ft (the slider's step). */
fun metersToDisplayFeet(meters: Int): Int = (Math.round(meters * 3.28084 / 10.0) * 10).toInt()

/** Feet to whole metres, within the geofence limits. */
fun feetToGeofenceMeters(feet: Int): Int =
    Math.round(feet / 3.28084).toInt().coerceIn(GEOFENCE_MIN_M, GEOFENCE_MAX_M)

data class AppSettings(
    val enabled: Boolean = false,
    val runMode: RunMode = RunMode.DRY_RUN,

    // Appearance.
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    // No longer used: LEAVE/LOCK keeps its own palette (dynamic colour off). Kept so older
    // backups and saved settings still load unchanged.
    val dynamicColor: Boolean = true,

    // Notification content the user wants to see.
    val showStatusInNotification: Boolean = true,
    val showLockNowAction: Boolean = true,
    // Pin the ongoing "watching" notification so it re-appears if swiped away.
    val pinNotification: Boolean = true,
    // Home's tiles follow these too, so 12V and Car on / off are on by default to keep those tiles.
    val notificationFields: Set<NotificationField> = setOf(
        NotificationField.LOCK_STATE,
        NotificationField.EV_BATTERY,
        NotificationField.RANGE,
        NotificationField.TWELVE_VOLT,
        NotificationField.ENGINE,
    ),

    // Behaviour toggles.
    val autoRefreshOnOpen: Boolean = true,
    // Periodic background status refresh in minutes (0 = off; min effective 15 via WorkManager).
    val autoRefreshIntervalMinutes: Int = 0,
    val hapticOnLock: Boolean = true,
    val soundOnLock: Boolean = false,
    // Optional custom lock sound (content URI). Null = the built-in EV chime.
    val customLockSoundUri: String? = null,
    val rememberParkedLocation: Boolean = false,

    // Low 12V battery warning.
    val lowVoltageAlert: Boolean = true,
    val lowVoltageThreshold: Int = 40,

    // Show a launcher badge for AutoLock notifications (off by default; the notification suffices).
    val showAppBadge: Boolean = false,

    // Show the AutoLock icon in the status bar. When off, the ongoing notification is minimised
    // (still visible in the shade) so no icon sits in the status bar.
    val showNotificationIcon: Boolean = true,

    // Optional active-hours schedule (minutes from midnight). Supports overnight ranges.
    val scheduleEnabled: Boolean = false,
    val scheduleStartMinutes: Int = 7 * 60,
    val scheduleEndMinutes: Int = 22 * 60,

    // Last place the car was parked (label only), for the status card.
    val parkedLabel: String? = null,
    val parkedLat: Double? = null,
    val parkedLng: Double? = null,

    /** When true, uses the in-memory fake client so the app can be tested without a car/account. */
    val demoMode: Boolean = false,

    // Detection tuning.
    val graceSeconds: Int = 45,
    val useBluetoothTrigger: Boolean = true,
    val useActivityRecognition: Boolean = true,
    // On for new installs: either signal proves you left, and a phone left in the car gives neither.
    val useGeofence: Boolean = true,
    // Stored in metres, shown in feet. Kept within GEOFENCE_MIN_M..GEOFENCE_MAX_M.
    val geofenceRadiusMeters: Int = 25,
    // Only lock if a walk-away signal (Activity Recognition or geofence) confirms you left;
    // otherwise skip instead of proceeding on the Bluetooth disconnect alone. On for new installs:
    // it stops the car locking with the phone still inside.
    val requireWalkAwayConfirmation: Boolean = true,

    // Lock reliability.
    // After locking, re-read the status and re-send once if the car still reports unlocked.
    val verifyLock: Boolean = true,
    // Don't send a lock while a door or window is open (the car can't lock anyway) — warn instead.
    val dontLockIfOpen: Boolean = true,
    // Keep retrying a failed lock (car asleep / temporary 503) for this many minutes (0 = off).
    val retryWindowMinutes: Int = 0,
    // Post a one-shot "departure summary" notification after a lock attempt completes.
    val departureSummary: Boolean = true,

    // The paired car Bluetooth device that signals "in the car".
    val carBluetoothMac: String? = null,
    val carBluetoothName: String? = null,

    // Selected vehicle.
    val vehicleId: String? = null,
    val vehicleNickname: String? = null,

    // Vehicles loaded from the account (cached so the Settings picker persists offline).
    val knownVehicles: List<KnownVehicle> = emptyList(),

    // Account (non-secret parts only; tokens live in SecureStore).
    val accountEmail: String? = null,

    // First-run onboarding wizard shown until completed.
    val onboardingComplete: Boolean = false,

    val requireConfirmationBeforeLock: Boolean = false,
) {
    val isConfigured: Boolean
        get() = accountEmail != null && vehicleId != null

    /** True if the current minute-of-day falls within the active-hours window. */
    fun isWithinSchedule(nowMinutes: Int): Boolean {
        if (!scheduleEnabled) return true
        return if (scheduleStartMinutes <= scheduleEndMinutes) {
            nowMinutes in scheduleStartMinutes until scheduleEndMinutes
        } else {
            // Overnight window, e.g. 22:00 → 06:00.
            nowMinutes >= scheduleStartMinutes || nowMinutes < scheduleEndMinutes
        }
    }
}
