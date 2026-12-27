# Awaz Parwaz — Auth Audit 3/16 (guest + signup/signin, local only)

Date: 2026-12-28 · Scope: `~/workspace/awaz-parwaz/app-project` · Read-only audit; this report is the only file written.
All auth code lives in one file: `app/src/main/java/com/awazparwaz/app/MainActivity.kt` (471 lines). No auth code in `content/`, `data/`, `sim/`. No tests exist anywhere in the project (`app/src/` contains only `main/`).

## Verdict

Guest + local signup/signin **exist and work as a UI flow**, and the PIN is **not stored in plain text**. But this is currently a *pilot-name label*, not an account lock:

- PIN is stored as unsalted `String.hashCode()` — effectively reversible for a 4-digit PIN.
- There is **no session and no gate**: after first setup the app always opens on HOME; signin is never required and sets no state.
- Signup **silently overwrites** any existing account. No sign-out, no PIN change/reset, no attempt limit.
- "Delete my data" wipes everything instantly with **no confirmation**.

Fix is small and dependency-free: salted PBKDF2 (built into Android API 26+, minSdk is 26), a session flag, overwrite/delete confirmation, and backup exclusion. Exact code in §5.

## 1. What exists today (verified in code)

| Feature | Exists? | Where |
|---|---|---|
| Guest mode | Yes — "Continue as Guest" sets `guest=true`, goes HOME | MainActivity.kt:166 |
| Local signup | Yes — pilot name + PIN ≥4 chars → `pilotName`, `pinHash`, `guest=false` | :158–161 |
| Local signin | Yes — name + PIN compared against stored values | :162–165 |
| PIN masked on screen | Yes — `PasswordVisualTransformation` | :24, :156 |
| Plain-text PIN stored | **No** — only `pin.hashCode()` Int is stored | :160 |
| Storage | `getSharedPreferences("awaz", MODE_PRIVATE)` — app-private, single prefs file for everything (coins, xp, logbook, language, auth) | :121 |
| Account status shown | Yes — Help screen: "Guest pilot…" or "Pilot: \<name\>" | :307 |
| Delete account/data | Partial — "Delete my data" = `prefs.edit().clear()` (everything) | :312–314 |
| Honest copy | Yes — "Optional local sign up saves your pilot name on this phone only. No internet account, no email." | :153 |
| Cloud/Firebase auth | No — no deps in `app/build.gradle.kts` (Compose only); README correctly says "guest/local signup-signin" | build.gradle.kts, README.md:7 |

Flow: first run SETUP → LOGIN (:147) → HOME. Help → "Account, sign up or sign in" → LOGIN (:308).

## 2. Findings (severity order)

### P0 — PIN hash is not a password hash (:160, :163)
`pin.hashCode()` is Java's fast, unsalted, 32-bit string hash. A 4-digit PIN has only 10,000 possibilities; anyone who extracts `shared_prefs/awaz.xml` (rooted phone, backup — see P1 backup) recovers the PIN instantly by hashing 0000–9999, and collisions mean wrong PINs can also match. "Not plain text" is true but gives almost no protection. Also: "at least 4 digits" is not enforced — any 4 characters pass (:159 checks only `pin.length < 4`), no confirm-PIN field, no maximum length.

### P0 — No session, no gate; signin is decorative
- Launch routing ignores auth entirely: `if (setupDone) HOME else SETUP` (:124). LOGIN is only seen once, right after setup, or via Help.
- Signin success writes **nothing** — no `signedIn` flag, no timestamp (:163). Signup only flips `guest=false` (:160), which nothing enforces.
- LOGIN's Back button goes straight to HOME (:150) — the screen can always be bypassed.
- Signin does not set `guest=false`: a user who tapped Guest, then signs in, still sees "Guest pilot" in Help (:307 reads stale `guest=true`).
- Guest after signup flips `guest=true` but leaves `pilotName`/`pinHash` in place (:166) — account still exists, status text lies.
- No sign-out anywhere.

Decision needed (product, not code): is this (a) an optional pilot profile with a PIN lock, or (b) just a name label? If (b), rename UI to "Pilot profile" and drop PIN claims. The patch in §5 implements (a) with a persistent session (sign in once, stay signed in until sign-out/delete) — right friction level for a blind-first game; do **not** force PIN entry on every launch.

### P0 — Signup silently overwrites the existing account (:158–161)
Anyone holding the phone can open Help → Account, type a new name/PIN, tap "Sign up", and the old account is gone — no current-PIN check, no "account exists" warning. The name field is even pre-filled with the current pilot name (:151).

### P1 — Delete is instant, total, and incomplete (:312–314)
- One tap, no confirmation, no PIN re-entry — an accidental TalkBack double-tap irreversibly wipes account + coins + xp + logbook + language + setup flag.
- It is "delete everything", not "delete account": no option to remove only the account and keep progress as guest.
- In-memory state is not reset: `urdu`, `engine`, `report`, origin/dest survive; screen stays on HELP; the next `save()` re-persists `urdu` (and coins/xp were reset to 5000/0, but language comes back from memory). Next cold launch goes to SETUP because `setupDone` was cleared — inconsistent with the still-running session.

### P1 — Backup leaks the PIN hash
`AndroidManifest.xml`: `android:allowBackup="true"` with no `fullBackupContent` / `dataExtractionRules`. The whole `awaz.xml` (pilotName, pinHash, logbook) is eligible for cloud backup and device-to-device transfer. Combined with P0 hash weakness, the PIN is recoverable from a backup. Fix: exclude the prefs file from backup/transfer (§5.4) — progress loss on new phone is acceptable for a local-only account, and the UI already promises "on this phone only".

### P1 — No attempt limiting (:162–165)
Unlimited signin guesses at full speed. With a 4-digit PIN and the app in hand, 10,000 taps is the only barrier. (Error message itself is good: generic "Name or PIN does not match", no user-enumeration leak. Keep it.)

### P2 — One shared progress pool; "account" separates nothing
`coins`, `xp`, `logbook` are global keys (:136, :268). Guest progress carries into a new account; a second pilot inherits the first pilot's coins/logbook. Acceptable if documented as single-pilot-per-phone; misleading if multiple pilots are ever promised. Patch keeps single-profile and says so in copy; per-account keys are out of scope unless product asks.

### P2 — Edge cases in signin compare (:163)
- Name compare is case-sensitive (signup stores `name.trim()`, signin compares `name.trim()` — whitespace OK, case not). "Ali" ≠ "ali" with no hint.
- No-account state: `pilotName` defaults `""`, `pinHash` defaults `0`. Empty name + any PIN string whose `hashCode()` is 0 would "sign in" to a non-existent account. Rare, but an explicit `hasAccount` check removes the class.
- Welcome speech uses untrimmed `$name` (:160, :163). PIN itself is never spoken — good, keep that.

### P2 — Accessibility of the auth form (:154–156)
- No `keyboardOptions`: PIN field opens a full text keyboard; should be `KeyboardType.NumberPassword`. No autofill hints (fine — local PIN should not autofill; but set `autofillHints` empty deliberately is unnecessary).
- Errors are spoken only via game TTS (`speaker.say`, :159/:164) — nothing visible, no live region. If TTS is off/not ready (`Speaker.ready` never checked), a TalkBack user gets silence. Mirror every auth message into visible text with `liveRegion = Polite`.
- Big 56dp buttons and masked PIN are good. Name pre-fill (:151) exposes pilot name to anyone opening the screen — minor; keep for convenience only if account lock is not a goal, else pre-fill only in guest mode.

### P2 — Design docs promise what code doesn't have
`docs/stitch-screens/15._help_account/code.html` promises "Optional Sign-In (Cloud Sync)", "Firebase Spark sync", "Delete Account & Data … via our web deletion page". None exists. Do not ship that copy; current in-app copy (:153) is honest. If cloud sync is ever added, Play policy then requires in-app + web account deletion — not required for this local-only account.

## 3. What is already right (don't regress)

- PIN never stored plain, never spoken, masked while typing.
- `MODE_PRIVATE` storage; no network auth, no email, no third-party SDK.
- Honest local-only copy; guest needs no account and is a first-class path.
- Generic signin error.

## 4. Patch plan (coordinator-applicable, in order)

1. Add `auth/AuthStore.kt` (§5.1) — salted PBKDF2-HMAC-SHA256, constant-time compare, legacy migration, lockout, session flag. No new dependencies.
2. Rewire LOGIN screen (§5.2): confirm-PIN on signup, digit-only 6–12 PIN, numeric password keyboard, visible+spoken messages, overwrite guard (require current PIN to replace account), signin sets session, guest keeps account intact but marks session guest.
3. Launch routing + Help (§5.3): route to LOGIN only when an account exists and no session; add Sign out; split "Delete account (keep progress as guest)" from "Delete all data", both two-step confirm, full state reset → SETUP.
4. Backup exclusion XML + manifest attrs (§5.4).
5. Manual test checklist (§6). No unit-test infra exists; adding `app/src/test` + junit dep is optional follow-up, not blocking.

PIN policy change: minimum 6 digits (was 4). Existing 4-digit PINs keep working via legacy migration on next successful signin, then are rehashed; prompt to lengthen is optional — do not lock existing users out.

## 5. Code

### 5.1 New file `app/src/main/java/com/awazparwaz/app/auth/AuthStore.kt`

```kotlin
package com.awazparwaz.app.auth

import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Local-only pilot account. PIN is never stored plain: salted PBKDF2-HMAC-SHA256.
 * Stored format in prefs key "pinV2": "pbkdf2-sha256$<iterations>$<saltB64>$<hashB64>"
 */
class AuthStore(private val prefs: SharedPreferences) {

    val hasAccount: Boolean get() = prefs.contains(KEY_PIN_V2) || prefs.contains(KEY_PIN_LEGACY)
    val pilotName: String get() = prefs.getString(KEY_NAME, "") ?: ""
    val isGuest: Boolean get() = prefs.getBoolean(KEY_GUEST, true)
    val hasSession: Boolean get() = prefs.getBoolean(KEY_SESSION, false)

    /** True if app may go straight HOME: guest, or signed-in account. */
    val canEnterHome: Boolean get() = !hasAccount || isGuest || hasSession

    fun signUp(name: String, pin: CharArray) {
        prefs.edit()
            .putString(KEY_NAME, name.trim())
            .putString(KEY_PIN_V2, hashPin(pin))
            .remove(KEY_PIN_LEGACY)
            .putBoolean(KEY_GUEST, false)
            .putBoolean(KEY_SESSION, true)
            .putLong(KEY_SIGNED_IN_AT, System.currentTimeMillis())
            .remove(KEY_FAILS).remove(KEY_LOCK_UNTIL)
            .apply()
    }

    sealed interface SignInResult {
        data object Ok : SignInResult
        data object BadCredentials : SignInResult
        data class Locked(val secondsLeft: Long) : SignInResult
    }

    fun signIn(name: String, pin: CharArray): SignInResult {
        val lockUntil = prefs.getLong(KEY_LOCK_UNTIL, 0L)
        val now = System.currentTimeMillis()
        if (now < lockUntil) return SignInResult.Locked((lockUntil - now + 999) / 1000)

        val nameOk = hasAccount && name.trim().equals(pilotName, ignoreCase = true)
        val pinOk = when {
            prefs.contains(KEY_PIN_V2) -> verifyPin(pin, prefs.getString(KEY_PIN_V2, "") ?: "")
            prefs.contains(KEY_PIN_LEGACY) ->
                String(pin).hashCode() == prefs.getInt(KEY_PIN_LEGACY, 0) // legacy, migrated below
            else -> false
        }
        if (!nameOk || !pinOk) {
            val fails = prefs.getInt(KEY_FAILS, 0) + 1
            val edit = prefs.edit().putInt(KEY_FAILS, fails)
            if (fails >= MAX_FAILS) edit.putLong(KEY_LOCK_UNTIL, now + LOCK_MS).putInt(KEY_FAILS, 0)
            edit.apply()
            return SignInResult.BadCredentials
        }
        // Success: migrate legacy hashCode PIN to PBKDF2, start session.
        val edit = prefs.edit()
            .putBoolean(KEY_GUEST, false)
            .putBoolean(KEY_SESSION, true)
            .putLong(KEY_SIGNED_IN_AT, now)
            .remove(KEY_FAILS).remove(KEY_LOCK_UNTIL)
        if (prefs.contains(KEY_PIN_LEGACY)) {
            edit.putString(KEY_PIN_V2, hashPin(pin)).remove(KEY_PIN_LEGACY)
        }
        edit.apply()
        return SignInResult.Ok
    }

    fun continueAsGuest() {
        // Keep any existing account; guest is a session choice, not a deletion.
        prefs.edit().putBoolean(KEY_GUEST, true).putBoolean(KEY_SESSION, false).apply()
    }

    fun signOut() {
        prefs.edit().putBoolean(KEY_SESSION, false).putBoolean(KEY_GUEST, false).apply()
    }

    /** Removes account only; progress (coins/xp/logbook) stays, becomes guest progress. */
    fun deleteAccountKeepProgress() {
        prefs.edit()
            .remove(KEY_NAME).remove(KEY_PIN_V2).remove(KEY_PIN_LEGACY)
            .remove(KEY_FAILS).remove(KEY_LOCK_UNTIL).remove(KEY_SIGNED_IN_AT)
            .putBoolean(KEY_GUEST, true).putBoolean(KEY_SESSION, false)
            .apply()
    }

    private fun hashPin(pin: CharArray): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt, ITERATIONS)
        return "pbkdf2-sha256\$$ITERATIONS\$${b64(salt)}\$${b64(hash)}"
    }

    private fun verifyPin(pin: CharArray, stored: String): Boolean {
        val parts = stored.split("$")
        if (parts.size != 4 || parts[0] != "pbkdf2-sha256") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = try { Base64.decode(parts[2], Base64.NO_WRAP) } catch (_: Exception) { return false }
        val expected = try { Base64.decode(parts[3], Base64.NO_WRAP) } catch (_: Exception) { return false }
        return MessageDigest.isEqual(expected, pbkdf2(pin, salt, iterations)) // constant-time
    }

    private fun pbkdf2(pin: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin, salt, iterations, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    companion object {
        // OWASP suggests 600k for PBKDF2-HMAC-SHA256 on servers; 210k keeps unlock
        // snappy on low-end phones while making a 6-digit PIN expensive to brute-force
        // offline. Benchmark on a low-end device; raise if unlock stays under ~0.5s.
        private const val ITERATIONS = 210_000
        private const val MAX_FAILS = 5
        private const val LOCK_MS = 30_000L
        private const val KEY_NAME = "pilotName"
        private const val KEY_PIN_V2 = "pinV2"
        private const val KEY_PIN_LEGACY = "pinHash" // old hashCode Int; migrated on signin
        private const val KEY_GUEST = "guest"
        private const val KEY_SESSION = "sessionActive"
        private const val KEY_SIGNED_IN_AT = "signedInAt"
        private const val KEY_FAILS = "pinFails"
        private const val KEY_LOCK_UNTIL = "pinLockUntil"
    }
}
```

Notes: `PBKDF2WithHmacSHA256` is available from API 26 = minSdk, no dependency needed. Do **not** add `androidx.security:security-crypto` (EncryptedSharedPreferences) — deprecated upstream and unnecessary once the PIN is a salted slow hash; `MODE_PRIVATE` + backup exclusion is the right level. Callers must wipe PIN arrays: `val pinChars = pin.toCharArray(); try { ... } finally { pinChars.fill(' ') }` and clear the Compose `pin` state after use. Hashing at 210k iterations takes ~0.1–0.5s — run signup/signin on `Dispatchers.Default` (coroutines already imported in MainActivity) or accept a brief pause with a spoken "Checking PIN…".

### 5.2 LOGIN screen replacement (MainActivity.kt:150–167)

Add imports: `androidx.compose.foundation.text.KeyboardOptions`, `androidx.compose.ui.text.input.KeyboardType`, `androidx.compose.ui.semantics.liveRegion`, `androidx.compose.ui.semantics.LiveRegionMode`, `com.awazparwaz.app.auth.AuthStore`.
In `AwazApp()` after `prefs` (:121): `val auth = remember { AuthStore(prefs) }`

```kotlin
Screen.LOGIN -> ScreenScaffold("Account", if (auth.canEnterHome) ({ go(Screen.HOME, "Home") }) else null) {
    var name by remember { mutableStateOf(if (auth.hasAccount) auth.pilotName else "") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    fun announce(text: String) { message = text; speaker.say(text, urdu) }

    Info("Guest mode needs no account. Optional local sign up saves your pilot name and PIN on this phone only. No internet account, no email. One pilot profile per phone; progress is shared between guest and account.")
    if (message.isNotEmpty()) {
        Text(message, color = Primary, fontSize = 19.sp,
            modifier = Modifier.padding(vertical = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite })
    }
    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Pilot name") },
        singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(value = pin, onValueChange = { v -> pin = v.filter { it.isDigit() }.take(12) },
        label = { Text("PIN, 6 to 12 digits") },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(value = pin2, onValueChange = { v -> pin2 = v.filter { it.isDigit() }.take(12) },
        label = { Text("Repeat PIN, only for sign up") },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    BigButton("Sign up on this phone", color = Primary) {
        when {
            auth.hasAccount && !auth.hasSession ->
                announce("An account already exists on this phone. Sign in first, then you can replace it from Help and Account.")
            name.trim().length < 2 -> announce("Enter a pilot name of at least 2 characters")
            pin.length < 6 -> announce("PIN must be 6 to 12 digits")
            pin != pin2 -> announce("PINs do not match. Type the same PIN twice.")
            else -> {
                val chars = pin.toCharArray()
                try { auth.signUp(name, chars) } finally { chars.fill(' ') }
                pin = ""; pin2 = ""
                announce("Welcome pilot ${name.trim()}")
                go(Screen.HOME, "Home")
            }
        }
    }
    BigButton("Sign in on this phone") {
        if (!auth.hasAccount) announce("No account on this phone yet. Sign up first, or continue as guest.")
        else {
            val chars = pin.toCharArray()
            val result = try { auth.signIn(name, chars) } finally { chars.fill(' ') }
            pin = ""; pin2 = ""
            when (result) {
                is AuthStore.SignInResult.Ok -> { announce("Signed in. Welcome ${auth.pilotName}"); go(Screen.HOME, "Home") }
                is AuthStore.SignInResult.BadCredentials -> announce("Name or PIN does not match this phone account")
                is AuthStore.SignInResult.Locked -> announce("Too many wrong PINs. Wait ${result.secondsLeft} seconds and try again.")
            }
        }
    }
    BigButton("Continue as Guest") { auth.continueAsGuest(); go(Screen.HOME, "Home. Guest pilot.") }
}
```

(If replacing an account while signed in is unwanted, drop the `!auth.hasSession` condition and always block signup when `hasAccount` — simpler and safer; account replacement then = delete account in Help, then sign up.)

### 5.3 Launch routing + Help screen

Routing — replace :124:
```kotlin
var screen by remember { mutableStateOf(when {
    !prefs.getBoolean("setupDone", false) -> Screen.SETUP
    auth.canEnterHome -> Screen.HOME
    else -> Screen.LOGIN   // account exists, signed out
}) }
```
(`auth` must be created before `screen`; move its `remember` above :124.)

Help screen — replace :306–315 body buttons:
```kotlin
Screen.HELP -> ScreenScaffold("Help and Account", { go(Screen.HOME, "Home") }) {
    var confirmDeleteAccount by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    Info(when {
        auth.hasAccount && auth.hasSession -> "Pilot: ${auth.pilotName}. Signed in on this phone."
        auth.hasAccount -> "Pilot: ${auth.pilotName}. Signed out."
        else -> "Guest pilot. Progress is saved on this phone only."
    })
    BigButton("Account, sign up or sign in") { go(Screen.LOGIN, "Account") }
    if (auth.hasAccount && auth.hasSession) {
        BigButton("Sign out") { auth.signOut(); speaker.say("Signed out", urdu); go(Screen.LOGIN, "Account. Sign in, or continue as guest.") }
    }
    BigButton("Gesture Guide") { go(Screen.GESTURES, "Gesture guide") }
    BigButton("Flying School help") { go(Screen.SCHOOL, "Flying school") }
    BigButton("About Awaz Parwaz") { speaker.say("Awaz Parwaz is an original audio flight simulator for blind and low vision pilots.") }
    if (auth.hasAccount) {
        if (!confirmDeleteAccount) {
            BigButton("Delete account, keep my progress") {
                confirmDeleteAccount = true
                speaker.say("Delete account? Your coins, XP and logbook stay as guest progress. Tap Confirm delete account, or Cancel.", urdu)
            }
        } else {
            BigButton("Confirm delete account", color = Danger) {
                auth.deleteAccountKeepProgress(); confirmDeleteAccount = false
                speaker.say("Account deleted. You are now a guest pilot. Progress kept.", urdu)
            }
            BigButton("Cancel") { confirmDeleteAccount = false; speaker.say("Cancelled", urdu) }
        }
    }
    if (!confirmDeleteAll) {
        BigButton("Delete all my data") {
            confirmDeleteAll = true
            speaker.say("Delete all data? Account, coins, XP, logbook and settings will be erased from this phone. This cannot be undone. Tap Confirm delete all data, or Cancel.", urdu)
        }
    } else {
        BigButton("Confirm delete all data", color = Danger) {
            prefs.edit().clear().apply()
            coins = 5000; xp = 0; urdu = false; engine = null; report = ""
            confirmDeleteAll = false
            speaker.say("All data deleted", urdu)
            go(Screen.SETUP, "Awaz Parwaz Setup")
        }
        BigButton("Cancel") { confirmDeleteAll = false; speaker.say("Cancelled", urdu) }
    }
}
```
Two-step confirm is deliberate for blind-first use: a native AlertDialog is also acceptable, but in-list confirm buttons keep TalkBack focus order predictable and reuse `BigButton`. Note `Danger` as button container with white text — check contrast; if poor, keep `Surface` and rely on label text.

Forgot-PIN: there is no recovery by design (no email). State it in signup copy or Help: "If you forget your PIN, delete the account from Help and Account and sign up again; progress is kept." Deleting without PIN is intentional for a local game profile — the PIN is a casual lock, not device security; Android lock screen is the real boundary. Say so honestly rather than implying strong security.

### 5.4 Backup exclusion

`app/src/main/res/xml/backup_rules.xml` (API ≤30, `fullBackupContent`):
```xml
<?xml version="1.0" encoding="utf-8"?>
<full-backup-content>
    <exclude domain="sharedpref" path="awaz.xml"/>
</full-backup-content>
```
`app/src/main/res/xml/data_extraction_rules.xml` (API 31+):
```xml
<?xml version="1.0" encoding="utf-8"?>
<data-extraction-rules>
    <cloud-backup>
        <exclude domain="sharedpref" path="awaz.xml"/>
    </cloud-backup>
    <device-transfer>
        <exclude domain="sharedpref" path="awaz.xml"/>
    </device-transfer>
</data-extraction-rules>
```
Manifest `<application>` add: `android:fullBackupContent="@xml/backup_rules" android:dataExtractionRules="@xml/data_extraction_rules"` (keep `allowBackup="true"`; with the only prefs file excluded, effectively nothing sensitive backs up. Simpler alternative: `allowBackup="false"` and skip both files — acceptable since there is no other user data worth backing up; choose one, not both half-done.)

## 6. Test checklist (manual, TalkBack on)

1. Fresh install → SETUP → LOGIN → Guest → HOME; kill/relaunch → HOME (guest persists).
2. Sign up (name + 6-digit PIN ×2) → HOME; Help shows "Pilot: name. Signed in"; relaunch → HOME (session persists).
3. Sign out → LOGIN with **no Back button**; wrong PIN ×5 → locked message with seconds; correct PIN after wait → HOME.
4. Name case: sign in with different name capitalization → succeeds.
5. Signup while account exists and signed out → blocked message, old PIN still works.
6. Guest after account exists → Help/guest flow works, account not deleted; sign in again with old PIN → works, Help no longer says guest.
7. Legacy migration: install old build, sign up with 4-digit PIN, install new build over it, sign in → succeeds; inspect prefs (debug build / run-as) → `pinHash` gone, `pinV2` present, no plain PIN anywhere.
8. Delete account (confirm flow) → guest, coins/xp/logbook unchanged; Cancel path leaves account intact.
9. Delete all data (confirm) → SETUP screen, language English, relaunch → SETUP; Cancel leaves everything.
10. PIN field: numeric keyboard, digits only, masked, max 12; errors both spoken and visible; PIN never spoken.
11. Backup: `adb shell bmgr backupnow com.awazparwaz.app` / check `dumpsys backup` — `awaz.xml` excluded (or `allowBackup=false` route verified in manifest).

## 7. Out of scope / explicitly not recommended now

- Firebase/cloud accounts, email, OTP, web deletion page — contradicts local-only promise; only with a product decision + Play account-deletion compliance.
- Biometric unlock — nice later (`androidx.biometric`), not needed to fix the above.
- Per-account progress separation — only if multi-pilot-per-phone becomes a requirement; then prefix progress keys with pilot name and migrate.
