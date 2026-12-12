# leavelock.app — the LEAVE/LOCK promo site

A single static page (no build step, no tracking) promoting LEAVE/LOCK to other Ioniq 5 owners.
Live at **https://leavelock.app**, hosted on Hostinger (website `leavelock.app`).
The domain is registered at Spaceship; DNS stays there (A `@` → 195.35.10.193, CNAME `www` → `leavelock.app`).

## Files
- `index.html`: the page.
- `assets/site.css`: page layout, built only from Porcelain Grid tokens.
- `assets/tokens.css`: copy of `design/tokens/tokens.css` with font paths changed to `fonts/`. Refresh it when the tokens change.
- `assets/screens/`: app screenshots (WebP, 864 px wide), personal details replaced.
- `assets/fonts/`, `assets/*.svg`, `assets/icons/`: copies from `design/` (SVG metadata stripped). Font licences are next to the fonts.

## Rules (from the project instructions)
- Every claim must match the repo README: US BlueLink only, tested only on an Ioniq 5, others "may work",
  no Kia/Genesis/non-US, needs a BlueLink plan with remote lock.
- Keep the unofficial notice, trademark line, "at your own risk" and credits in the footer.
- Dry run is the default and Armed is opt-in; never suggest it unlocks automatically.
- Downloads link to GitHub Releases, never a re-hosted APK.
- No carmaker logos or photos.

## Deploying
Zip the *contents* of `site/` except this README, upload it to the website root with Hostinger's upload URL, then run
"Deploy static site archive". That replaces everything on the site.

## Log
- 2026-11-30: first version published.
- 2026-11-30: added three real app screenshots in phone frames (`assets/screens/`); the account email and parked address were replaced with placeholders (you@example.com, 100 Main St, Springfield). The illustrative "example run" card was replaced by the Home screenshot.

- 2026-12-02: added Ioniq 5 exterior cues, all flat and static per Porcelain Grid: Z-line door-crease facets behind the hero (`.facets` SVG), a front fascia band with two pixel headlamps and one amber turn-signal cell under a clamshell seam (`.fascia`), charge-port style segment meters on the five steps (`.seg`), and a ribbed rocker garnish at the top of the footer (`.garnish`). Pre-change copies are in `_backup-2026-12-02/` (don't upload that folder).
- 2026-12-02: Greg approved moderate exceptions to Porcelain Grid on the website for a more dynamic, car-like feel. Added: a one-time welcome-light sequence on the fascia lamps (outer to inner, then three amber turn-signal blinks) and a highlight that runs along the clamshell seam; soft halos on lit lamp pixels (stronger in dark mode); step meters that charge up segment by segment when each card scrolls into view; a satin sheen on the hero facet and the footer garnish. Motion runs once, starts on scroll via IntersectionObserver (inline script at the end of index.html), and is skipped entirely under prefers-reduced-motion.
- 2026-12-02 (later): Greg found the sheen too subtle and wanted the motion tied to scrolling. The sheen is now a visible highlight band clipped to the hero door facet (`.intro::after`) plus one on the footer garnish, both sliding with scroll. The lamp pixels, seam highlight and step meters now follow scroll position (reversible) through one rAF-throttled scroll handler at the end of index.html; the amber turn-signal blink still plays once each time the lamps reach full. Reduced motion: no script, everything lit and still. Previous version saved as `_backup-2026-12-02/index.v2.html` and `site.v2.css`.
- 2026-12-02 (later): dark mode's lower door facet now uses a darker shadow tone so both facets read; the left lamp got a mirrored amber turn-signal pixel so both blink together, like the lock-confirmation flash.
- 2026-12-02 (evening): rebuilt the hero background from Greg's reference: three static gradient body panels (upper door, lit lower facet, shaded rocker corner) split by a hard 5px black crease and lit edge lines, drawn in one SVG (`viewBox 0 0 1600 900`, `xMaxYMax slice` so angles never stretch). Panel colours are `--facet-*` variables with light and dark sets in site.css. The scroll-linked sheen overlay on the hero was removed; the seam glimmer, lamps, step meters and footer garnish highlight stay. Previous version: `_backup-2026-12-02/index.v3.html`, `site.v3.css`.
- 2026-12-02 (evening): added a one-time glint that runs along the hero crease, lower left to upper right, 0.55 s after load, 0.95 s long (`.facets .glint`, a dashed SVG line animated by stroke-dashoffset; hidden for reduced motion).
- 2026-12-02 (evening): deployed all of the above to leavelock.app (archive `leavelock-site-2026-12-02.zip`, index.html + assets only; uploaded from the Windows PC because the Cowork VM's network can't reach Hostinger's file server). Verified live.
- 2026-12-03: "No silent failures" card fix. On phones the three status pixels stretched across the card width (the grid cell stretched the `.px` strip); `.px` now keeps fixed 8px columns and sits at the start. Unlit pixels changed from `--teal-deep-raised` (nearly invisible on teal-deep) to `--on-teal-deep-muted` at 40%, in both themes.
- 2026-12-03: copy and detail fixes from Greg's review. Callout LEDs now five 6px cells (one amber) to match the step meters. Safety card retitled "It never unlocks on its own" and now mentions the in-app Lock and Unlock buttons (both PIN-gated). Privacy line drops the unconfirmed "about 30 minutes" (README.md changed to match). Install steps now explain installing an APK (unknown-apps permission, Play Protect warning); README.md Install section got the same steps. Footer copyright is now for the site only ("© 2026 Greg Thibodeaux"); the Vel-San credit line stays. Widget card is now "Optional home screen widget" (lock in one tap; unlock opens the app and asks for the PIN, which matches the code). "Try it safely" / "when you trust it" replaced: install heading "Install and set it up", Safety lead and step now say Dry run shows how it works up to the moment it would lock, and to switch to Armed "when you're ready for it to lock your car" (README.md step 6 matches).
- 2026-12-03: deployed all of the above to leavelock.app (archive `leavelock-site-2026-12-03.zip`, index.html + assets only, built with `tar.exe` so zip paths use forward slashes; uploaded from the Windows PC, the archive is removed by the deploy). Verified live.
- 2026-12-12: Safety card PIN line updated for app 0.10.0 (#68): Lock in the app is now one tap, only Unlock asks for the PIN (README.md already said so).
- 2026-12-12: deployed to leavelock.app (archive `leavelock-site-2026-12-12.zip`, index.html + assets only, `tar.exe`; uploaded from the Windows PC through the Hostinger connector's upload URL, removed by the deploy). Verified live.

## Next
- Maybe add a screenshot of the widget and of the walk-away notification.
- Any new screenshot: replace the email, address and anything else personal before adding it.
