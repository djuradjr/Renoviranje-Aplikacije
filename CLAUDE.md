# CLAUDE.md — CleanSocial (screen-time tracker/blocker → paid SaaS)

Guidance for AI agents working in this repo. Read this first.
Scoped docs: `app/src/main/java/com/example/stayfree/domain/content/CLAUDE.md`
(detection) · `app/src/main/java/com/example/stayfree/ui/CLAUDE.md` (design system).
Project skills in `.claude/skills/`: **bb-code-review** (every diff review),
**bb-security** (a11y/PIN/manifest/billing changes), **bb-ui** (any screen work),
**bb-verify** (proving any feature works), **bb-play-policy** (before any release
or manifest/permission change), **bb-billing** (payments/premium work).

## 1. Project & location (critical)
- **Repo lives at `C:\Users\djuki\IdeaProjects\Block Brainrot main`** — work ONLY here.
- `main` is the user's branch — never commit to it; each task gets its own branch
  from `main`, the user merges. Remote: `https://github.com/djuradjr/Milioni-Kamioni.git`.
  Privacy URL (already wired in `SettingsFragment`):
  `https://djuradjr.github.io/Milioni-Kamioni/privacy.html`.
- Public app name **"CleanSocial"** (release) / **"CleanSocial Test"** (debug) —
  renamed from "Block Doomscroll" on 2026-12-18 (and from "Block Brainrot" on 2026-09-29); package ids
  and repo paths keep the old name, set via `resValue` in `app/build.gradle.kts`.
- Package rebrand is **partial by design**: `namespace = com.example.stayfree` stays
  (never rename packages); `applicationId = com.djuki.blockbrainrot` (debug adds
  `.debug`, installs alongside release). applicationId is locked (1.0.0 is on Play).

## 2a. Dizajn: Skor
Ceo UI je na **Skor** dizajn sistemu: Fokus skor 0-100 u prstenu, tokeni `skor_*`,
font Archivo, tamna tema podrazumevana. Pravila i komponente: `bb-ui` skill.

## 2. Product direction: paid SaaS (decided 2026-07-06)
- CleanSocial is a **paid product** — NOT ad-supported. Do not add AdMob/rewarded
  ads.
- **2026-07-07: the timed-unlock model is REMOVED from code** — detected content
  gets a branded hard-block screen (`ContentBlockActivity`): no unlock path,
  Exit/Back → home. Since 2026-07-14 each content target can carry a per-target
  **daily allowance** (0 = block immediately); once spent, the same no-unlock
  hard block fires.
- **Blocking is free** (decided 2026-11-24, in code 2026-12-22): apps, sites, rules, Focus
  and Sleep all work without premium. **Premium** = the clean feeds, plus the strict lock
  and the PIN. The a11y service reads `premiumActive` only to open the clean feed in place
  of a block screen. Strict mode always keeps the social apps in
  `domain/strict/StrictSocialApps` closed (reason `STRICT_SOCIAL`); no off switch, only the
  1–15 min short unlock. Every UI path that turns a block ON calls `ensureProtection()`
  (the a11y setup screen if access is missing), one that turns a premium feature ON calls
  `requirePremium()`; turning one OFF calls neither. Onboarding: questions → usage →
  paywall (skipped with premium) → a11y step for everyone (skippable, disclosure first); a
  closed intro resumes where it was (`IntroFlow.resumePath`). Its demo, paywall answer and last
  button speak about the user's own top network (`TopNetwork`, texts in `IntroNetworkTexts`). No overlay, battery or
  notification step — see `bb-play-policy` §7. Details, debug flags and tests: `bb-billing`.
- **Strict mode** (2026-11-10, `util/StrictGate` + `domain/strict/StrictLock`): a
  self-chosen lock with no early exit. Every UI path that LOOSENS protection (block off,
  limit up, rule deleted, Focus ended early, Sleep schedule replaced, reset time moved)
  goes through `ui/common/LoosenGate` — the counterpart of `ensureProtection()`. It refuses
  while locked and otherwise asks the PIN. The lock holds only with premium. It does NOT
  resist the system: switching accessibility off is recorded as a violation and nudged by
  notification, never prevented (`bb-play-policy` §6).
- Before release, the `bb-security` payments section is MANDATORY (paywall-bypass +
  data-leak tests, 3/3 each).

## 3. Build, run, verify
- JDK before every Gradle call: `export JAVA_HOME="$HOME/.jdks/openjdk-22.0.2"`;
  build with `./gradlew :app:assembleDebug`.
- ⚠️ **Gotcha #1**: every `adb install -r` and every `am force-stop` turns the
  accessibility service off, and then NOTHING blocks — the #1 cause of "it doesn't
  work". Re-enable it before judging any blocking behaviour.
- The full runbook — emulator boot, install paths, re-enabling a11y, the 3/3
  protocol, usage-stats checks, seeing what the service sees — is the **`bb-verify`**
  skill. Follow it instead of improvising.

## 4. Content-blocking architecture (the heart of the app)
Flow: **`ContentSignatures.kt` → `StayFreeAccessibilityService.handleContentBlock` → `ContentBlockActivity`**
- `domain/content/ContentSignatures.kt` — the SINGLE source of detection signatures.
  When detection breaks after an app update, **edit ONLY this file** (details in the
  module CLAUDE.md next to it).
- `service/StayFreeAccessibilityService.kt` — `handleContentBlock`: detect surface
  (visible + ≥60% screen height, OR whole-app) → past 4s on-open grace → per-target
  daily allowance (0/missing = block now; otherwise a ~5s persisted ticker
  accumulates on-surface time until it's spent) → (optional Back) → launch the
  block screen. A match landing *inside* the grace schedules a one-shot recheck at
  grace expiry — static surfaces (TikTok's login wall) emit no further events, so
  without it the block would never fire. **Arming logic was removed** (it stopped
  Reels/Shorts from ever firing — those apps restore straight into the feed on open).
- `ui/content/ContentBlockActivity.kt` — the branded, immersive hard-block screen;
  Exit and Back both go home.
- Enabled-target set + per-target limits/usage live in
  `data/local/preferences/AppPreferences.kt` (DataStore); per-target toggles +
  limit steppers in the app's expandable row on the Block Apps screen
  (`ui/blockapps`).

**4 targets verified working 3/3:** Instagram Reels (`clips_*`), Instagram Stories
(`reel_viewer_*`), YouTube Shorts (`reel_watch_*`/`shorts`) — id-match; TikTok
(`com.zhiliaoapp.musically`) — whole-app.

## 5. Network: only the clean-feed WebViews
Until `cisti-instagram` the app had no `INTERNET` (Data Safety = "no data collected").
Now `INTERNET` exists ONLY for the clean feeds' WebViews (`ui/cleanfeed/CleanFeedActivity`,
one subclass per network; rules per network in `domain/cleanfeed/*Network.kt`), which talk
to instagram.com / facebook.com / youtube.com / tiktok.com directly — nothing goes to our servers. Clean
Facebook and Clean TikTok run the desktop site (mobile Facebook has no chronological feed and no
messages; mobile TikTok pushes the app and has no messages). That also lets Play Billing's
datatransport telemetry through (it used to be stripped). Before release, Data Safety,
the privacy policy and every "no internet" claim (disclosure, a11y declaration) must be
re-checked — open items in `docs/PLAY_RELEASE_CHECKLIST.md`. Add no other egress.

## 6. Play / release state
- `keystore.properties` (repo root, gitignored) drives release signing; absent →
  release stays unsigned. See `docs/PLAY_RELEASE_CHECKLIST.md` + `docs/PRIVACY_POLICY.md`
  + `docs/MANUAL_TEST_SCRIPT.md`.
- `versionCode=17`, `versionName=1.1.3` (16 / 1.1.2 is on Play internal testing; 3–15 were used earlier), `targetSdk=36`; release has R8 minify + shrink — test minified
  builds on a real device (R8 bugs only show there).
- Privacy policy URL is DONE (GitHub Pages, wired in Settings).

## 7. Known dead ends (don't re-investigate)
- **X / Twitter** (`com.twitter.android`): crashes on the x86_64 emulator — `UnsatisfiedLinkError: libyoga.so not found`. X's x86_64 split genuinely omits `libyoga.so` (confirmed by unzipping the split); Play serves the same broken build. It's X's bug — works on a real arm64 phone, not on this emulator.
- **Snapchat** (`com.snapchat.android`): opens fine but blocks emulator **login** (anti-bot). Test on a real device. Also the worst content-detection candidate (exposes ~nothing to a11y; not all short-form, so whole-app is wrong).
