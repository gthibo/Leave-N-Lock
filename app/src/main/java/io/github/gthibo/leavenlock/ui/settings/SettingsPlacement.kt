package io.github.gthibo.leavenlock.ui.settings

/** The Settings sub-page each `AppSettings` field lives on (spec 5.5). */
enum class SettingsPage { AUTO_LOCK, CAR_ACCOUNT, NOTIFICATIONS, APP }

/**
 * Where every `AppSettings` field is shown. Keys are `AppSettings` property names.
 *
 * Adding an `AppSettings` field means placing it here and on that page. A test
 * fails if a field is missing from both this map and [NOT_ON_SETTINGS].
 */
val SETTINGS_PLACEMENT: Map<String, SettingsPage> = buildMap {
    listOf(
        "runMode", "requireConfirmationBeforeLock", "useBluetoothTrigger",
        "useActivityRecognition", "useGeofence", "geofenceRadiusMeters",
        "requireWalkAwayConfirmation", "graceSeconds", "dontLockIfOpen", "verifyLock",
        "retryWindowMinutes", "scheduleEnabled", "scheduleStartMinutes", "scheduleEndMinutes",
    ).forEach { put(it, SettingsPage.AUTO_LOCK) }
    listOf(
        "accountEmail", "vehicleId", "vehicleNickname", "carBluetoothMac", "carBluetoothName",
        "rememberParkedLocation", "lowVoltageAlert", "lowVoltageThreshold",
    ).forEach { put(it, SettingsPage.CAR_ACCOUNT) }
    listOf(
        "pinNotification", "showAppBadge", "showNotificationIcon", "showLockNowAction",
        "showStatusInNotification", "notificationFields", "departureSummary", "hapticOnLock",
        "soundOnLock", "customLockSoundUri",
    ).forEach { put(it, SettingsPage.NOTIFICATIONS) }
    listOf(
        "themeMode", "autoRefreshOnOpen", "autoRefreshIntervalMinutes", "demoMode",
    ).forEach { put(it, SettingsPage.APP) }
}

/** `AppSettings` fields that have no Settings page: Home's switch, unused or data-only fields, caches. */
val NOT_ON_SETTINGS: Set<String> = setOf(
    "enabled",
    "dynamicColor",
    "parkedLabel",
    "parkedLat",
    "parkedLng",
    "knownVehicles",
    "onboardingComplete",
)
