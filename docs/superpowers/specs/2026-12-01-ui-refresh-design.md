# UI refresh: Home activity, Activity screen, Settings, Lock/Unlock — design

Date: 2026-12-01 · Status: approved by the maintainer (2026-12-01) · Mockups: `2026-12-01-ui-refresh/` (open the `.html`
files in a browser; they load the fonts from `design/android/res/font/`).

## 1. Intent

The maintainer finds Home's Recent activity too long and badly formatted, and the app's UI overall
not quite right. A design review on 2026-12-01 (phone screenshots, Pixel 11 Pro, dark theme, font
size 1.15×) scored Home 28/40 and Settings/Stats 26/40. This change fixes the problems the
maintainer chose to act on, picked from HTML mockups:

1. Home's Recent activity rows take about 4 lines each, and 10 of them fill about 2½ screens.
2. The full log is three levels deep, on a screen called "API statistics", under up to 50 API-call
   rows.
3. Settings is 18 cards in one scroll, with no structure.
4. "Unlock now" is the loudest thing on Home while the car is locked, and Lock greys out on any
   LOCKED status, **even a stale one** (a bug: see 5.4).

## 2. Goals, non-goals, anti-goals

**Goals**
- Home's activity reads at a glance: 5 runs, one short line each, newest first.
- The full log is one tap from Home, on its own screen, grouped by day.
- Settings has an overview page; each setting has one obvious home.
- Lock is always available when the status can't be trusted; Unlock never dominates the screen.

**Non-goals (explored or noted, not in this change)**
- Saying "Locked" three times on Home (status card, Vehicle card, button), the uneven stat tiles,
  and the status card's always-full meter. Noted in the review; left for a later pass.
- Folding repeated runs into one row with a count ("Cancelled ×2").
- Changing the app's type scale. 1.0× vs 1.15× is the phone's Font size setting; the app follows it.
- The widget, notifications, onboarding and Help: unchanged.

**Anti-goals (would make this a failure even if it works)**
- Hiding Lock when the car might be unlocked.
- Making Unlock easier to hit than today, or removing its confirmation / PIN.
- Breaking the Porcelain Grid rules (`design/README.md`, CLAUDE.md §6b): tokens only, chamfered
  cards, 4dp radius ceiling, 48dp targets, no shadows on cards.
- Losing a setting in the Settings reorganisation, or changing a stored settings key or backup
  format.

## 3. Constraints

- Porcelain Grid components only (`ui/components/Porcelain.kt`), colours from `Porcelain.colors`,
  text from `PorcelainText`, spacing from `PorcelainSpace`. Status always has words.
- Every layout must hold at font scale 1.15× (the maintainer's phone) and 1.0×, light and dark.
- `ActivityLog` messages are hard-coded English in the domain layer (no `Context`), so new short
  texts live there too.
- The Activity log never holds the account email, PIN, VIN or tokens (CLAUDE.md §5b).
- Safety model unchanged: auto-lock only ever locks; unlock stays manual and PIN-confirmed.
- Settings keys and `SettingsBackup` stay as they are; only where things appear on screen changes.
- Each user-facing change gets a CHANGELOG `## [Unreleased]` entry; CLAUDE.md §3 / §9 updated in the
  same change (e.g. "Home shows … 10 items" becomes 5 and the Activity screen).

## 4. Approaches considered

**Home's activity rows** (mockup `recent-activity.html`)
- Frame 2, compact layout only: time on the right without seconds, a chevron, 5 runs. At 1.15×,
  four of five messages still wrap to two lines.
- **Frame 3, compact rows with short results — chosen.** Each row leads with a short result
  ("Locked") and a quiet detail line ("Hyundai confirmed it"); the full sentence moves into the
  steps. Half a screen for 5 runs.
- Last result only (one card plus a count): most compact, but hides earlier runs. Rejected.

**Where the full log lives** (mockup `activity-screen.html`)
- **Its own Activity screen — chosen.** A record of what happened isn't a setting; Home's link lands
  directly on it.
- Inside Settings: would be one more card in a long scroll. Rejected.
- Keep it in Stats, moved above the API calls: still named and framed as diagnostics. Rejected.

**Settings structure** (mockup `settings-structure.html`)
- **A category list with sub-pages — chosen**, like Android's own Settings.
- One page with four headed bands: less navigation, but still one long scroll. Rejected.
- Keep the structure, fix wording only. Rejected.

**Lock / Unlock** (mockup `lock-unlock.html`)
- **A · Steady pair — chosen.** Both buttons always in the same places; weights change, positions
  don't, so the thumb learns them.
- B · One button that follows the state (like the widget): cleanest, but the button changes place
  and meaning, so you have to read before tapping.
- C · Controls inside the Vehicle card: ties state to control, but makes the card taller and busier.

## 5. The design

### 5.1 Short results for runs

Every line that ends a run (`outcome = true`) gets a **headline** and an optional **detail**, set
where the line is written. The full message stays as it is (Stats copy, steps, clipboard).

| Today's outcome line | Headline | Detail | Dot |
|---|---|---|---|
| Locked. Hyundai confirmed it. | Locked | Hyundai confirmed it | teal |
| Lock sent, but Hyundai hasn't confirmed it. Check the car. | Lock sent, not confirmed | Check the car | amber |
| Lock sent. Not checked (lock check is off in Settings). | Lock sent | Not checked: lock check is off | amber |
| Already locked. Nothing to do. | Already locked | Nothing to do | grey |
| Not locked: \<reason\>. (each `NOT_LOCKED` reason) | Not locked | \<Reason\>, sentence case | amber |
| "Require walk-away confirmation" is on, but … nothing can confirm you left … | Not locked | Nothing can confirm you left | amber |
| No walk-away confirmation within the window — not locking. | Not locked | Didn't confirm you walked away | amber |
| Outside active hours — not locking. | Not locked | Outside active hours | grey |
| Dry run: would have locked now. Nothing sent. | Dry run | Would have locked | grey |
| \<Reason\> — auto-lock cancelled. / Auto-lock cancelled. | Cancelled | \<Reason\> (e.g. Car Bluetooth reconnected) | grey |
| Lock cancelled: \<reason\>. | Cancelled | \<Reason\> | amber |
| Lock not confirmed in time — aborted. | Cancelled | Lock not confirmed in time | amber |
| Lock failed: \<reason\> (every `fail()`) | Lock failed | \<Reason\> | red |
| No car selected, so nothing was locked. … | Not locked | No car selected | amber |

Manual lock/unlock lines (`manualCommandLogLine`) become rows too, tagged APP, with no steps:
"Locked" / "Unlocked" + "From the app"; refusals as "Lock from the app refused" + reason.

Dot colours follow today's `LogLevel` mapping (SUCCESS teal, WARN signal/amber, ERROR danger,
INFO line-strong grey); the table shows the intended level.

**Older entries** (written before this change, no headline): show the full message as the
headline, no detail. They age out of the log.

*My call:* store `headline` / `detail` as new optional fields on `LogEntry` (written at the source),
rather than deriving them by parsing messages. Parsing would break silently whenever a message is
reworded.

### 5.2 Home · Recent activity

- **5 items** (runs or single lines), newest first, from `activityItems()`.
- Row: dot · headline (body-strong) with detail under it (body-sm, muted) · time on the right
  (body-sm, muted, no seconds, `TimeFormat`) · chevron. Min height 56dp, whole row tappable,
  expands in place to show the steps (as today).
- Steps when expanded: mono time **with** seconds (data style) and the full message; the outcome
  step in ink, the others muted.
- Time label: today's runs show the clock time; older ones show "Yesterday 6:41 PM" or
  "Nov 29, 7:58 AM". *(My call; frame 3 only showed today.)*
- A pending arrival (prelude with no run yet) shows as a quiet row: hollow dot, "Arrived at the car"
  + "Auto-lock starts when you walk away", no chevron.
- The pending arrival counts as one of the 5 items. *(My call.)*
- Under the card: **"Full log →"** (teal link, 48dp) opens the Activity screen. Hidden while the
  log is empty (the card shows today's "no activity" text).
- **Copy is removed from Home** (it moves to the Activity screen).

### 5.3 Activity screen (new)

- New route, top bar: Back · "Activity" · **Copy** (text action) · ⋮ menu with **Share…** and
  **Clear activity…** (confirm dialog, as Stats does today).
- Content: runs and single lines grouped by day. Day header row: eyebrow ("TODAY", "YESTERDAY",
  "SUN, NOV 29") and, right-aligned, a count ("2 locked · 2 already locked · 2 cancelled").
- Each day is one Porcelain card of the same rows as Home (5.2), all expandable.
- End of list: "That's everything LEAVE/LOCK has kept." Empty state: today's `stats_no_activity`
  text.
- Reached from Home's "Full log →" and from Settings › More › Activity.
- **Day counts:** count the day's runs by headline ("2 locked · 2 already locked · 2 cancelled"),
  most common first, at most three kinds; manual (APP) rows and the pending arrival aren't counted.
  *(My call.)*
- **Log retention:** `ActivityLog.MAX` goes from 100 to **500** lines (about 80–100 runs). *My
  call:* 100 lines is only about 15–20 runs, which makes a full-log screen nearly as short as
  Home.
- **The log is saved on the phone (decided 2026-12-01).** Today `ActivityLog` is a
  `MutableStateFlow` with no storage, so it empties whenever Android stops the process (an update,
  a reboot, or the system killing the app). From this change on:
  - Entries are written to a private file in the app's own storage, trimmed to `MAX`, and read back
    when the process starts, so the Activity screen keeps earlier days across updates and reboots.
  - Writes happen off the main thread (`Dispatchers.IO`) and never block a run; a failed write or an
    unreadable file is not fatal (start empty, keep logging in memory).
  - "Clear activity…" deletes the saved entries too.
  - It stays on the phone: no network, and it's already excluded from cloud backup and
    device-to-device transfer (`data_extraction_rules.xml` excludes every domain;
    `allowBackup=false`). Re-check the privacy page (`onboarding_privacy_body`, `help_privacy_*`)
    still reads true, as CLAUDE.md requires for data changes.
  - The never-in-the-log rule (no email, PIN, VIN, tokens) matters more once lines are kept: keep
    it, and the clipboard export, as they are.
  - *Left to the builder:* the storage format (a small JSON file via kotlinx.serialization, or
    DataStore), and whether writes are batched.
- Copy / Share text: the same `toClipboardText()` export as today (flat, 24-hour, full messages).

### 5.4 Home · Lock / Unlock (A · Steady pair)

Lock on the left, Unlock on the right, always both visible (when `isConfigured || demoMode`, as
today). "Fresh" = `LockPolicy.isFresh` (report ≤ 5 min old), the rule auto-lock already uses.

| State | Lock button | Unlock button |
|---|---|---|
| Locked, fresh | Tonal, "Lock again", enabled | Outlined danger, "Unlock…" |
| Locked, **not** fresh | Primary, "Lock now" | Outlined danger, "Unlock…" |
| Unlocked or unknown | Primary, "Lock now" | Outlined danger, "Unlock…"; disabled only when a fresh status says unlocked, drawn as a muted outline (never the near-black fill) |
| Lock in flight | Primary, spinner, "Locking…" | Outlined, disabled (muted outline) |
| Unlock in flight | Primary "Lock now", disabled | Outlined danger, spinner, "Unlocking…" |

- **Bug fixed here:** today `alreadyLocked` disables Lock on any LOCKED status, however old. With
  Hyundai's snapshot stale (it was once 27 h old and wrongly LOCKED), Home couldn't lock the car
  without a refresh first.
- Unlock keeps its confirmation dialog and PIN; the dialog's confirm button stays a filled danger
  button (that is the deliberate moment).
- **New component:** `ButtonVariant.DangerOutline` in `PgButton` (transparent fill, 1dp `danger`
  border, `danger` label/icon; disabled = `line` border, `inkMuted` label). Add it to the design
  system page first, then `design/`, then the app (CLAUDE.md §6b order).
- Disabled `PgButton`s no longer use `surfaceSunken` fills on Home's pair; see the muted outline
  above. *(Whether to change the disabled style app-wide is left to the builder; Home is required.)*
- "Simulate leaving" (Demo / Dry run only) stays where it is, above the pair.
- *My call:* "Lock again" sends a normal lock (same confirmation dialog as "Lock now"). Locking a
  locked car is harmless and is the escape hatch when the status is wrong.

### 5.5 Settings: category list with sub-pages

**Top level (`Settings`):**
- **Mode strip** replaces the hero card: a teal-deep card, "Armed · Locks your car for real" or
  "Dry run · Never sends a real lock", with a "Change" action that opens Auto-lock.
- Group "Settings": four category rows, each with an icon well, title, a one-line summary of the
  current values, and a chevron:
  - **Auto-lock** — e.g. "Walking + geofence · 30 s wait · all day"
  - **Car & account** — e.g. "2027 IONIQ 5 · signed in · Bluetooth set" (or "Not signed in" /
    "Pick your car's Bluetooth" when something is missing, so setup gaps show here)
  - **Notifications & sounds** — e.g. "Pinned · lock sound on · vibrate on"
  - **App** — e.g. "Dark theme · background check every 30 min"
- Group "More": **Activity**, **Diagnostics** (was "API statistics"), **Help**, **About** (with the
  version), as plain rows.

**Where every current setting goes:**
- **Auto-lock** (in this order):
  - Locking: Dry run / Armed, Confirm before locking.
  - How it knows you left: Bluetooth disconnect, Activity ("Walking"), Geofence + distance
    slider, Require walk-away confirmation (+ the no-signal warning).
  - Before and after locking: Grace period, Don't lock if open, Verify lock, Retry window.
  - When it runs: Only during set hours (+ From / Until).
- **Car & account:** Account (sign in/out, check sign-in, reload vehicles), Vehicle picker, Car
  Bluetooth picker (+ permission notice), Remember parked location (+ background-location notice),
  Low 12V battery warning (+ threshold).
- **Notifications & sounds:** Pin the notification, badge, status-bar icon, "Lock now" button,
  Show vehicle status + Vehicle details fields, Departure summary, Vibrate on lock, Sound on lock
  (+ chooser / test).
- **App:** Theme, Auto-refresh on open, Background auto-check, Demo mode, Keep LEAVE/LOCK running,
  Backup & restore.
- **More:** Activity (5.3), Diagnostics (5.6), Help, About.

Demo mode moves from Safety to App (it swaps in a simulated car; Home already shows a banner while
it's on). Each sub-page is its own route with a top bar (Back + title) and today's rows/cards.
Permission requests keep working from their new pages.

**Copy fix:** "Verify lock" says it sends one more lock if the car still shows unlocked.
Verification never sends another command (CLAUDE.md §4a.4). New text: "After locking, ask Hyundai
until it confirms the car is locked." Ship this even if the rest slips.

### 5.6 Diagnostics (was "API statistics")

- Title "Diagnostics"; keeps Session, Rate limiting, Totals, Recent API calls (with Copy / Clear).
- **The Activity log section is removed** (it lives on the Activity screen).
- "Command mode" shows "Dry run" / "Armed", not the enum name `DRY_RUN` / `ARMED`.

## 6. Left to the builder

- Component structure, file split (one file per Settings sub-page or one with sections), and route
  names.
- Animation for row expand (today's `animateContentSize` is fine) and screen transitions (Material
  defaults, reduced-motion respected).
- How the category summaries are composed, within one line at 1.15×.
- Whether the disabled-button style changes app-wide (Home's pair is required).
- PR split. Suggested order, smallest risk first: (1) Lock/Unlock + `DangerOutline` + Verify lock
  copy; (2) short results + saved log + Home rows + Activity screen + retention; (3) Diagnostics; (4) Settings
  categories.

## 7. Done when

- Unit tests: `activityItems()` with headlines/details and old entries without them; a pure
  function for the Lock/Unlock button state per row of the 5.4 table; outcome-line tests updated
  for headline/detail; `ManualCommandLogTest` covers the manual rows; the saved log round-trips
  (write, restart, read; trimmed to `MAX`; Clear empties the file; an unreadable file starts empty).
- Lint 0 errors; all existing tests green.
- Checked on the Pixel (release-signed or debug) at font size 1.15× and 1.0×, light and dark:
  Home, Activity, every Settings page, Diagnostics.
- Car test for Lock/Unlock: locked-fresh, stale, unlocked, in-flight.
- CHANGELOG `## [Unreleased]` and CLAUDE.md §3 / §6 / §9 updated.
