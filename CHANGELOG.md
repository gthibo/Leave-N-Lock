# Changelog

## [0.10.0] - 2026-12-12

- **Lock on Home is now one tap.** It no longer asks for your BlueLink PIN or to confirm, the same
  as the widget and the notification's Lock now. Unlock still asks for your PIN.

## [0.9.0] - 2026-12-02

- **Updating straight from 0.2.0 now asks you to sign in again.** Versions 0.3.0 to 0.8.0 moved
  your PIN and sign-in from the old storage; this version only deletes the old copy. If you're on
  0.3.0 or later, nothing changes.
- **Demo mode no longer says "Locks your car for real".** In Demo mode, the line at the top of
  Settings now says "Demo mode: simulated car only", whichever of Armed or Dry run is chosen.

## [0.8.0] - 2026-12-02

- **Settings has an overview.** A line at the top says whether LEAVE/LOCK locks for real (Armed)
  or only practises (Dry run). Below it, four categories (Auto-lock, Car & account,
  Notifications & sounds, App), each with a one-line summary of what's set, and More: Activity,
  Diagnostics, Help, About. Every setting is still there; Demo mode moved to App. Notifications
  & sounds asks for notifications if they're off.

## [0.7.0] - 2026-12-01

- **"API statistics" is now Diagnostics.** The same session, rate-limit and API-call details,
  without the activity log, which now has its own Activity screen. "Command mode" reads Dry run or
  Armed. In Settings, the button is "Open diagnostics".
- **No more crash when Nearby devices is off.** With auto-lock on and Nearby devices not allowed,
  LEAVE/LOCK crashed as soon as it opened (Android 14 and later won't run its background watcher
  without that permission). Home now says "Paused" with "Allow Nearby devices to start
  watching.", and watching starts as soon as you allow it.
- **Your email no longer shows in the API calls list on Diagnostics.** When a call to Hyundai failed
  with a network error, the list saved the error text, which could include the web address used
  and so your email. That text was shown on Diagnostics and included when you tapped Copy. Failed calls
  now show only the kind of error, and any old entries holding an email or web address are cleaned
  up the next time the app opens.
- **Recent activity is shorter and easier to scan.** Home shows the last 5 auto-locks, each as one
  line with its result ("Locked", "Already locked", "Cancelled") and a short reason under it. Tap
  a row for its steps. Lock and unlock from the app are marked App.
- **A new Activity screen.** "Full log" under Recent activity opens every entry, grouped by day
  with a count for each day. Copy, Share and Clear are at the top.
- **The activity log survives restarts.** It used to empty whenever Android stopped LEAVE/LOCK,
  after an update or a reboot. It's now kept on the phone (the last 500 entries) and still never
  leaves it.
- **"Verify lock" describes what it does.** Its description said it sends another lock if the car
  still shows unlocked. It never does: it only asks Hyundai until the lock is confirmed.
- **Lock and Unlock on Home stay put.** Lock is never greyed out when the car's status might be
  out of date: it reads "Lock now" until a recent status (5 minutes or newer) confirms the car is
  locked, then "Lock again". Unlock is an outlined button instead of a bright red one, so it no
  longer stands out more than anything else on Home. It still asks for confirmation and your PIN.
- **Arriving at the car is part of the auto-lock that follows.** "Arrived at the car — geofence
  armed." used to take its own row in Recent activity before every auto-lock. It's now the first
  step of the next auto-lock's row (tap the row to see it).
- **Your email no longer shows in the activity log.** Signing in used to log "Sign in requested
  for" followed by your email address, which then showed on Home and in copied logs. It now
  reads "Signing in to Hyundai…".

## [0.6.0] - 2026-11-30

- **Recent activity shows one line per auto-lock.** Each auto-lock now takes one row on Home with
  its result ("Locked. Hyundai confirmed it.", "Not locked: a door is open.", …). Tap a row to see
  its steps. The full log is still under Stats → Activity log.
- **Plainer activity messages.** A normal lock no longer logs two "done" lines or yellow warnings
  while Hyundai's status catches up. Messages now say what happened in plain words, for example
  "Lock sent." and "Lock cancelled: you switched to Dry run."
- **Permissions are asked one at a time, with the reason.** On first launch, LEAVE/LOCK used to
  ask for four permissions before the welcome screens, with one line about each, and wouldn't
  open until you allowed them all. Now the welcome screens come first. Each permission then gets
  its own page saying what it's for and whether it's needed or recommended. It's only asked when
  you tap Allow, and "Not now" moves on. Location and Physical activity are how LEAVE/LOCK
  confirms you walked away (both checks are on by default), so allow at least one. If Nearby
  devices or Notifications is off later, Home says what that breaks and offers to ask again.
  Settings asks for location or physical activity when a feature that uses it is on.
- **A privacy page in the welcome screens and Help.** Before any permission is asked, a page now
  says what happens to your data: LEAVE/LOCK has no ads, analytics, tracking or server of its
  own, your sign-in goes only to Hyundai, and your location and activity log stay on the phone.
  It also names the one exception: with Remember parked location on, Android's address lookup
  gets the parked spot to show its street name. Help has a matching Privacy section.

## [0.5.0] - 2026-11-30

- **"Already secure" only when it is.** Home and the notification said "Already secure — nothing
  to do" after every skipped run, including ones that left the car unlocked (an out-of-date
  status, "Require walk-away confirmation" not confirmed, outside active hours, car on, a Dry
  run). Those now read "Not locked — " and the reason, for example "Not locked — vehicle status
  too old". "Already secure" is kept for a car that a current status shows locked.
- **Refresh shows the car as it is now.** The Refresh button (and pulling down) on Home only
  fetched the status Hyundai keeps for your car, which can be a day old, so it could keep showing
  yesterday's state. Now, when that status is more than 5 minutes old, Refresh asks the car
  directly; the card reads "Asking the car…" while it waits, which can take a minute. If the car
  doesn't answer, you keep the old status with a note saying so. Opening the app still never
  wakes the car.
- **No more "Already locked" when the car isn't.** Before locking, LEAVE/LOCK reads the status
  Hyundai keeps for your car. That status only updates when the car reports in, and it can be a
  day old: a "Locked" from yesterday made the app skip with "Already locked" while the car sat
  unlocked. Now an out-of-date status never decides anything. When it's more than 5 minutes old,
  the app asks the car directly for a live reading (this wakes the car briefly, so it only
  happens when needed), and if the car doesn't answer it skips and tells you the car is not
  locked.
- **Either walk-away signal is enough.** With Activity confirmation and Geofence confirmation
  both on, a run used to wait for both, so it could sit there after the geofence had already
  confirmed you left. Now whichever comes first starts the countdown. Both still prove you left:
  a phone left in the car produces neither. "Moved beyond the geofence" is also logged once,
  not every few seconds.
- **Safer defaults for new installs.** Activity confirmation, Geofence confirmation and "Require
  walk-away confirmation" are now on by default, so the car won't lock with your phone still
  inside it. Existing installs keep their settings. If "Require walk-away confirmation" is on
  with both signals off, Settings warns you, and a run skips instead of locking on Bluetooth
  alone. Skipping because nothing confirmed you walked away now posts a "not locked" notice.
- **Geofence radius in feet, 50–250 ft.** It was 10–100 m. Phone GPS is usually only accurate to
  about 15–50 ft (worse near buildings or in a parking garage), so a very small radius could be
  crossed by GPS drift while you stand next to the car. A radius below 50 ft is raised to 50 ft.
  Settings and Help now explain this.
- **"Require walk-away confirmation" waits long enough.** With it on, LEAVE/LOCK gave you only
  20 seconds to confirm you'd left. Android often takes 30 to 60 seconds to report that you're
  walking, and the geofence needs a GPS fix plus about 20 seconds of walking, so runs often ended
  "No walk-away confirmation within the window — not locking." even when you had walked away. It
  now waits up to 90 seconds. If you come back and the car's Bluetooth reconnects, the run is
  still cancelled straight away. With the setting off, nothing changes: after 20 seconds it
  locks on the Bluetooth disconnect alone.
- **Demo mode can't hide any more.** Home now opens with a "Demo mode is on" notice when the app
  is using its simulated car, and each auto-lock run in Demo mode says so in the activity log.
  Before, the only sign was a small "DEMO" label, so the app could look like it was watching
  your real car while it never touched it.

## [0.4.0] - 2026-11-27

- **Lock and unlock show that they're working.** After you confirm Lock or Unlock on Home, the
  button now reads "Locking…" or "Unlocking…" with a spinner until the car answers, which can
  take up to half a minute. Both buttons are unavailable meanwhile, so a second press can't send
  another command.
- **Android saves your BlueLink password, not your PIN.** After signing in, Android's "Save
  password?" offer picked up the 4-digit PIN instead of the password. The sign-in fields now tell
  Android which is the email and which is the password, and the PIN fields (on sign-in and in the
  Lock/Unlock confirmation) are no longer marked as passwords, so autofill leaves them alone. The
  PIN still shows as dots while you type it.
- **Clearer vehicle details settings.** "Engine" is now "Car on / off" (on an EV, BlueLink's
  engine flag means the car is on, in Ready), and reads "Car on" or "Car off" in the notification
  and widget. On Home the tile is labelled "Car". It and Climate each have a short explanation in
  Settings. The list, now called "Vehicle details", is always visible, even with "Show vehicle
  status" off, and says where each choice shows.
- **The welcome screen describes the whole app.** It said LEAVE/LOCK "does one job", which
  undersold it. The welcome screen and the Help page now also mention the car's status, lock and
  unlock from the app or widget, and the parked spot.
- **Home's tiles follow your detail choices.** The Range, 12V and Car tiles on Home always
  showed, whatever you picked in Settings. Settings → "Vehicle details" now sets what Home shows
  too, and turning on Climate adds a Climate tile when the car reports it. The lock state and drive
  battery always show. New installs start with 12V and Car on / off turned on as well. If you've
  already used LEAVE/LOCK, your earlier choices carry over, so if the 12V or Car tile is missing
  from Home, turn it on under Vehicle details (it then also shows in the notification and widget).

## [0.3.0] - 2026-11-27

- **The status card updates when auto-lock skips.** If LEAVE/LOCK didn't lock because it couldn't
  confirm you walked away, the Home card, widget and notification kept showing the car's
  previous state (for example "Locked" when it was really unlocked). It now reads the car's
  latest reported status in that case too, without waking the car. If the geofence can't get
  your location, the activity log now says so, and when walking confirms you left, the log says
  "Walking detected — confirmed you left."
- **The parked spot is more accurate.** "Parked near" and Open in Maps could be a few blocks
  off, because the app asked for a quick, low-power location (Wi-Fi and cell towers) and would
  take one up to a minute old, from while you were still driving in. It now asks for a GPS fix
  when the car's Bluetooth disconnects and only uses a location from the last few seconds; if
  GPS can't get one in time (for example in a garage), it falls back to the low-power location.
  The walk-away check and the spot it measures from use the same, more accurate location. If
  Android's location for LEAVE/LOCK is set to approximate, the activity log now says so.
- **Lock and unlock from the app show up in the activity log.** Pressing Lock or Unlock on the
  Home screen now adds a line to the activity log saying whether it worked, failed (and why), or
  wasn't sent (for example a wrong PIN or Dry run mode). They don't play a sound; sounds are
  only for auto-lock.
- **Sign-in storage updated.** Your stored PIN and BlueLink sign-in now use the Android Keystore
  directly, because the library they used before is deprecated. They carry over automatically.
  If you go back to 0.2.0 after updating, you will need to sign in again.
- **Built for Android 17.** LEAVE/LOCK now targets Android 17, so it follows that version's
  newer rules. On Android 16 and later, the back gesture shows a preview of where you're going
  (for example, a peek at the home screen) before you let go.
- **Lock sounds play as notifications.** Android 17 silences sounds that apps play on their own
  in the background, which would have muted the auto-lock chimes. With "Sound on lock" on, the
  start chime and the lock sound now come with a short notification ("Auto-lock started",
  "Car locked") that clears itself after a few seconds. They follow your notification volume and
  Do Not Disturb, and you can change or mute each one under Android's notification settings for
  LEAVE/LOCK ("Auto-lock start sound", "Lock sound"). Notifications need to be allowed for the
  sounds to play. Your custom lock sound still works.
- **"Remember parked location" works after you leave the car.** It only saved the spot when the
  app happened to be open, because LEAVE/LOCK never asked for location "Allow all the time".
  Turning on "Remember parked location" or "Geofence confirmation" now asks for it, and Settings
  shows a notice with an "Allow all the time" button while it's missing. If the location still
  can't be read, the activity log says so and the old spot is cleared instead of staying on the
  status card. A failed street-name lookup (for example with no signal) can no longer hold up an
  auto-lock.

## [0.2.0] - 2026-11-06

- **"What's new" reads properly.** In Settings → About & changelog, each change now shows as
  one flowing paragraph instead of breaking partway through sentences, and bold titles keep
  their formatting.
- **Updated build tools and libraries.** LEAVE/LOCK is now built with the current Android
  tools (Gradle 9.8, Android Gradle Plugin 9.5, Kotlin 2.4, Android 17 SDK) and up-to-date
  libraries, including the network client it uses to talk to Hyundai. Nothing should look or
  behave differently; this keeps the app buildable and ready for future fixes.
- **The activity log says when a reconnect cancels an auto-lock.** If your phone reconnects to
  the car's Bluetooth while an auto-lock is running (say, you got back in), the log now shows
  "Car Bluetooth reconnected — auto-lock cancelled." instead of the run just stopping with no
  explanation. Nothing else changes: a reconnect still cancels the run and no lock is sent.
- **The widget's button follows the lock state.** When the car is saved as locked, the
  widget offers "Unlock…" (in the red danger colour) instead of "Lock now". Tapping it never
  unlocks right away: it opens LEAVE/LOCK on the same "Unlock the car now?" confirmation as
  Home, with your BlueLink PIN if you set one, and Dry run still sends nothing. Unlocked or
  unknown keeps one-tap "Lock now". While an auto-lock is running the button reads
  "Auto-lock running…" and opens the app, where Cancel is.
- **Refreshed app icon.** The lock's pixel cluster is now a bolder notched grid, and a thin
  light seam runs along the body's diagonal. The launcher icon, themed (one-colour) icon, logo
  marks and favicon all match, and so does the logo inside the app (welcome screen and top bar).
- **Slightly darker control borders.** Text boxes, switches, radio buttons and outline buttons
  get a touch more contrast so their edges stay easy to see on the new backgrounds.
- **The home-screen widget gets the cut corner.** Like the cards in the app, the widget now has
  its top-right corner cut off and square corners elsewhere, instead of rounded corners.
- **Removed the "Minimum refresh interval" slider.** It never did anything: LEAVE/LOCK
  doesn't poll the car on a timer, and it wakes the car only once, at the end of an auto-lock
  check. Older backups still restore.
- **Fewer "Lock sent, not verified" results.** If Hyundai's saved status still hasn't caught
  up after the three checks, LEAVE/LOCK asks the car once for a live status before giving up.
  This wakes the car briefly, so it happens only at that last step, never on Home refreshes.
  It still never sends a second lock.
- **New look and name: LEAVE/LOCK.** The app now uses the Porcelain Grid design: calm
  porcelain (light) and graphite (dark) themes, flat cards with one cut corner, square
  "pixel lamp" meters, new fonts, a new app icon and a new notification icon. The old
  gradients and glowing, animated pixel textures are gone.
- **Theme choice:** Settings → Appearance offers System default, Light or Dark. The
  "Dynamic color" (wallpaper colours) switch was removed so the app keeps its own palette.
- **Clearer settings:** Dry run and Armed now say what they do on a second line ("Never sends
  a real lock", "Locks the car for real").
- **The Home card now updates after an auto-lock.** The card reads the same saved status as
  the widget and notification, so auto-locks and background refreshes show up right away. As
  soon as Hyundai reports a lock or unlock command done, the card shows it, and an older status
  from Hyundai (which often lags by minutes) can't flip it back for 30 minutes.
- **Auto-lock checks the result longer:** after the lock command it checks Hyundai's status up
  to 3 times, 20 seconds apart, before saying "Lock sent, not verified". That outcome is no
  longer shown as an error. It still never sends a second lock.
- **One time on the card:** "Retrieved …" and "Car reported …" are replaced by a single
  "Updated …" line (the newer of the car's last report and your last command).
- **Simpler Home screen:** in Armed mode the "Simulation off (Armed)" button and its hint are
  gone. Cancel now appears in the System status card only while a countdown or lock is running.
- **12-hour times:** every clock time follows your phone's setting: 12-hour with AM/PM, or
  24-hour if you've turned that on.
- **Quieter activity log:** the temporary "US status report time" lines are gone.
- **Range on the Home card, in miles.** The card now shows the car's remaining driving range
  from Hyundai (it only appeared in demo mode before, and in km). The notification and widget
  summary also show range in miles.

## [0.1.0] - 2026-11-04

First release of **Leave-N-Lock**, a US-only, English-only fork of
[i5-AutoLock](https://github.com/Vel-San/i5-AutoLock) by Vel-San. It automatically locks your
Hyundai Ioniq 5 through Hyundai BlueLink (US) when you walk away.

- **US BlueLink client:** sign in with email, password and PIN; read the car's status; lock and
  unlock, confirming with the car that the command actually went through. Your sign-in is kept
  encrypted on the phone, so it survives restarts and settings changes.
- **No silent failures:** if Leave-N-Lock can't reach BlueLink, gets signed out, or hits an
  error, it posts a notification saying the car was not locked. The pre-lock status check now
  retries up to 3 times.
- **Honest status times:** the Home card shows when the app retrieved the status and when the
  car itself last reported it.
- **Removed:** the EU client and region picker, EU-only settings (live wake, device
  re-registration, API diagnosis), and the German, Spanish, French and Dutch translations.
- **New identity:** app name Leave-N-Lock, app ID `io.github.gthibo.leavenlock`, so it can be
  installed next to the original app.
- **Tested on** an Ioniq 5 only. Other BlueLink-enabled US Hyundais may work.

[0.8.0]: https://github.com/gthibo/Leave-N-Lock/releases/tag/v0.8.0
[0.7.0]: https://github.com/gthibo/Leave-N-Lock/releases/tag/v0.7.0
[0.6.0]: https://github.com/gthibo/Leave-N-Lock/releases/tag/v0.6.0
[0.5.0]: https://github.com/gthibo/Leave-N-Lock/releases/tag/v0.5.0
[0.4.0]: https://github.com/gthibo/Leave-N-Lock/releases/tag/v0.4.0
[0.3.0]: https://github.com/gthibo/Leave-N-Lock/releases/tag/v0.3.0
[0.2.0]: https://github.com/gthibo/Leave-N-Lock/releases/tag/v0.2.0
[0.1.0]: https://github.com/gthibo/Leave-N-Lock/releases/tag/v0.1.0
