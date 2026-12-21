# LEAVE/LOCK release checklist

Go through this before tagging a release. It's the pre-flight list a pilot reads even after
the hundredth flight: most items take a minute, and each one has caught (or would have caught)
a real problem. Tick them in the release PR's description.

Car steps (marked 🚗) are the maintainer's to run. Agents never send commands to the real car.

## 1. Before the release PR

- [ ] Every PR going into the release is merged into `main`, one at a time, each tested on the
      newest `main`.
- [ ] CI is green on `main` (Repo hygiene & secret scan + Build · Lint · Test).
- [ ] Unit tests pass locally with the Windows recipe (project instructions). Only count
      "BUILD SUCCESSFUL".
- [ ] Nothing in the change weakens a safety rule (CLAUDE.md 5): Dry run still the default,
      only lock is automatic, Unlock still asks for the PIN.
- [ ] Anything that touches sign-in, storage, network, logs, permissions or exported components
      is checked against [THREAT_MODEL.md](THREAT_MODEL.md), and that file is updated if a
      protection changed.
- [ ] No new network host, analytics or third-party service. If a permission was added, the
      welcome pages and Help explain why.

## 2. The release PR (branch `claude/release-X.Y.Z`)

- [ ] `versionCode` +1 and `versionName` set in `app/build.gradle.kts`.
- [ ] `CHANGELOG.md` has a `## [X.Y.Z] - YYYY-MM-DD` section in plain words. The release
      workflow copies it into the GitHub Release notes, and the in-app What's new shows it.
- [ ] CLAUDE.md section 8 ("Where we left off") and section 9 (Changelog) updated.
- [ ] Squash-merge with the PR title (`gh pr merge N --squash --subject "<title> (#N)"`).

## 3. Tag and publish

- [ ] Tag `main` and push: `git tag vX.Y.Z && git push origin vX.Y.Z`.
- [ ] The Release workflow finishes and the GitHub Release has `leave-n-lock-X.Y.Z.apk` with
      the right notes.
- [ ] The APK is **signed with the same certificate** as earlier releases:
      `apksigner verify --print-certs leave-n-lock-X.Y.Z.apk` shows SHA-256
      `a4ffa3052cd2263af66148ce60ed74e2fb05a0c614e8dc969e435c4bf16de218`.
      If it's unsigned or a different key, stop: delete the release and fix the secrets.

## 4. On the phone

- [ ] 🚗 Install over the previous version with `adb install -r` (data kept), still signed in.
- [ ] 🚗 Every screen looks right (Home, Activity, Diagnostics, each Settings page, widget).
- [ ] 🚗 Home: Lock is one tap; Unlock asks for the PIN; a wrong PIN is refused.
- [ ] 🚗 Walk-away in **Dry run** logs "would have locked".
- [ ] 🚗 If the release changes detection, locking or the BlueLink client: one walk-away in
      **Armed**, confirmed by the verify step, plus a Bluetooth reconnect that cancels a run.
- [ ] Only one copy of the app runs auto-lock (uninstall any debug build).

## 5. After the release

- [ ] If the release changes what the app does, says or needs, update leavelock.app
      (`site/`) so every claim still matches the README, then redeploy.
- [ ] CLAUDE.md section 8 records the release and the phone/car check result.
- [ ] Capture the outcome and next steps to Open Brain.
