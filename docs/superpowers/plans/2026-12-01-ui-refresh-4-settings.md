# UI refresh part 4: Settings categories Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace Settings' 18-card scroll with an overview page (mode strip, four category rows with one-line summaries, a More group) and four sub-pages, without moving any stored setting.

**Architecture:** Pure functions in `ui/settings/SettingsSummaries.kt` build each category row's summary as a list of string-resource parts; a pure placement table (`SettingsPlacement.kt`) names the page of every `AppSettings` field and a test keeps it complete. Today's `SettingsScreen.kt` is split into one file per sub-page plus shared parts, under a nested `settings_graph` navigation graph whose back-stack entry owns **one** `SettingsViewModel` for all five pages. `AppSettings`, `SettingsRepository` and `SettingsBackup` are not touched.

**Tech Stack:** Kotlin, Jetpack Compose + Material 3 (Porcelain Grid components), Navigation Compose (nested graph), Hilt (`hiltViewModel(backStackEntry)`), Accompanist permissions, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-01-ui-refresh-design.md` §5.5 (also §2 anti-goals, §3 constraints, §7 done-when). Mockup: `docs/superpowers/specs/2026-12-01-ui-refresh/settings-structure.html`.

## Global Constraints

- Porcelain Grid components only (`ui/components/Porcelain.kt`), colours from `Porcelain.colors`, text from `PorcelainText`, spacing from `PorcelainSpace`. Cards chamfered top-right, 48dp touch targets, no shadows. Status always has words.
- Every layout must hold at font scale 1.15× (the maintainer's phone) and 1.0×, light and dark.
- "Losing a setting in the Settings reorganisation, or changing a stored settings key or backup format" is a failure. `data/settings/*`, `data/backup/*` get no changes.
- Request permissions in context, never as a gate (CLAUDE.md §6).
- "Verify lock" copy (`set_verify_lock_sub`) already shipped in #43: no work.
- Diagnostics was renamed in part 3 (#47): here it only becomes a plain More row.
- Each user-facing change gets a CHANGELOG entry under a new `## [Unreleased]` heading (0.7.0 rolled the last one); CLAUDE.md §3 / §6 / §9 updated in the same change.
- Branch: `claude/ui-refresh-4-settings`, cut from `main` at `d47385c` (v0.7.0). No force-push; merge `main` in if it moves. Squash-merge with the PR title as subject.
- Build env (Windows): `JAVA_HOME=C:\Users\mrthi\.jdks\jbr-21.0.11`; fresh worktree needs `ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk`; if `app\build` gives AccessDenied, `gradlew --stop`, delete `app\build`, rebuild with `--no-daemon`.

## Review Focus

1. **One ViewModel per page reloads vehicles.** `SettingsViewModel.init` calls `refreshDevices()` and, when signed in, `loadVehicles()` (a Hyundai API call). A plain `hiltViewModel()` on each of five routes would fire it on every sub-page open. Expected: one VM scoped to `settings_graph`, so opening all four pages costs one `vehicles()` call. (Task 3 Step 3; Task 5 Step 4 checks Diagnostics' call list.)
2. **Permission grant side effects lost in the move.** Physical activity grant must still re-send START_WATCH; Nearby devices grant must still `refreshDevices()` and re-send START_WATCH; location must still ask fine first, then "Allow all the time". Expected: each works from its new page. (Task 3 Step 2 keeps the callbacks in shared helpers; Task 5 Step 4 checks each with `adb shell pm revoke`.)
3. **Toasts from the ViewModel.** "Check sign-in" and backup results come through `viewModel.notice`. Expected: shown once, on the page that caused them, not lost because the collector lived on the old screen. (Task 3 Step 2 `SettingsNotices`; Task 5 Step 4.)
4. **Long or missing values in a summary.** A long car nickname, a missing car or Bluetooth, notifications blocked, a 180 s grace: the row must stay one line and say what's missing. Expected: ≤ 44 characters in English for every worst case, `maxLines = 1` with an ellipsis as the backstop. (Task 1 `SummaryLengthTest`.)
5. **A new `AppSettings` field added later with no page.** Expected: a test fails until it's placed. (Task 2.)

Not in this plan (noted): `SettingsBackup` doesn't carry `requireWalkAwayConfirmation`, `verifyLock`, `dontLockIfOpen`, `retryWindowMinutes`, `departureSummary` (pre-existing; out of scope, since the backup format must not change here). The mockup's renamed rows ("Walking", "Check the lock", "Keep trying" as a sub-page) are not adopted: the spec says sub-pages hold "today's rows/cards", so titles stay. There's no bell icon in `design/`; Notifications & sounds uses `ic_pg_bolt` rather than adding an icon outside the design page.

---

### Task 1: Category summaries and the mode strip

**Files:**
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/SettingsSummaries.kt`
- Test: `app/src/test/java/io/github/gthibo/leavenlock/ui/settings/SettingsSummariesTest.kt`
- Test: `app/src/test/java/io/github/gthibo/leavenlock/ui/settings/SummaryLengthTest.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `AppSettings`, `RunMode`, `ThemeMode`; existing `R.string.set_armed` ("Armed"), `R.string.set_dry_run` ("Dry run").
- Produces:
  - `data class SummaryPart(@StringRes val res: Int, val args: List<Any> = emptyList())`
  - `const val SUMMARY_SEPARATOR = " · "`
  - `fun autoLockSummary(s: AppSettings): List<SummaryPart>`
  - `fun carAccountSummary(s: AppSettings, signedIn: Boolean): List<SummaryPart>`
  - `fun notificationsSummary(s: AppSettings, notificationsAllowed: Boolean): List<SummaryPart>`
  - `fun appSummary(s: AppSettings): List<SummaryPart>`
  - `data class ModeStrip(@StringRes val title: Int, @StringRes val subtitle: Int)` and `fun modeStrip(mode: RunMode): ModeStrip`
  - `@Composable fun summaryText(parts: List<SummaryPart>): String` (resolves each part with `stringResource(res, *args.toTypedArray())`, joins with `SUMMARY_SEPARATOR`)

**Rules** (every summary has at most 3 parts):
- Auto-lock: part 1 = first match of `!useBluetoothTrigger` → `sum_bt_trigger_off`; `requireWalkAwayConfirmation && !useActivityRecognition && !useGeofence` → `sum_no_signal`; both signals → `sum_signals_both`; activity only → `sum_signals_walking`; geofence only → `sum_signals_geofence`; else `sum_signals_bt_only`. Part 2 = `sum_grace(graceSeconds)`. Part 3 = `scheduleEnabled` ? `sum_set_hours` : `sum_all_day`.
- Car & account: gaps = (`!signedIn` → `sum_not_signed_in`), (`signedIn && vehicleId == null` → `sum_no_car`), (`carBluetoothMac == null` → `sum_pick_bt`). Any gap → the gaps only. Else [`sum_plain(vehicleNickname)` or `sum_car_selected` when the nickname is null, `sum_signed_in`, `sum_bt_set`].
- Notifications & sounds: `!notificationsAllowed` → [`sum_notif_blocked`] alone. Else [`pinNotification` ? `sum_pinned` : `sum_not_pinned`, `soundOnLock` ? `sum_sound_on` : `sum_sound_off`, `hapticOnLock` ? `sum_vibrate_on` : `sum_vibrate_off`].
- App: `demoMode` → [`sum_demo_on`, theme]; else [theme, `autoRefreshIntervalMinutes == 0` ? `sum_autocheck_off` : `sum_autocheck(minutes)`]. Theme: `sum_theme_system` / `sum_theme_light` / `sum_theme_dark` (exhaustive `when`, no `else`).
- Mode strip: `ARMED` → (`set_armed`, `settings_mode_armed_sub`); `DRY_RUN` → (`set_dry_run`, `settings_mode_dry_sub`). Exhaustive `when`.

- [ ] **Step 1: Add the strings** (exact copy) to `strings.xml`, near the other `settings_*` strings:

| name | text |
|---|---|
| `settings_mode_armed_sub` | Locks your car for real |
| `settings_mode_dry_sub` | Never sends a real lock |
| `settings_mode_change` | Change |
| `settings_group_more` | More |
| `settings_cat_auto_lock` | Auto-lock |
| `settings_cat_car` | Car &amp; account |
| `settings_cat_notifications` | Notifications &amp; sounds |
| `settings_cat_app` | App |
| `settings_more_diag_sub` | API calls, rate limits |
| `settings_more_about_sub` | Version %1$s · What\'s new |
| `sum_bt_trigger_off` | Bluetooth off |
| `sum_no_signal` | No walk-away signal |
| `sum_signals_both` | Walking + geofence |
| `sum_signals_walking` | Walking |
| `sum_signals_geofence` | Geofence |
| `sum_signals_bt_only` | Bluetooth only |
| `sum_grace` | %1$d s wait |
| `sum_all_day` | all day |
| `sum_set_hours` | set hours |
| `sum_not_signed_in` | Not signed in |
| `sum_no_car` | No car selected |
| `sum_pick_bt` | Pick your car\'s Bluetooth |
| `sum_plain` | %1$s |
| `sum_car_selected` | Car selected |
| `sum_signed_in` | signed in |
| `sum_bt_set` | Bluetooth set |
| `sum_notif_blocked` | Notifications not allowed |
| `sum_pinned` | Pinned |
| `sum_not_pinned` | Not pinned |
| `sum_sound_on` / `sum_sound_off` | lock sound on / lock sound off |
| `sum_vibrate_on` / `sum_vibrate_off` | vibrate on / vibrate off |
| `sum_demo_on` | Demo mode on |
| `sum_theme_system` / `_light` / `_dark` | System theme / Light theme / Dark theme |
| `sum_autocheck` | auto-check every %1$d min |
| `sum_autocheck_off` | auto-check off |

- [ ] **Step 2: Write the failing tests** in `SettingsSummariesTest` (one `@Test` per line; `p(res, vararg args)` builds a `SummaryPart`; `AppSettings()` defaults have AR + geofence + require on, grace 45, schedule off):

```kotlin
autoLock_defaults            -> autoLockSummary(AppSettings()) == listOf(p(sum_signals_both), p(sum_grace, 45), p(sum_all_day))
autoLock_walkingOnly         -> useGeofence=false: first part sum_signals_walking
autoLock_geofenceOnly        -> useActivityRecognition=false: first part sum_signals_geofence
autoLock_btOnly              -> both off, require off: first part sum_signals_bt_only
autoLock_requiredNoSignal    -> both off, require on: first part sum_no_signal
autoLock_btTriggerOff        -> useBluetoothTrigger=false (signals on): first part sum_bt_trigger_off
autoLock_setHours            -> scheduleEnabled=true: last part sum_set_hours
car_allSet                   -> accountEmail="x", vehicleId="v", vehicleNickname="2027 IONIQ 5", carBluetoothMac="m", signedIn=true
                                == listOf(p(sum_plain,"2027 IONIQ 5"), p(sum_signed_in), p(sum_bt_set))
car_noNickname               -> same, vehicleNickname=null: first part p(sum_car_selected)
car_notSignedIn              -> signedIn=false, no mac == listOf(p(sum_not_signed_in), p(sum_pick_bt))
car_signedInNoCar            -> signedIn=true, vehicleId=null, mac set == listOf(p(sum_no_car))
notif_defaults               -> notificationsSummary(AppSettings(), true) == listOf(p(sum_pinned), p(sum_sound_off), p(sum_vibrate_on))
notif_blocked                -> notificationsSummary(AppSettings(), false) == listOf(p(sum_notif_blocked))
app_defaults                 -> appSummary(AppSettings()) == listOf(p(sum_theme_system), p(sum_autocheck_off))
app_darkEvery30              -> themeMode=DARK, autoRefreshIntervalMinutes=30 == listOf(p(sum_theme_dark), p(sum_autocheck, 30))
app_demo                     -> demoMode=true, themeMode=LIGHT == listOf(p(sum_demo_on), p(sum_theme_light))
mode_armed / mode_dryRun     -> modeStrip(ARMED) == ModeStrip(set_armed, settings_mode_armed_sub); DRY_RUN likewise
atMostThreeParts             -> every list above has size <= 3
```

- [ ] **Step 3: Write the failing `SummaryLengthTest`.** It reads `src/main/res/values/strings.xml` (unit tests run with the `app` module as working directory), maps a resource id to its name via `R.string::class.java.fields`, unescapes `\'` and `&amp;`, formats with the part's args (`String.format(Locale.US, …)`), and joins with `SUMMARY_SEPARATOR`. Assert each worst case is ≤ **44** characters (the text column on a 412dp phone at 1.15× holds about that many Instrument Sans characters at `bodySm`; the emulator check in Task 5 confirms):
  - Auto-lock: `useBluetoothTrigger=false, graceSeconds=180, scheduleEnabled=true`; also both signals on, grace 180, set hours.
  - Car: not signed in, no mac; signed in, no car, no mac; all set with nickname `"2027 IONIQ 5"`.
  - Notifications: not pinned, sound off, vibrate off; blocked.
  - App: System theme + every 15 min; Demo + System theme.

- [ ] **Step 4: Run them to make sure they fail**

Run: `./gradlew testDebugUnitTest --tests "*SettingsSummariesTest" --tests "*SummaryLengthTest"`
Expected: compile failure, `Unresolved reference: autoLockSummary`.

- [ ] **Step 5: Implement `SettingsSummaries.kt`** per the Interfaces and Rules above. `summaryText` is the only composable in the file.

- [ ] **Step 6: Run them to make sure they pass**

Run: same command. Expected: all PASS.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/ui/settings/SettingsSummaries.kt app/src/test/java/io/github/gthibo/leavenlock/ui/settings app/src/main/res/values/strings.xml
git commit -m "Settings: one-line category summaries and mode strip text"
```

### Task 2: Every setting has one page

**Files:**
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/SettingsPlacement.kt`
- Test: `app/src/test/java/io/github/gthibo/leavenlock/ui/settings/SettingsPlacementTest.kt`

**Interfaces:**
- Produces: `enum class SettingsPage { AUTO_LOCK, CAR_ACCOUNT, NOTIFICATIONS, APP }`, `val SETTINGS_PLACEMENT: Map<String, SettingsPage>`, `val NOT_ON_SETTINGS: Set<String>` (keys are `AppSettings` property names). Task 3 builds each page from this table's grouping; Task 5's device checklist walks it.

The table (spec §5.5 "Where every current setting goes"):
- `AUTO_LOCK`: runMode, requireConfirmationBeforeLock, useBluetoothTrigger, useActivityRecognition, useGeofence, geofenceRadiusMeters, requireWalkAwayConfirmation, graceSeconds, dontLockIfOpen, verifyLock, retryWindowMinutes, scheduleEnabled, scheduleStartMinutes, scheduleEndMinutes
- `CAR_ACCOUNT`: accountEmail, vehicleId, vehicleNickname, carBluetoothMac, carBluetoothName, rememberParkedLocation, lowVoltageAlert, lowVoltageThreshold
- `NOTIFICATIONS`: pinNotification, showAppBadge, showNotificationIcon, showLockNowAction, showStatusInNotification, notificationFields, departureSummary, hapticOnLock, soundOnLock, customLockSoundUri
- `APP`: themeMode, autoRefreshOnOpen, autoRefreshIntervalMinutes, demoMode
- `NOT_ON_SETTINGS`: enabled (Home's switch), dynamicColor (unused, kept for backups), parkedLabel, parkedLat, parkedLng (data), knownVehicles (cache), onboardingComplete

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun everyFieldIsPlacedOrExcluded() {
    val fields = AppSettings::class.java.declaredFields
        .filterNot { it.isSynthetic || java.lang.reflect.Modifier.isStatic(it.modifiers) }
        .map { it.name }.toSet()
    assertEquals(fields, SETTINGS_PLACEMENT.keys + NOT_ON_SETTINGS)
}
@Test fun noFieldIsBothPlacedAndExcluded() = assertTrue((SETTINGS_PLACEMENT.keys intersect NOT_ON_SETTINGS).isEmpty())
@Test fun demoModeIsOnApp() = assertEquals(SettingsPage.APP, SETTINGS_PLACEMENT["demoMode"])
@Test fun everyPageHasSettings() = assertEquals(SettingsPage.entries.toSet(), SETTINGS_PLACEMENT.values.toSet())
```

- [ ] **Step 2: Run them to make sure they fail**

Run: `./gradlew testDebugUnitTest --tests "*SettingsPlacementTest"`
Expected: compile failure, `Unresolved reference: SETTINGS_PLACEMENT`.

- [ ] **Step 3: Implement `SettingsPlacement.kt`** with the table above and a KDoc saying: adding an `AppSettings` field means placing it here and on that page.

- [ ] **Step 4: Run them to make sure they pass.** Expected: 4 PASS (43 fields = 36 placed + 7 excluded).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/ui/settings/SettingsPlacement.kt app/src/test/java/io/github/gthibo/leavenlock/ui/settings/SettingsPlacementTest.kt
git commit -m "Settings: placement table so no setting goes missing"
```

### Task 3: Overview, four sub-pages, one shared ViewModel

**Files:**
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/components/Porcelain.kt` (add `NavRow`)
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/SettingsParts.kt`
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/AutoLockSettingsScreen.kt`
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/CarAccountSettingsScreen.kt`
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/NotificationSettingsScreen.kt`
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/AppSettingsScreen.kt`
- Modify (rewrite as the overview): `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/SettingsScreen.kt`
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/AppNavigation.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: Task 1's summary functions, `summaryText`, `modeStrip`; Task 2's grouping; `SettingsViewModel` unchanged (`settings`, `extras`, `notice`, every setter).
- Produces:
  - `@Composable fun NavRow(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, summary: String? = null, @DrawableRes icon: Int? = null, divider: Boolean = true)` in `Porcelain.kt`: optional `Hairline`, then a full-width clickable `Row`, min height 64dp with an icon (52dp without), `IconWell(icon, size = 40.dp, iconSize = 22.dp)`, title `PorcelainText.bodyStrong`, summary `PorcelainText.bodySm` in `mutedText` with `maxLines = 1, overflow = TextOverflow.Ellipsis`, trailing `PgIcon(R.drawable.ic_pg_arrow_right, null, size = 16.dp, tint = mutedText)`. Role `Button` semantics.
  - Routes: `SETTINGS_GRAPH = "settings_graph"`, `SETTINGS = "settings"` (overview, graph start), `SETTINGS_AUTO_LOCK = "settings/auto_lock"`, `SETTINGS_CAR = "settings/car"`, `SETTINGS_NOTIFICATIONS = "settings/notifications"`, `SETTINGS_APP = "settings/app"`.
  - `SettingsScreen(onBack, onOpenAutoLock, onOpenCar, onOpenNotifications, onOpenApp, onOpenActivity, onOpenDiagnostics, onOpenHelp, onOpenAbout, viewModel: SettingsViewModel)`
  - `AutoLockSettingsScreen(onBack, viewModel)`, `CarAccountSettingsScreen(onBack, onLogin, viewModel)`, `NotificationSettingsScreen(onBack, viewModel)`, `AppSettingsScreen(onBack, viewModel)`; each `viewModel: SettingsViewModel` with no default.

- [ ] **Step 1: `NavRow`** in `Porcelain.kt` as above, next to `SettingRow`. It is built only from existing pieces and tokens (`IconWell`, `Hairline`, `PgIcon`, the mockup's approved row); if the maintainer wants it on the design-system page first, do that before this step (CLAUDE.md §6b order).

- [ ] **Step 2: `SettingsParts.kt`.** Move, unchanged, from today's `SettingsScreen.kt`: `Section`, `GroupTitle`, `PermissionNotice`, `RowToggle`, `SelectableRow`, `formatMinutes`, `openBatterySettings` (all `internal`). Add:
  - `@Composable internal fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit)`: today's `Scaffold` + `PgTopBar(title, onBack)` + scrolling `Column` with today's padding and `spacedBy(PorcelainSpace.s4)`.
  - `@Composable internal fun SettingsNotices(viewModel: SettingsViewModel)`: today's `notice` → Toast → `clearNotice()` `LaunchedEffect`. Called at the top of every sub-page and the overview (only the visible page collects it).
  - `internal class LocationAccess(val granted: Boolean, val request: () -> Unit)` and `@Composable internal fun rememberLocationAccess(): LocationAccess`: today's fine-then-background logic (lines 82–91), unchanged.
  - `@Composable internal fun rememberActivityPermission(enabled: Boolean): PermissionState`-style helper and `rememberBluetoothPermission(viewModel, enabled)` keeping today's grant callbacks exactly: activity grant + `enabled` → `AutoLockService.startWatching(context)`; Bluetooth grant → `viewModel.refreshDevices()`, and + `enabled` → `startWatching`. Return `granted` folded with the `minSdk` check as today (`hasActivity`, `hasBluetooth`).

- [ ] **Step 3: Navigation.** In `AppNavigation.kt` replace `composable(Routes.SETTINGS)` with `navigation(startDestination = Routes.SETTINGS, route = Routes.SETTINGS_GRAPH) { … }` holding the five destinations. Each gets the shared VM with
  `val parent = remember(entry) { navController.getBackStackEntry(Routes.SETTINGS_GRAPH) }; val vm: SettingsViewModel = hiltViewModel(parent)`.
  Overview callbacks navigate to the four sub-routes, `Routes.ACTIVITY`, `Routes.STATS`, `Routes.HELP`, `Routes.ABOUT`; Car's `onLogin` → `Routes.LOGIN`. Home's `onOpenSettings` keeps `navigate(Routes.SETTINGS)`. The widget unlock `popBackStack(Routes.HOME, …)` is unchanged.

- [ ] **Step 4: Sub-pages**, moving today's blocks unchanged (same strings, setters, conditions), in this order. Section titles: existing strings where they fit, new ones listed in Step 6.
  - **Auto-lock** (`settings_cat_auto_lock`): `sec_locking` — Dry run / Armed radios, Confirm before locking. `sec_how_left` — Bluetooth disconnect, Activity (+ request on turn-on + notice), Geofence (+ location request + notice) + radius slider, Require walk-away (+ no-signal warning). `sec_before_after` — Grace slider, Don't lock if open, Verify lock, Retry window slider. `sec_when_runs` — Only during set hours (+ From / Until).
  - **Car & account** (`settings_cat_car`): `sec_account` (sign in/out, Reload vehicles, Check sign-in), `sec_vehicle` (picker), `sec_car_bt` (Refresh devices asks Nearby devices first, notice, device list), `sec_parked` — Remember parked location (+ location request + notice), `sec_low_volt` (toggle + threshold).
  - **Notifications & sounds** (`settings_cat_notifications`): `sec_notification` — Pin, Badge, Status-bar icon, "Lock now" button, Show vehicle status, Vehicle details fields. `sec_after_lock` — Departure summary, Vibrate on lock, Sound on lock (+ current sound, Choose / Use default, Test / Play default; the ringtone `rememberLauncherForActivityResult` moves here).
  - **App** (`settings_cat_app`): `sec_appearance` (theme radios), `sec_status_updates` — Auto-refresh on open, Background auto-check choice row, `sec_demo` — Demo mode toggle, `sec_keep_running` (unchanged), `sec_backup` (unchanged; both document launchers move here).

- [ ] **Step 5: Overview** (`SettingsScreen.kt`, title `settings_title`):
  - Mode strip: `PgCard(tone = CardTone.Hero, cut = 24.dp)` holding a full-width clickable `Row` (min 48dp, opens Auto-lock): `modeStrip(settings.runMode)` title in `PorcelainText.heading2`, subtitle `bodySm`, then "Change" (`settings_mode_change`) as text + `ic_pg_arrow_right`. Content colours come from `LocalOnHero` (on-teal-deep). Replaces today's hero card.
  - `Eyebrow(settings_title)`, then one `PgCard(contentPadding = horizontal s5, spacing = 0.dp)` with four `NavRow`s (first `divider = false`): Auto-lock `ic_pg_lock`, Car & account `ic_pg_car`, Notifications & sounds `ic_pg_bolt`, App `ic_pg_sliders`; summaries via `summaryText(…)`. `signedIn` = `extras.signedIn || settings.accountEmail != null` (today's rule). `notificationsAllowed` = Notifications not in `rememberMissingPermissions().missing` (same rule as Home's card).
  - `Eyebrow(settings_group_more)`, one card with `NavRow`s without icons: Activity (`activity_title`), Diagnostics (`stats_title`, summary `settings_more_diag_sub`), Help (`sec_help`), About (`sec_about`, summary `settings_more_about_sub` with `BuildConfig.VERSION_NAME`).

- [ ] **Step 6: Strings.** Add: `sec_locking` "Locking", `sec_how_left` "How it knows you left", `sec_before_after` "Before and after locking", `sec_when_runs` "When it runs", `sec_parked` "Parked spot", `sec_after_lock` "After locking", `sec_status_updates` "Status updates", `sec_demo` "Demo". Then `grep -rn` each of these and delete the ones with no remaining user: `settings_hero_eyebrow`, `settings_hero_subtitle`, `sec_safety`, `sec_detection`, `sec_timing`, `sec_behaviour`, `sec_reliability`, `sec_schedule`, `sec_diagnostics`, `set_locking_behaviour`, `set_diag_intro`, `set_open_stats`, `set_help_intro`, `set_open_help`, `set_about_intro`, `set_open_about`. Keep `sec_help`, `sec_about` (More rows).

- [ ] **Step 7: Build, test, lint**

Run: `./gradlew testDebugUnitTest lint assembleDebug`
Expected: BUILD SUCCESSFUL, all tests pass, lint 0 errors.

- [ ] **Step 8: Confirm nothing in data changed**

Run: `git diff --stat main -- app/src/main/java/io/github/gthibo/leavenlock/data`
Expected: no output.

- [ ] **Step 9: Commit**

```bash
git add -A app/src
git commit -m "Settings: overview with categories and four sub-pages"
```

### Task 4: Notifications notice and the Demo banner

**Files:**
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/settings/NotificationSettingsScreen.kt`
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/home/HomeScreen.kt` (`DemoModeBanner` callback), `app/src/main/java/io/github/gthibo/leavenlock/ui/AppNavigation.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `AppPermission.NOTIFICATIONS`, `PermissionNotice`, `openAppInfo`, `Routes.SETTINGS_APP`.
- Produces: `HomeScreen(…, onOpenDemoSettings: () -> Unit, …)`.

- [ ] **Step 1: Notifications notice.** Settings never asked for Notifications before (only the welcome page and Home's card did); its page is now the natural place. At the top of Notifications & sounds, on Android 13+ while `POST_NOTIFICATIONS` isn't granted, show `PermissionNotice(set_notif_perm_needed, perm_allow, request, openAppInfo)`. On grant, if `settings.enabled`, `AutoLockService.startWatching(context)` (re-posts the watching notification). New string `set_notif_perm_needed`: "Notifications are off for LEAVE/LOCK, so you won\'t see auto-lock runs or hear the lock sound."

- [ ] **Step 2: Demo banner opens App.** Demo mode now lives on App, so Home's "Demo mode is on" banner navigates to `Routes.SETTINGS_APP` (new `onOpenDemoSettings` parameter; the top-bar Settings button keeps `onOpenSettings`). Back from App returns to Home.

- [ ] **Step 3: Build, test, lint** — same command as Task 3 Step 7, same expectation.

- [ ] **Step 4: Commit**

```bash
git add -A app/src
git commit -m "Settings: ask for notifications on its page; Demo banner opens App"
```

### Task 5: Docs and the device check

**Files:**
- Modify: `CHANGELOG.md`, `CLAUDE.md`

- [ ] **Step 1: CHANGELOG.** New `## [Unreleased]` heading above `## [0.7.0]`, entry: **Settings has an overview.** A line at the top says whether LEAVE/LOCK locks for real (Armed) or only practises (Dry run). Below it, four categories (Auto-lock, Car & account, Notifications & sounds, App), each with a one-line summary of what's set, and More: Activity, Diagnostics, Help, About. Every setting is still there; Demo mode moved to App. Notifications & sounds asks for notifications if they're off.

- [ ] **Step 2: CLAUDE.md.**
  - §3 `ui/`: `settings/` (overview `SettingsScreen` + `AutoLockSettingsScreen`, `CarAccountSettingsScreen`, `NotificationSettingsScreen`, `AppSettingsScreen` under the `settings_graph` nav graph, one `SettingsViewModel` scoped to it; pure `SettingsSummaries` (one-line category summaries, ≤ 44 chars, `SummaryLengthTest`) and `SettingsPlacement` (every `AppSettings` field's page)); `components/`: add `NavRow`.
  - §6: Settings asks in context *on the page that owns the feature*: Car & account → Nearby devices (Refresh devices), parked spot → location; Auto-lock → Physical activity, geofence → location; Notifications & sounds → Notifications. A new `AppSettings` field goes into `SettingsPlacement` and onto that page.
  - §8: "Where we left off" → part 4 built on `claude/ui-refresh-4-settings`, waiting for the Pixel check.
  - §9: dated entry for this branch (what moved, shared VM, placement test, notifications notice, Demo banner target, test count).

- [ ] **Step 3: Full build.** `./gradlew testDebugUnitTest lint assembleDebug` → BUILD SUCCESSFUL, lint 0 errors. Note the test count for §9.

- [ ] **Step 4: Emulator check** (`Medium_Phone_API_37.0`, debug build `io.github.gthibo.leavenlock.debug`), at font scale 1.15 and 1.0 (`adb shell settings put system font_scale 1.15`, reset after), light and dark:
  - Overview: mode strip reads Armed / Dry run and "Change" opens Auto-lock; each summary is one line and changes when its setting changes (flip a toggle, go Back); the Car row says "Not signed in · Pick your car's Bluetooth" in a signed-out Demo install.
  - Walk `SETTINGS_PLACEMENT` page by page: every setting it lists is on that page and works.
  - Permissions, one at a time after `adb shell pm revoke io.github.gthibo.leavenlock.debug <perm>`: `BLUETOOTH_CONNECT` via Refresh devices (list fills, watching resumes if on); `ACTIVITY_RECOGNITION` via the Activity toggle; `ACCESS_FINE_LOCATION` then background via Geofence and via Remember parked location; `POST_NOTIFICATIONS` via the new notice.
  - Toasts: Check sign-in (Armed, signed in) and Export to app folder each show once.
  - Shared VM: signed in, clear Diagnostics' API calls, open Settings and all four sub-pages → Diagnostics lists one `vehicles` call.
  - More: Activity, Diagnostics, Help, About open; About row shows the version. Home's Demo banner opens App; system Back from every sub-page returns to the overview.
  - The Pixel check (spec §7) is the maintainer's, after the PR.

- [ ] **Step 5: Commit**

```bash
git add CHANGELOG.md CLAUDE.md
git commit -m "Docs: Settings categories (UI refresh part 4)"
```
