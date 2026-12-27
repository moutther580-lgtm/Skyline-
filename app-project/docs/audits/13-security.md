# Awaz Parwaz — Expert 13/16: Security, Privacy & Google Play Policy Audit

**Date:** 28 December 2026 · **Scope:** `~/workspace/awaz-parwaz/app-project` (read-only audit; only this report was written)
**Files audited:** `AndroidManifest.xml`, `app/build.gradle.kts`, root `build.gradle.kts`, `settings.gradle.kts`, `.github/workflows/build.yml`, `README.md`, and all 5 Kotlin sources (1,779 lines: `MainActivity.kt`, `content/Content.kt`, `data/Airports.kt`, `data/Weather.kt`, `sim/SimCore.kt`). No `res/` folder, no tests, no ProGuard rules, no signing config, no Gradle wrapper, no `.gitignore` exist in the project.

---

## 1. Verdict

**Privacy posture: genuinely good. Play-submittable today: NO — 3 blockers.**

The app is close to a model citizen: no analytics, no ads, no Firebase, no trackers, no dangerous permissions, no API keys/secrets anywhere in the repo (verified by scan), guest mode, virtual money only, and exactly **one** network call (HTTPS weather, user-tapped). Almost everything below is cheap to fix.

**Blockers before Play submission:**

| # | Blocker | Severity |
|---|---------|----------|
| B1 | `targetSdk = 34` / `compileSdk = 34`. Since **31 Aug 2026** new apps/updates must target **Android 16 (API 36)**; the extension ended 1 Nov 2026. Play Console will reject the upload outright. | 🔴 P0 |
| B2 | No privacy policy (URL + in-app) and no Data safety form answers prepared. Required for **every** Play app, even zero-collection ones. | 🔴 P0 |
| B3 | No release build: no `buildTypes.release`, no minify/shrink, no signing config, CI builds only a **debug APK**. Play requires a signed **AAB** (`bundleRelease`). | 🔴 P0 |

**High (fix before release, not upload-blockers):** PIN stored as unsalted 32-bit `hashCode()`; sign-in is bypassable by design (Back button / restart goes straight Home) so the PIN gives false security; "Sign up" wording risks triggering Play's account-deletion web-link requirement; `allowBackup="true"` backs up pilot name + PIN hash + logbook to Google cloud and resurrects them after "Delete my data"; delete has no confirmation and doesn't reset in-memory state; Open-Meteo attribution (CC BY 4.0) missing in-app; unused `VIBRATE` permission.

---

## 2. Permissions

Declared in `AndroidManifest.xml` (complete list — only two):

| Permission | Type | Used? | Verdict |
|---|---|---|---|
| `android.permission.INTERNET` | Normal (install-time, no prompt) | Yes — only `WeatherClient.fetchMetarLike()` | ✅ Keep **iff** live weather stays (see §3 decision) |
| `android.permission.VIBRATE` | Normal | **No.** `VibrationEffect`/`Vibrator` are imported (`MainActivity.kt:9-10`) but never called anywhere | ⚠️ Remove permission + both imports, **or** implement haptics (e.g. stall/touchdown buzz — genuinely useful for blind pilots) and keep it. Declaring an unused permission is a (minor) Play review smell. |

**Excellent news, verified by grep across all sources:** no runtime/dangerous permissions at all — no location, camera, microphone, contacts, storage, notifications, phone, SMS, calendar; no special-access (`SYSTEM_ALERT_WINDOW`, accessibility service, `QUERY_ALL_PACKAGES`, exact alarms, foreground service); no `WebView`, no deep links/app links, no content providers, no broadcast receivers, no clipboard access, no device IDs (`ANDROID_ID`, advertising ID), no `Settings.Secure` reads. The only exported component is the launcher `MainActivity` (`exported="true"` with MAIN/LAUNCHER — correct and required). No intent extras are read, so there is no intent-injection surface.

⚠️ **Caveat — merged manifest:** AndroidX dependencies (activity-compose, Compose, profileinstaller, startup) inject their own components/permissions into the final AAB (e.g. `ProfileInstallReceiver`, typically guarded by `android.permission.DUMP`). Before submitting, dump the merged manifest and confirm nothing unexpected ships:

```bash
# after building the release AAB/APK:
aapt2 dump permissions app-release.apk
# or inspect app/build/intermediates/merged_manifests/release/AndroidManifest.xml
```

Declare in Play Console exactly what the merged manifest contains, not just the two lines in source.

---

## 3. Network

**One endpoint, well-behaved:** `GET https://api.open-meteo.com/v1/forecast?latitude=…&longitude=…&current=…` (`Weather.kt:36-50`).

✅ What's right:
- HTTPS only, hardcoded host, no cleartext (and targetSdk ≥ 28 blocks cleartext by default; no `usesCleartextTraffic` override present). Default TLS certificate/hostname validation — no trust-all manager, no custom `HostnameVerifier`. **Do not add certificate pinning** — unnecessary here and it breaks when Open-Meteo rotates certs.
- No API key to leak (Open-Meteo free tier is keyless). No auth headers, no cookies, no request body.
- Only fired on explicit user tap ("Load real weather", `MainActivity.kt:219-227`), on `Dispatchers.IO`, with 8 s connect/read timeouts, graceful offline simulated fallback. This is exactly the pattern Play's User Data policy wants (user-initiated, expected).
- Coordinates sent are the **chosen destination airport's public coordinates** (`dest.lat/dest.lon` from the bundled airport list), **not** the user's GPS location. The app never accesses device location.

⚠️ Issues & exact fixes:

1. **What actually leaves the device:** destination-airport lat/lon (4 decimal places) **plus the device's IP address** (inherent to any HTTPS request; Open-Meteo sees it and may log it) plus the default `Dalvik/…` User-Agent (reveals Android version + device model). This must be disclosed in the privacy policy (§7) and reflected in Data safety (§6), even though no name/PIN/logbook ever leaves the phone.
2. **Unbounded response read** (`Weather.kt:57-58`, `readText()`): a compromised/MITM'd/huge response can OOM the app. Cap it:
   ```kotlin
   val body = connection.inputStream.use { input ->
       val buf = ByteArray(64 * 1024); var total = 0
       val out = java.io.ByteArrayOutputStream()
       while (true) { val n = input.read(buf); if (n == -1) break
           total += n; if (total > 512 * 1024) return null; out.write(buf, 0, n) }
       out.toString("UTF-8")
   }
   ```
   Also validate parsed ranges (temperature −90..60, humidity 0..100, pressure 870..1085) before speaking them — currently any number in the JSON is announced as fact.
3. **Missing Open-Meteo attribution (licence breach, low but real):** Open-Meteo data is CC BY 4.0 and its terms require credit next to displayed data ("Weather data by Open-Meteo.com" with link), and the free API is **non-commercial only** (<10,000 calls/day). Fixes: (a) append attribution to the weather sentence / show it on the Planning + Help screens, e.g. `Info("Weather data by Open-Meteo.com (CC BY 4.0)")` with a tappable link; (b) keep the app free with no ads/IAP, or buy an Open-Meteo commercial plan before monetising. Sources: https://open-meteo.com/en/licence · https://open-meteo.com/en/terms
4. **No in-app disclosure before first weather fetch.** Add one spoken/shown line on Planning: *"Load real weather sends the destination airport's coordinates to Open-Meteo over the internet. Your name and progress never leave this phone."* (Also satisfies Play's prominent-disclosure expectation.)
5. Minor: `ACCESS_NETWORK_STATE` is **not** needed — current try/catch + fallback is fine and keeps permissions minimal. Don't add it. Redirects: `HttpURLConnection` won't follow HTTPS→HTTP downgrades by default — good, leave as is.

**Owner decision (pick one):**
- **Option A — keep live weather** (recommended; it's a headline feature): keep `INTERNET`, do fixes 1–4, declare as in §6.
- **Option B — fully offline:** delete `WeatherClient.fetchMetarLike` call + `INTERNET` permission; simulated weather only. Then Data safety becomes a clean "No data collected/shared" and the privacy policy shrinks to a paragraph. Loses real weather.

---

## 4. Local data, account & PIN

**Everything stored** is in one `SharedPreferences` file `"awaz"`, `MODE_PRIVATE` (`MainActivity.kt:121`) — correct mode, app-sandboxed:

| Key | Content | Sensitivity |
|---|---|---|
| `pilotName` | Free-text name user typed | Personal data (on-device only) |
| `pinHash` | `pin.hashCode()` — 32-bit, unsalted, instant to brute-force | ⚠️ See below |
| `guest`, `setupDone`, `urdu` | Booleans | None |
| `coins`, `xp` | Virtual progress | None (tamperable via backup/root — harmless, no real money/leaderboard) |
| `logbook` | `"LYP-LHE score … income …"` lines, grows unbounded | Low; cap at e.g. last 200 flights to avoid slow prefs writes |

No database, no files written, no external storage, no logging of user data (`Log.*`/`println` absent — good; keep it that way, and never log PIN/name).

### 4.1 The PIN is cosmetic — three compounding problems

1. **Weak storage:** `pin.hashCode()` (`MainActivity.kt:160,163`) is a 32-bit non-cryptographic hash, unsalted. Anyone with the prefs file (backup extraction, rooted/shared phone) recovers a 4-digit PIN instantly — only 10,000 possibilities even before hash collisions (many PINs share a hashCode, so wrong PINs can also "match").
2. **Bypassable by design:** after setup, app restart goes straight to `HOME` (`MainActivity.kt:124`); the LOGIN screen's Back button goes Home (`:150`); "Continue as Guest" always works. Sign-in gates nothing — coins/XP/logbook are identical for guest and signed-in. So the PIN protects nothing while implying it does.
3. **Overwrite without verification:** "Sign up on this phone" silently replaces an existing pilot name + PIN with no old-PIN check (`:158-161`) — anyone holding the phone can hijack/reset the profile. No attempt limit/lockout on sign-in guesses; PIN field accepts any characters (label says digits; no `KeyboardOptions(keyboardType = KeyboardType.NumberPassword)`, no max length, no autofill hints); name comparison is case/whitespace-sensitive beyond `trim()`.

**Exact fix — choose one (A recommended):**

- **A. Drop the PIN, rename to a profile (simplest, honest, Play-safe):** replace "Account / Sign up / Sign in" with **"Pilot profile on this phone"** — name only, guest always available, text: *"No internet account, no email, no password. Your name and progress stay on this phone."* Delete `pinHash` entirely. This also removes the Play account-deletion web-link question (§5) because there is no "account" at all.
- **B. Keep a real local lock:** salted PBKDF2 (or Argon2 via a vetted lib), constant-time compare, 5-attempt/30 s lockout, require old PIN to change/overwrite, `KeyboardType.NumberPassword`, and actually gate HOME behind it when a PIN is set (with an accessible "forgot PIN → delete profile & progress" path). Sketch:
  ```kotlin
  fun hashPin(pin: String, salt: ByteArray): ByteArray =
      javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
          .generateSecret(javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)).encoded
  // store Base64(salt) + Base64(hash); verify with MessageDigest.isEqual(...)
  ```
  Even then, warn users not to reuse a banking PIN: a 4-digit PIN on a shared phone is a courtesy lock, not security.

Also: pilot name is **spoken aloud** by TTS on sign-in (`"Welcome pilot $name"`) and typed through the user's keyboard IME / read by TalkBack — normal for this app, but the privacy policy should note speech/keyboard are provided by the device's own services. Consider `FLAG_SECURE` on the LOGIN screen only (blocks screenshots/recents preview of the PIN field) — weigh against low-vision users who screenshot for support; if added, make it a Settings toggle, default off. `FLAG_KEEP_SCREEN_ON` (`:88`) needs no permission; it's a battery cost, acceptable for a flight sim — consider releasing it outside COCKPIT.

### 4.2 Backup leak

`android:allowBackup="true"` (`AndroidManifest.xml:5`) with **no** `dataExtractionRules`/`fullBackupContent`: `awaz.xml` (pilot name, PIN hash, logbook) is included in Google cloud backup and device-to-device transfer. Consequences: data leaves the device (contradicts "on this phone only" copy), and **"Delete my data" is undone by a restore**. Exact fix (simplest — progress loss on new phone is acceptable for v1 and matches the privacy story):

```xml
<application ... android:allowBackup="false">
```
Or keep backup for coins/XP only: add `res/xml/data_extraction_rules.xml` excluding `sharedpref/awaz.xml` from both `cloud-backup` and `device-transfer`, referenced via `android:dataExtractionRules` (+ legacy `fullBackupContent` for API < 31). If backup stays on in any form, the privacy policy and Data safety must say so.

---

## 5. Account deletion & "Delete my data"

Current: Help screen → **"Delete my data"** → `prefs.edit().clear().apply(); coins = 5000; xp = 0` (`MainActivity.kt:312-314`).

✅ Good: deletion exists in-app, is immediate, needs no email/support ticket, and since there is **no server account**, nothing server-side can linger. Play's account-deletion policy (in-app path **+** web link) applies to apps where users create an account; accounts "created and operated offline are not app accounts" — so a purely local profile is exempt from the web-link requirement. **But** the UI literally says "Sign up", which invites a reviewer to apply the rule anyway. Renaming per §4.1-A removes the ambiguity; if "sign up" wording stays, you must also publish a web deletion page and enter its URL in the Data safety form.

⚠️ Bugs to fix (exact):
1. **No confirmation** — one accidental TalkBack double-tap wipes everything. Add a confirm step: *"Delete pilot name, PIN, coins, XP and logbook from this phone? This cannot be undone."* [Delete everything] [Cancel].
2. **Incomplete reset:** in-memory `urdu`, `engine`, `report`, `weather`, origin/dest survive; screen stays on HELP showing stale state; the next `save()` re-writes coins/XP/urdu into the cleared prefs. Fix: reset all state vars and navigate to SETUP:
   ```kotlin
   prefs.edit().clear().commit()   // commit(), not apply(), so deletion is durable before you announce it
   coins = 5000; xp = 0; urdu = false; engine = null; report = ""; weather = "Weather not loaded yet"
   go(Screen.SETUP, "All data deleted from this phone. Setup.")
   ```
3. **Backup resurrection** — fixed by §4.2. Also state in the confirm dialog + privacy policy: deletion covers this phone; Open-Meteo may retain IP logs under its own policy (you cannot delete those — another reason the §6 declaration must be honest).
4. Rename button to **"Delete my profile and data"** and put the same action in Settings as well as Help (findability = Play's "intuitive and prominent" test).

---

## 6. Data safety form — exact recommended answers

(Assumes Option A: live weather kept, profile renamed per §4.1-A, backup off per §4.2. If Option B/offline: answer "No" to collection/sharing and skip the location row.)

| Play Console question | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** | Weather request transmits data off-device (Play: "collect = transmitting data off the device") |
| Data type: **Location → Approximate location** | Collected **and** shared; **optional** (only when user taps "Load real weather"); purpose: **App functionality**; not for ads/tracking/analytics | Airport coordinates + IP address go to Open-Meteo (a third party). The coordinates are the *airport's*, not the user's GPS — but the IP can approximate user location, so declaring is the conservative, rejection-proof answer. Do **not** declare "Precise location" (no GPS is accessed) |
| Personal info (name), financial, health, messages, photos, contacts, device IDs, app activity, crash logs, diagnostics | **Not collected / not shared** | Pilot name, PIN hash, coins, XP, logbook never leave the device (after §4.2 backup fix); no SDKs collect anything — only AndroidX Compose/activity libraries, no analytics/ads/crash SDKs |
| Is all user data encrypted in transit? | **Yes** | HTTPS/TLS to Open-Meteo; nothing else transmitted |
| Can users request that data be deleted? | **Yes** — in-app "Delete my profile and data" | §5. Note server-side IP logs are Open-Meteo's, per its policy |
| Account creation | **No account creation** (local profile only, guest available) | After §4.1-A rename. If sign-up wording stays: declare account creation + provide deletion web URL |
| Data collection required or optional? | Optional | App fully works offline/guest; weather is opt-in per tap |

Consistency rule: privacy policy (§7), Data safety answers, store listing, and actual behaviour must all tell the same story — mismatches are the top rejection cause in this area. Re-answer the form before adding **any** SDK (analytics, crash reporting, ads, Play Games, billing) — SDK collection counts as your collection.

---

## 7. Privacy policy — required, currently missing

Play requires a privacy policy for **every** app: public HTTPS URL (not a PDF, no login/geofence) entered in Play Console **and** linked/shown inside the app (add "Privacy policy" to Help/Settings — spoken text + link). No policy exists in the repo. Minimum content for this app (draft — owner/developer name + contact email must be filled in; not legal advice):

> **Awaz Parwaz Privacy Policy** (developer: [name], contact: [email], effective [date])
> Awaz Parwaz is an audio flight simulator. It has no internet accounts, no ads, no analytics and no tracking. Guest mode needs nothing from you.
> **On your phone only:** optional pilot name, language choice, virtual coins/XP and flight logbook are stored in the app's private storage on your device. They are never sent to us or anyone else, and are not backed up to the cloud by the app. Delete them any time in Help → "Delete my profile and data", or by uninstalling.
> **Weather (optional):** if you tap "Load real weather", the app sends the destination airport's coordinates to Open-Meteo (open-meteo.com) over an encrypted HTTPS connection to fetch current weather; Open-Meteo also receives your IP address as part of any internet request and handles it under its own privacy policy. We receive and store none of this. Weather data © Open-Meteo, CC BY 4.0. If you never tap that button, the app makes no network connections.
> **Device services:** speech uses your phone's text-to-speech engine and typing uses your keyboard; those are provided by your device and governed by their own policies.
> **Children:** the app is not directed at children under 13 and collects no data from anyone. **Changes:** updates will be posted at this URL. **Contact:** [email].

Host it anywhere stable and free (e.g. GitHub Pages) — but the URL must stay live for the life of the listing.

---

## 8. Target SDK & platform compliance (Blocker B1)

Current: `compileSdk = 34`, `targetSdk = 34`, `minSdk = 26`, AGP 8.5.2, Kotlin 2.0.20, Compose BOM 2024.09.00, activity-compose 1.9.2 (`app/build.gradle.kts`, root `build.gradle.kts`).

**Rule in force today (28 Dec 2026):** since 31 Aug 2026, new apps and updates for phones/tablets must target **Android 16 (API 36)** or higher (extension to 1 Nov 2026 has passed); existing apps need API 35+ to stay visible to new users on newer devices. API 34 cannot be submitted at all. Source: https://support.google.com/googleplay/android-developer/answer/11926878?hl=en-GB

**Exact migration:**
1. `compileSdk = 36`, `targetSdk = 36` (keep `minSdk = 26` — fine, good for older phones blind users may have).
2. Upgrade AGP to a version supporting compileSdk 36 (8.9+; use latest stable at build time), Kotlin + Compose BOM + activity-compose to current stable, and **commit the Gradle wrapper** (`gradlew`, `gradle/wrapper/*`) pinned to the matching Gradle — currently absent, so builds aren't reproducible and CI floats on `gradle-version: '8.7'`.
3. Behaviour changes to test when jumping 34 → 36: **edge-to-edge enforced** (target 35+: content draws behind status/nav bars — add `WindowInsets` padding / `enableEdgeToEdge()` handling, critical since buttons sit at screen bottom); predictive-back; 16 KB page-size support (Play blocks non-compliant updates from 1 Feb 2027 — pure Kotlin/Compose app with no native `.so` of its own should pass, but verify the AAB); photo-picker/notification rules don't affect this app. Re-test TalkBack flow + cockpit gestures on an API 35/36 device or emulator.
4. `versionCode = 1`, `versionName = "0.1.0"` — fine for first upload; bump `versionCode` every upload.

---

## 9. Release build, signing & supply chain (Blocker B3)

- Add release config; ship **AAB**, enrol in **Play App Signing**, keep the upload keystore out of git:
  ```kotlin
  buildTypes { release { isMinifyEnabled = true; isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }
  ```
  (Create `proguard-rules.pro`, even if near-empty; test the minified build — Compose is generally R8-safe.)
- CI (`.github/workflows/build.yml`) builds only `assembleDebug` and uploads a **debug APK** (debuggable, debug-signed — never distribute this to users/Play). Add a release job: `bundleRelease` with signing secrets from GitHub Secrets, `permissions: contents: read`, actions pinned by commit SHA (currently floating `@v4/@v3` tags), and Gradle wrapper validation. Debug artifacts from a public repo are downloadable by anyone — acceptable for testing, but say so in the README.
- Add `.gitignore` (`*.jks`, `*.keystore`, `local.properties`, `/build`, `.gradle/`) **before** any keystore exists near the repo. No secrets were found in the repo today — keep it that way; no `google-services.json`, no API keys to rotate.
- Dependencies are ~2 years old (BOM 2024.09). No known-critical issue for these specific libs, but update with the SDK bump (§8), enable Dependabot, and consider Gradle dependency-verification metadata. Only 4 direct deps, all Google AndroidX — minimal third-party risk, no SDK data collection to declare.
- No app icon (`android:icon` absent, no `res/mipmap*`) and hardcoded label/strings (no `strings.xml`): Play listing needs a 512×512 icon + feature graphic regardless; add adaptive icon + `android:roundIcon`. Urdu strings are inline — fine functionally, but `values-ur/strings.xml` is the maintainable path.

---

## 10. Other Play policy checks

- **Ads / IAP / monetisation:** none. Coins/tickets/aircraft are virtual-only and labelled as such in-app ("Virtual money only. No real payment." — keep this wording; also state it in the store listing). No Play Billing needed unless real-money sales are added — at which point Open-Meteo commercial licence (§3.3) and Data safety must be revisited. No gambling mechanics (no randomised paid rewards); declare accordingly in the content-rating (IARC) questionnaire: simulated flight/crash content, virtual currency, no user-generated content, no chat, no location sharing, no purchases.
- **Target audience / Families:** declare target age **13+** (or 18+ if preferred) and "not designed for children" unless you intend full Families-policy compliance. Nothing in the app targets children; no child data issue.
- **Accessibility claims:** listing may truthfully say TalkBack-friendly menus + gesture cockpit; don't claim "fully accessible" absolutes. The "suspend TalkBack" instruction is a UX pattern, not a policy violation (the app does not use an AccessibilityService — good; that API is heavily restricted).
- **Permissions declaration form:** no sensitive permissions → no declaration video/forms needed. `INTERNET`/`VIBRATE` need no justification.
- **Impersonation/IP:** original name/content; README states no Eurofly assets — keep sound credits (`assets/sounds/CREDITS*`, `AUDIT_AND_CREDITS.md`) accurate and ship attribution in-app (Sound Library / About) for any CC BY sounds, same as Open-Meteo.
- **Data deletion / account forms in Console:** answer per §6; internal-testing track is exempt from Data safety, but closed/open/production are not — prepare before closed testing (also note new personal developer accounts may face closed-testing requirements before production — check Console at signup).

---

## 11. Fix checklist (in order)

**P0 — cannot submit without:**
- [ ] `compileSdk/targetSdk = 36`; upgrade AGP/Kotlin/Compose; commit Gradle wrapper; fix edge-to-edge insets; test on API 36 (§8)
- [ ] Release buildType + R8 + signing + Play App Signing; CI `bundleRelease`; `.gitignore` (§9)
- [ ] Privacy policy published at stable HTTPS URL + linked in-app + in Console (§7)
- [ ] Data safety form answered per §6; merged-manifest permission dump verified (§2)

**P1 — fix before release:**
- [ ] Rename account → local pilot profile, remove PIN (or implement §4.1-B properly)
- [ ] `allowBackup="false"` (or data-extraction rules excluding `awaz.xml`)
- [ ] Delete flow: confirmation, full state reset, `commit()`, navigate to Setup (§5)
- [ ] Remove unused `VIBRATE` + imports, or implement haptics
- [ ] Open-Meteo attribution in-app + pre-fetch disclosure line; cap weather response size; range-validate values (§3)

**P2 — polish:**
- [ ] Adaptive icon, `strings.xml` (+ `values-ur`), cap logbook size, Dependabot, CI action SHA-pinning + least-privilege permissions, `FLAG_KEEP_SCREEN_ON` only in cockpit

**What is already right (don't regress):** guest-first, no trackers/ads/SDKs, no dangerous permissions, HTTPS-only single user-initiated network call, no secrets in repo, `MODE_PRIVATE` storage, virtual-money labelling, offline fallback, honest "on this phone only" copy (make backup match it).
