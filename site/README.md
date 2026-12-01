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

## Next
- Maybe add a screenshot of the widget and of the walk-away notification.
- Any new screenshot: replace the email, address and anything else personal before adding it.
