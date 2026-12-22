# Block Doomscroll — Google Play Release Checklist

> Deklaracioni tekst (a11y, FGS, App access, Data safety) živi u
> `docs/PLAY_CONSOLE_DECLARATIONS.md` — copy-paste odatle.

## Pre-flight (code, already done in repo)

- [x] `applicationId = com.djuki.blockbrainrot` (debug `.debug`), `versionName = 1.1.0`
      (`versionCode 10` — kandidat za produkciju; 3–9 potrošeni ili napravljeni ranije)
- [x] `compileSdk` / `targetSdk = 36` (Play requirement as of 31 Aug 2026; needs AGP 8.12.0)
- [x] `allowBackup = false`, backup/data-extraction rules exclude everything
- [ ] INTERNET is back since `cisti-instagram` (only the clean-feed WebViews →
      instagram.com / facebook.com / youtube.com / tiktok.com; nothing to our servers). Every "no INTERNET" claim below must be
      re-checked before release — see "Čisti Instagram / INTERNET" section.
- [x] Account username/email are LOCAL-ONLY (DataStore, backup-excluded, never
  transmitted) — Data Safety stays "no data collected"; re-answer the form if
  any egress path is ever added
- [x] FGS type `specialUse` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` description
- [x] Accessibility prominent disclosure dialog before enabling the service
- [x] Release minify + shrinkResources, signing config wired to `keystore.properties`

## Čisti feedovi / INTERNET (pre prvog izdanja sa WebView-om)

Mrežni saobraćaj ide SAMO iz WebView-a čistih feedova, direktno ka: instagram.com,
cdninstagram.com, facebook.com, fbcdn.net, youtube.com, googlevideo.com (video),
ytimg.com / ggpht.com (sličice, avatari), accounts.google.com (YouTube prijava),
tiktok.com, tiktokcdn.com / ttwstatic.com (TikTok video i skripte).

- [ ] Data Safety ponovo popunjen po `PLAY_CONSOLE_DECLARATIONS.md` §4 (WebView
      prijava, poruke, otvorene objave/videa na Meta, Google i TikTok sajtovima)
- [ ] Play Billing datatransport telemetrija: proveriti da li sad zaista ide na mrežu
      (ranije je INTERNET bio uklonjen) i da li mora u Data Safety
- [x] Politika privatnosti lokalno (`docs/PRIVACY_POLICY.md`, 2026-11-28): WebView-i,
      instagram.com / facebook.com / youtube.com / tiktok.com, kolačići na uređaju,
      uklonjeno "no internet access"
- [ ] Ista politika OBJAVLJENA na GitHub Pages (repo `Milioni-Kamioni`, `privacy.html`):
      Djuki prenosi sadržaj `docs/PRIVACY_POLICY.md` — dok se to ne uradi, javna
      politika i dalje tvrdi "no internet access" i ne sme ići izdanje
- [x] In-app disclosure (`disclosure_message`), `onboarding_privacy_note` i Accessibility
      izjava više ne tvrde "no internet access" — pominju vezu Čistog Instagrama,
      Čistog Facebooka, Čistog YouTube-a i Čistog TikToka
- [ ] Store listing i ekran ne smeju sugerisati zvaničnu Instagram/YouTube/TikTok
      aplikaciju ni povezanost sa Metom, Google-om ili TikTokom (nazivi "Čisti Instagram" /
      "Čisti Facebook" / "Čisti YouTube" / "Čisti TikTok", ikonice, screenshotovi)
- [ ] Čisti TikTok: desktop user agent na tiktok.com (kao Facebook), reklame se ne diraju,
      Google/Facebook/Apple prijava ne radi u WebView-u (popup) i to se ne zaobilazi;
      TikTok traži captchu za komentare i listu videa na profilu (rešava je korisnik)
- [ ] Čisti YouTube: reklame se ne diraju i user agent je WebView-ov podrazumevani
      (Google ToS) — ne menjati bez nove provere politike
- [ ] Čisti Facebook koristi desktop user agent na facebook.com: proveriti da opis u
      Data Safety / politici to ne prećutkuje (sajt vidi "Linux desktop Chrome")
- [ ] `aapt2 dump permissions` na release APK-u: INTERNET je očekivan, ništa drugo novo

## Plaćanje (pre svakog izdanja sa billing-om)

- [x] `aapt2 dump permissions` na release APK-u: `com.android.vending.BILLING` da,
      `android.permission.INTERNET` NE (Billing vuče Google telemetriju koja bi je dodala)
      — od `cisti-instagram` INTERNET postoji namerno, vidi sekciju iznad
- [x] Paywall i kupovina provereni na pravom Play nalogu (kupovina, otkazivanje,
      istek, chargeback, vraćanje kupovine) — vidi `bb-billing` §5
- [x] U DataStore-u samo `premium_active` i `trial_*` (kraj probe, cena); u logovima nema tokena/mejla/order id-a
- [ ] Promo kod za Google recenzenta napravljen za jednokratni proizvod
      `premium_review` (ne za pretplatu) i ubačen u App access
      (Monetize with Play → Promotional codes) — bez njega recenzent ne može
      da isproba blokiranje
- [ ] Store listing kaže šta je deo pretplate (čiste mreže, strogi režim, PIN) + screenshot paywall-a
- [ ] Politika privatnosti na GitHub Pages dopunjena delom o probi (`docs/PRIVACY_POLICY.md`)
- [ ] Data Safety ponovo potvrđen (od `cisti-instagram` više nije automatski "no data collected")
- [ ] Minified release testiran na PRAVOM telefonu (emulator nije dovoljan)

## Manual steps (one-time)

1. **Generate the upload keystore** (keep passwords in a password manager;
   losing this file means losing the ability to update the app unless you
   enroll in Play App Signing — do enroll, it's the default):

   ```
   keytool -genkeypair -keystore blockbrainrot-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias blockbrainrot
   ```
   > Postojeći keystore koristi alias `MOREMONE` (nasleđe). Alias je interan,
   > Play ga ne vidi — ne diraj ga, samo ne izgubi `.jks`.

2. **Create `keystore.properties`** in the repo root (gitignored) — VEĆ POSTOJI:

   ```
   storeFile=C:\\path\\to\\blockbrainrot-release.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```

3. **Regenerate legacy launcher webp icons**: Android Studio → right-click
   `res` → New → Image Asset → use `ic_launcher_foreground.xml` /
   `ic_launcher_background.xml` as sources, regenerate all mipmap densities.

4. **Host the privacy policy** (e.g. GitHub Pages from `docs/PRIVACY_POLICY.md`)
   and put the final URL into:
   - `SettingsFragment.PRIVACY_POLICY_URL`
   - Play Console → App content → Privacy policy

## Play Console

- [ ] Create developer account ($25 one-time)
- [ ] **New personal accounts: closed testing with at least 12 testers for 14
      continuous days is mandatory before production access**
- [ ] App content → Privacy policy URL
- [ ] App content → **Data safety form**: answer per `PLAY_CONSOLE_DECLARATIONS.md` §4
      (clean-feed WebViews); nothing goes to our servers; device-or-other-IDs: none
- [ ] App content → Content rating questionnaire (utility, no objectionable content)
- [ ] App content → **Accessibility API declaration**: explain the core
      functionality (app/website blocking chosen by the user), attach a
      screenshot of the in-app prominent-disclosure dialog and a short screen
      recording of the disclosure → settings flow
- [ ] App content → **Foreground service declaration** (`specialUse`): continuous
      on-device screen-time tracking that powers user-configured app blocking;
      a video showing the persistent notification helps
- [ ] App access → provide instructions for reviewers: which permissions to
      grant (usage access at first launch, accessibility after the purchase) and
      how (onboarding walks through each), note that no account/login exists
- [ ] Store listing assets: 512×512 icon, 1024×500 feature graphic, ≥2 phone
      screenshots (dashboard, blocking screen, block overlay)

## Build the release artifact

```
.\gradlew.bat bundleRelease
# artifact: app\build\outputs\bundle\release\app-release.aab
```

Verify before upload:

- merged manifest contains `com.djuki.blockbrainrot`, `allowBackup="false"`; `INTERNET`
  only for the clean-feed WebViews (Instagram, Facebook, YouTube, TikTok)
- install the minified APK (`assembleRelease`) on a device and re-run the core
  flow from `docs/MANUAL_TEST_SCRIPT.md` — R8 issues only appear in minified builds
