# Play Console — deklaracije (copy-paste artifact)

Ovaj fajl je **jedini izvor istine** za tekst koji se lepi u Play Console.
Kad se ponašanje app-a promeni, prvo izmeni ovde, pa u Konzoli — tako je
diffabilno po release-u (najčešći razlog odbijanja a11y aplikacija je
deklaracija koja se razišla sa stvarnim ponašanjem).

Provereno prema kodu na grani `placanje-billing` (verzija 1.1.0, versionCode 3):
- app: `com.djuki.blockbrainrot` (debug `.debug`)
- a11y klasa: `com.example.stayfree.service.StayFreeAccessibilityService`
- config: `flagReportViewIds|flagRetrieveInteractiveWindows`, `canRetrieveWindowContent=true`

---

## 1. Accessibility API — Prominent disclosure (Policy Declaration)

**Which accessibility capabilities does your app use?**
`flagReportViewIds`, `canRetrieveWindowContent` (retrieve window content /
active window info).

**Describe the functionality this enables (paste):**

> CleanSocial is a self-control tool that the device owner configures to
> block distracting apps and websites on their own device. The Accessibility
> Service is used only to detect what is currently on screen so the block
> screen can appear at the right moment:
>
> 1. The package name of the foreground app, to know which app is open.
> 2. `viewIdResourceName` and on-screen bounds of UI nodes, to detect specific
>    short-form-video surfaces the user chose to block (e.g. Reels, Shorts).
> 3. Only when the user has added one or more websites to block: the text of
>    the browser's address bar, to read the current URL and match it against
>    the user's blocklist.
>
> When a blocked app has just been opened, the service holds a plain cover with that
> app's icon and a lock over it for about two seconds (five at most) while the block
> screen opens. It covers only the blocked app and is removed as soon as the user
> leaves; Home and Back keep working.
>
> The service never reads, stores, or transmits general screen text, messages,
> or content beyond the URL described above. The user selects every blocked
> target, except strict mode: once the user enables the service (explained on the
> setup screen and in the disclosure), it keeps a fixed list of social-network apps (e.g. Instagram, TikTok,
> YouTube, Facebook) closed, each openable for 1–15 minutes at a time; the list is
> shown on the strict mode screen. Nothing is monitored silently. All processing is on-device; what the
> service reads is never transmitted, shared, or sold. The app's only network use is
> the Clean Instagram, Clean Facebook, Clean YouTube and Clean TikTok screens, WebViews
> that talk to instagram.com, facebook.com, youtube.com and tiktok.com directly.
>
> Before the Accessibility settings are ever opened, an in-app disclosure
> screen shows this same explanation and the user must accept it.

**Is there an alternative to the Accessibility API?** No — detecting the
foreground app/URL the instant it opens, in order to draw our own block screen,
is not possible through a less-privileged API for third-party apps.

> ⚠️ Mora se poklopiti sa in-app disclosure tekstom
> (`R.string.disclosure_message`). Ako menjaš jedno, menjaj oba.

**Attach:** screenshot in-app disclosure dijaloga + kratak screen-recording
disclosure → Accessibility settings flow.

> 2026-12-18: aplikacija je preimenovana u **CleanSocial** (servis u Android
> podešavanjima: "CleanSocial Screen Monitor"). Stari snimak i screenshot
> pokazuju "Block Doomscroll" — pre slanja verzije sa novim imenom snimi ih ponovo.

---

## 2. Foreground Service (specialUse)

**Type:** `specialUse`. Subtype (već u manifestu):

> Continuous on-device screen-time tracking that powers the user's app-blocking
> limits and statistics. No data leaves the device.

**Why a persistent FGS is needed (paste):**

> The service tracks on-screen time continuously so per-app daily limits and
> usage statistics stay accurate even when the app is in the background. While
> tracking, a persistent notification is shown (on Android 13+ with notifications
> off, Android lists the service in its Task Manager instead). This cannot be done
> with WorkManager/JobScheduler because enforcement must be immediate and
> continuous, not batched.

**Attach:** video koji pokazuje trajnu notifikaciju.

---

## 3. App access (instrukcije za reviewera, paste)

> No account or login exists — the app opens straight to onboarding.
>
> Blocking is a paid feature, except strict mode's social-app block, which is free.
> Onboarding asks for Usage access, shows a report, then the subscription screen
> (closing it skips it and Accessibility is asked for strict mode): tap "Have a promo code?", enter the code
> below and tap "Redeem in Google Play"; confirm in Google Play, then press Back
> to return. The app unlocks and asks for Accessibility — accept the disclosure
> and follow the on-screen guide in Settings. (The code also works in Play Store →
> profile → Payments & subscriptions → Redeem code; redeemed before onboarding,
> the subscription screen is skipped and Accessibility is asked right away.)
>
> Then add an app (e.g. Instagram) or a website to the block list and open it —
> the block screen appears. Screen-time tracking and statistics work without a
> subscription. Everything is on-device; there is no server.
>
> Promo code: <CODE> — it grants a one-time item that unlocks premium for free.
> It is not a trial: no payment method is needed and nothing is charged later.

Kod se pravi za jednokratni proizvod `premium_review`, NIKAKO za pretplatu:
promo kod pretplate je besplatna proba sa karticom i automatskom naplatom, a
recenzenti probe ne koriste (piše na samoj stranici App access).

---

## 4. Data safety

- Naš kod ništa ne šalje — nema servera, analitike ni JS interfejsa u WebView-ima.
  Ali Play podatke iz WebView-a koji aplikacija otvara na fiksnom sajtu (nije
  „otvoren web“) može da računa kao prikupljene, zato odgovor više nije „None“.
- INTERNET postoji od `cisti-instagram`, SAMO za WebView-e čistih feedova
  (instagram.com, facebook.com, youtube.com, tiktok.com + njihovi CDN-ovi, npr.
  googlevideo.com, ytimg.com, fbcdn.net, cdninstagram.com, tiktokcdn.com,
  ttwstatic.com). Korisnik tamo direktno koristi sajt Mete / Google-a / TikToka;
  prijava ostaje kao kolačić tog sajta na uređaju.
- Kako popuniti formular (Djuki, u Play Console → App content → Data safety):
  1. „Does your app collect or share any of the required user data types?“ → **Yes**.
  2. Tipovi (sve *collected*, *not shared*, svrha **App functionality**, obavezno
     = **No** jer su čisti feedovi opcioni, „processed ephemerally“ = **No**):
     - Personal info → **Email address**, **User IDs** (prijava na sajt)
     - Messages → **Other in-app messages** (poruke na Instagramu/Facebooku/TikToku)
     - Photos and videos → **Photos** (slika poslata u poruci/objavi)
     - App activity → **App interactions**, **Other user-generated content**
       (otvorene objave i videa, komentari)
  3. Šifrovanje u prenosu: **Yes** (samo HTTPS, `MIXED_CONTENT_NEVER_ALLOW`).
     Brisanje: korisnik briše podatke aplikacije / nalog na tom sajtu.
  4. Provereno 2026-12-18 u Play pomoći „Data safety“ (answer/10787469): prikupljanje
     kroz WebView se prijavljuje ako aplikacija kontroliše kod ili ponašanje koje se
     kroz njega isporučuje; ne prijavljuje se samo kad korisnik slobodno pretražuje
     „otvoren web“. Mi učitavamo fiksne sajtove i ubacujemo svoj JavaScript
     (`CleanFeedJs`), dakle kontrolišemo ponašanje → odgovor ostaje **Yes**, tipovi
     kao u tački 2. Plaćanje: podatke koje Play Billing sam prikuplja (kartica) ne
     prijavljujemo; istoriju kupovine ne šaljemo nigde (čuva se samo `premium_active`).
  5. Play Billing `datatransport` telemetrija (Google): od kad INTERNET postoji,
     može da ide na mrežu. Google je navodi kao podatke koje Billing obrađuje —
     ne menja naš odgovor, ali to proveri u Billing „Data safety“ smernicama pre
     slanja.
- Account username/email (if set) is local-only (DataStore, backup-excluded).
- Play Billing ne menja ovaj odgovor — Google procesira te podatke. Provereno
  2026-09-23 na pravoj kupovini: u aplikaciji se čuva samo `premium_active`
  (boolean), bez tokena, broja porudžbine i mejla; u logovima nema ničega od toga.
  Od 2026-12-22 čuva se i kraj besplatne probe i cena posle nje (`trial_*`), samo na
  uređaju, za podsetnik dva dana pre naplate.
- Posle svake nadogradnje Billing-a ili WebView-a proveri `aapt2 dump permissions`
  na release APK-u: INTERNET je očekivan, ništa drugo novo.

---

## 5. Store listing — kategorija i publika

- Category: **Tools** (ili Health & Fitness). **NIKAD Parenting/Families.**
- Target audience: **NOT children.** Self-blocking alat za vlasnika uređaja.
- Listing mora da kaže šta je deo pretplate: čiste mreže, strogi režim i PIN
  (blokiranje, Fokus, San i statistika su besplatni) — opis koji to prećuti je obmanjujuć.
  Novi CleanSocial opis (2026-12-18) sme uživo TEK sa verzijom u kojoj je blokiranje
  zaista besplatno (1.1.8 i novije); do tada važi stari opis.
- Screenshot-ovi moraju da prikažu i ekran sa pretplatom.

---

## 6. Pretplata (Play Billing)

- Proizvod: `premium`, bazni planovi `monthly` / `quarterly` / `semiannual`,
  ponude `trial-monthly` / `trial-quarterly` / `trial-semiannual` (7 dana,
  samo za one koji pretplatu nikad nisu imali).
- `premium_review`: jednokratni proizvod koji aplikacija nikad ne nudi — dobija
  se samo promo kodom, za recenzente. Opcija kupovine „Buy" (ne „Rent", ona
  ističe), cena najviše kao 6-mesečni plan da ne širi raspon cena na listingu.
- Paywall pre kupovine prikazuje: cenu iz Play-a, period, dužinu probe, kada
  počinje naplata i da se otkazuje u Google Play-u. Bez lažne hitnosti; mesečni
  plan je unapred izabran, nijedan skuplji nije.
- Otkazivanje ide kroz Play (Podešavanja → Premium → upravljanje pretplatom).
  U aplikaciji nema zasebnog toka otkazivanja.
- Podsetnik pre naplate: dva dana pre kraja probe stiže obaveštenje sa cenom i
  linkom ka pretplati u Play-u; bez dozvole za obaveštenja isto piše u aplikaciji
  kad se otvori. Ne šalje se ako je pretplata već otkazana.
- Kad pretplata istekne ili bude povučena, gase se čiste mreže i strogi režim;
  blokade su besplatne i korisnik ih uvek može isključiti bez plaćanja —
  aplikacija nikad ne drži uređaj zaključan.
