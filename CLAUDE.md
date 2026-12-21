# CLAUDE.md — Leave-N-Lock (US BlueLink auto-locker)

> **This file is the source of truth for how this codebase is built and must be kept
> up to date.** Whenever you change architecture, conventions, dependencies, the
> detection flow, or the BlueLink client, update the relevant section in the SAME
> change. Treat drift between code and this file as a bug.

Leave-N-Lock is a US-only, English-only fork of [i5-AutoLock](https://github.com/Vel-San/i5-AutoLock)
by Vel-San (MIT). Credit for the original app, design and detection engine is Vel-San's.

## 1. Mission (do not scope-creep)
One job: **automatically detect that the user has left their (unlocked) Hyundai and lock it via
the Hyundai BlueLink (US) API.** Tested on an Ioniq 5; other BlueLink-enabled US Hyundais may
work. Everything else exists only to make that reliable, private, and effortless. No trip
logging, multi-user, cloud, or analytics. Kia, Genesis and non-US regions are out of scope.

## 2. Tech stack
- 100% Kotlin, JDK 17, `minSdk 26`, `compileSdk 37.1` (`release(37) { minorApiLevel = 1 }`;
  Compose 1.13 needs it), `targetSdk 37`. Toolchain: Gradle 9.9.3,
  AGP 9.5.3, Kotlin 2.4.21, KSP 2.3.14, Hilt 2.60.1, Ktor 3.6.1, OkHttp 5.5.1.
  Target rules in force: edge-to-edge can't be opted out (we never did); predictive back is on
  (`onBackPressed`/`KEYCODE_BACK` are not delivered: use Compose/`OnBackPressedDispatcher` only);
  orientation/resize locks are ignored on sw ≥ 600dp (set none); certificate transparency is on
  by default (the Hyundai host's Sectigo cert carries 3 SCTs); widget `RemoteViews` bitmap memory
  is capped (the widget uses no bitmaps — keep it that way). **Background-audio hardening
  (Android 17):** the app must never play audio itself from `AutoLockService` — it's usually
  started from the background (Bluetooth/geofence receivers, boot, sticky restart) without
  while-in-use rights, so `AudioTrack`/`Ringtone`/`MediaPlayer` there is silently muted. Sounds
  during a run go through `service/SoundCues` (notification-channel sounds, played by the system);
  direct playback is only for previews while an activity is visible.
- UI: Jetpack Compose + Material 3, themed with the **Porcelain Grid** design system
  (`ui/theme/porcelain/`, see §6b). Dynamic colour is **off**; the user picks System default /
  Light / Dark. Fonts are bundled in `res/font/`. No XML layouts (except the widget).
- DI: Hilt. Async: Coroutines + Flow. HTTP: Ktor (OkHttp engine) + kotlinx.serialization.
- Storage: DataStore (settings); `SecureStore` = plain prefs + AES-256-GCM under an Android
  Keystore key (PIN + US sign-in).
- Background: Foreground Service (`connectedDevice`) + BroadcastReceivers. WorkManager via Hilt.
- Build: Gradle version catalog (`gradle/libs.versions.toml`), KSP (never kapt). AGP 9's
  built-in Kotlin compiles the app: `app/build.gradle.kts` does **not** apply
  `org.jetbrains.kotlin.android` (the root keeps it `apply false` only to pin KGP 2.4.21, which
  must match the compose/serialization plugins). Compiler settings go in the top-level
  `kotlin { compilerOptions { … } }` block (`kotlinOptions` is gone). Generated sources/assets
  go through the Variant API (`androidComponents.onVariants { sources.… }`), not `sourceSets`
  with a Provider: see `SyncChangelogAsset`, which bundles `CHANGELOG.md` as an asset.
  `hiltViewModel` comes from `androidx.hilt.lifecycle.viewmodel.compose`.
- App id / namespace / Kotlin package: `io.github.gthibo.leavenlock`. Strings: English only
  (`res/values/strings.xml`).

## 3. Package map (`app/src/main/java/io/github/gthibo/leavenlock`)
- `data/settings/` — `AppSettings`, `SettingsRepository` (DataStore). All non-secret prefs.
- `data/secure/` — `SecureStore`: BlueLink PIN + US email/password, encrypted. **Never log them.**
  `SecretCipher` (AES-GCM, AAD = key name), `KeystoreKey` (Keystore alias `leavenlock_secure_v1`),
  `OldSecureStore` / `OldSecureStoreFile` (deletes the pre-0.3.0 `autolock_secure` file and its
  master key without reading them; no security-crypto).
- `data/device/` — `BluetoothDevices` (bonded devices for the car picker).
- `data/location/` — `LocationHelper` (fresh, accurate fix + reverse-geocoded parked label),
  pure `FixRules` / `FixQuality` (which fix to use: fresh ≤ `MAX_FIX_AGE_MS` 5 s, "good enough"
  ≤ `GOOD_ACCURACY_METERS` 50 m, else the most accurate). Every read goes through
  `accurateFix(gpsWaitMs)`: `CurrentLocationRequest` with `PRIORITY_HIGH_ACCURACY`, max update
  age 5 s, duration = the GPS wait; if missing or > 50 m, one balanced-power request (5 s, same
  max age), then `FixRules.best`. Never the plain `getCurrentLocation(priority, token)`: its
  defaults accept a fix up to 60 s old (from while still driving). GPS waits: parked spot 20 s,
  geofence centre at connect 5 s (`BluetoothStateReceiver`, under `goAsync()`), confirm-window
  start 8 s (default), walk-away polls 3 s (`GEO_POLL_GPS_WAIT_MS`).
  It runs from the background (Bluetooth trigger), so it needs `ACCESS_BACKGROUND_LOCATION`; the
  service's `connectedDevice` type grants no location. Settings asks for it when "Remember parked
  location" (Car & account) or "Geofence confirmation" (Auto-lock) is turned on
  (`rememberLocationAccess` + `PermissionNotice` in `ui/settings/SettingsParts.kt`). The geocode is
  bounded (`GEOCODE_TIMEOUT_MS`) and handles `GeocodeListener.onError`, so it can't stall a run.
- `data/detection/` — `ActivityRecognitionManager`, `GeofenceManager`.
- `data/status/` — `StatusCache` (last full status; the single source for the Home card, widget
  and notification). Save command results with `saveStatus(…, fromCommand = true)`: for
  `CachedStatus.COMMAND_HOLD_MS` (30 min) a plain read the car reported before that command, or
  with no report time, keeps the command's lock/door state (`CachedStatus.after`). The cache holds
  one vehicle; `clear()` on vehicle switch.
- `data/metrics/` — `ApiMetrics` (persisted telemetry: op name, duration, outcome only).
- `data/log/` — `FileActivityLogStore` (the Activity log saved as `files/activity_log.json`, temp-file-then-rename, newest 500; implements `domain/ActivityLogStore`).
- `data/backup/` — `BackupManager` (non-secret settings export/restore).
- `data/sound/` — `EvChime` (pure synth; source of `res/raw/chime_lock.wav` / `chime_start.wav`,
  `EvChimeTest` checks and regenerates them), `Wav`, `LockSound` (sound URIs + in-app previews).
- `data/bluelink/` — `BlueLinkClient` (interface), `BlueLinkProvider` (demo → fake, else US),
  `MeteredBlueLinkClient` (times every call into `ApiMetrics`), `CertPins`, `model/`.
  - `us/` — `UsBlueLinkClient` + `UsCredentialStore` (see §4b).
  - `fake/` — `FakeBlueLinkClient` for demo mode and tests.
- `domain/` — `detection/` (`DetectionState`, `DetectionEvent`, pure `LockStateMachine`),
  `usecase/LockPolicy` (pure `decide()`), `AutoLockController` (timers + side effects),
  `ActivityLog` (each `LogEntry` has an optional `runId` + `outcome` flag; kept on the phone through `ActivityLogStore` / `data/log/FileActivityLogStore`, newest 500), pure
  `activityItems()` (groups a run's lines into one `ActivityItem.Run` for Home), `RunTrigger`
  (what started a run; its message is the run's first line), `StatusSummary`, `ManualCommandLog` (pure `manualCommandLogLine`: the Activity-log
  line for Home's lock/unlock).
- `service/` — `AutoLockService` (foreground, watch mode; every start goes through pure
  `serviceStart()` in `ServiceStart.kt`: no `startForegroundService` without Nearby devices),
  `AutoLockNotification`, `NotificationChannels`,
  `SoundCues` (start/lock sounds as short self-removing notifications; `SoundChannelIds` names the
  channels: `sound_start_v1`, `sound_lock_default` or `sound_lock_c<hash>` per custom sound).
- `receiver/` — Bluetooth (primary trigger), boot, geofence, activity-transition receivers.
- `tile/`, `widget/` (`AutoLockWidget`, pure `widgetActionFor` → `WidgetAction`),
  `work/StatusRefreshWorker`, `di/AppModule`.
- `ui/` — Compose: `home/`, `activity/` (`ActivityPresentation` pure `rowText`/`dayGroups`, `ActivityRow`
  `ActivityItemRow`, `ActivityScreen` + `ActivityViewModel`: the full log by day with Copy / Share /
  Clear), `settings/` (overview `SettingsScreen`: run-mode strip, four category rows with one-line
  summaries, More; plus `AutoLockSettingsScreen`, `CarAccountSettingsScreen`,
  `NotificationSettingsScreen`, `AppSettingsScreen`, all under the `settings_graph` nav graph
  (routes `settings`, `settings/auto_lock`, `settings/car`, `settings/notifications`,
  `settings/app`) sharing one `SettingsViewModel` scoped to the graph entry; `SettingsParts`: the
  shared `SettingsPageScaffold`, `SettingsNotices`, `PermissionNotice`, `PermissionAccess` and the
  `remember*Permission` / `rememberLocationAccess` helpers; pure `SettingsSummaries` (one-line
  category summaries, ≤ 35 chars, `SummaryLengthTest`; `modeStrip`) and `SettingsPlacement`
  (`SETTINGS_PLACEMENT`: every `AppSettings` field's page, or `NOT_ON_SETTINGS`;
  `SettingsPlacementTest`)), `login/`, `stats/` (the Diagnostics screen: session, rate limiting, totals,
  recent API calls; pure `commandModeLabel`), `help/`, `about/`, `onboarding/`,
  `permissions/` (`AppPermission`: the runtime permissions in welcome-page order with reason and
  need strings, `applicable(sdk)`; `openAppInfo`; `MissingPermissionsCard` +
  `rememberMissingPermissions` for Home. No gate in front of the app: `PermissionGate` is gone),
  `components/` (`Porcelain.kt`: the shared design pieces — `PgCard`, `PgButton`,
  `PgSwitch`, `PgRadio`, `PgSlider`, `PgLabel`, `SegmentMeter`, `StatTile`, `SettingRow`,
  `PgField`, `PgTopBar`, `NavRow`, `PorcelainMark`; `Hero.kt`: `HeroBanner`), `theme/` (`porcelain/` theme
  files copied from `design/`, `ThemeViewModel`), `AppNavigation`.

## 4. The two hard parts
### 4a. "I left the car" detection
1. **Primary trigger:** car Bluetooth `ACL_DISCONNECTED` (user picks the paired device).
2. **Confirmation (optional):** Activity Recognition (→ walking) and/or geofence distance polling
   during the confirm window. **Any one enabled signal confirms** (`LockStateMachine`); with none
   enabled the disconnect alone moves on. `requireWalkAwayConfirmation` makes a signal mandatory;
   with it on and both signals off, the run skips straight away with a WARN and a "not locked"
   notice (it used to lock on Bluetooth alone). New-install defaults: `useActivityRecognition`,
   `useGeofence`, `requireWalkAwayConfirmation` all true (existing installs keep their stored
   values: `SettingsRepository.update` writes every key). Geofence radius is stored in metres,
   shown in feet (`metersToDisplayFeet` / `feetToGeofenceMeters`, 50–250 ft in 10 ft steps) and
   clamped to `GEOFENCE_MIN_M` 15..`GEOFENCE_MAX_M` 76 on read and write: phone GPS is usually
   only good to 5–15 m, so a smaller radius can be "crossed" by drift. The poll stops after the
   first "Moved beyond" (one log line). The window is
   `CONFIRM_TIMEOUT_MS` (20 s; afterwards Bluetooth alone moves on to the grace countdown) or,
   when confirmation is required, `REQUIRED_CONFIRM_TIMEOUT_MS` (90 s; afterwards the run is
   skipped). Activity Recognition often reports walking only after 30–60 s, so 20 s skipped real
   walk-aways. A Demo-mode run logs "Demo mode is on: using a simulated car, not your real one."
   first, and Home shows `DemoModeBanner` at the top while `demoMode` is on.
   **Parked spot** (`rememberParkedLocation`): at the start of a run the controller launches
   `rememberParkedSpot()` beside the evaluation (`parkedJob`, so a ~20 s GPS wait never delays
   the lock); `cancel()` cancels it (a reconnect means it wasn't a parking spot). It logs a WARN
   if only approximate location is granted. Readers: Home card + Open in Maps (lat/lng, label as
   pin name) and the departure notification (label). The widget doesn't show it.
   The log says what confirmed a run: "Walking detected — confirmed you left." (Activity
   Recognition, once per run, only while CONFIRMING) or "Moved beyond the geofence — confirmed you
   left.". If the geofence is on but has no starting fix, a WARN says so. A skip for "no walk-away
   confirmation" calls `refreshStatusAfterSkip()`: one cached `status(forceRefresh = false)` read
   saved to `StatusCache` (best effort, silent on failure, never a live read), so Home / widget /
   notification don't keep the previous run's lock state. It then posts a "Didn't confirm you
   walked away · Not locked" departure notice (`postWalkAwaySkip`) unless that read shows a
   fresh LOCKED.
3. State flow: `IDLE → (ARMED) → CONFIRMING → GRACE → VERIFYING → (AWAITING_CONFIRM) → LOCKING →
   LOCKED / SKIPPED / NOT_LOCKED_OPEN / NOT_LOCKED / SENT_UNVERIFIED / ERROR`. `SKIPPED` ("Already
   secure") is only for a fresh "Already locked"; every other skip that leaves the car unlocked is
   `NOT_LOCKED` with `AutoLockUiState.skipReason` (via `notLocked(reason)`: status too old /
   unknown, engine on, walk-away not confirmed, nothing can confirm, outside active hours, dry
   run), shown as "Not locked — <reason>" on Home and in the run notification; reconnect or cancel → `ABORTED` (a car Bluetooth reconnect mid-run logs "Car Bluetooth reconnected —
   auto-lock cancelled." via `cancel(reason)`). When adding a
   `DetectionState`, also add it to `isTerminal()` in `AutoLockService`.
   **Activity log runs:** every line the controller writes during a run goes through `note()`,
   which tags it with that run's `runId` (set at the start of `runEvaluation`, cleared in its
   `finally`; `cancel()` and `rememberParkedSpot` use the id they captured). The line that ends a
   run passes `outcome = true` (every `fail()`, skip incl. each `NOT_LOCKED` reason, cancel, dry
   run, locked, unverified).
   Receivers don't log the trigger: they pass a `RunTrigger` to `AutoLockService.start` (intent
   extra) and the controller logs its message first. Home shows 5 compact rows with short results
   (headline/detail from `LogEntry`); "Full log" opens the Activity screen (day groups, Copy, Share,
   Clear). Tap a row for its steps. A new end of a run must
   be an outcome line, or Home shows the run's latest step instead. A line outside any run that
   leads into the next one passes `prelude = true` (today only the Bluetooth receiver's "Arrived
   at the car — geofence armed."): `activityItems()` puts it first in the steps of the next run
   that starts at or after it, and leaves it a row of its own until that run exists. The run's
   time and place on Home stay its own first step's.
4. `AutoLockController` owns the grace timer, the pre-lock status read (up to 3 tries, 15 s
   each; if the cached snapshot isn't `LockPolicy.isFresh` (≤ 5 min), one live
   `status(forceRefresh = true)` read via `readLiveStatus`, 95 s cap, falling back to the stale
   snapshot, which then skips as "Vehicle status too old"), `LockPolicy.decide`, the lock call with a retry window (exponential backoff), the
   post-lock verify, and the one-off departure / failure notifications (`failAndNotify`), so a
   give-up is never silent. When Hyundai reports the lock command done, the controller saves the
   LOCKED status to `StatusCache` as a command right away (the Home card updates like a manual
   lock). Verify then reads cached status up to `VERIFY_ATTEMPTS` (3) times, `VERIFY_PAUSE_MS`
   (20 s) apart; if none confirms, one live read (`status(forceRefresh = true)`) asks the car
   itself. `LOCKED` only on a newer, fresh LOCKED read, otherwise `SENT_UNVERIFIED` (not
   `ERROR`). Verification never sends another command.

### 4b. US BlueLink client (`data/bluelink/us/UsBlueLinkClient`)
Host `https://api.telematics.hyundaiusa.com`. Verified against `hyundai_kia_connect_api` and
`bluelinky`; re-verify there if Hyundai changes things.
- **Sign-in:** password grant → access token (~30 min). Email + password are saved encrypted via
  `UsCredentialStore` → `SecureStore` because refreshing needs the password; cleared on sign-out
  or a failed sign-in. Access token lives in memory only. `UsCredentials.toString()` is redacted.
- **Vehicles:** `GET /ac/v2/enrollment/details/{username}` (generation, VIN, registration id).
- **Status:** `GET /ac/v2/rcs/rvs/vehicleStatus`. `forceRefresh = false` → header `refresh: false`
  (Hyundai's cached snapshot); `forceRefresh = true` → `refresh: true` (wakes the car for a live
  reading; 90 s timeout instead of the app-wide 30 s, when `HttpTimeout` is installed). Live reads
  drain the 12V battery and count toward Hyundai's limits, so they happen only when the cached
  snapshot is too old to trust or as a last resort: the pre-lock read (`readLiveStatus`) and
  Home's Refresh button / pull (`ManualStatusRead`) when the snapshot isn't `LockPolicy.isFresh`,
  and the verify step's final try. App open and the widget worker stay cached (never wake the
  car). The snapshot only updates when the car reports in, so it can be a day old. `dateTime` → `timestamp` +
  `reportedAtEpochMs`; `LockPolicy` skips if the report is missing, in the future or > 5 min old.
- **Range:** `evStatus.drvDistance[0].rangeByFuel.totalAvailableRange`, else `dte`, each
  `{value, unit}`; unit 1 = km (converted), 2/3 = miles (`DISTANCE_UNITS` in
  hyundai_kia_connect_api). Stored as `VehicleStatus.rangeMiles`; the app is miles-only (Home tile
  "%d mi", notification/widget summary "mi"). `StatusCache` key `range_mi`; an old `range_km`
  value is converted km → mi when read and removed on the next write.
- **Lock/unlock:** `POST /ac/v2/rcs/rdo/off|on` with vehicle headers + `blueLinkServicePin`, body
  `{userName, vin}`; then poll `GET /ac/v2/rmt/getRunningStatus` (10 × 3 s) by transaction id.
  `SUCCESS` → Success, `ERROR`/`errorCode` → Failure, 429 → RateLimited, 401 → Failure + fresh
  sign-in next call. The client never re-sends; the controller's retry window does.
- `client_id` / `clientSecret` headers are **public app constants**, not user credentials.

## 5. Safety model (never bypass)
- `RunMode.DRY_RUN` (default) runs the whole flow but NEVER sends a real lock. `ARMED` does.
- The app only ever sends **lock** automatically; unlock is a manual, PIN-confirmed action.
  The widget's "Unlock…" (shown only when `StatusCache` says LOCKED) never unlocks itself: it
  launches `MainActivity.ACTION_CONFIRM_UNLOCK`, which only opens Home's unlock dialog; the
  unlock goes through `HomeViewModel.manualUnlock` (Armed mode, PIN, sign-in). Keep it that way.
  Home's Lock is one tap (no dialog, no PIN), like the widget and auto-lock; only Unlock opens the
  PIN dialog (pure `domain/pinRefused`: wrong PIN refuses UNLOCK only). Never remove the PIN from
  unlock.
  Home's Lock/Unlock (`HomeViewModel.runManual`; labels and enabled state from pure
  `ui/home/manualButtons()`: Lock is never disabled by the status, Unlock is `DangerOutline`) log every outcome to `ActivityLog`, sent or
  refused (dry run, wrong PIN, no vehicle, session expired), and play no sound: sounds stay
  reserved for auto-lock.
- `demoMode` swaps in `FakeBlueLinkClient`.
- `LockPolicy.decide` checks report age **before** lock state: Hyundai's cached snapshot can be a
  day old, and a stale LOCKED once skipped an unlocked car as "Already locked".
- Always read status and run `LockPolicy.decide` before locking: skip if already locked, engine
  running, unknown/stale status, or (default on) a door/window open.
- Tests never touch the real BlueLink API; use `FakeBlueLinkClient` or Ktor `MockEngine`.

## 5b. Security model
- `SecureStore`: values in a private prefs file `secure_v2`, each `"v1:" + Base64(iv ‖ AES-256-GCM
  ciphertext)` with AAD = key name. Key: Keystore alias `leavenlock_secure_v1`, StrongBox when
  available (falls back to TEE), no user-auth/unlocked-device requirement (auto-lock reads the
  PIN with the phone locked). A value that can't be decrypted (bad tag, malformed, key
  invalidated) is removed → re-sign-in, never plaintext; other Keystore errors return null but
  keep the value; failed saves are warned (class name only), never thrown. Not backed up: the
  manifest sets `allowBackup`/`fullBackupContent` false (Android 11 and below) and
  `res/xml/data_extraction_rules.xml` excludes every domain from `<cloud-backup>` and
  `<device-transfer>` (Android 12+, where `allowBackup="false"` doesn't stop D2D transfer). On
  open (warmed up on `Dispatchers.IO` by `AutoLockApp`) it deletes any leftover pre-0.3.0
  `autolock_secure` EncryptedSharedPreferences file and its master key without reading them
  (0.3.0–0.8.0 migrated them; an install updating straight from 0.2.0 signs in again). A failed
  delete is retried on the next open. Old installs may still hold a `migrated` int in
  `secure_v2`; nothing reads it.
  Decrypted values are cached in memory after warm-up (and the Keystore key handle is cached), so
  reads don't hit StrongBox; a transient Keystore error is retried on the next read.
- Network: `network_security_config.xml` forbids cleartext, trusts system CAs only. An OkHttp
  `CertPins` pinner is wired but empty (no-op) until real SPKI pins are supplied.
- Login screen uses `FLAG_SECURE`. Ktor request logging stays off; never log credentials,
  PIN, tokens, VINs or auth headers. The Activity log (shown on Home and the Activity screen, copied or shared from the Activity screen) never
  holds the account email either.
  The log is saved in `files/activity_log.json` (newest 500, `FileActivityLogStore`), excluded from
  backup and device transfer like everything else. Error lines log exception class names only,
  so no URL or email reaches it.
- `ApiMetrics` records only operation name / duration / outcome. `MeteredBlueLinkClient` records a
  thrown exception by class name only (a Ktor error message holds the request URL, and
  `/ac/v2/enrollment/details/{email}` puts the email in it). `ApiMetrics.record` drops any detail
  with "@", "://", "url=" or "/ac/v2/" (`safeMetricsDetail`), and saved snapshots get the same
  scrub on load.
- No secrets in the repo (CI guard blocks keystores, `local.properties`, `.env`, etc.).
- `docs/THREAT_MODEL.md` is the threat map (what's protected, from whom, what's covered,
  accepted or open). Update it in the same change when a protection changes or a new way in
  appears (permission, exported component, network host, stored value).

## 6. Conventions
- Pure functions in `domain`; Android/IO at the edges (`data`, `service`, `ui`).
- ViewModels expose `StateFlow`; collect with `collectAsStateWithLifecycle`. Blocking
  Keystore/disk work runs on `Dispatchers.IO`.
- Request permissions contextually, never all at once and never as a gate in front of the app.
  `ui/permissions/AppPermission` lists the runtime permissions with their reason strings (Nearby
  devices = needed, Notifications / Location / Physical activity = recommended, since
  new installs turn both walk-away signals on by default;
  `applicable()` drops ones a given Android version grants at install). The welcome flow has one
  page per permission, asked only on "Allow" (a grant moves on; a refusal with no rationale left
  shows "Open App info"). Home shows `MissingPermissionsCard` while Nearby devices or
  Notifications is off. Settings asks in context, on the page that owns the feature
  (`PermissionNotice`, helpers in `ui/settings/SettingsParts.kt`): Car & account → Nearby devices
  (Refresh devices; a grant refreshes the list and re-sends START_WATCH) and, for "Remember parked
  location", fine location then "Allow all the time"; Auto-lock → Physical activity (Activity
  confirmation; a grant re-sends START_WATCH so transitions register) and, for "Geofence
  confirmation", fine location then "Allow all the time"; Notifications & sounds → Notifications
  (Android 13+, a notice at the top of the page while they're off; a grant re-sends START_WATCH to
  re-post the watching notification). A new `AppSettings` field goes into `SETTINGS_PLACEMENT`
  (`ui/settings/SettingsPlacement.kt`) and onto that page (`SettingsPlacementTest` fails
  otherwise). The data
  layer already checks each permission, so nothing crashes when one is missing. Auto-lock's
  `connectedDevice` foreground service needs Nearby devices on Android 14+ (`startForeground`
  throws, and a `startForegroundService` start can't be undone without it), so
  `AutoLockService.safeStart` skips starts without it (a stop becomes a plain `stopService`), a
  sticky restart without it stops itself, and Home shows "Paused" until it's allowed; granting it
  (Home card, Settings) re-sends START_WATCH.
- Clock times on screen go through `ui/util/TimeFormat` (follows the phone's 12/24-hour setting;
  12-hour with AM/PM by default). Never hard-code `"HH:mm"`. Exceptions: the clipboard log export
  and backup filenames keep fixed 24-hour formats.
- The Home vehicle card shows one time, "Updated …" = `CachedStatus.statusAsOfEpochMs()`.
- Before changing behavior, trace every reader, test, screen, notification and widget it touches.
- Keep `LockPolicy`, `LockStateMachine`, `AutoLockController`, `UsBlueLinkClient` and the fake
  client tests green.

## 6b. Design system (Porcelain Grid) — adopted
The app's look is the **Porcelain Grid** design system; the user-facing name is **LEAVE/LOCK**
(app label, screens, notifications, README). The repo name `Leave-N-Lock` and the app ID stay.
Read `design/README.md` before any UI, theme, icon, copy or notification work.
- Source of truth: the maintainer's design system page on claude.ai; `design/` is a copy. If
  they disagree, the page wins. Change the page first, then refresh `design/`, then the app.
- Wiring: `design/android/theme/*.kt` → `ui/theme/porcelain/`, fonts → `res/font/`,
  `porcelain_colors.xml` → `res/values(-night)/`, `ic_launcher_*`, `ic_stat_leavelock` and the
  used `ic_pg_*` icons → `res/drawable/`. `MainActivity` applies `PorcelainTheme(darkTheme)` from
  the saved `ThemeMode` and sets the system-bar icon colour to match. `AppSettings.dynamicColor`
  is kept (backups) but no longer used or shown.
- Screens build only from `ui/components/Porcelain.kt`; colours come from `Porcelain.colors`
  (never raw hex), text from `PorcelainText`, spacing from `PorcelainSpace`. Inside a hero card
  `LocalOnHero` flips controls to the on-teal-deep colours.
- Two app-side deviations from the `design/` copy (keep them when refreshing): the `ic_pg_*`
  icons use `?android:attr/colorControlNormal` (the app has no AppCompat), and the Material
  `Shapes` slots use `CutCornerShape(topEnd = …)` because Material 3 1.3 needs corner-based
  shapes there (`ChamferShape` is still used for cards).
- `PorcelainMark` (welcome screen, `BrandLockup`) redraws `mark-compact-on-*` on a Canvas with
  the `markPx*` / `markSeam` tokens; keep its geometry in step with `design/brand/` when the art
  changes.
- The widget is a flat teal-deep surface with the hero chamfer (24dp, top-right) and square
  corners. RemoteViews can't use `ChamferShape`, so `widget_bg.xml` builds the cut from layers
  (two rects + the `widget_bg_corner` triangle, edge then 1dp-inset fill); a single vector would
  warp on resize. The layout root is `@android:id/background` with `clipToOutline` so Launcher3
  doesn't round the corners; keep the transparent full-size first layer, since a LayerDrawable's
  outline (and so the clip) comes from its first layer.
  Its button: "Lock now" on `widget_button_bg` (unlocked/unknown), "Unlock…" on
  `widget_button_danger_bg` (locked), "Auto-lock running…" while a run is under way.
  `AutoLockService` redraws the widget when the detection state changes.
- UI rules in short: tokens only; cards chamfered top-right (16dp, 24dp hero), 4dp max radius
  elsewhere; Exo 2 / Instrument Sans / IBM Plex Mono; no gradients, glows, blurred textures,
  pulsing or heavy shadows; pixel clusters crisp and static; 48dp touch targets; short,
  factual, sentence-case copy; status always has words.

## 7. Build & test
- `./gradlew testDebugUnitTest` · `./gradlew lint` · `./gradlew assembleDebug` · `./gradlew installDebug`
- Needs SDK platform `android-37.0` and build-tools 36.0.0. A fresh worktree has no
  `local.properties`, so set `ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk` there.
- On this Windows PC, Android Studio's bundled JDK (25) breaks Gradle: set
  `JAVA_HOME=C:\Users\mrthi\.jdks\jbr-21.0.11` first. If `app\build` gives AccessDenied, run
  `gradlew --stop`, delete `app\build`, then build again with `--no-daemon`.

## 7b. CI (`.github/workflows/`)
- `ci.yml` — `guard` (required docs incl. this file with a Changelog, ≥ 40 lines; no committed
  secrets; secret-pattern scan + best-effort gitleaks) and `android` (wrapper validation, JDK 17,
  platform 37.1 + build-tools 36.0.0, unit tests, lint, assembleDebug).
- `release.yml` — on `v*` tags: builds the release APK, notes from `CHANGELOG.md`, publishes a
  GitHub Release (signed if the `RELEASE_*` secrets exist).
- Before tagging, go through `docs/RELEASE_CHECKLIST.md` and tick it in the release PR.

## 8. Open TODOs / known gaps
**Where we left off (2026-12-20, docs):** Added `docs/THREAT_MODEL.md` (threat map) and
`docs/RELEASE_CHECKLIST.md` (`claude/threat-map-release-checklist`; docs only, no code change).
The threat map lists three open items, none started: (1) no limit on wrong Unlock PIN guesses
(`pinRefused` refuses each one but nothing slows repeated tries); (2) certificate pinning still
empty (`CertPins`, `<pin-set>`): add real pins with a backup and expiry, or record a decision
not to; (3) publish the full release-signing SHA-256 (today only in 9, 0.2.0 entry) in the README so
new installers can check the APK. Kotlin 2.5 (#64) still waits for Hilt (below).
**Earlier (2026-12-12, release):** **v0.10.0 is released** (#70, tag `v0.10.0`, signed APK
`leave-n-lock-0.10.0.apk` on the GitHub Release) with #68 and the Dependabot merges below. Installed over
0.9.0 on the Pixel (`adb install -r`, data kept). **Pixel/car check passed (maintainer,
2026-12-12):** one-tap Lock on Home, Unlock still asks for the PIN, every screen looks right.
The leavelock.app "Safety modes" line is fixed (Lock is one tap, Unlock asks for the PIN; #73,
deployed 2026-12-12, #74; live page checked 2026-12-15). **Next:** nothing queued. Kotlin 2.5 (#64)
waits for a Hilt release that supports it (Dependabot will open the Hilt PR; see below).
**Earlier (2026-12-12, later):** #68 (Home's Lock is one tap) is merged. Dependabot #65
(MockK 1.14.13), #67 (KSP 2.3.15), #63 (Compose BOM 2026.12.00) and #66 (Hilt 2.61) are merged one
at a time, each tested on top of the newest `main` (366 tests green each time). **On hold: #64
(Kotlin 2.4.21 → 2.5.0; left open).** Two blockers: (1) Kotlin 2.5 makes `return` inside an
expression-body function with no declared type an error: `AutoLockController.runEvaluation` needs
`: Unit` before `= mutex.withLock {` (same behaviour). (2) Hilt 2.61, the newest as of 2026-12-12,
can't read Kotlin 2.5 class metadata (`hiltJavaCompileDebug`: "maximum supported version is
2.4.0"); Hilt ships its own shaded copy of the metadata reader, so it can't be bumped from our
side. Retry #64 when a Hilt release supports Kotlin 2.5, with the `: Unit` fix in the same change.
**Next:** a release with #63, #65–#68, then one Pixel/car check of the new Lock plus a quick look
at every screen (Compose BOM bump; unit tests don't check looks). After the release, fix the
leavelock.app line that says both Home buttons ask for the PIN (`site/index.html`, "Safety modes").
**Earlier (2026-12-12):** v0.9.0 is released (#59, tag `v0.9.0`) and **installed on
the Pixel**. The maintainer confirmed (2026-12-12, run earlier, dates not recorded) that two
older car checks passed: #43's Home Lock/Unlock check (locked-fresh, stale, unlocked, in flight)
and the live verify read (`refresh: true`) on the real Ioniq 5. The site work since (#60, #61)
and the AGENTS.md pointer (#62) are merged. **Open PR:** `claude/home-lock-one-tap` (Home's Lock
is one tap, no PIN, like the widget; Unlock keeps its PIN; see 9). **Next:** the open Dependabot
PRs (androidx group, KSP 2.3.15, Hilt 2.61, MockK 1.14.13, Ktor group) one at a time, then a
release with all of it, then one Pixel/car check of the new Lock. After the release, fix the
leavelock.app line that says both Home buttons ask for the PIN (`site/index.html`, "Safety modes").
**Earlier (2026-12-02):** **v0.9.0 is prepared** (`claude/release-0.9.0`: versionCode 9,
changelog dated 2026-12-02) with #51 (Demo-mode mode strip, NavRow, stale comment), #52 (security-crypto
migration removed; old file and key deleted unread) and the build bumps #54–#58 (Ktor, KSP, Gradle,
AGP, Compose BOM 2026.11.01 with compileSdk 37.1). Not Pixel-checked; emulator only. Next after the
release: install 0.9.0 over 0.8.0 on the Pixel (the old `autolock_secure` file is deleted on first open).
**Earlier (2026-12-02):** **v0.8.0 is prepared** (`claude/release-0.8.0`: versionCode 8,
changelog dated 2026-12-02) with #49 (UI refresh 4: Settings overview, four category pages, More
group; summaries capped at 35 characters). #49 passed its Pixel check on a debug build 2026-12-02
(signed in, Armed, font 1.15×: one-line summaries, Check sign-in toast once, one `vehicles` call
across all four pages); the debug app was uninstalled afterwards. All four UI refresh parts are now
merged. Next after the release: install 0.8.0 over 0.7.0 on the Pixel.
**Earlier (2026-12-01):** **UI refresh part 4 (Settings categories, spec 5.5) is built**
on `claude/ui-refresh-4-settings-impl` (plan `docs/superpowers/plans/2026-12-01-ui-refresh-4-settings.md`; see 9),
emulator-checked (22 of 25 checks passed first time; the one failure, summaries ellipsizing at font
scale 1.15× where about 37 characters fit, is resolved with shorter copy and a 35-char cap in
`SummaryLengthTest`, re-checked on the emulator). Not run (needs a signed-in session): the Check
sign-in toast and the one-`vehicles`-call check for the shared ViewModel; both are for the Pixel
check (spec §7), which must pass before its PR is merged. v0.7.0 is released (#48, tag `v0.7.0`).
**Earlier (2026-12-01):** **v0.7.0 is prepared** (`claude/release-0.7.0`: versionCode 7,
changelog dated 2026-12-01) with #41 (arrival line folded into the next run, no email in the
sign-in line), #43 (UI refresh 1: steady Lock/Unlock pair, Verify lock text), #44 (no crash with
Nearby devices off), #45 (no email in ApiMetrics), #46 (UI refresh 2: short results, saved log,
Activity screen; phone-tested on a debug build 2026-12-01) and #47 (UI refresh 3: Diagnostics).
#43 was merged before its car test: run it (locked-fresh, stale, unlocked, in flight) before
tagging `v0.7.0`. Next after the release: UI refresh part 4 (Settings categories, spec 5.5).
**Earlier (2026-11-30):** `main` holds everything and is pushed. **v0.5.0 is the
release of PR #35** (versionCode 5; tag `v0.5.0`): fresh status before locking (live read when
Hyundai's snapshot is > 5 min old), `NOT_LOCKED` + skip reason instead of "Already secure",
either walk-away signal confirms, 90 s required window, new-install defaults AR + geofence +
require on, geofence radius in feet (50–250 ft), Home Refresh asks the car when stale, Demo mode
banner. **Car test 2026-11-30 (Pixel 11 Pro, debug build of `main`): passed** — walk-away
auto-lock confirmed by the verify step (after Hyundai fixed an outage that had frozen the car's
status on their side; during it a run skipped "Not locked — vehicle status too old", as
intended), then Home Refresh with a stale status, the "Not locked — <reason>" text and notice,
and the geofence at 250 ft all worked. **Next:** install 0.5.0 over the release app, turn
auto-lock on there, and uninstall the debug app (only one app should run auto-lock) — done:
the phone runs only the 0.5.0 release app. **v0.6.0 is prepared** (`claude/release-0.6.0`:
versionCode 6, changelog dated 2026-11-30) with #38 (Home's Recent activity: one row per
auto-lock run, plainer log messages; car-tested 2026-11-30) and #39 (welcome pages first, one
page per permission, privacy page + Help Privacy section, Home permission card, Settings asks in
context; phone-tested 2026-11-30 on a cleared debug install). **v0.6.0 is released** (PR #40, tag on 6f57dd3, signed with the same
cert) and installed on the Pixel over 0.5.0; the debug app is uninstalled. **Open PR:**
`claude/activity-arrival-signin` (arrival line folded into the next run; no email in the
sign-in log line; see 9). Both squash commits on `main` are titled "WIP: …" (no title was passed to the
squash merge); left as is, since fixing them would mean force-pushing `main`. Pass the PR title
when squash-merging (`gh pr merge N --squash --subject "<title> (#N)"`).
**Car test 2026-11-06 (Pixel 11 Pro, Ioniq 5, Armed): passed.** Three auto-locks, each confirmed
on the first cached verify read about 70 s after walking away; the range in miles and the widget
Unlock flow look right. One pre-lock status read timed out (15 s) and the retry worked. The
toolchain upgrade (Gradle 9.8.2 / AGP 9.5.1 / Kotlin 2.4.21 / compileSdk 37, PR #11) passed a
second car test (walk-away lock, reconnect-cancel log line, widget Unlock confirmation, What's
new) and is merged; Dependabot #6–#10 are closed as superseded. The What's new screen now joins
wrapped CHANGELOG lines (`ui/about/ChangelogText.kt`).
**v0.2.0 is released** (tag on 19b63d9, PR #12): signed APK `leave-n-lock-0.2.0.apk` on the
GitHub Release, cert SHA-256 `a4ffa305…6de218` (keystore + password kept by the maintainer,
never in the repo). **targetSdk 37 is merged** (PR #13: 35 → 36; PR #14: 36 → 37 with the
notification-channel sound rework), after a car test that passed: walk-away lock, reconnect
cancel, widget Lock/Unlock…, start chime + lock sound, What's new. Dependabot #15–#20 are merged
too (setup-java 6, Gradle wrapper 9.9.0, play-services-location 21.4.0,
accompanist-permissions 0.37.3, turbine 1.2.1, mockk 1.14.12); CI green on the combined `main`.
**v0.3.0 is released** (PR #25, tag on c62363b; signed with the same cert as 0.2.0) and holds
everything below plus targetSdk 37 and Dependabot #15–#20. **v0.4.0 is released**
(PR #33, tag `v0.4.0`; versionCode 4) with the 2026-11-27 phone-test fixes (#26–#32; all
confirmed on the Pixel).
**The security-crypto
replacement is merged** (PR #22, squash 857b1e3). **Car test 2026-11-26 (Pixel 11 Pro, in-place
update from the 0.2.0 debug build): passed** — migration ran (`secure_v2` holds PIN + sign-in,
`autolock_secure` gone), still signed in, walk-away auto-lock, widget Unlock… with PIN, sign-out
/ sign-in, no unlock-dialog lag or "PIN needed" failures (see 5b, and 9 on 2026-11-26).
**Parked-spot accuracy fix is merged** (PR #24, squash be17dd1): the 2026-11-26 car test had
shown the spot several blocks off (balanced-power fix up to 60 s old). **Car test 2026-11-26
(Pixel 11 Pro, debug build of 1f97ef3): passed** — parked spot and Open in Maps correct, garage
fallback, geofence walk-away, reconnect cancel. **PR #21** (`claude/parked-location-background`,
background-location request + geocode `onError`/timeout) has `main` merged in, with its
"clear the old spot + WARN when no fix" branch moved into `rememberParkedSpot()`. Partly
car-tested 2026-11-26 ("Allow all the time" notice passed; feedback fixed: status refresh after a
walk-away skip, geofence no-location WARN, stacked notice buttons, "Walking detected" log line).
Merged before its full car test at the maintainer's call; the maintainer then confirmed #21, #22,
#23 and #24 all working in the car (2026-11-27).
Ideas not started yet, in priority order: US diagnostics export with redaction; Stats "Session
expires" row; car-reported location. New work goes on its own branch cut from `main`.
- Only tested on an Ioniq 5. Gather compatibility reports for other US Hyundais.
- The live verify read (`refresh: true`) has now run against the real Ioniq 5 (maintainer,
  confirmed 2026-12-12; date of the run not recorded). In the 2026-11-06 car test the cached
  reads always confirmed first.
- **Shelved (2026-11-06): US refresh-token grant.** Not worth it: still one call per ~30 min
  (no felt speed-up); the password must stay saved as the fallback, so on-phone exposure is
  unchanged (it only crosses HTTPS less often); and the references disagree on the call
  (bluelinky: `POST /v2/ac/oauth/token/refresh` with `refresh_token` only;
  hyundai_kia_connect_api: `POST /v2/ac/oauth/token` with `grant_type: refresh_token` +
  username/password, falling back to a full sign-in), so it adds an untested path in front of
  every lock. Revisit only if full sign-ins start causing trouble (lockouts, sign-in emails,
  rate limits). Today `authenticate()` ignores the `refresh_token` Hyundai returns.
- Cert-pin hashes and Play `GeofencingClient` at arrival are not done.
- `ActivityLog` diagnostic messages are hard-coded English (no `Context` in the domain layer).

## 9. Changelog
- 0.1.0 (2026-11-04) — Forked from i5-AutoLock as Leave-N-Lock: removed the EU client, region
  picker, EU-only settings (live wake, device re-registration, API diagnosis, CCS2/legacy
  control flags, EU token fields) and the de/es/fr/nl translations; new app id + Kotlin package
  `io.github.gthibo.leavenlock`; network config limited to the US host; new README, CONTRIBUTING,
  issue templates; credits to Vel-San, hyundai_kia_connect_api and bluelinky. Carried over from
  i5-AutoLock development: real US lock/unlock with confirmation polling, encrypted US sign-in
  that survives restarts, car-reported time on the Home card, pre-lock status retries and
  "not locked" failure notifications.
- 2026-11-05 — Added the Porcelain Grid design system under `design/` as reference (not wired in);
  package paths updated to `io.github.gthibo.leavenlock`. Fonts are SIL OFL (licences in
  `design/licenses/`).
- 2026-11-05 — Adopted the Porcelain Grid design on the `design-system` branch: `PorcelainTheme`
  (dynamic colour off, System/Light/Dark kept), bundled fonts, new launcher and notification
  icons, shared components in `ui/components/Porcelain.kt`; every screen, the widget and the
  notification accent restyled; old gradients, glows and pixel textures (`Theme.kt`, `Color.kt`,
  `Brand.kt`, `PixelDecor.kt`) removed. User-facing name is now LEAVE/LOCK. No locking-logic
  changes; two controller notice texts renamed and their two test assertions updated.
- 2026-11-05 — Home card wired to `StatusCache` (it had only shown its own fetches, so auto-lock
  results never reached it). Command results saved with `fromCommand` and held over older reads
  (`CachedStatus.after`, `COMMAND_HOLD_MS`); `lastLockedAt` is now stamped only when the state
  becomes LOCKED or on a lock command. Auto-lock saves LOCKED on command success, verify retries
  3× / 20 s, unverified ends `SENT_UNVERIFIED`. Card shows one "Updated …" time. Armed-mode
  simulate button + hint removed; Cancel lives in the status card while in flight. New
  `ui/util/TimeFormat` (device 12/24 h) for Home and Stats. Temporary "US status report time"
  diagnostic removed from `UsBlueLinkClient`.
- 2026-11-05 — Real range on the Home card, in miles: `UsBlueLinkClient` parses
  `totalAvailableRange` (or `dte`) with its unit code; `VehicleStatus.rangeKm` → `rangeMiles`
  (merge, `CachedStatus`, `StatusSummary`, Home tile, fake client 198 mi). Cache key `range_km` →
  `range_mi` with a one-time km → mi read. `StatusCache.read`/`write` moved to its companion so
  tests round-trip them. New `kmToMiles` in `model/`.
- 2026-11-05 — Live status for the lock check: `UsBlueLinkClient.status(forceRefresh = true)` now
  sends `refresh: true` (live read from the car, 90 s timeout); `false` still reads the cache.
  `AutoLockController.verifyLocked` adds one live read after the 3 cached tries fail, so a lock
  that worked no longer ends "Lock sent, not verified" just because Hyundai's snapshot lagged.
  Home's pull/refresh button now always asks for the cached read (it passed `force` before, which
  the US client ignored), so it still never wakes the car. 5 new tests (178 total).
- 2026-11-06 — Removed the dead "Minimum refresh interval" setting (left from i5-AutoLock, never
  enforced; its copy promised live-poll throttling the app doesn't do). Gone from `AppSettings`,
  `SettingsBackup` (old backups still restore: `ignoreUnknownKeys`), the ViewModel, the Settings
  Timing section and `strings.xml`. `SettingsRepository` deletes the stored `min_refresh_seconds`
  key on the next save.
- 2026-11-06 — App icon refresh from the maintainer's Illustrator file: art moved 14 units left,
  4×4 8.25-unit pixel cluster replaced by a notched 3×4 grid of 11.022-unit cells, light seam
  (#E6E8E5, 2.4) along the body diagonal, right shackle leg runs down behind the grid. Updated
  `ic_launcher_foreground/monochrome.xml` (translateX 68.56 → 77.8), `design/brand/app-icon*.svg`,
  `mark-*.svg` (viewBox x 128 → 114) and `favicon.svg`.
- 2026-11-06 — Widget chamfer: `widget_bg.xml` is now a layer-list with a 24dp top-right cut
  (new `widget_bg_corner.xml`) and square corners; the layout root id is `@android:id/background`
  with `clipToOutline` (opts out of Launcher3's rounding), so `AutoLockWidget` sets the open-app
  click on `android.R.id.background` (was `R.id.widget_root`). Checked on the API 37 emulator in
  light and dark.
- 2026-11-06 — Caught the claude.ai design page up with the app (icon/mark art, corner bleed,
  widget spec, copy), then the app with the page: `line-strong` #80888C → #7A8286 (light) and
  #687075 → #70787C (dark) to keep 3:1 on the new surfaces; new mark tokens `mark-px-lit/-mid/
  -dim/-off` and `mark-seam` (Kotlin, `porcelain_colors.xml`, `design/tokens`); `PorcelainMark`
  redrawn with the new art (notched 3×4 grid, seam, viewBox x 114). `design/tokens` and
  `design/web/bundle.*` refreshed from the page.
- 2026-11-06 — Widget button follows the saved lock state (`widget/WidgetAction.kt`,
  `widgetActionFor`): LOCKED → "Unlock…" (danger) which opens Home's existing unlock
  confirmation via `MainActivity.ACTION_CONFIRM_UNLOCK` (never a one-tap unlock); unlocked or
  unknown → one-tap "Lock now"; a running auto-lock → "Auto-lock running…" (opens the app).
  `AutoLockService` refreshes the widget on detection-state changes. 5 new tests.
- 2026-11-06 — Toolchain upgrade in one change (replaces Dependabot #6–#10): Gradle 8.11.1 →
  9.8.2, AGP 8.7.3 → 9.5.1 (built-in Kotlin, kotlin-android plugin dropped from `app`), Kotlin
  2.1.0 → 2.4.21, KSP → 2.3.13, Hilt 2.60.1, compileSdk 35 → 37 (targetSdk stays 35), androidx
  (Compose BOM 2026.09.00, navigation 2.10.2, hilt-navigation 1.4.0, work 2.12.0, datastore
  1.3.0, security-crypto 1.1.0), Ktor 3.6.1, OkHttp 5.5.1 (`CertificatePinner` API unchanged),
  kotlinx serialization 1.12.0 / coroutines 1.11.0. `kotlinOptions` → `compilerOptions`; the
  changelog asset copy is now a Variant-API task; `hiltViewModel` import moved; one new lint
  error fixed (Settings ringtone title read via `stringResource`). CI/release install platform
  37.0 + build-tools 36.0.0. No locking-logic changes; 185 tests green.
- 2026-11-06 — What's new joins wrapped CHANGELOG lines (`ui/about/ChangelogText.kt`,
  `unwrapChangelog`, 4 tests).
- 0.2.0 (2026-11-06) — First tagged release (v0.1.0 was never tagged; its changelog link 404s).
  versionCode 1 → 2. `## [Unreleased]` rolled into `## [0.2.0]`; start a new `## [Unreleased]`
  heading with the next user-facing change. Release title in `release.yml` renamed from the
  i5-AutoLock leftover "AutoLock" to "Leave-N-Lock". Release APKs are signed from the
  `RELEASE_*` repo secrets (keystore kept off the repo by the maintainer). First release run
  failed: a blank `RELEASE_KEY_PASSWORD` makes AGP report "Keystore file not set for signing
  config release" (misleading). Notes extraction in `release.yml` now matches the heading
  literally (gawk read the old dynamic regex as a character class). Release cert SHA-256:
  a4ffa3052cd2263af66148ce60ed74e2fb05a0c614e8dc969e435c4bf16de218.
- 2026-11-06 — targetSdk 35 → 36 (`claude/target-sdk-36`; compileSdk stays 37). Reviewed the
  Android 16 and 17 target-SDK changes against the code: 36 needs no code changes (edge-to-edge
  already on, no `onBackPressed`/back-key handling, no orientation locks, no `scheduleAtFixedRate`,
  no LAN, no body sensors). Manifest `tools:targetApi` → 36. 37 deferred: Android 17
  background-audio hardening would mute the evaluation chime and lock sound when the service is
  started from the background (see §2). 189 tests green, lint 0 errors.
- 2026-11-06 — targetSdk 36 → 37 (`claude/target-sdk-37`, stacked on #13). Android 17's
  background-audio hardening would have muted the start chime and lock sound, so they now play as
  notification-channel sounds: new `service/SoundCues` posts a short "Auto-lock started" / "Car
  locked" notification (10 s timeout) on `sound_start_v1` / `sound_lock_*` channels; a custom lock
  sound gets its own channel (`SoundChannelIds.lockChannelId`) and stale ones are deleted. The
  synth chimes ship as `res/raw/chime_lock.wav` / `chime_start.wav`, generated from
  `EvChime.render` (now `StrictMath`, deterministic); `AudioTrack` playback removed. Settings
  previews play the same files via `Ringtone`. Sounds now follow notification volume / DND and
  need notifications allowed (Settings copy says so). Hyundai host passes CT (3 SCTs). 7 new tests
  (196 total), lint 0 errors.
- 2026-11-26 — Merged #13 and #14 after the car test passed, then Dependabot #15–#20 (setup-java
  4 → 6, Gradle wrapper 9.8.2 → 9.9.0, play-services-location 21.3.0 → 21.4.0,
  accompanist-permissions 0.36.0 → 0.37.3, turbine 1.2.0 → 1.2.1, mockk 1.13.13 → 1.14.12).
  #14 was brought up to date by merging `main` into it (no force-push). CI green on `72c9377`.
- 2026-11-26 — Moved `SecureStore` off deprecated EncryptedSharedPreferences (branch
  `claude/secure-store-keystore`; design
  `docs/superpowers/specs/2026-11-26-secure-store-design.md`, plan
  `docs/superpowers/plans/2026-11-26-secure-store-keystore.md`). New `secure_v2` prefs file,
  AES-256-GCM with AAD = key name (`SecretCipher`/`AesGcmSecretCipher`), Keystore alias
  `leavenlock_secure_v1` (`KeystoreKey`, StrongBox then TEE). One-time migration reads the old
  `autolock_secure` file via `LegacySecureStoreReader`, writes all values + `migrated = 1` in one
  `commit()`, never overwrites an existing `secure_v2` value, retries next launch on failure, then
  deletes the old file and `_androidx_security_master_key_`; an unreadable old store starts empty
  (sign in again). New JVM tests `AesGcmSecretCipherTest`, `SecureStoreTest`,
  `SecureStoreMigrationTest`; instrumented `SecureStoreDeviceTest` (2 tests, passed on the API 37
  emulator). Follow-ups in 8: drop security-crypto after v0.3.0; fix `data_extraction_rules.xml`.
  230 tests green, lint 0 errors. Merged as #22 after the car test passed.
- 2026-11-26 — Home's Lock/Unlock now write to the Activity log (`claude/log-manual-lock-unlock`):
  one line per outcome from pure `domain/manualCommandLogLine` (SUCCESS on success, ERROR with the
  reason on failure, WARN for rate limit / not signed in / session expired / wrong PIN / no
  vehicle, INFO for dry run); never the PIN. No sound for in-app commands. `manualLock` /
  `manualUnlock` share one `runManual`; on-screen messages unchanged. `ManualCommandLogTest`; 234 tests green, lint 0 errors.
- 2026-11-26 — Parked spot several blocks off (car test, Pixel 11 Pro): `LocationHelper` asked
  for `PRIORITY_BALANCED_POWER_ACCURACY` (Wi-Fi/cell, ~100 m+) through
  `getCurrentLocation(priority, null)`, whose defaults accept a cached fix up to 60 s old. Now
  every read (parked spot, geofence centre, walk-away polls) uses `accurateFix`: high accuracy
  with max age 5 s and a bounded wait, then a fresh balanced fallback, chosen by pure `FixRules`
  (`FixRulesTest`, 9 tests). The parked capture runs beside the evaluation (`parkedJob`, cancelled
  on reconnect) and warns when only approximate location is granted. 5 new controller tests;
  geofence mocks now match `currentLocation(any())`. 248 tests green.
- 2026-11-26 — Parked location fix (`claude/parked-location-background`): the spot was only saved
  while the app was open, since `ACCESS_BACKGROUND_LOCATION` was declared but never requested.
  Settings now requests it when "Remember parked location" or "Geofence confirmation" is turned
  on and shows a notice with "Allow all the time" / "App info" while it's missing. No location →
  WARN log line and the old spot is cleared. `reverseGeocode` handles `onError` (a lambda left it
  waiting forever) and times out after 10 s. 1 new test. Merged `main` in
  after #24: the no-location branch now lives in `AutoLockController.rememberParkedSpot()`.
  Car test feedback: the walk-away skip now refreshes the cached status (`refreshStatusAfterSkip`;
  two tests that asserted "no status read on skip" now assert "no live read"); WARN when the
  geofence has no starting fix; the notice's buttons are stacked full width ("Allow all the time"
  wrapped when side by side). 3 new tests, 252 green. Then an INFO line when walking confirms a
  run (a lock with background location off had no visible reason); 2 tests, 254 green.
- 0.3.0 (2026-11-27) — Release after #21–#24 were confirmed in the car. versionCode 2 → 3.
  `## [Unreleased]` rolled into `## [0.3.0]`; start a new `## [Unreleased]` heading with the next
  user-facing change. Ships `LegacySecureStoreReader` / security-crypto (so does 0.4.0).
- 2026-11-27 — Home lock/unlock progress (`claude/manual-command-progress`): `HomeViewModel`
  exposes `commandInFlight` (set before the command, cleared in `finally`; a second press while
  one runs is ignored). The pressed button reads "Locking…" / "Unlocking…" with a spinner
  (`PgButton(loading = true)` keeps its colour and ignores taps); the other is disabled.
- 2026-11-27 — Sign-in autofill hints (`claude/login-autofill-hints`): Android offered to save
  the PIN as the password (no hints, so the service took the last hidden field). `PgField` takes
  a Compose `contentType`; Login marks email `Username + EmailAddress`, password `Password`, and
  the PIN with the custom hint `bluelinkPin` so autofill services skip it.
- 2026-11-27 — Status line labels (`claude/status-detail-labels`): the `ENGINE` field (name kept
  for saved settings/backups) shows as "Car on / off" / "Car on" / "Car off", Home tile "Car".
  `NotificationField.descriptionRes` gives ENGINE and CLIMATE a Settings explanation. The details
  list is no longer hidden behind "Show vehicle status": the widget uses it either way.
- 2026-11-27 — Home tiles follow the toggles (`claude/home-tiles-follow-toggles`): pure
  `ui/home/homeTiles(status, fields)` (`HomeTilesTest`, 4 tests) picks Home's tiles from
  `notificationFields`: RANGE, TWELVE_VOLT, ENGINE → CAR_ON, CLIMATE (new tile + `ic_pg_climate`,
  only when `climateOn` is reported). Lock state + drive battery always show. Settings group renamed
  "Vehicle details". Default fields gain TWELVE_VOLT and ENGINE so Home keeps those tiles, but
  only fresh installs get them: every settings save writes `notif_fields` in full, so existing
  installs keep their saved set (no migration: we can't tell a deliberate "off" from the old
  default). The CHANGELOG tells them to turn the tiles on under Vehicle details.
- 2026-11-27 — Debug app name (`claude/debug-app-name`): `app/src/debug/res/values/strings.xml`
  overrides `app_name` as "LEAVE/LOCK Debug", so the debug build (`.debug` ID, installed next to
  the release) is distinguishable in the launcher, App info, widget picker and the in-app
  wordmark. Release builds are unchanged; no CHANGELOG entry (not user-facing).
- 2026-11-27 — Welcome copy (`claude/welcome-copy`): `onboarding_welcome_body`,
  `help_hero_body` and the README intro no longer say "does one job"; they name status, manual
  lock/unlock + widget, and the parked spot. §1's "One job" and CONTRIBUTING's "keep the mission
  small" stay: they describe scope, not the feature list.
- 2026-11-27 — PIN not a password (`claude/pin-not-password`): #27's custom `bluelinkPin` hint
  didn't help; Google autofill still offered to save the PIN. Compose 1.12 overrides it:
  `KeyboardType.NumberPassword` makes the field set `ContentType.Password` itself, and
  `PasswordVisualTransformation` adds `password()` semantics → ViewStructure inputType 129 (text
  password). New `ui/components/PinField.kt`: `PinMask` (dots, not PasswordVisualTransformation),
  `PgPinField` (`KeyboardType.Number`, hint `bluelinkPin`), used by Login and Home's lock/unlock
  dialog. Never mask a non-password with PasswordVisualTransformation or NumberPassword.
- 0.4.0 (2026-11-27) — Release of the phone-test fixes #26–#32 (lock/unlock progress, autofill
  saves the password not the PIN, Vehicle details labels + Home tiles, welcome copy). Minor bump:
  Home's tiles and defaults changed. versionCode 3 → 4. `## [Unreleased]` rolled into
  `## [0.4.0]`; start a new `## [Unreleased]` heading with the next user-facing change.
- 2026-11-27 — Backup rules (`claude/data-extraction-rules`): `res/xml/data_extraction_rules.xml`
  had a `<full-backup-content>` root, which Android 12+ doesn't read as `dataExtractionRules`, so
  device-to-device transfer (not stopped by `allowBackup="false"` there) could copy app data,
  including `secure_v2` (unusable without the Keystore key, but still). Now a
  `<data-extraction-rules>` root excluding every domain from `<cloud-backup>` and
  `<device-transfer>`. Android 11 and below keep `fullBackupContent="false"`, so no separate
  file. No CHANGELOG entry (not user-visible).
- 2026-11-30 — Walk-away window and Demo banner (`claude/walkaway-window-demo-banner`). Phone
  check: the release app was left in Demo mode (fake car: 72%, 198 mi, "door open" whenever
  unlocked) and the debug app had auto-lock off, so nothing locked the real car; on top of that,
  both of the morning's runs skipped with "No walk-away confirmation" after the 20 s window. Now
  `REQUIRED_CONFIRM_TIMEOUT_MS` = 90 s when `requireWalkAwayConfirmation` is on (20 s otherwise,
  unchanged); Home's first item is a "Demo mode is on" banner (Open Settings) while `demoMode`
  is on; Demo runs log a line saying so. 3 new controller tests, 4 required-window tests moved
  to 90 s; 264 green, lint 0 errors.
- 2026-11-30 — Same branch, after the first car test: both runs ended "Skipped: Already locked"
  with the car unlocked. The debug app's `StatusCache` showed `car_reported_at` 2026-11-29 07:32
  (27 h old, LOCKED): Hyundai's cached snapshot hadn't updated after driving, and `LockPolicy`
  trusted LOCKED before the age check. Fix: age checks first, plus one live read when the
  snapshot is stale. Also 7× "Moved beyond the geofence" (both signals on, waiting for walking).
  With the user: any one signal confirms; new-install defaults AR + geofence + require on;
  require with no signal skips (was: locked on BT alone) and warns in Settings; walk-away skips
  post a "not locked" notice; radius in feet 50–250 ft (min 15 m for GPS error), documented in
  Settings and Help. The fixture now sets `requireWalkAwayConfirmation = false` explicitly.
  273 green. Note: `app/build` had a stuck Windows handle; tests ran with an init script that
  sets `layout.buildDirectory` to `build-alt/` (untracked, not committed).
- 2026-11-30 — Same branch: Home's Refresh (button and pull) showed yesterday's status, since it
  only read the cached snapshot (by design since 2026-11-05). Now `ManualStatusRead.read`: cached
  first; if not fresh (> 5 min), one live read (95 s cap), card text "Asking the car…"
  (`VehicleStatusUi.askingCar`); no answer → keeps the cached status with a "car didn't answer"
  note. App open still never wakes the car. 4 tests, 277 green, lint 0 errors.
- 2026-11-30 — Same branch: Hyundai's servers weren't updating the car's status at all (MyHyundai
  app and web portal too, confirmed by the user; the US `refresh: true` read returned the cached
  snapshot in ~200 ms, same request as `hyundai_kia_connect_api`). A run then skipped "Vehicle
  status too old" but Home said "Already secure — nothing to do": every skip mapped to
  `SKIPPED`. New `DetectionState.NOT_LOCKED` + `skipReason` (see §4a.3); 9 tests now expect
  NOT_LOCKED. 277 green, lint 0 errors.
- 0.5.0 (2026-11-30) — Release of PR #35 after the 2026-11-30 car tests passed (fresh status
  before locking, NOT_LOCKED skip reasons, either walk-away signal, geofence in feet, Refresh
  asks the car, Demo banner). Minor bump: new-install defaults and lock behaviour changed.
  versionCode 4 → 5. `## [Unreleased]` rolled into `## [0.5.0]`; start a new `## [Unreleased]`
  heading with the next user-facing change. Still ships `LegacySecureStoreReader` /
  security-crypto.
- 2026-11-30 — Activity log grouped by run (`claude/activity-runs`): `LogEntry.runId` / `outcome`,
  pure `activityItems()` (`ActivityItemsTest`, 6 tests), `RunTrigger` passed from the Bluetooth /
  geofence receivers through the service intent (their own trigger lines and the controller's
  "Trigger fired" line are gone). Home's Recent activity shows one expandable row per run. Messages
  reworded: "Hyundai reported the lock command done." → "Lock sent."; "A newer cached status
  reports locked." → "Locked. Hyundai confirmed it."; verify misses are INFO steps, not WARN;
  "Skipped: X" → "Not locked: x" ("Already locked. Nothing to do." for a fresh locked status);
  "Lock attempt aborted" → "Lock cancelled: <plain reason>"; dry run, verify-off, no-vehicle and
  status-retry lines plain. Started before #35 and finished after it: `main` merged in (no
  rebase); #35's paths are run steps too — the Demo line and live status read are steps, the
  "nothing can confirm you left" WARN and every `NOT_LOCKED` skip end the run with an outcome
  line. Tests updated, 4 controller tests added or extended; 285 green, lint 0 errors. Car test
  2026-11-30 (Pixel 11 Pro, debug build): passed — a walk-away lock and two reconnect cancels each
  showed as one row with the right headline; merged as #38. Also found (not a code issue): Android 16's notification
  organizer had bundled our notifications into silent Promotions and left a system group summary
  (`android.app.promotions`, badge on) that put a dot on the icon.
- 2026-11-28 — Permissions in the welcome flow (`claude/onboarding-permissions`): `PermissionGate`
  wrapped the whole app, so on first launch it showed before the welcome pages and asked for all
  four permissions in one tap, with one line of reason each, and blocked the app until all were
  granted. Removed. New `ui/permissions/AppPermission` + `openAppInfo` (moved from Settings),
  `MissingPermissionsCard` on Home; onboarding pages are welcome, how, safety, one page per
  applicable permission (icons: bluetooth, lock for notifications since there's no bell icon, pin,
  route), then "Finish setup". Settings asks for Nearby devices / Physical activity / fine location
  when their features need them (see §6). `AppPermissionTest` (3 tests).
- 2026-11-29 — Privacy page (`claude/onboarding-permissions`): a "Your data stays on your phone"
  page (new `ic_pg_shield`) sits between safety and the permission pages, and Help has a Privacy
  section (`help_privacy_*`). The claims hold only while the app has no analytics/crash-reporting
  SDK, talks to no host but `api.telematics.hyundaiusa.com`, keeps cloud backup off, and
  reverse-geocodes only for Remember parked location (`LocationHelper.currentParkedPlace`). Adding
  any other network call, SDK or geocode means updating `onboarding_privacy_body` and
  `help_privacy_*_d` in the same change.
- 2026-11-30 — Same branch, carried to a PR after 0.5.0: the work had stayed uncommitted in its
  worktree. Committed, then `origin/main` (0.5.0) merged in (no rebase); only CHANGELOG and
  this file conflicted. Since 0.5.0 turns Activity confirmation, Geofence confirmation and
  "Require walk-away confirmation" on for new installs, the Location and Physical activity pages
  are now "Recommended" (was "Optional", string `perm_need_optional` removed) and their copy says
  allowing neither means a required confirmation can't happen. Privacy text re-checked against
  0.5.0: the live status read (`refresh: true`, `ManualStatusRead`) still goes only to Hyundai's
  host, so no change. New `## [Unreleased]` CHANGELOG heading with the two entries.
- 2026-11-30 — #39's phone test passed (fresh-install walk-through approved); merged after
  `main` (#38) was merged into it (CHANGELOG / CLAUDE.md conflicts only).
- 0.6.0 (2026-11-30) — Release of #38 (activity log grouped by run) and #39 (permissions in the
  welcome flow, privacy page). Minor bump: first-launch flow and Home's activity list changed.
  versionCode 5 → 6. `## [Unreleased]` rolled into `## [0.6.0]`; start a new `## [Unreleased]`
  heading with the next user-facing change. Still ships `LegacySecureStoreReader` /
  security-crypto.
- 2026-11-30 — Arrival prelude and sign-in line (`claude/activity-arrival-signin`): after the
  #38 car test, "Arrived at the car — geofence armed." took 3 of Home's 7 rows. New
  `LogEntry.prelude` / `ActivityLog.add(prelude = …)`; the Bluetooth receiver logs arrival as a
  prelude, and `activityItems()` makes it the first step of the next run (`Run.timestamp` is now
  a field: the run's own first step). The login's "Sign in requested for <email>" line → "Signing
  in to Hyundai…" (no email in the Activity log; see 5b). 4 new `ActivityItemsTest` tests.
- 2026-12-01 — Steady Lock/Unlock pair (`claude/ui-refresh-design`; spec
  `docs/superpowers/specs/2026-12-01-ui-refresh-design.md` 5.4, plan
  `docs/superpowers/plans/2026-12-01-ui-refresh-1-lock-unlock.md`). Bug fixed: Home disabled Lock
  ("Already locked") on any LOCKED status, however old, so a stale snapshot blocked a manual lock.
  New pure `ui/home/manualButtons(lockState, statusAsOfEpochMs, now, inFlight)`
  (`ManualButtonsTest`, 11 tests): fresh = `statusAsOfEpochMs` known, not in the future, ≤
  `LockPolicy.MAX_STATUS_AGE_MS`; Lock = "Lock again" (Tonal) only for fresh LOCKED, else "Lock
  now" (Primary), disabled only while an unlock runs (drawn Secondary); Unlock = new
  `ButtonVariant.DangerOutline` "Unlock…", disabled only for fresh UNLOCKED. Home's `now` is a
  `produceState` keyed on the status time and command (set at once, then every 30 s): with only
  the 30 s tick, a just-saved status looked "from the future" and showed "Lock now". Disabled
  Secondary buttons now keep a `line` hairline. Strings `action_already_locked/unlocked` →
  `action_lock_again`, `action_unlock_ellipsis`. Checked on the API 37 emulator (Demo + Armed):
  unknown, unlocked, locked, locking, unlocking, light and dark, font 1.15×.
- 2026-12-01 — "Verify lock" description (`set_verify_lock_sub`) said verification sends one more
  lock; it never sends another command (see 4a.4). Now "After locking, ask Hyundai until it
  confirms the car is locked."
- 2026-12-01 — UI refresh part 2, Activity (`claude/ui-refresh-2-activity`; spec
  `docs/superpowers/specs/2026-12-01-ui-refresh-design.md` 5.3). New: `ActivityLogStore` /
  `data/log/FileActivityLogStore` (the log survives restarts; `MAX` 500 entries, newest kept),
  `LogEntry.headline` / `detail` / `manual`, `ui/activity/` (`ActivityPresentation`:
  `rowText`, `dayGroups`, `DayGroup`, `ActivityWhen`; `ActivityRow`: `ActivityItemRow`;
  `ActivityScreen` + `ActivityViewModel`; route `Routes.ACTIVITY`). Uses the existing `activityItems()` (from #38). Home shows 5 compact rows;
  "Full log" opens Activity. Run outcomes carry a headline and detail; skips that leave the car unlocked (other than "Already
  locked"), the no-walk-away line and the confirm-lock timeout moved from INFO to WARN. Privacy fix
  in `SettingsViewModel` / `AutoLockController`: exception messages (a network error holds the
  request URL, so the email) no longer reach the saved log, class names only.
  Stats keeps its flat log until part 3. Checked on the API 37 emulator (Demo + Armed): Home 5 rows
  with APP tag, Activity day group with counts, row expands to steps, Copy toast, Share chooser
  carries the export text, Clear asks then empties (and deletes the file), force-stop and reopen
  keeps the rows, `files/activity_log.json` holds no email, PIN or VIN, light and dark, font 1.15.
  Tests and lint green.
- 2026-12-01 — Crash with Nearby devices off (`claude/fix-startforeground-bt-permission`): with
  auto-lock on and `BLUETOOTH_CONNECT` not granted, opening the app (Home's START_WATCH), the
  switch, the tile, boot, the receivers or "Simulate leaving" called `startForegroundService`, and
  `startForeground` with type `connectedDevice` threw a SecurityException inside the service
  (Android 14+, targetSdk 37) — a crash on every launch, which also hid the permission card. New
  pure `service/ServiceStart.kt` (`canWatch(sdk, granted)`: API < 31 or granted;
  `serviceStart(action, …)` → FOREGROUND / STOP_ONLY / SKIP; `ServiceStartTest`, 5 tests) used by
  `safeStart`; `onStartCommand(null)` stops when it can't watch. Home: "Paused" + "Allow Nearby
  devices to start watching." while the switch is on but Nearby devices is off; watching resumes
  when it's granted (Home `LaunchedEffect`, Settings' Refresh devices grant); "Simulate leaving"
  shows a notice instead. Emulator (API 37): app open, switch off/on, Simulate leaving, grant via
  the card (→ Watching, foreground type connectedDevice), revoke while running (sticky restart
  stops), reboot (boot receiver skips): no crash. 308 tests, lint 0 errors.
- 2026-12-01 — Privacy fix in `MeteredBlueLinkClient`: thrown exceptions were saved to `ApiMetrics`
  as `ApiCall.detail = t.message`; a Ktor error from `vehicles()` holds the request URL
  (`/ac/v2/enrollment/details/{email}`), so the email reached DataStore, the Stats API calls list
  and its Copy text. Now the class name only. New `safeMetricsDetail` / `ApiCall.scrubbed()` /
  `MetricsSnapshot.scrubbed()` in `data/metrics/ApiMetrics.kt`: `record` drops details with "@",
  "://", "url=" or "/ac/v2/", and the saved snapshot is scrubbed once on load (re-saved if
  changed). Failure reasons from `UsBlueLinkClient` are fixed text, so they're kept. Tests:
  `MeteredBlueLinkClientTest` (exception tests expect class names; new email/`url=` test),
  new `ApiMetricsScrubTest` (4 tests).
- 2026-12-01 — UI refresh part 3, Diagnostics (`claude/ui-refresh-3-diagnostics`; spec 5.6, plan
  `docs/superpowers/plans/2026-12-01-ui-refresh-3-diagnostics.md`). "API statistics" is now
  "Diagnostics" (title, Settings button "Open diagnostics", Help section). Its Activity log section
  and Clear are gone (the log lives on the Activity screen); `StatsViewModel` no longer injects
  `ActivityLog`. "Command mode" shows "Dry run" / "Armed" via pure `ui/stats/commandModeLabel`
  (`DiagnosticsTextTest`, 2 tests). Package and route stay `stats`. API-call rows still show
  `ApiOutcome` names. Checked on the API 37 emulator (Demo, Dry run and Armed, light at 1.15×,
  dark at 1.0×, Help). 339 tests, lint 0 errors.
- 0.7.0 (2026-12-01) — Release of #41, #43–#47 (arrival prelude, UI refresh parts 1–3, the
  Nearby-devices crash fix, the email scrub in ApiMetrics). Minor bump: Home's buttons and
  activity list, the new Activity screen and Diagnostics changed. versionCode 6 → 7.
  `## [Unreleased]` rolled into `## [0.7.0]`; start a new `## [Unreleased]` heading with the next
  user-facing change. Still ships `LegacySecureStoreReader` / security-crypto.
- 2026-12-01 — UI refresh part 4, Settings categories (`claude/ui-refresh-4-settings-impl`; spec 5.5, plan
  `docs/superpowers/plans/2026-12-01-ui-refresh-4-settings.md`). Settings is now an overview
  (`SettingsScreen`): a run-mode strip (Armed / Dry run, pure `modeStrip(runMode, demoMode)`; "Change" opens
  Auto-lock), four `NavRow` categories with one-line summaries (pure `SettingsSummaries`, ≤ 35
  chars, `SummaryLengthTest`) and More (Activity, Diagnostics, Help, About with the version).
  Every setting moved unchanged onto `AutoLockSettingsScreen`, `CarAccountSettingsScreen`,
  `NotificationSettingsScreen` or `AppSettingsScreen` (Demo mode now on App); the Auto-lock page
  dropped its "Locking behaviour" title. The five routes live in a nested `settings_graph` and
  share one `SettingsViewModel` scoped to the graph entry, so its init (`vehicles` call) runs once
  per visit, not once per page. Shared page parts in `SettingsParts.kt`; `NavRow` added to
  `Porcelain.kt`. `SETTINGS_PLACEMENT` maps every `AppSettings` field to its page
  (`SettingsPlacementTest` fails on a field with no page and not in `NOT_ON_SETTINGS`). New:
  Notifications & sounds shows a `PermissionNotice` asking for POST_NOTIFICATIONS while it's off.
  Home's Demo banner opens `settings/app`. No locking-logic changes. 366 tests, lint 0 errors.
  Emulator check: 22 passed, 1 failed, 2 not run. The failure (at font scale 1.15× about 37
  characters fit, not 44) is resolved: shorter summary copy, cap 35, re-checked on the emulator.
  Not run (needs a signed-in session, for the Pixel check): the Check sign-in toast and the one-`vehicles`-call check for the shared ViewModel.
- 0.8.0 (2026-12-02) — Release of #49 (UI refresh 4: Settings categories; Pixel check passed
  2026-12-02 on a debug build, signed in and Armed at 1.15×). Minor bump: Settings layout changed.
  versionCode 7 → 8. `## [Unreleased]` rolled into `## [0.8.0]`; start a new `## [Unreleased]`
  heading with the next user-facing change. Still ships `LegacySecureStoreReader` / security-crypto.
- 2026-12-02 — Removed the security-crypto migration (`claude/remove-legacy-secure-store`), due
  since v0.3.0. `LegacySecureStoreReader` / `LegacySecretSource` and the
  `androidx.security:security-crypto` dependency are gone; `SecureStore` no longer copies old
  values or writes the `migrated` marker. New `OldSecureStore` / `OldSecureStoreFile` delete a
  leftover `autolock_secure` file and `_androidx_security_master_key_` without reading them
  (logged as a warning; a failed delete is retried next open). An install updating straight from
  0.2.0 signs in again. `SecureStoreMigrationTest` (11) replaced by `SecureStoreOldStoreTest` (5);
  `SecureStoreDeviceTest` seeds a stand-in file and key (2 tests pass on the API 37 emulator).
  361 tests, lint 0 errors.
- 2026-12-02 — Settings follow-ups (`claude/settings-follow-ups`). The mode strip said "Locks your
  car for real" for Armed in Demo mode; `modeStrip(runMode, demoMode)` now gives
  `settings_mode_demo_sub` ("Demo mode: simulated car only") whenever Demo mode is on (2 new
  tests in `SettingsSummariesTest`). `NavRow` added to the design system page (bundle, styles,
  types, `components/NavRow/`), then `design/web/` refreshed from it. Stale "Settings →
  Vehicle details" comment in `HomeScreen` fixed.
- 2026-12-02 — Dependabot #55 (KSP 2.3.14), #56 (Gradle 9.9.3) and #57 (AGP 9.5.3) merged.
  Compose BOM 2026.09.00 → 2026.11.01 (`claude/compile-sdk-37-1`, replaces #53): Compose 1.13
  requires compileSdk 37.1, so `compileSdk { version = release(37) { minorApiLevel = 1 } }`
  (targetSdk stays 37) and CI / release / docs/TESTING.md install `platforms;android-37.1`.
  Material 3 1.5 dropped the `Slider(value, …, thumb, track)` overload: `PgSlider` now builds a
  `SliderState` (remembered per steps + range, value copied in on each composition, drags still
  report through `onValueChange`) and draws its track from `coercedValueAsFraction`. Look unchanged.
- 0.9.0 (2026-12-02) — Release of #51, #52 and the build bumps #54–#58. Minor bump: an update
  straight from 0.2.0 now signs in again. versionCode 8 → 9. `## [Unreleased]` rolled into
  `## [0.9.0]`; start a new `## [Unreleased]` heading with the next user-facing change. Not
  Pixel-checked before release (unit tests, lint and an emulator slider check only).
- 2026-12-12 — Home's Lock is one tap (`claude/home-lock-one-tap`). The maintainer found the
  widget's Lock needed no PIN while Home's did; the PIN check only compared the typed PIN to the
  saved one (the app sends the saved PIN to Hyundai itself), so it added no security to the safe
  direction. Home's Lock button now calls `manualLock()` directly; the dialog is `UnlockDialog`
  (Unlock only); the three `home_lock_dialog_*` strings are gone. The rule is the pure
  `pinRefused(command, storedPin, enteredPin)` in `domain/ManualCommandLog.kt`
  (`ManualPinRuleTest`, 3 tests). Dry run, Armed, sign-in and in-flight checks are unchanged.
  366 tests, lint 0 errors. Windows note: when the recipe still fails with "Unable to delete
  directory" under app\build, delete the whole app\build folder and rerun.
- 2026-12-12 — Dependabot #65 (MockK 1.14.13), #67 (KSP 2.3.15), #63 (Compose BOM 2026.12.00)
  and #66 (Hilt 2.61) merged, 366 tests green after each. #64 (Kotlin 2.5.0) on hold, see 8.
- 0.10.0 (2026-12-12) — Release of #68 (Home's Lock is one tap, no PIN) and Dependabot #63, #65,
  #66, #67. Minor bump: Home's Lock behaviour changed. versionCode 9 → 10. `## [Unreleased]` rolled
  into `## [0.10.0]`; start a new `## [Unreleased]` heading with the next user-facing change. Not
  Pixel-checked before release.
- 2026-12-20 — Docs only (`claude/threat-map-release-checklist`): `docs/THREAT_MODEL.md` (threat
  map: assets, who we guard against, each risk as Covered / Accepted / Open, three open items)
  and `docs/RELEASE_CHECKLIST.md` (before the PR, release PR, tag and publish incl. signing-cert
  check, phone/car steps, after the release). Pointers added in 5b, 7b and 8.
