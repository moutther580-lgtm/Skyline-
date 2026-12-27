# Awaz Parwaz — Expert Audit 11/16: Logbook / Persistence

Date: 2026-12-28 · Scope: flights, certificates, badges, pilot diary, black box,
settings save, data-loss risks · Method: read-only code audit of
`app-project/` (5 Kotlin files, 1,779 lines; no tests exist). Only this report was written.

## Verdict

Persistence is one `SharedPreferences` file named `"awaz"` with 8 keys and no
schema, version, migration, backup rules, export, or structured records
(`MainActivity.kt:121`, all reads/writes `:124-314`; no Room/DataStore dependency
in `app/build.gradle.kts`). Of the five promised logbook sections
(`docs/stitch-screens/12._logbook/code.html`: "Completed flights, certificates,
badges, pilot diary, and black box telemetry"), **only flights exist, as one
unstructured appended string. Certificates, badges, diary and black box have
zero implementation** — no data class, screen, key, or file anywhere in Kotlin.
Three defects can actively corrupt progress today (duplicate flight credit,
one-tap irreversible reset/delete, mid-flight total loss). Fix P0 before any
new feature; the logbook string must be replaced before users accumulate
history that then needs migrating.

## What is actually persisted (complete inventory)

| Key | Type | Written | Read |
|---|---|---|---|
| `setupDone` | Boolean | `:147` | `:124` (initial screen) |
| `urdu` | Boolean | `save()` `:136` | `:125` |
| `coins` (default 5000) | Int | `save()` `:136` | `:126` |
| `xp` (default 0) | Int | `save()` `:136` | `:127` |
| `pilotName`, `pinHash`, `guest` | String/Int/Boolean | `:160,166` | `:151,163,307` |
| `logbook` | String, append-only | `:268-269` | `:292-293` |

Everything else is `remember` (process-lifetime only): screen, origin (LYP),
dest (LHE), `aircraftIdx`, `engine`, `report`, `weather` (`:124-133`), gate
checklist (`:247`), cockpit `paused`/`buttonsMode` (`:333-334`), login
name/PIN fields (`:151-152`). There is no `rememberSaveable`,
`onSaveInstanceState`, or SavedState anywhere.

---

## P0 — Data loss / corruption now

### P0-1. Finished flight can be credited repeatedly (duplicate coins/XP/logbook)
`onFinish` (`:266-270`) never clears `engine` and there is no finished-guard.
Path: finish → REPORT → Back/Home → "Continue Flight" sees `engine != null`
(`:172`) → COCKPIT → `LaunchedEffect` ticks a PARKED/CRASHED engine and calls
`finish()` again (`:350-360`). Each loop adds income, XP and another logbook
line. Same via Pause → "Finish flight now" (`:450`) mid-air, then Continue and
finish again. **Fix (exact):** add `var recordedFlightId` guard in Cockpit
(`if (finished) return; finished = true` before `onFinish`), set
`engine = null` inside `onFinish`, and make "Continue Flight" check a persisted
in-progress flight (P0-3), not a stale object. Add a stable `flightId = UUID`
created at GATE (`:257`) and refuse to record the same id twice in the store.

### P0-2. Non-atomic, asynchronous flight recording
Recording is two separate `apply()` edits: `save()` for coins/XP, then a
read-modify-write of `logbook` (`:267-269`). `apply()` is in-memory-immediate
but disk-async; a crash, battery pull, or force-stop in that window can keep
the coins and lose the flight (or lose both after the user heard the report).
Every write in the app is `apply()`; none checks a result. **Fix:** one editor,
all fields, `commit()` with the Boolean checked and spoken on failure for
flight finish, sign-up, ticket, repair, reset/delete:
```kotlin
val ok = prefs.edit().putInt("coins", coins).putInt("xp", xp)
    .putBoolean("urdu", urdu).putString("logbook", newLog).commit()
if (!ok) speaker.say("Warning: flight could not be saved on this phone.")
```
(Long-term this whole transaction belongs in the structured store below.)

### P0-3. In-progress flight is never saved — process death = flight gone
`SimEngine` + `FlightState` + `mistakes` (`SimCore.kt:95-151`) live only in
memory. Android killing the process in background (common on low-RAM phones,
exactly this audience), "Don't keep activities", a locale/font-scale/dark-mode
recreation, or an app crash loses the flight, route, aircraft, checklist,
report and screen; relaunch goes HOME (`setupDone`) with default LYP→LHE and
Trainer. `configChanges="orientation|screenSize|keyboardHidden"`
(`AndroidManifest.xml:7`) masks rotation only. "Exit flight" (`:455`) likewise
records nothing — no partial/abandoned entry. **Fix:** checkpoint the flight:
add `snapshot()/restore()` to `SimEngine` (must include the private flags
`hasBeenAirborne, landed, touchdownVerticalSpeedFpm/SpeedKt`, warning-episode
flags and `mistakes`, `SimCore.kt:141-151` — currently inaccessible, so a
naive state-only save restores wrong landing score/mistakes), plus
origin/dest/aircraft/mission/checklist/buttonsMode; write throttled (every
5 s of ticks and on pause/`onStop`), clear on finish. On launch, if a
checkpoint exists, offer "Resume flight LYP to LHE, cruise, 40 km to go" —
spoken, one button. Use `rememberSaveable` for screen/route/aircraft/checks
as the cheap first layer.

### P0-4. One-tap irreversible Reset and Delete, with inconsistent scope
- "Reset progress" (`:304`): single tap, no confirmation/undo. Resets
  coins/XP only — logbook, pilot, language, setup remain, so Logbook shows
  scored flights under a Student rank with 0 XP. History and totals now
  contradict each other permanently.
- "Delete my data" (`:312-314`): single tap, no confirmation.
  `clear().apply()` wipes prefs but in-memory `urdu/origin/dest/aircraftIdx/
  engine/report/screen` survive; the next `save()` (any language tap, ticket,
  flight) resurrects coins/XP/urdu into the "deleted" store, and the user is
  left on HELP although `setupDone` is gone (next launch: SETUP).
**Fix:** both need a spoken two-step confirm ("Tap again to confirm… this
cannot be undone"), `commit()`, and a defined scope: Reset = coins/XP **and**
logbook/awards/diary/black-box **or** rename to "Reset coins and XP only";
Delete = clear store + reset every in-memory state + go to SETUP. Prefer a
pre-delete export (P2) so it is recoverable.

### P0-5. "Finish now" fabricates a completed, paid flight
Pause → Finish at the gate (never airborne) gives `score = 0` but
`income = 300 + 0` because only CRASHED pays 0 (`:344-345`), and writes a
normal logbook line indistinguishable from a real flight. Repeatable income
with zero flying (compounds P0-1). **Fix:** income/XP only if `landed` or
phase PARKED after airborne; otherwise record outcome `ABANDONED` with
income 0 (still log it — diary/black-box value), and store the outcome.

---

## P1 — Logbook record quality

### P1-1. Unstructured, unbounded, unparseable string
Each flight appends `"\nLYP-LHE score 85 income 725"` (`:269`). Missing: date/
time, aircraft, mission, duration (`elapsedSec` exists, unused), distance,
phase/outcome (crash vs parked vs abandoned), mistakes, landing quality,
pilot. Consequences: no totals (flights, hours, km, best landing, crashes),
no per-aircraft/mission stats, no sorting/filtering, no single-entry delete,
and any future format change breaks parsing of all history. The whole string
is rewritten into the prefs XML on every flight (O(n) per flight, O(n²)
lifetime) and loaded whole on every Logbook open. **Fix:** structured records
(schema below); migrate legacy lines with regex
`^([A-Z]{3})-([A-Z]{3}) score (-?\d+) income (-?\d+)$`, timestamp = null /
"date unknown", keep the raw legacy string under `logbook_legacy_backup`
until migration is verified.

### P1-2. Logbook screen breaks as history grows (blind-first failure)
`Info(fullString)` (`:292`) is one non-scrollable `Text` in a plain `Column`
(`ScreenScaffold :110-117`) — after ~15 flights the text overflows, the
"Hear logbook summary" button is pushed off-screen, and TalkBack gets one
giant node. That button speaks rank + **entire history** as one
`QUEUE_FLUSH` utterance (`:293`, `Speaker :54-57`): long histories exceed TTS
utterance limits and are truncated or fail silently, with no way to hear
"last flight", "last 5", or totals. Empty-state bug: display default is
`"No flights yet."` (`:292`) but the write default is `""` (`:268`), so the
first entry starts with a blank line and an existing-but-empty logbook shows
blank, not the empty message. **Fix:** `LazyColumn` of flight rows (newest
first, each row one TalkBack stop: "12 Dec, Faisalabad to Lahore, Trainer,
score 85, landed"), summary button speaks totals only, plus "Hear last
flight" / "Hear last 5"; chunk any long speech with `QUEUE_ADD`.

### P1-3. Certificates & badges: promised, absent; rank is fragile
Rank is purely derived from current XP (`rankFor :458`, `careerRanks`
Content.kt:195-203). No certificate is ever issued (no date, no "Private
Pilot earned on…"), no badges exist, lessons have no completion state
(tapping a lesson only speaks it, `:188-192`), missions have no
completed/failed state and `rewardCoins` is displayed but never paid
(finish income ignores the mission, `:344-345`; `rewardCoins` read nowhere
else). Reset XP (P0-4) silently demotes the pilot and would erase any
derived certificate. **Fix:** award ledger (schema below): on flight finish
and lesson completion, evaluate criteria and insert once
(`UNIQUE(pilotId, awardId)`), storing `earnedAt`, `flightId`, criteria
snapshot; announce "New badge: First Solo" in the report. Minimum set:
first flight, first landing ≥80, first crash survived (diary prompt), 10/50
flights, each rank certificate, each mission, night/long-haul (distance),
all-lessons. Certificates screen lists earned + next requirement spoken.

### P1-4. Pilot diary: absent
No entry UI, storage, or audio files. Design promises "Add new voice or text
pilot diary entry". **Fix:** table + files: `diary(id, pilotId, createdAt,
flightId?, text?, audioPath?, durationSec)`; audio under
`filesDir/diary/<id>.m4a` (app-private, included in backup rules), text via
TalkBack-friendly field; after each flight report offer "Add diary note"
(pre-linked to that flight); list newest-first, play/delete per entry,
delete removes file + row in one operation. Cap/warn on audio storage.

### P1-5. Black box: absent, and design claim currently impossible
Design: "Deterministic 20 Hz flight log (seed + input stream)". Reality:
`SimEngine` has no seed/randomness, no input log, no telemetry samples;
events/mistakes exist only transiently (`tick()` return, `mistakes` list) and
die with the process or after the report text is replaced. Actual tick is
2 game-seconds per 500 ms (`:353`), not 20 Hz. **Fix (honest version):**
record per flight, at each tick (0.5 Hz real / 2 s game is enough and tiny):
`t, lat, lon, altFt, speedKt, heading, vsFpm, throttle, gear, flaps,
autopilot, phase` + timestamped events (warnings, phase changes, control
inputs with type/value). Store as one file per flight
(`filesDir/blackbox/<flightId>.jsonl`) with a DB index row; keep last N
(e.g. 20) flights, delete older with the flight record. Replay = spoken
timeline ("Minute 3: stall warning at 2,000 feet…") with play/pause/skip —
that is the blind-first equivalent of a chart. Do not claim determinism
unless inputs + fixed dt are actually recorded and re-simulated in a test.

### P1-6. Economy records don't exist (ticket / hangar / repair)
- Ticket: confirming deducts fare every tap (`:229`), no ticket record, no
  "already booked for this route", and Gate is reachable with no ticket.
  Double-tap = double fare, unrecoverable, unauditable.
- Hangar: selecting a priced aircraft checks `coins >= price` but **never
  deducts and never persists ownership or selection** (`:237`); restart =
  Trainer; a rich pilot flies the Airliner free forever, a pilot who spent
  coins loses access. `priceCoins` is labelled "unlock price"
  (`SimCore.kt:41`) — implement unlock: deduct once, persist
  `ownedAircraft` set + `selectedAircraft`, speak "owned/selected/locked".
- Repair: deducts 200 every tap (`:243`) with no damage state anywhere —
  pure coin sink, repeatable. Persist `aircraftDamage` (set by hard
  landing/crash) or remove the button.
All three need ledger entries (`transactions(id, at, kind, amount, balanceAfter,
refId)`) so coins are auditable and support questions ("where did my coins
go?") are answerable by ear.

### P1-7. One shared progress pool for guest + pilot; sign-up overwrites
Coins/XP/logbook are global keys. Sign-up overwrites `pilotName/pinHash`
without verifying the old PIN (`:160`); "Continue as Guest" after sign-up
flips `guest=true` over the same progress (`:166`); sign-in loads nothing
separate (`:163`). Two people sharing a phone share one logbook; a guest's
flights silently become the pilot's. **Fix:** `pilotId` on every record
(guest = `"guest"`), progress tables keyed by pilot; sign-up creates a new
pilot row (offer "keep guest progress" merge), never overwrites an existing
PIN without entering it. (PIN storage itself — unsalted `hashCode()` — is
covered by the account audit; note `pinHash` is inside the backed-up prefs,
P2-1.)

---

## P2 — Settings save, backup, robustness

### P2-1. Backup/transfer: implicit, untested, includes PIN hash
`android:allowBackup="true"` (`AndroidManifest.xml:5`) with no
`dataExtractionRules`/`fullBackupContent`: Auto Backup may copy
`shared_prefs/awaz.xml` (including `pinHash`) to cloud/device-transfer, but
there is no user-visible export/import, so uninstall, clear-storage, or a
new phone without Google backup = total, silent loss of logbook/career —
and the app itself tells users "Progress is saved on this phone only"
(`:307`), contradicting the backup flag. **Fix:** decide and say one thing:
add `res/xml/data_extraction_rules.xml` (include logbook/settings, exclude
or keep PIN hash deliberately), plus in-app **Export logbook** (share
JSON/text via share sheet) and **Import** with spoken confirmation — the
only recovery path a blind user can operate unaided. Test restore on a
second device/emulator before claiming backup works.

### P2-2. Settings: only language is saved; the rest of the design is absent
Settings screen = English/Urdu + test voice + reset (`:300-305`). Design
promises voices, audio volumes, gestures, keyboard remapping — none exist.
Not persisted (reset every launch/cockpit entry): buttons-vs-gesture mode
(defaults buttons, `:334` — a gesture pilot must re-switch every flight),
speech rate/pitch, sound volume, vibration on/off. Setup-screen language
taps don't save until "Continue" (`:143-147`): kill the app there and the
choice is lost. `save()` also rewrites coins/XP on every language change
(`:136`) — harmless today, a stale-overwrite hazard once anything else
writes coins. **Fix:** dedicated settings keys written immediately on change
(`language, cockpitMode, speechRate, speechPitch, soundVolume, vibration`),
applied at startup (Speaker/SoundPlayer read them), each change spoken as
confirmation; split `save()` into `saveProgress()` / `saveSettings()`.

### P2-3. No schema version / corruption handling
No `schemaVersion` key; typed getters (`getInt("coins"…)`) throw
`ClassCastException` if a future build ever changes a key's type — a
crash-on-launch loop with the only cure being clear-data (total loss).
Corrupt prefs XML similarly has no fallback. **Fix:** `schemaVersion` +
migration function run before first read; wrap initial load in try/catch
that backs up the raw file and starts fresh with a spoken warning instead
of crashing; never change a key's type in place — new key + migrate.

### P2-4. Route/aircraft/weather not remembered
Origin/dest/aircraft reset to LYP/LHE/Trainer every launch (`:128-130`);
weather text is transient. A pilot repeating one route re-picks from a
125-airport list by ear every session. **Fix:** persist
`lastOrigin,lastDest,selectedAircraft` on change; restore at startup and
announce on Home ("Last route Faisalabad to Lahore").

---

## Recommended target design (exact)

Move to Room (add `androidx.room` + KSP) — or, if avoiding dependencies,
one JSON file per collection with atomic write-temp-then-rename. Room is
preferred: transactions fix P0-2/P1-6 properly. Tables:

```
pilots(id, name, pinHash, isGuest, createdAt)
progress(pilotId PK, coins, xp)                      -- or derive xp from flights
flights(id UUID PK, pilotId, startedAt, endedAt, origin, dest, aircraft,
        missionId?, outcome LANDED|CRASHED|ABANDONED, score, income,
        durationSec, distanceKm, mistakesJson, reportText)
awards(pilotId, awardId, earnedAt, flightId?, UNIQUE(pilotId, awardId))
diary(id, pilotId, createdAt, flightId?, text?, audioPath?, durationSec)
blackbox(flightId PK, filePath, samples, bytes)      -- samples in filesDir
transactions(id, pilotId, at, kind TICKET|UNLOCK|REPAIR|INCOME, amount,
             balanceAfter, refId)
lessonsDone(pilotId, lessonId, completedAt, UNIQUE(pilotId, lessonId))
ownedAircraft(pilotId, aircraft, unlockedAt, UNIQUE(pilotId, aircraft))
settings(key PK, value)  -- or DataStore Preferences
inProgressFlight(pilotId PK, snapshotJson, savedAt)  -- P0-3 checkpoint
```
Flight finish = **one Room transaction**: insert flight (ignore on duplicate
id), update progress, insert income transaction, evaluate+insert awards,
clear in-progress. Migration: read legacy prefs once, parse logbook lines
(P1-1), copy coins/xp/pilot/settings, set `migratedFromPrefs=true`, keep
legacy keys untouched for one release as rollback.

## Fix order

1. **P0-1 + P0-5** guard/null-engine/outcome-gated income (small, same day).
2. **P0-2** single `commit()`; **P0-4** confirm dialogs + scope.
3. **P1-2** LazyColumn logbook + totals/last-flight speech (user-visible win).
4. Structured store + migration (P1-1, P1-6, P1-7, P2-3), settings keys (P2-2, P2-4).
5. **P0-3** checkpoint/resume; awards+certificates (P1-3); diary (P1-4); black box (P1-5).
6. Backup rules + export/import (P2-1).

## Acceptance tests (none exist today — add with the fixes)

- Finish → Home → Continue: no second credit, no second logbook row.
- Kill process mid-flight (adb `am kill`), relaunch: resume offered, state,
  mistakes and landing score identical.
- Kill process immediately after landing report: flight + coins both present
  or both absent, never one.
- Pause→Finish at gate: outcome ABANDONED, income 0.
- 200-flight logbook: Logbook opens, scrolls by TalkBack, summary speaks
  totals only, last-5 correct; legacy-string migration preserves all rows.
- Reset/Delete: require confirm; after Delete + relaunch, SETUP with no
  resurrected coins; after Reset, logbook and XP agree.
- Award idempotence: replaying finish/migration never duplicates a badge.
- Export → clear data → import: flights, awards, diary text, settings equal;
  backup restore verified on clean install.
