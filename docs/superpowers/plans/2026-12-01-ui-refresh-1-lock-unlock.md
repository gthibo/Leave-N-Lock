# UI refresh, part 1: Lock / Unlock steady pair — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Home's Lock and Unlock become a steady pair: Lock is never greyed out when the status can't be trusted, Unlock is always an outlined danger button, and the wrong "Verify lock" description is fixed.

**Architecture:** A pure function `manualButtons()` in `ui/home/` decides each button's label and enabled state from the lock state, the status time and the command in flight (unit-tested like `homeTiles()`). `PgButton` gains a `DangerOutline` variant. `HomeScreen` maps the result to `PgButton`s and re-evaluates freshness every 30 s.

**Tech Stack:** Kotlin, Jetpack Compose + Material 3, Porcelain Grid components, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-01-ui-refresh-design.md` — sections 5.4 (Lock / Unlock) and the "Verify lock" copy fix in 5.5. Mockup: `docs/superpowers/specs/2026-12-01-ui-refresh/lock-unlock.html`, option "A · Steady pair".

## Global Constraints

- Porcelain Grid only: colours from `Porcelain.colors`, text from `PorcelainText`, spacing from `PorcelainSpace`; 4dp button corners; 48dp touch targets; no shadows (CLAUDE.md §6b).
- Design-system order: change the design system page first, then `design/`, then the app (CLAUDE.md §6b).
- Safety model unchanged: Unlock keeps its confirmation dialog and PIN; the dialog's confirm button stays a filled `Danger` button (CLAUDE.md §5).
- "Fresh" uses the auto-lock threshold `LockPolicy.MAX_STATUS_AGE_MS` (5 min).
- Build: set `JAVA_HOME=C:\Users\mrthi\.jdks\jbr-21.0.11` before Gradle (CLAUDE.md §7). Tests: `./gradlew testDebugUnitTest`; lint: `./gradlew lint` (0 errors).
- Branch: `claude/ui-refresh-design` (cut from `main`). No force-push; bring `main` in by merging.
- Every user-facing change gets a CHANGELOG `## [Unreleased]` entry and a CLAUDE.md §9 line in the same change.

## Review Focus

1. **A status time in the future** (phone or car clock skew): treat as not fresh, so Lock shows "Lock now" as primary. Test in Task 2.
2. **No status time at all** (never fetched, `statusAsOfEpochMs == null`) while the state says LOCKED: not fresh, "Lock now". Test in Task 2.
3. **Exactly 5 minutes old:** still fresh ("Lock again"), matching `LockPolicy.isFresh`'s `<=`. Test in Task 2.
4. **Home left open while the status ages past 5 min:** Lock switches from "Lock again" to "Lock now" within 30 s, with no refresh. Checked on the phone in Task 3.
5. **Unlock in flight:** Lock is disabled and Unlock shows its spinner; neither can start a second command. Test in Task 2.

**Plan decision (not in the spec):** freshness is measured on `VehicleStatusUi.statusAsOfEpochMs` (the time Home shows as "Updated …", which includes a successful command), not only on the car's own report time. Right after a confirmed manual lock, Home then shows "Lock again" rather than asking to lock a car it just locked. The threshold is still `LockPolicy.MAX_STATUS_AGE_MS`.

---

### Task 1: Add the outlined danger button to the design system

**Files:**
- Modify: the design system page (claude.ai artifact `https://claude.ai/artifact/MBB1pMEZ219qXmbJMCFqxp`, linked from `design/README.md`)
- Modify: `design/README.md` (Rules → Colour line)

**Interfaces:**
- Produces: the documented variant name **Danger outline**, used by Task 3.

- [ ] **Step 1: Ask the maintainer before changing the page.** It's their artifact. With a yes, read it with the Artifact tool (`action: "read"`), add a "Danger outline" button to its Buttons section (transparent fill, 1px `danger` border, `danger` label and icon; disabled: `line` border, `ink-muted` label; use: a risky action that must not dominate the screen, e.g. Home's Unlock…), and republish. Without a yes, skip the page and note it in the PR description.
- [ ] **Step 2: Update `design/README.md`'s Colour rule** to: "`danger` is for risky actions on the real car: filled in the confirmation dialog, outlined (Danger outline) on Home's Unlock…."
- [ ] **Step 3: Commit**

```bash
git add design/README.md
git commit -m "docs(design): add the Danger outline button"
```

---

### Task 2: `manualButtons()` decides Home's Lock / Unlock state

**Files:**
- Create: `app/src/main/java/io/github/gthibo/leavenlock/ui/home/ManualButtons.kt`
- Test: `app/src/test/java/io/github/gthibo/leavenlock/ui/home/ManualButtonsTest.kt`

**Interfaces:**
- Consumes: `LockState` (`data/bluelink/model/Models.kt`), `ManualCommand` (`domain/ManualCommandLog.kt`), `LockPolicy.MAX_STATUS_AGE_MS`.
- Produces (used by Task 3):

```kotlin
enum class LockAction { LOCK_NOW, LOCK_AGAIN, LOCKING }
enum class UnlockAction { UNLOCK, UNLOCKING }
data class ManualButtons(
    val lock: LockAction,
    val lockEnabled: Boolean,
    val unlock: UnlockAction,
    val unlockEnabled: Boolean,
)
fun manualButtons(
    lockState: LockState?,
    statusAsOfEpochMs: Long?,
    nowEpochMs: Long,
    inFlight: ManualCommand?,
): ManualButtons
```

- [ ] **Step 1: Write the failing tests** (`now = 1_000_000_000L`, `fiveMin = LockPolicy.MAX_STATUS_AGE_MS`)

| Test | Input (lockState, asOf, inFlight) | Expected `ManualButtons` |
|---|---|---|
| `lockedAndFresh_offersLockAgain` | LOCKED, now − 2 min, null | LOCK_AGAIN, true, UNLOCK, true |
| `lockedButStale_offersLockNow` | LOCKED, now − 29 min, null | LOCK_NOW, true, UNLOCK, true |
| `lockedExactlyFiveMinutesOld_isFresh` | LOCKED, now − fiveMin, null | LOCK_AGAIN, true, UNLOCK, true |
| `lockedWithNoStatusTime_offersLockNow` | LOCKED, null, null | LOCK_NOW, true, UNLOCK, true |
| `statusFromTheFuture_isNotFresh` | LOCKED, now + 60 s, null | LOCK_NOW, true, UNLOCK, true |
| `unlockedAndFresh_disablesUnlock` | UNLOCKED, now − 1 min, null | LOCK_NOW, true, UNLOCK, false |
| `unlockedButStale_keepsUnlock` | UNLOCKED, now − 29 min, null | LOCK_NOW, true, UNLOCK, true |
| `unknownState_offersBoth` | UNKNOWN, now − 1 min, null | LOCK_NOW, true, UNLOCK, true |
| `noStatus_offersBoth` | null, null, null | LOCK_NOW, true, UNLOCK, true |
| `lockInFlight_showsLockingAndBlocksUnlock` | UNLOCKED, now − 1 min, LOCK | LOCKING, false, UNLOCK, false |
| `unlockInFlight_showsUnlockingAndBlocksLock` | LOCKED, now − 1 min, UNLOCK | LOCK_NOW, false, UNLOCKING, false |

Each test is one `assertEquals(ManualButtons(...), manualButtons(...))`.

- [ ] **Step 2: Run the tests to verify they fail**

Run: `./gradlew testDebugUnitTest --tests "io.github.gthibo.leavenlock.ui.home.ManualButtonsTest"`
Expected: FAIL (compilation: `manualButtons` unresolved)

- [ ] **Step 3: Implement `manualButtons()` in `ManualButtons.kt`.** Fresh = `asOf != null && asOf <= now && now - asOf <= LockPolicy.MAX_STATUS_AGE_MS`. A command in flight disables both buttons; the in-flight one shows LOCKING / UNLOCKING and the other shows LOCK_NOW / UNLOCK. Otherwise LOCK_AGAIN only for LOCKED + fresh; Unlock disabled only for UNLOCKED + fresh. KDoc: one line per rule, pointing at spec 5.4.

- [ ] **Step 4: Run the tests to verify they pass**

Run: `./gradlew testDebugUnitTest --tests "io.github.gthibo.leavenlock.ui.home.ManualButtonsTest"`
Expected: PASS, 11 tests

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/ui/home/ManualButtons.kt app/src/test/java/io/github/gthibo/leavenlock/ui/home/ManualButtonsTest.kt
git commit -m "feat(home): decide Lock/Unlock state from status freshness"
```

---

### Task 3: Danger outline button and Home's steady pair

**Files:**
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/components/Porcelain.kt:275-330` (`ButtonVariant`, `PgButton`)
- Modify: `app/src/main/java/io/github/gthibo/leavenlock/ui/home/HomeScreen.kt:236-273` (the Lock/Unlock `Row`)
- Modify: `app/src/main/res/values/strings.xml` (lines 106–109)
- Modify: `CHANGELOG.md` (`## [Unreleased]`), `CLAUDE.md` (§5 Home buttons note, §9 entry)

**Interfaces:**
- Consumes: `manualButtons()`, `LockAction`, `UnlockAction` (Task 2).
- Produces: `ButtonVariant.DangerOutline`.

- [ ] **Step 1: Add `DangerOutline` to `ButtonVariant` and `PgButton`.** Container transparent and disabled container transparent (never `surfaceSunken`); content `c.danger`; border `BorderStroke(PorcelainSpace.hairline, c.danger)` when enabled or loading, `c.line` when disabled; disabled content `c.inkMuted`. Loading keeps the danger colours (as other variants do). Update the KDoc's variant list. Also give a disabled `Secondary` button a `c.line` hairline border (today it has none), so Home's disabled Lock can use it instead of the near-black `surfaceSunken` fill.
- [ ] **Step 2: Strings.** Add `action_lock_again` = "Lock again" and `action_unlock_ellipsis` = "Unlock…". Remove `action_already_locked` and `action_already_unlocked` once nothing references them (grep `app/src` first; the widget uses its own `widget_unlock`).
- [ ] **Step 3: Wire Home.** Replace the `alreadyLocked` / `alreadyUnlocked` / `locking` / `unlocking` / `busy` locals with one `manualButtons(vehicleStatus.status?.lockState, vehicleStatus.statusAsOfEpochMs, now, commandInFlight)`. `now` comes from a `produceState(System.currentTimeMillis())` that updates every 30 s while Home is composed. Mapping:
  - Lock: `LOCK_AGAIN` → `Tonal`, "Lock again"; `LOCK_NOW` → `Primary`, "Lock now"; `LOCKING` → `Primary`, "Locking…", `loading = true`. Icon `ic_pg_lock`. `onClick` unchanged (`pendingCommand = true`, same dialog).
  - Unlock: `DangerOutline`, icon `ic_pg_unlock`; `UNLOCK` → "Unlock…"; `UNLOCKING` → "Unlocking…", `loading = true`. `onClick` unchanged.
  - `enabled` from `lockEnabled` / `unlockEnabled`. When Lock is disabled and not loading (only while an unlock runs), draw it as `Secondary` (muted outline) instead of `Primary`, so neither button ever shows the near-black disabled fill. Layout, weights and the "Simulate leaving" button above stay as they are. `LockCommandDialog`'s confirm button stays `Danger` for unlock.
- [ ] **Step 4: Build, test, lint**

Run: `./gradlew testDebugUnitTest lint assembleDebug`
Expected: BUILD SUCCESSFUL, all tests pass, lint 0 errors

- [ ] **Step 5: Check on the phone.** Install the debug build (`./gradlew installDebug`; it sits next to the release app as "LEAVE/LOCK Debug" — keep auto-lock off in it). Turn on Demo mode in the debug app (fake car, no real commands). Capture Home with `adb exec-out screencap -p` in each case and compare with the mockup's option A:
  - Locked with a fresh status → "Lock again" (tonal) + outlined "Unlock…".
  - Leave Home open for more than 5 minutes after the last refresh → within 30 s Lock turns into a teal "Lock now" (Review Focus 4).
  - Tap Lock → spinner on Lock, Unlock outlined and muted.
  - Dark and light theme; font size 1.15× and 1.0× (`adb shell settings get system font_scale` first, restore afterwards). No label wraps or truncates.
- [ ] **Step 6: Docs.** CHANGELOG `## [Unreleased]`: "**Lock and Unlock on Home stay put.** Lock is never greyed out when the car's status might be out of date, and Unlock is an outlined button instead of a bright red one, so it no longer stands out more than anything else on Home." CLAUDE.md §9: one dated line naming `manualButtons()`, `ButtonVariant.DangerOutline`, the freshness rule (statusAsOf, 5 min) and the bug fixed (Lock disabled on a stale LOCKED status).
- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/io/github/gthibo/leavenlock/ui/components/Porcelain.kt app/src/main/java/io/github/gthibo/leavenlock/ui/home/HomeScreen.kt app/src/main/res/values/strings.xml CHANGELOG.md CLAUDE.md
git commit -m "feat(home): steady Lock/Unlock pair with outlined Unlock"
```

---

### Task 4: Fix the "Verify lock" description

**Files:**
- Modify: `app/src/main/res/values/strings.xml:246` (`set_verify_lock_sub`)
- Modify: `CHANGELOG.md`, `CLAUDE.md` §9

- [ ] **Step 1: Change `set_verify_lock_sub`** to "After locking, ask Hyundai until it confirms the car is locked." Grep `app/src/main/res` and `README.md` for any other text saying verification re-sends a lock; fix those to match (verification never sends another command, CLAUDE.md §4a.4).
- [ ] **Step 2: Build and lint**

Run: `./gradlew lint assembleDebug`
Expected: BUILD SUCCESSFUL, lint 0 errors

- [ ] **Step 3: Docs.** CHANGELOG `## [Unreleased]`: "**\"Verify lock\" describes what it does.** It said it sends another lock if the car still shows unlocked; it only asks Hyundai until the lock is confirmed." CLAUDE.md §9: one dated line.
- [ ] **Step 4: Commit**

```bash
git add app/src/main/res/values/strings.xml CHANGELOG.md CLAUDE.md
git commit -m "fix(settings): Verify lock text matches what it does"
```

---

### Task 5: Car test and PR

- [ ] **Step 1: Car test** with the debug build in Armed mode on the real car (release app's auto-lock off for the test, per the one-app-runs-auto-lock rule): manual lock from "Lock now"; "Lock again" right after a confirmed lock; Unlock… with PIN; the stale case (status > 5 min old) offers "Lock now". Record the result in CLAUDE.md §8 / §9.
- [ ] **Step 2: Open the PR** from `claude/ui-refresh-design`, titled "UI refresh 1: steady Lock/Unlock pair, Verify lock text". Description lists the spec, the mockup, the plan decision on `statusAsOfEpochMs`, and whether the design system page was updated (Task 1). Squash-merge with the PR title as the subject.
