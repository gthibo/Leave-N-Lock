# UI refresh part 3: Diagnostics Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn the "API statistics" screen into "Diagnostics": same Session / Rate limiting / Totals / Recent API calls, no Activity log section, and "Command mode" in words ("Dry run" / "Armed").

**Architecture:** One new pure function picks the command-mode label; the rest is a trim of `ui/stats/StatsScreen.kt` and `StatsViewModel.kt` plus string, Help, Settings-button and doc updates. The package, file names and route (`Routes.STATS`, `ui/stats/`) stay as they are; only what the user sees changes.

**Tech Stack:** Kotlin, Jetpack Compose + Material 3 (Porcelain Grid components), Hilt, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-01-ui-refresh-design.md` §5.6 (also §3 constraints, §7 done-when).

## Global Constraints

- Porcelain Grid components only (`ui/components/Porcelain.kt`), colours from `Porcelain.colors`, text from `PorcelainText`, spacing from `PorcelainSpace`. Status always has words.
- Every layout must hold at font scale 1.15× and 1.0×, light and dark.
- Settings keys and `SettingsBackup` stay as they are.
- Each user-facing change gets a CHANGELOG `## [Unreleased]` entry; CLAUDE.md §3 / §9 updated in the same change.
- Branch: `claude/ui-refresh-3-diagnostics`, cut from `main` at `f9c236e`. No force-push; merge `main` in if it moves.
- Build env (Windows): `JAVA_HOME=C:\Users\mrthi\.jdks\jbr-21.0.11`; if `app\build` gives AccessDenied, `gradlew --stop`, delete `app\build`, rebuild with `--no-daemon`.

## Review Focus

1. **Strings still used elsewhere.** `stats_clear` and `stats_no_activity` are used by `ui/activity/ActivityScreen.kt`; removing them with the log section breaks the build. Only `stats_sec_log`, `stats_clear_log_title`, `stats_clear_log_msg` go. (Task 2 Step 1 greps before deleting.)
2. **`ActivityLog` still injected for nothing.** After the section goes, `StatsViewModel` must not keep `ActivityLog`, `log` or `clearLog()`; Activity's Clear is the only Clear for the log. (Task 2 Step 2.)
3. **Help still describes the old screen.** Help's Diagnostics section lists "Activity log" as part of this screen; it must point to the Activity screen instead or the item goes. (Task 2 Step 3.)
4. **Settings button still says "API statistics".** `set_open_stats` must read "Open diagnostics" so the name matches the screen title. (Task 2 Step 3.)
5. **A future `RunMode` value.** `commandModeLabel` uses an exhaustive `when` with no `else`, so a new enum value fails to compile instead of showing an enum name. (Task 1.)

Not in this plan (noted, not specified): the API-call rows and "Last call" still show `ApiOutcome` enum names (`SUCCESS`, `RATE_LIMITED`); the Settings "More" group with a Diagnostics row is part 4.

---

### Task 1: Command mode in words

**Files:**
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/stats/DiagnosticsText.kt`
- Test: `app/src/test/java/io/github/gthibo/leavenlock/ui/stats/DiagnosticsTextTest.kt`
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/stats/StatsScreen.kt:108`

**Interfaces:**
- Consumes: `data.settings.RunMode` (`DRY_RUN`, `ARMED`); existing strings `R.string.set_dry_run` ("Dry run"), `R.string.set_armed` ("Armed").
- Produces: `@StringRes fun commandModeLabel(mode: RunMode): Int`.

- [ ] **Step 1: Write the failing test**

```kotlin
class DiagnosticsTextTest {
    @Test fun dryRun_readsDryRun() =
        assertEquals(R.string.set_dry_run, commandModeLabel(RunMode.DRY_RUN))

    @Test fun armed_readsArmed() =
        assertEquals(R.string.set_armed, commandModeLabel(RunMode.ARMED))
}
```

- [ ] **Step 2: Run it to make sure it fails**

Run: `./gradlew testDebugUnitTest --tests "*DiagnosticsTextTest"`
Expected: compile failure, `Unresolved reference: commandModeLabel`.

- [ ] **Step 3: Implement `commandModeLabel(mode: RunMode): Int`** in `DiagnosticsText.kt` as an exhaustive `when` (no `else`).

- [ ] **Step 4: Run it to make sure it passes**

Run: `./gradlew testDebugUnitTest --tests "*DiagnosticsTextTest"`
Expected: 2 tests PASS.

- [ ] **Step 5: Use it on the screen.** `StatsScreen.kt:108`: `KeyValue(stringResource(R.string.stats_command_mode), stringResource(commandModeLabel(settings.runMode)))` instead of `settings.runMode.name`.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/ui/stats/DiagnosticsText.kt app/src/test/java/io/github/gthibo/leavenlock/ui/stats/DiagnosticsTextTest.kt app/src/main/java/io/github/gthibo/leavenlock/ui/stats/StatsScreen.kt
git commit -m "Diagnostics: command mode reads Dry run / Armed"
```

### Task 2: Diagnostics screen without the log

**Files:**
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/stats/StatsScreen.kt` (title; delete the Activity-log `SectionWithAction` at lines 164–182, `LogRow`, the `clearLog*` strings captured at lines 74–75, and now-unused imports `LogEntry`, `LogLevel`, `toClipboardText` only if no longer used — `snapshot.calls.toClipboardText()` still uses it)
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/stats/StatsViewModel.kt` (drop `ActivityLog`, `log`, `clearLog()`)
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/help/HelpScreen.kt:130-136`
- Modify: `CHANGELOG.md`, `CLAUDE.md`

**Interfaces:**
- Consumes: Task 1's `commandModeLabel`.
- Produces: nothing new; `StatsScreen(onBack)` keeps its signature, so `AppNavigation` is unchanged.

- [ ] **Step 1: Strings.** First `grep -rn "stats_sec_log\|stats_clear_log\|stats_no_activity\|stats_clear\b" app/src/main/java` to confirm users. Then in `strings.xml`:
  - `stats_title` → "Diagnostics"
  - `set_open_stats` → "Open diagnostics"
  - `help_sec_diag` → "Diagnostics"
  - `help_diag_1_d` → "Live or demo, Dry run or Armed, account, and selected vehicle at a glance."
  - remove `stats_sec_log`, `stats_clear_log_title`, `stats_clear_log_msg`, `help_diag_5_t`, `help_diag_5_d`
  - keep `stats_clear`, `stats_no_activity` (used by `ActivityScreen`)

- [ ] **Step 2: Screen and ViewModel.** Apply the StatsScreen / StatsViewModel changes listed under Files. The screen order stays Session, Rate limiting, Totals, Recent API calls (Copy / Clear unchanged).

- [ ] **Step 3: Help.** In `HelpScreen.kt` drop the `help_diag_5_t to help_diag_5_d` pair from the Diagnostics section.

- [ ] **Step 4: Build, test, lint**

Run: `./gradlew testDebugUnitTest lint assembleDebug`
Expected: BUILD SUCCESSFUL, all tests pass (current count + 2), lint 0 errors.

- [ ] **Step 5: Check on the API 37 emulator** (`Medium_Phone_API_37.0`, debug build, Demo mode): Settings → "Open diagnostics" opens "Diagnostics"; Session shows "Dry run", then "Armed" after switching; no Activity log card; Recent API calls Copy / Clear still work; Help shows "Diagnostics" with four items. Light and dark, font scale 1.0 and 1.15 (`adb shell settings put system font_scale 1.15`, reset to 1.0 after).

- [ ] **Step 6: Docs.**
  - CHANGELOG `## [Unreleased]`, new top entry: **"API statistics" is now Diagnostics.** Same session, rate-limit and API-call details, without the activity log (it's on the Activity screen). "Command mode" reads Dry run or Armed. Also change the existing entry "Your email no longer shows in the API calls list on Stats." → "…on Diagnostics." and "That text was shown on Stats" → "…on Diagnostics",. Leave the `## [0.6.0]` notes alone (released history, even where they mention Stats → Activity log).
  - CLAUDE.md §3: `stats/` → `stats/` (Diagnostics screen: session, rate limiting, totals, API calls; `commandModeLabel`). §4a.3: remove "Stats still has its flat log and Copy until part 3." §5b: "(and still from Stats)" removed. §9: new dated entry for this branch.

- [ ] **Step 7: Commit**

```bash
git add -A app/src CHANGELOG.md CLAUDE.md
git commit -m "Diagnostics: rename API statistics, drop the activity log section"
```
