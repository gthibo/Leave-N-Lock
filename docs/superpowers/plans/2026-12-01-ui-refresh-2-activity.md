# UI refresh, part 2: short results, saved log, Home rows, Activity screen — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every run ends with a short result ("Locked" · "Hyundai confirmed it"), the activity log is saved on the phone (500 lines), Home shows 5 compact rows with a "Full log →" link, and a new Activity screen shows the whole log grouped by day.

**Architecture:** `LogEntry` gains `headline` / `detail` / `manual`, written where each line is logged (controller, manual commands, arrival receiver). `ActivityLog` keeps its `StateFlow` API but restores from and saves to an `ActivityLogStore` (domain interface; `FileActivityLogStore` in `data/log/`, a JSON file in the app's files dir). Pure functions in `ui/activity/` turn items into row text, time labels and day groups (unit-tested); Home and the new Activity screen share one row composable.

**Tech Stack:** Kotlin, Jetpack Compose + Material 3, Porcelain Grid components, Hilt, kotlinx.serialization, kotlinx-coroutines-test, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-01-ui-refresh-design.md` — sections 5.1 (short results), 5.2 (Home Recent activity), 5.3 (Activity screen, saved log). Mockups: `docs/superpowers/specs/2026-12-01-ui-refresh/recent-activity.html` (frame 3) and `activity-screen.html`. Part 1's plan for style: `docs/superpowers/plans/2026-12-01-ui-refresh-1-lock-unlock.md`.

## Global Constraints

- Porcelain Grid only: `Porcelain.colors`, `PorcelainText`, `PorcelainSpace`, components from `ui/components/Porcelain.kt`; cards chamfered; 48dp touch targets; no shadows; sentence-case, short, factual copy (CLAUDE.md §6b).
- The Activity log never holds the account email, PIN, VIN, tokens or auth headers (CLAUDE.md §5b). Saving it to disk makes this matter more: no new log line may include them.
- Saved log: a private file in the app's files dir, never sent anywhere; backup rules already exclude every domain (`data_extraction_rules.xml`, `allowBackup=false`). Writes on `Dispatchers.IO`; a failed write or unreadable file is never fatal.
- `ActivityLog.MAX` = **500** lines (was 100).
- Home shows **5** items. Activity screen shows everything kept.
- Clock times through `ui/util/TimeFormat` (device 12/24 h); no hard-coded `"HH:mm"` on screen. Clipboard export keeps its fixed 24-hour format.
- Stats' Activity log section stays as it is (removed in part 3, Diagnostics). Settings › More › Activity comes with part 4 (Settings categories).
- Build: `export JAVA_HOME='C:\Users\mrthi\.jdks\jbr-21.0.11'` before Gradle. If `app\build` gives AccessDenied: `./gradlew --stop`, delete `app/build`, rebuild with `--no-daemon`. In Git Bash, prefix adb commands that use device paths with `MSYS_NO_PATHCONV=1`.
- Branch `claude/ui-refresh-2-activity` (cut from `main` at a2bab20). No force-push; bring `main` in by merging.
- Every user-facing change gets a CHANGELOG `## [Unreleased]` entry and CLAUDE.md §3 / §9 lines in the same change.

## Review Focus

1. **A log saved by this version's first build, or a file with unknown keys** (a later version added a field): entries without `headline` load and show their full message as the headline; unknown keys are ignored. Test in Task 2 (`FileActivityLogStoreTest.readsEntriesWithoutHeadlineFields`, `ignoresUnknownKeys`).
2. **A half-written or corrupt file** (process killed mid-write): the log starts empty and keeps working; the file is replaced on the next save. Writes go to a temp file then rename. Tests in Task 2 (`corruptFileLoadsEmpty`, `saveReplacesFileAtomically`).
3. **Lines logged before the restore finishes** (a Bluetooth trigger right after a reboot): they are kept, merged with the restored ones, newest first, and the next save contains both. Test in Task 2 (`ActivityLogTest.linesAddedBeforeRestoreAreKept`).
4. **Midnight:** a run that starts at 11:59 PM and ends at 12:02 AM belongs to the day it started (its `Run.timestamp`); "Yesterday" is the previous local calendar day, not "24 h ago". Tests in Task 3 (`runIsGroupedByItsStartDay`, `yesterdayIsTheCalendarDayBefore`).
5. **A run still going** (no outcome line yet): its row headline is its latest step's message (as today), it gets no detail, and it isn't counted in the day's counts. Test in Task 3 (`runWithoutOutcomeShowsLatestStepAndIsNotCounted`).
6. **Clear while a save is pending:** the file ends up empty, not restored by the earlier save. Test in Task 2 (`clearAfterAddLeavesStoreEmpty`).

**Plan decisions (not spelled out in the spec):**
- Short-result fields live on `LogEntry` as nullable `headline` / `detail` plus `manual: Boolean` (APP rows). The steps list and clipboard keep showing `message`.
- `LogEntry` and `LogLevel` become `@Serializable` and are saved as they are (no separate DTO). `ignoreUnknownKeys = true`, defaults not encoded.
- Log levels change where the spec's table asks (dot colour): "Not locked: <reason>" skip lines, "No walk-away confirmation…" and "Lock not confirmed in time" become WARN; "Already locked" stays INFO.
- `fail(message)` gains a `detail` argument with the plain reason; headline is always "Lock failed".
- Icons: the app has no chevron or "more" icon (`res/drawable` has only `ic_pg_arrow_left` / `ic_pg_arrow_right`). Rows that open use `ic_pg_arrow_right` (16dp, muted), as Home's parked-spot row already does; "Full log" uses it too. The ⋮ button is drawn in Compose as three 3dp squares stacked 3dp apart (the Porcelain pixel motif), `ink`, inside a 48dp `IconButton` with `cd_more` — no new drawable, so the design system page doesn't need to change first.

---

### Task 1: Short results on every outcome line

**Files:**
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/domain/ActivityLog.kt` (`LogEntry`, `ActivityLog.add`)
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/domain/AutoLockController.kt` (`note`, `cancel`, `fail`, `failAndNotify`, `skipLogLine`, each `outcome = true` call)
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/domain/ManualCommandLog.kt`, `app/src/main/java/io/github/gthibo/leavenlock/ui/home/HomeViewModel.kt:150-156`
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/receiver/BluetoothStateReceiver.kt:62`
- Test: `app/src/test/java/io/github/gthibo/leavenlock/domain/AutoLockControllerTest.kt`, `ManualCommandLogTest.kt`

**Interfaces:**
- Produces (used by Tasks 2–5):

```kotlin
@Serializable enum class LogLevel { INFO, SUCCESS, WARN, ERROR }
@Serializable data class LogEntry(
    val timestamp: Long,
    val level: LogLevel,
    val message: String,
    val runId: Long? = null,
    val outcome: Boolean = false,
    val prelude: Boolean = false,
    val headline: String? = null,
    val detail: String? = null,
    val manual: Boolean = false,
)
// ActivityLog
fun add(level: LogLevel, message: String, runId: Long? = null, outcome: Boolean = false,
        prelude: Boolean = false, headline: String? = null, detail: String? = null, manual: Boolean = false)
// ManualCommandLog.kt (replaces the Pair return)
data class ManualLogLine(val level: LogLevel, val message: String, val headline: String, val detail: String)
fun manualCommandLogLine(command: ManualCommand, outcome: ManualOutcome): ManualLogLine
```

The full table (spec 5.1; detail is sentence case, no trailing period):

| Where | message (unchanged unless noted) | level | headline | detail |
|---|---|---|---|---|
| `performLock` success | Locked. Hyundai confirmed it. | SUCCESS | Locked | Hyundai confirmed it |
| verify missed | Lock sent, but Hyundai hasn't confirmed it. Check the car. | WARN | Lock sent, not confirmed | Check the car |
| verify off | Lock sent. Not checked (lock check is off in Settings). | WARN | Lock sent | Not checked: lock check is off |
| `skipLogLine("Already locked")` | Already locked. Nothing to do. | INFO | Already locked | Nothing to do |
| `skipLogLine(other reason)` | Not locked: \<reason\>. | **WARN** | Not locked | \<Reason\> |
| require walk-away, no signal | (long WARN line) | WARN | Not locked | Nothing can confirm you left |
| no walk-away in window | No walk-away confirmation within the window — not locking. | **WARN** | Not locked | Didn't confirm you walked away |
| outside active hours | Outside active hours — not locking. | INFO | Not locked | Outside active hours |
| no car selected | No car selected, so nothing was locked. Pick one in Settings. | WARN | Not locked | No car selected |
| dry run | Dry run: would have locked now. Nothing sent. | INFO | Dry run | Would have locked |
| `cancel(reason)` | \<reason\> — auto-lock cancelled. | INFO | Cancelled | \<reason\> |
| ABORTED while confirming | Auto-lock cancelled. | INFO | Cancelled | null |
| `commandStillAllowed` | Lock cancelled: \<reason\>. | WARN | Cancelled | \<Reason\> |
| confirm-lock timeout | Lock not confirmed in time — aborted. | **WARN** | Cancelled | Lock not confirmed in time |
| `fail("Lock failed: $reason")` | Lock failed: \<reason\> | ERROR | Lock failed | \<Reason\> |
| session expired | Session expired — please sign in again. | ERROR | Lock failed | Session expired |
| not signed in | Not signed in — please log in again. | ERROR | Lock failed | Not signed in |
| status unreadable | Could not read vehicle status: \<error\> | ERROR | Lock failed | Couldn't read the car's status |
| unexpected error | LEAVE/LOCK hit an error: \<x\> | ERROR | Lock failed | Unexpected error |
| arrival (receiver, `prelude = true`) | Arrived at the car — geofence armed. | INFO | Arrived at the car | Auto-lock starts when you walk away |

Manual lines (`manual = true`, no `runId`): Success → "Locked"/"Unlocked" · "From the app" (SUCCESS); DryRun → "Dry run" · "Lock from the app not sent" (INFO); WrongPin → "Lock from the app refused" · "Incorrect PIN"; NoVehicle → … refused · "No vehicle selected"; SessionExpired → … refused · "Session expired"; NotAuthenticated → … refused · "Not signed in"; RateLimited → … refused · "Rate-limited by Hyundai" (all WARN); Failure → "Lock from the app failed" · \<Reason\> (ERROR). "Lock"/"Unlock" follows the command. `message` and level stay as `manualCommandLogLine` writes them today.

- [ ] **Step 1: Write the failing tests.** In `ManualCommandLogTest`, change each assertion to the `ManualLogLine` shape and add the headline/detail per outcome above (e.g. `successIsLoggedAsSuccess` expects `ManualLogLine(SUCCESS, "Locked from the app.", "Locked", "From the app")`). In `AutoLockControllerTest`, add `outcomeLinesCarryHeadlineAndDetail` cases for: confirmed lock (`"Locked"`, `"Hyundai confirmed it"`), already locked (`"Already locked"`, `"Nothing to do"`, INFO), a door open skip (`"Not locked"`, `"A door is open"`, WARN), reconnect cancel (`"Cancelled"`, `"Car Bluetooth reconnected"`), dry run (`"Dry run"`, `"Would have locked"`), lock failed after the retry window (`"Lock failed"`, reason). Each asserts on the entry with `outcome == true` in `f.log.entries.value`.
- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew testDebugUnitTest --tests "io.github.gthibo.leavenlock.domain.ManualCommandLogTest" --tests "io.github.gthibo.leavenlock.domain.AutoLockControllerTest"`
Expected: FAIL (compilation: `ManualLogLine`, `headline` unresolved)

- [ ] **Step 3: Implement.** Add the fields and `@Serializable` (kotlinx.serialization) to `LogLevel` / `LogEntry`; extend `ActivityLog.add`. Give the controller's `note()` `headline: String? = null, detail: String? = null` and pass them at every outcome site per the table; `fail(message: String, detail: String)`; `failAndNotify` passes a detail through; `skipLogLine` returns the message and the caller sets headline/detail (or return a small pair — implementer's choice). Receiver passes the arrival headline/detail. `HomeViewModel.finish` calls `activityLog.add(line.level, line.message, headline = line.headline, detail = line.detail, manual = true)`. Update `ActivityItemsTest`'s `e()` helper only if the constructor change breaks it (named args keep it compiling).
- [ ] **Step 4: Run the tests to verify they pass, then the full suite**

Run: `./gradlew testDebugUnitTest`
Expected: BUILD SUCCESSFUL, 0 failures (tests asserting the old INFO level on "Not locked" lines are updated to WARN, with that reason in the commit)

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/domain app/src/main/java/io/github/gthibo/leavenlock/receiver/BluetoothStateReceiver.kt app/src/main/java/io/github/gthibo/leavenlock/ui/home/HomeViewModel.kt app/src/test/java/io/github/gthibo/leavenlock/domain
git commit -m "feat(log): short headline and detail on every run outcome"
```

---

### Task 2: Save the activity log on the phone

**Files:**
- Create: `app/src/main/java/io/github/gthibo/leavenlock/domain/ActivityLogStore.kt`
- Create: `app/src/main/java/io/github/gthibo/leavenlock/data/log/FileActivityLogStore.kt`
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/domain/ActivityLog.kt`
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/di/AppModule.kt`
- Create: `app/src/test/java/io/github/gthibo/leavenlock/domain/ActivityLogTest.kt`, `app/src/test/java/io/github/gthibo/leavenlock/data/log/FileActivityLogStoreTest.kt`, `app/src/test/java/io/github/gthibo/leavenlock/testutil/FakeActivityLogStore.kt`
- Modify: the three tests that call `ActivityLog()` (`AutoLockControllerTest`, `BlueLinkProviderTest`, `UsBlueLinkClientTest`)

**Interfaces:**
- Consumes: `LogEntry` (`@Serializable`, Task 1).
- Produces:

```kotlin
// domain/ActivityLogStore.kt
interface ActivityLogStore {
    suspend fun load(): List<LogEntry>      // newest first; empty when missing or unreadable
    suspend fun save(entries: List<LogEntry>)
    suspend fun clear()
}
// domain/ActivityLog.kt
@Singleton
class ActivityLog(private val store: ActivityLogStore, private val scope: CoroutineScope) {
    @Inject constructor(store: ActivityLogStore) : this(store, CoroutineScope(SupervisorJob() + Dispatchers.IO))
    val entries: StateFlow<List<LogEntry>>
    fun add(...)   // signature from Task 1
    fun clear()
    companion object { const val MAX = 500 }
}
// data/log/FileActivityLogStore.kt
class FileActivityLogStore(private val file: java.io.File) : ActivityLogStore
// AppModule
@Provides @Singleton
fun provideActivityLogStore(@ApplicationContext context: Context): ActivityLogStore =
    FileActivityLogStore(File(context.filesDir, "activity_log.json"))
```

- [ ] **Step 1: Write the failing tests.**
  - `FileActivityLogStoreTest` (JUnit `TemporaryFolder`, `runTest`): `missingFileLoadsEmpty`; `roundTripKeepsEveryField` (an entry with all nine fields set); `readsEntriesWithoutHeadlineFields` (hand-written JSON with only the first six keys → headline/detail null, manual false); `ignoresUnknownKeys` (extra `"future": 1`); `corruptFileLoadsEmpty` (file contains `[{"timestamp":`); `saveReplacesFileAtomically` (after save, no `activity_log.json.tmp` left and the file decodes); `clearDeletesTheFile`.
  - `ActivityLogTest` (`StandardTestDispatcher` + `TestScope`, `FakeActivityLogStore` holding a list and counting saves): `restoresSavedEntriesOnStart`; `linesAddedBeforeRestoreAreKept` (store holds 2 old entries; `add` one before `advanceUntilIdle()`; expect 3, newest first, and the store's last save has 3); `eachAddIsSaved`; `keepsOnlyTheNewest500` (add 501 → 500 kept, the oldest dropped, saved list size 500); `clearAfterAddLeavesStoreEmpty` (add then clear, `advanceUntilIdle()`, store empty and `entries` empty); `aFailingStoreDoesNotBreakLogging` (store throws on save/load → `add` still updates `entries`).
- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew testDebugUnitTest --tests "io.github.gthibo.leavenlock.domain.ActivityLogTest" --tests "io.github.gthibo.leavenlock.data.log.FileActivityLogStoreTest"`
Expected: FAIL (compilation: `ActivityLogStore`, `FileActivityLogStore` unresolved)

- [ ] **Step 3: Implement.**
  - `FileActivityLogStore`: its own `Json { ignoreUnknownKeys = true; encodeDefaults = false }`; `load` / `save` / `clear` in `withContext(Dispatchers.IO)`; `save` writes `<name>.tmp` then `renameTo` (delete the target first if rename fails on Windows-backed JVM tests); any exception in `load` → `emptyList()` (log with `android.util.Log.w` is not available in JVM tests — swallow, no logging).
  - `ActivityLog`: a `Mutex` serialises restore, saves and clear. `init` launches `mutex.withLock { merge store.load() under the live entries, sortedByDescending timestamp, take(MAX) }`. `add` updates `_entries` at once, then launches `mutex.withLock { store.save(_entries.value) }` (always the latest list, so saves can't go backwards). `clear` empties `_entries`, then `mutex.withLock { store.clear() }`. Every store call is wrapped so a throw never escapes (CancellationException rethrown).
  - `AppModule`: `provideActivityLogStore` as in Interfaces.
  - Tests that built `ActivityLog()` now use `ActivityLog(FakeActivityLogStore(), backgroundScope or TestScope)` via a helper in `testutil/FakeActivityLogStore.kt`: `fun testActivityLog(scope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined)) = ActivityLog(FakeActivityLogStore(), scope)`.
- [ ] **Step 4: Run the tests to verify they pass, then the full suite**

Run: `./gradlew testDebugUnitTest`
Expected: BUILD SUCCESSFUL, 0 failures

- [ ] **Step 5: Privacy check.** Re-read `onboarding_privacy_body` and `help_privacy_3_d` (`app/src/main/res/values/strings.xml`): the latter already says the activity log is kept only on the phone and left out of cloud backup, which stays true; change nothing unless a sentence now reads false. Grep `ActivityLog`/`log.add`/`activityLog.add` call sites for anything that could carry an email, PIN, VIN or token (`BlueLinkProvider` `diag`, `LoginViewModel.logInfo`, `SettingsViewModel` messages, `failAndNotify("LEAVE/LOCK hit an error: ${t.message}")`); note any that could, and fix by dropping the raw text from `message`.
- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/domain app/src/main/java/io/github/gthibo/leavenlock/data/log app/src/main/java/io/github/gthibo/leavenlock/di/AppModule.kt app/src/test/java/io/github/gthibo/leavenlock
git commit -m "feat(log): save the activity log on the phone, keep 500 lines"
```

---

### Task 3: Row text, time labels and day groups (pure)

**Files:**
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/activity/ActivityPresentation.kt`
- Test: `app/src/test/java/io/github/gthibo/leavenlock/ui/activity/ActivityPresentationTest.kt`

**Interfaces:**
- Consumes: `ActivityItem`, `activityItems()`, `LogEntry` (Task 1 fields).
- Produces (used by Tasks 4 and 5):

```kotlin
data class RowText(
    val headline: String,
    val detail: String?,
    val level: LogLevel,       // dot colour
    val pendingArrival: Boolean, // quiet row: hollow dot, no chevron
    val manual: Boolean,         // APP tag, no steps
    val hasSteps: Boolean,       // chevron + expandable
)
fun rowText(item: ActivityItem): RowText

sealed interface ActivityWhen {
    data object Today : ActivityWhen
    data object Yesterday : ActivityWhen
    data class Earlier(val date: java.time.LocalDate) : ActivityWhen
}
fun activityWhen(epochMs: Long, nowEpochMs: Long, zone: java.time.ZoneId): ActivityWhen

data class DayGroup(
    val day: ActivityWhen,
    val items: List<ActivityItem>,          // newest first
    val counts: List<Pair<String, Int>>,    // headline → runs, most common first, at most 3
)
fun dayGroups(items: List<ActivityItem>, nowEpochMs: Long, zone: java.time.ZoneId): List<DayGroup>
```

Rules: a `Run` with an outcome → outcome's `headline ?: message`, outcome's `detail`, outcome's level, `hasSteps = true`. A `Run` without an outcome → latest step's `message`, no detail, `LogLevel.INFO`, `hasSteps = true`. A `Single` → `headline ?: message`, `detail`, its level; `pendingArrival = entry.prelude`; `manual = entry.manual`; `hasSteps = false`. Groups and day labels use each item's `timestamp` (a run's own start). Counts include only `Run`s with an outcome; ties keep first-seen order.

- [ ] **Step 1: Write the failing tests** (`zone = ZoneId.of("America/Chicago")`, a fixed `now` of Dec 1 2026 10:00 local):
  - `runWithOutcomeUsesHeadlineAndDetail` → `RowText("Locked", "Hyundai confirmed it", SUCCESS, false, false, true)`
  - `oldEntryWithoutHeadlineFallsBackToMessage` → headline `"Locked. Hyundai confirmed it."`, detail null
  - `runWithoutOutcomeShowsLatestStepAndIsNotCounted` → headline = latest step message, detail null, INFO; `dayGroups` counts empty
  - `pendingArrivalIsAQuietRow` → `pendingArrival = true`, `hasSteps = false`
  - `manualLineIsTaggedAndHasNoSteps` → `manual = true`, `hasSteps = false`
  - `todayYesterdayEarlier` → 09:00 today `Today`; 18:41 Nov 30 `Yesterday`; 07:58 Nov 29 `Earlier(2026-11-29)`
  - `yesterdayIsTheCalendarDayBefore` → 23:59 Nov 30 is `Yesterday` and 00:01 Dec 1 is `Today` (2 minutes apart)
  - `runIsGroupedByItsStartDay` → a run whose steps go 23:59 Nov 30 → 00:02 Dec 1 lands in the Yesterday group
  - `countsAreRunsByHeadlineMostCommonFirstMaxThree` → 2 Locked, 2 Already locked, 2 Cancelled, 1 Not locked, 1 manual Unlocked, 1 pending arrival → `[("Locked",2), ("Already locked",2), ("Cancelled",2)]`
  - `groupsAreNewestFirst` → Today, Yesterday, Earlier order; items newest first inside each
- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew testDebugUnitTest --tests "io.github.gthibo.leavenlock.ui.activity.ActivityPresentationTest"`
Expected: FAIL (compilation: `rowText` unresolved)

- [ ] **Step 3: Implement** the three functions in `ActivityPresentation.kt` with `java.time` (`Instant.ofEpochMilli(t).atZone(zone).toLocalDate()`; Yesterday = `today.minusDays(1)`).
- [ ] **Step 4: Run to verify they pass**

Run: `./gradlew testDebugUnitTest --tests "io.github.gthibo.leavenlock.ui.activity.ActivityPresentationTest"`
Expected: PASS, 10 tests

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/ui/activity/ActivityPresentation.kt app/src/test/java/io/github/gthibo/leavenlock/ui/activity/ActivityPresentationTest.kt
git commit -m "feat(activity): row text, time labels and day groups"
```

---

### Task 4: Home's compact rows and the "Full log" link

**Files:**
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/activity/ActivityRow.kt` (shared row composable)
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/home/HomeScreen.kt` (header row ~305-319, `ActivityLogCard` / `RunRow` / `LogRow` ~687-790, `HOME_ACTIVITY_ITEMS`, new `onOpenActivity` parameter)
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/util/TimeFormat.kt` (add `dayHeader`)
- Modify: `app/src/main/res/values/strings.xml`, `app/src/main/java/io/github/gthibo/leavenlock/ui/AppNavigation.kt` (Home gets `onOpenActivity`; the route itself comes in Task 5, so pass `{}` until then)

**Interfaces:**
- Consumes: `rowText()`, `activityWhen()` (Task 3).
- Produces (used by Task 5):

```kotlin
// ui/activity/ActivityRow.kt
@Composable fun ActivityItemRow(item: ActivityItem, nowEpochMs: Long, modifier: Modifier = Modifier)
// TimeFormat
fun dayHeader(context: Context, epochMs: Long): String   // skeleton "EEEMMMd" → "Sun, Nov 29"
```

Row layout (spec 5.2, mockup frame 3): dot (6dp, colour by level; hollow `lineStrong` outline when `pendingArrival`) · headline (`bodyStrong`) with detail under it (`bodySm`, muted) · APP tag after the headline when `manual` (mono `label` style, 1dp `lineStrong` border, 2dp radius) · time on the right (`bodySm`, muted, no seconds) · `ic_pg_arrow_right` (16dp, muted) when `hasSteps`, rotated 90° while open. Min height 56dp; the whole row toggles steps (`rememberSaveable` per run id, `animateContentSize` as today). Time: `Today` → `TimeFormat.clock`; `Yesterday` → `stringResource(R.string.activity_yesterday_at, clock)`; `Earlier` → `TimeFormat.dateAndClock`. Steps when open: today's compact `LogRow` (mono time with seconds, full `message`; the outcome step in ink, others muted), indented under the row.

- [ ] **Step 1: Strings.** Add `activity_yesterday_at` = "Yesterday %1$s", `activity_full_log` = "Full log", `activity_app_tag` = "App", `cd_open_steps` = "Show steps", `cd_hide_steps` = "Hide steps". Keep `home_no_activity`. Remove `home_run_show_steps`, `home_run_hide_steps` and the `home_run_steps` plural once nothing references them.
- [ ] **Step 2: Build `ActivityItemRow`** in `ActivityRow.kt` per the layout above, moving `LogRow` there as an internal helper for steps. Accessibility: the row's click label is `cd_open_steps` / `cd_hide_steps`; the dot never carries meaning alone (headline has words).
- [ ] **Step 3: Rewire Home.** `HOME_ACTIVITY_ITEMS = 5`. Remove the Copy button from the Recent activity header (keep the eyebrow). `ActivityLogCard` renders `ActivityItemRow`s with hairlines between them. Under the card, when the log isn't empty, a teal "Full log" text action with `ic_pg_arrow_right` after the label (48dp tall) calling `onOpenActivity`. `now` for the rows comes from a `produceState` ticking every 60 s (day labels roll over at midnight).
- [ ] **Step 4: Build, test, lint**

Run: `./gradlew testDebugUnitTest lint assembleDebug`
Expected: BUILD SUCCESSFUL, 0 test failures, lint 0 errors

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/ui app/src/main/res/values/strings.xml
git commit -m "feat(home): five compact activity rows and a Full log link"
```

---

### Task 5: The Activity screen

**Files:**
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/activity/ActivityScreen.kt`, `ActivityViewModel.kt`
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/AppNavigation.kt` (`Routes.ACTIVITY = "activity"`, composable, Home's `onOpenActivity`)
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `CHANGELOG.md`, `CLAUDE.md` (§3 package map + §4a.3 "Home shows … 10 items" → 5 + Activity screen, §5b saved log, §9 entry)

**Interfaces:**
- Consumes: `ActivityItemRow`, `TimeFormat.dayHeader` (Task 4); `dayGroups()` (Task 3); `ActivityLog.entries` / `clear()` (Task 2); `toClipboardText()`, `copyToClipboard()` (`ui/util`).
- Produces:

```kotlin
@HiltViewModel
class ActivityViewModel @Inject constructor(private val activityLog: ActivityLog) : ViewModel() {
    val log: StateFlow<List<LogEntry>>
    fun clear()
}
@Composable fun ActivityScreen(onBack: () -> Unit, viewModel: ActivityViewModel = hiltViewModel())
```

- [ ] **Step 1: Strings.** `activity_title` = "Activity"; `activity_share` = "Share…"; `activity_clear` = "Clear activity…"; `activity_clear_title` = "Clear activity?"; `activity_clear_msg` = "This deletes every activity entry on this phone. It can't be undone."; `activity_end` = "That's everything LEAVE/LOCK has kept."; `activity_today` = "Today"; `activity_yesterday` = "Yesterday"; `cd_more` = "More options". Empty state reuses `home_no_activity`.
- [ ] **Step 2: Build the screen** (mockup `activity-screen.html`): `PgTopBar(title = activity_title, onBack)` with actions: Copy (ghost text button, `action_copy`, copies `log.toClipboardText()` with label "LEAVE/LOCK activity log") and the ⋮ button (three Compose-drawn squares, see Plan decisions; `cd_more`) opening a `DropdownMenu` with Share… (`Intent.ACTION_SEND`, `text/plain`, the same export text, via `Intent.createChooser`) and Clear activity… (danger-coloured text; opens an `AlertDialog` styled like Stats' clear dialog: confirm `PgButton(stats_clear, Danger)`, dismiss Ghost `action_cancel`; confirm calls `viewModel.clear()`). Copy, Share and Clear are disabled/hidden while the log is empty. Body: `LazyColumn` over `dayGroups(activityItems(log), now, ZoneId.systemDefault())`; per group a header row (eyebrow: `activity_today` / `activity_yesterday` / `dayHeader`, uppercased by `Eyebrow`; right-aligned `bodySm` muted counts joined as "2 locked · 2 already locked", each `"$n ${headline.lowercase()}"`) then one `PgCard` of `ActivityItemRow`s with hairlines; after the last group, `activity_end` centred, muted. `now` ticks every 60 s.
- [ ] **Step 3: Navigation.** `Routes.ACTIVITY`; `composable(Routes.ACTIVITY) { ActivityScreen(onBack = { navController.popBackStack() }) }`; Home's `onOpenActivity = { navController.navigate(Routes.ACTIVITY) }`.
- [ ] **Step 4: Build, test, lint**

Run: `./gradlew testDebugUnitTest lint assembleDebug`
Expected: BUILD SUCCESSFUL, 0 test failures, lint 0 errors

- [ ] **Step 5: Check on the emulator** (API 37, `Medium_Phone_API_37.0`; install with `adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk`, never `installDebug`, which would also install on the attached phone). Demo mode on, Armed. Make runs with "Simulate leaving" and Lock/Unlock. Check and capture (`adb -s emulator-5554 exec-out screencap -p`):
  - Home: 5 rows max, short results, APP tag on manual rows, "Full log →" opens Activity, no Copy on Home.
  - Activity: Today group with counts, rows expand to steps, Copy fills the clipboard, Share opens the chooser, Clear asks then empties the list.
  - Saved log: `adb -s emulator-5554 shell am force-stop io.github.gthibo.leavenlock.debug`, reopen → the rows are still there. `MSYS_NO_PATHCONV=1 adb -s emulator-5554 shell run-as io.github.gthibo.leavenlock.debug cat files/activity_log.json` shows JSON with no email, PIN or VIN.
  - Light and dark (`cmd uimode night yes/no`), font scale 1.0 and 1.15 (restore afterwards); no clipped labels. Compare with the mockups.
- [ ] **Step 6: Docs.** CHANGELOG `## [Unreleased]`:
  - "**Recent activity is shorter and easier to scan.** Home shows the last 5 auto-locks, each as one line with its result ("Locked", "Already locked", "Cancelled") and a short reason under it. Tap a row for its steps. Lock and unlock from the app are marked App."
  - "**A new Activity screen.** "Full log" under Recent activity opens every entry, grouped by day with a count for each day. Copy, Share and Clear are at the top."
  - "**The activity log survives restarts.** It used to empty whenever Android stopped LEAVE/LOCK, after an update or a reboot. It's now kept on the phone (the last 500 entries) and still never leaves it."
  CLAUDE.md: §3 package map (`ui/activity/`, `data/log/FileActivityLogStore`, `domain/ActivityLogStore`), §4a.3 ("Home shows … 5 items, short results; the Activity screen shows all"), §5b (saved log file `files/activity_log.json`, excluded from backup), §9 dated entry naming the new types, MAX 500, the level changes, and the emulator check.
- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/ui app/src/main/res/values/strings.xml CHANGELOG.md CLAUDE.md
git commit -m "feat(activity): Activity screen with day groups, Copy, Share and Clear"
```

---

### Task 6: Phone check and PR

- [ ] **Step 1: Phone check** with a debug build on the Pixel (auto-lock off in the debug app; the release app keeps running auto-lock): Home and Activity at the phone's real font size (1.15×), dark theme. Also run the part 1 car check from PR #43 if not done yet (Lock now → Lock again, Unlock… with PIN).
- [ ] **Step 2: Open the PR** from `claude/ui-refresh-2-activity`, titled "UI refresh 2: short results, saved activity log, Activity screen". Description: spec sections, mockups, the plan decisions above, the level changes, and what's left for parts 3 and 4 (Stats' log section still there; Settings › More › Activity). Squash-merge with the PR title as the subject.
