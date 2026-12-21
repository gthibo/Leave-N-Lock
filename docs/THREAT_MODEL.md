# LEAVE/LOCK threat map

A plain-English list of what could go wrong, who or what could cause it, what already protects
against it, and what's still open. Think of it as a walk around the house checking every door
and window: for each one, is it locked, and if not, do we know why?

Written 2026-12-20 against `main` at v0.10.0. The detailed rules live in
[CLAUDE.md](../CLAUDE.md) section 5 (Safety model) and 5b (Security model); this file points
at them rather than repeating them. Update this file when a protection changes or a new way in
appears (new permission, new exported component, new network host, new stored value).

## What we're protecting

| Thing | Where it lives | Why it matters |
|---|---|---|
| The car itself | Your driveway | Unlock opens a real vehicle; a wrong lock can trap keys or people |
| BlueLink email + password | Encrypted on the phone (`SecureStore`) | Full control of the Hyundai account |
| BlueLink 4-digit PIN | Encrypted on the phone (`SecureStore`) | Needed for every lock/unlock command |
| Access token (~30 min) | Memory only | Short-lived account access |
| Parked spot, activity log, VIN | App's private files | Where you are, when you leave, which car |
| Release signing key | Maintainer's own storage + GitHub secrets | Lets someone ship an "official" update |

## Who or what we're guarding against

1. **Someone holding your phone** (lost, stolen, borrowed).
2. **Another app on the same phone.**
3. **Someone on the network** (public Wi-Fi, a fake hotspot, a tampered certificate).
4. **A fake or tampered APK** passed around instead of the real release.
5. **Leaks by accident**: backups, logs, screenshots, shared diagnostics, the public repo.
6. **The app itself doing the wrong thing** (bad lock, silent failure, surprise unlock).
7. **Hyundai's side**: API changes, rate limits, account lockouts, battery drain.

## The map

Status: **Covered** = protection in place. **Accepted** = a known gap we chose to live with, and
why. **Open** = a gap with a decision still to make.

### 1. Someone holding your phone

| Risk | Protection | Status |
|---|---|---|
| Opens the app and unlocks the car | Unlock always asks for the PIN, only works in Armed, and is never automatic. The widget's "Unlock…" only opens that PIN dialog (CLAUDE.md 5). | Covered |
| Guesses the PIN by trying again and again | Nothing limits wrong tries. A 4-digit PIN is 10,000 guesses; every wrong one is refused and logged, but there's no wait or lockout. | **Open** (see Open items) |
| Taps Lock | Lock is one tap by design. Worst case: the car locks. | Accepted |
| Reads saved sign-in from a phone they've broken into | Encrypted with a Keystore key (StrongBox when available). The key doesn't require the phone to be unlocked, because auto-lock needs the PIN while the phone is in your pocket. A thief who can break the phone's own lock screen could get at it. | Accepted (auto-lock can't work otherwise) |
| Takes screenshots of the sign-in screen | `FLAG_SECURE` on the login screen. | Covered |

### 2. Another app on the same phone

Only four parts of the app can be reached from outside, and each is checked:

| Entry point | Who can reach it | Protection | Status |
|---|---|---|---|
| `MainActivity` (the app icon) | Any app can open it | Opening it never sends a command. The confirm-unlock intent only shows the PIN dialog. | Covered |
| `BluetoothStateReceiver` (car Bluetooth on/off) | Android only: `ACL_CONNECTED`/`ACL_DISCONNECTED` are system-only broadcasts | Also ignores any device that isn't your chosen car. Even a real disconnect only starts a lock check, which still has to pass walk-away and status checks. | Covered |
| `BootReceiver` | Android only (`BOOT_COMPLETED` is system-only) | Only re-arms the watcher. | Covered |
| Quick Settings tile | Android only (needs `BIND_QUICK_SETTINGS_TILE`) | Same rules as the in-app buttons. | Covered |

Everything else (the service, widget, activity and geofence receivers, start-up provider) is
`exported="false"`. Saved data is in the app's private storage, which other apps can't read.

### 3. Someone on the network

| Risk | Protection | Status |
|---|---|---|
| Reads traffic on open Wi-Fi | HTTPS only; plain HTTP is blocked app-wide (`network_security_config.xml`). | Covered |
| Fake certificate installed on the phone (a "corporate" or spyware CA) | Only the system's built-in certificate authorities are trusted, not user-added ones. | Covered |
| A real-but-wrong certificate from a compromised authority | Certificate pinning (checking Hyundai's exact certificate) is wired up but empty: `CertPins` and the commented `<pin-set>`. Wrong pins would lock everyone out the day Hyundai changes certificates. | **Open** (see Open items) |
| App talks to some other server | The only host is `api.telematics.hyundaiusa.com`. No analytics, ads or third-party servers. | Covered |

### 4. A fake or tampered APK

| Risk | Protection | Status |
|---|---|---|
| Someone shares a modified APK | Downloads only come from GitHub Releases; the site never re-hosts the APK. Every release is signed with the same key, so Android refuses to install a differently signed "update" over it. | Covered for updates |
| First-time installer gets a fake | The full signing fingerprint is only in CLAUDE.md's changelog (0.2.0 entry), where installers won't look. | **Open** (see Open items) |
| A bad library update sneaks in | Dependabot PRs merged one at a time with tests; Gradle wrapper is validated in CI. | Covered |
| Signing key leaks | Keystore and passwords stay with the maintainer and in GitHub secrets; CI blocks committed keystores, `local.properties`, `.env` and secret-looking strings (plus gitleaks). | Covered |

### 5. Leaks by accident

| Risk | Protection | Status |
|---|---|---|
| Cloud backup or phone-to-phone transfer copies the secrets | `allowBackup=false` plus `data_extraction_rules.xml` excluding everything (Android 12+). | Covered |
| Logs or shared Activity log reveal account details | Network logging off; the Activity log and Diagnostics never hold email, password, PIN, token, VIN or URLs; errors are logged by class name only; metrics are scrubbed (CLAUDE.md 5b). | Covered |
| Credentials end up in the public repo | CI secret guard (above). `client_id`/`clientSecret` in the code are public app constants, not anyone's account. | Covered |
| Shared Activity log shows where you parked or when you leave | The parked spot isn't in the log; times are. Sharing is always a manual choice. | Accepted |

### 6. The app doing the wrong thing

| Risk | Protection | Status |
|---|---|---|
| Unlocks on its own | Never. Auto only ever sends lock; there is no automatic unlock path. | Covered (never loosen) |
| Locks with you still in the car or the phone inside | Walk-away confirmation required by default; a Bluetooth reconnect cancels the run; grace countdown can be cancelled. | Covered |
| Locks based on old information | Status older than 5 minutes is refused or refreshed first; engine on or (by default) door/window open skips the lock. | Covered |
| Says "locked" when it isn't | "Locked" only after a fresh read confirms it; otherwise "Sent, not confirmed". Every failure posts a "not locked" notice, so a failure is never silent. | Covered |
| New user's first run locks the real car | Dry run is the default; Armed is opt-in. | Covered |
| A code change breaks a safety rule | Tests use `FakeBlueLinkClient` / `MockEngine` only; car tests are the maintainer's; CLAUDE.md lists the rules agents must not bypass. | Covered |

### 7. Hyundai's side

| Risk | Protection | Status |
|---|---|---|
| Hyundai changes the API | Client is checked against two reference projects; a failure gives a "not locked" notice. | Accepted (unofficial API) |
| Rate limits or account lockout | The client never re-sends on its own; one retry window with backoff; 429 handled. Repeated full sign-ins could still trigger Hyundai's own checks. | Accepted (refresh-token grant shelved, CLAUDE.md 8) |
| Draining the car's 12V battery | Live "wake the car" reads only when the saved status is too old, or as a last resort. | Covered |

## Open items

1. **Limit wrong PIN guesses for Unlock.** For example: after 5 wrong tries, wait a few minutes
   before allowing another. Needs a design choice (how many tries, how long a wait, does it reset
   on sign-out) and tests. Today the official Hyundai app is the main limit.
2. **Decide on certificate pinning.** Either add real pins (with a backup pin and an expiry date,
   and a plan for when Hyundai rotates certificates) or write down that we've chosen not to.
3. **Publish the full signing certificate fingerprint** (SHA-256) in the README, so a new
   installer can check the APK with `apksigner verify --print-certs`. Today it's only in
   CLAUDE.md section 9 (0.2.0 entry).

Accepted gaps are listed in the tables above with the reason; revisit them if the reason stops
being true.
