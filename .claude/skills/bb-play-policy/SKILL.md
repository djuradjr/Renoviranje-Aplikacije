---
name: bb-play-policy
description: Google Play compliance for Block Doomscroll. Use before any release/submission, when touching the manifest or permissions, when writing store-listing or declaration text, and whenever Data Safety consistency is in question. An a11y-based blocker lives or dies on this.
---

# Block Doomscroll — Play policy

The app uses an AccessibilityService + PACKAGE_USAGE_STATS — two of the most
scrutinized capabilities on Play. Rejection is a bigger business risk than any
bug. Check every item before submit.

## 1. Listing & audience
- Category: **Productivity** (the live listing; confirmed by the user 2026-11-13).
  **NEVER Parenting/Families** — that triggers the far stricter Families review
  pipeline. This is a self-blocking tool for the device owner, not child
  monitoring; confirm in Play Console → Target audience that children are NOT
  targeted.

## 2. Accessibility API declaration form (biggest rejection risk)
- Declared use-case must match actual behavior EXACTLY. Declare as app
  blocking / content filtering for **user-selected** apps, stating explicitly:
  only `viewIdResourceName`, package names and bounds are read — never screen
  text or content; the user configures every target; nothing is hidden or
  silent monitoring.
- Keep the exact submitted wording as a checked-in artifact in `docs/` so it is
  diffable release over release — vague or drifted wording is a common
  rejection reason.

## 3. Prominent disclosure
- An in-app disclosure screen must appear BEFORE requesting the a11y permission
  and its copy must match the console declaration (neither underselling nor
  overselling). The acceptance flag exists:
  `AppPreferences.ACCESSIBILITY_DISCLOSURE_ACCEPTED` — verify the shown copy
  whenever the declaration text changes.

## 4. Data Safety consistency
- Since the clean feeds, `INTERNET` exists only for their WebViews (instagram.com,
  facebook.com, youtube.com, tiktok.com and their CDNs); the form follows
  `docs/PLAY_CONSOLE_DECLARATIONS.md` §4. Any other egress (analytics, crash
  reporting, anything) requires updating the form in the SAME release. Play
  Billing itself needs no Data Safety change (Google processes that data).
- Clean YouTube changes youtube.com's page (hides Shorts/recommendations) but never
  ads, never downloads or background-plays, and keeps WebView's own user agent:
  anything beyond that risks Device and Network Abuse (violating YouTube's terms).
- Clean TikTok runs tiktok.com's desktop site (like Facebook), hides For You/feeds and
  the "You may like" tab, never touches ads, and never works around TikTok's captcha or
  the Google/Facebook/Apple sign-in popups the WebView cannot open.

## 5. Device and Network Abuse boundary
- Allowed: reading node info + the single documented Back press before showing
  our own gate/overlay.
- Danger zone: injecting any other input/gestures into target apps,
  auto-clicking, interfering with other apps beyond the documented block.

## 6. Self-defense boundary (what keeps us un-banned)
- Allowed: detecting that protection is off (a11y disabled, service dead) and
  nudging the user (notification/banner); graceful permission re-request;
  re-querying entitlements on launch.
- Ban-risk — never do: fighting force-stop, auto-re-enabling the a11y service,
  blocking access to Settings, hiding from recents to resist disabling.
  Force-stop killing the service is an accepted, documented limitation.
- **Strict mode stays on the allowed side** (decided 2026-11-10; the AppBlock-style
  Settings lock was considered and rejected). It locks only our own UI, records a
  violation in `onUnbind` and posts a "protection is off" notification. The service reads
  nothing new. Since 2026-11-15 strict mode also blocks a fixed social-app list
  (`StrictSocialApps`) the user did not pick one by one — the declaration (§2) and the
  disclosure name it; keep them in sync with that list's purpose. Store and in-app copy
  must say "lock your rules", never "impossible to bypass" — force-stop, uninstall and
  Safe mode still work, and the strict screen says so.

## 7. Permissions asked, and when (decided 2026-10-17)
- First launch asks for usage access; accessibility comes right after the paywall for
  every user (free users get strict mode's fixed social-app block), or when a block is
  first turned on — always behind the disclosure (§3), always skippable.
- **No `SYSTEM_ALERT_WINDOW`**: both block screens are activities started by the
  a11y service, which the system binding exempts from background-launch limits
  (verified 3/3 on the emulator with the op denied). Unverified on MIUI, whose own
  "background pop-ups" switch may still block them — check on a real Xiaomi before
  calling it done there; the fallback is a TYPE_ACCESSIBILITY_OVERLAY window.
- **Start-up cover** (`service/HostCover`, 2026-12-21): a TYPE_ACCESSIBILITY_OVERLAY window
  over a just-opened blocked app, so its own start-up screens don't flicker through ours.
  Keep it unfocusable, time-bounded (`HostSettle.MAX_MS`) and dropped the moment any other
  app is in front: over Settings or an uninstall dialog it would break §6. Google's a11y
  policy doesn't mention overlays, but changed API use means resubmitting the declaration.
- **No `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`**: Play allows the direct exemption
  prompt only for narrow use cases. The dashboard banner (shown when the system
  killed the service) opens the system list instead
  (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`), which needs no permission.
- POST_NOTIFICATIONS is asked from the Settings switch and, since 2026-12-22, right after a
  free trial is bought on the intro paywall (for the reminder before the charge). Without it
  the tracking FGS still runs; Android 13+ shows it in Task Manager instead.
- **In-App Review** (`com.google.android.play:review`, no permissions of its own):
  once, on the dashboard, after 5 block screens were shown and while the service
  runs — never on a block screen, never behind a "do you like us?" pre-question or
  a reward (Play policy). No Data Safety change: Google handles the review.

## 8. Pre-submit checklist
Signed `.aab` (`bundleRelease` + `keystore.properties`), R8-minified build
tested on a real device, `versionCode` bumped, privacy policy URL live
(`https://djuradjr.github.io/Milioni-Kamioni/privacy.html`), PACKAGE_USAGE_STATS
declaration filled, a11y declaration text matches the in-app disclosure, Data
Safety still truthful, store screenshots current.
