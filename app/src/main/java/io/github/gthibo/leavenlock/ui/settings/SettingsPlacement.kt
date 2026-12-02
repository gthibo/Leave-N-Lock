package io.github.gthibo.leavenlock.ui.settings

/** The Settings sub-page each `AppSettings` field lives on (spec 5.5). */
enum class SettingsPage { AUTO_LOCK, CAR_ACCOUNT, NOTIFICATIONS, APP }

/** The placement table as pairs, so a test can detect a field listed under two pages. */
internal val SETTINGS_PLACEMENT_ENTRIES: List<Pair<String, SettingsPage>> = buildList {
    listOf(
        "runMode", "requireConfirmationBeforeLock", "useBluetoothTrigger",
        "useActivityRecognition", "useGeofence", "geofenceRadiusMeters",
        "requireWalkAwayConfirmation", "graceSeconds", "dontLockIfOpen", "verifyLock",
        "retryWindowMinutes", "scheduleEnabled", "scheduleStartMinutes", "scheduleEndMinutes",
    ).forEach { add(it to SettingsPage.AUTO_LOCK) }
    listOf(
        "accountEmail", "vehicleId", "vehicleNickname", "carBluetoothMac", "carBluetoothName",
        "rememberParkedLocation", "lowVoltageAlert", "lowVoltageThreshold",
    ).forEach { add(it to SettingsPage.CAR_ACCOUNT) }
    listOf(
        "pinNotification", "showAppBadge", "showNotificationIcon", "showLockNowAction",
        "showStatusInNotification", "notificationFields", "departureSummary", "hapticOnLock",
        "soundOnLock", "customLockSoundUri",
    ).forEach { add(it to SettingsPage.NOTIFICATIONS) }
    listOf(
        "themeMode", "autoRefreshOnOpen", "autoRefreshIntervalMinutes", "demoMode",
    ).forEach { add(it to SettingsPage.APP) }
}

/**
 * Where every `AppSettings` field is shown. Keys are `AppSettings` property names.
 *
 * Adding an `AppSettings` field means placing it here and on that page. A test
 * fails if a field is missing from both this map and [NOT_ON_SETTINGS].
 *
 * This table is a checklist used by tests and the device check; the pages don't read it.
 */
val SETTINGS_PLACEMENT: Map<String, SettingsPage> = SETTINGS_PLACEMENT_ENTRIES.toMap()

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
