# Awaz Parwaz — Audit 9/16: Screens & Navigation vs 16 Stitch Screens

Date: 2026-12-28 · Read-only audit. Sources: `app-project/docs/stitch-screens/{1..16}_*/code.html`
(visible text + aria-labels) vs `app/src/main/java/com/awazparwaz/app/MainActivity.kt` (471 lines,
the entire UI) + `content/Content.kt`. No code changed.

## Verdict

**All 16 Stitch screens exist as routes, plus a 17th (LOGIN) Stitch never asked for — but most
are thin shells.** Navigation is a hand-rolled `enum class Screen` + `when(screen)` in one
composable; every screen is reachable, yet cross-links Stitch specifies (Career→Ticket/Hangar,
School→Gesture/Sounds, Settings→Gesture) are missing, system Back exits the app, and roughly
half the Stitch controls per screen do not exist. Cockpit is the strongest screen; Settings,
Career, Logbook, Atlas, Ticket are the weakest.

Route map (built): `SETUP → LOGIN → HOME → {SCHOOL, CAREER→PLANNING, PLANNING→GATE→COCKPIT→REPORT,
TICKET→GATE, HANGAR, ATLAS, LOGBOOK, SOUNDS, SETTINGS, HELP→{LOGIN,GESTURES,SCHOOL}, GESTURES}`.
Orphans/dead ends: SETUP unreachable after `setupDone=true`; REPORT reachable only by finishing a
flight; no screen is a dead end via on-screen Back, but see system-Back bug below.

## Global navigation defects (exact)

1. **No `BackHandler`, no keyboard handling anywhere** (grep: zero hits). Android system Back /
   TalkBack back gesture finishes the Activity from every screen instead of following the
   on-screen Back target. Stitch keyboard bindings (Settings screen 14) are entirely unimplemented.
2. **No `rememberSaveable`**: rotation/process death resets `screen` to HOME (or SETUP), loses the
   live `SimEngine`, gate checklist, login fields, cockpit pause/buttons-mode. Stitch cockpit
   promises "flight saves and pauses if locked or hidden" — not implemented; no `onPause` handling.
3. **Back button is last in focus order** (`ScreenScaffold` puts it after content): a TalkBack user
   must swipe through the whole list (e.g. 81 sound cues, 2× full airport list in Planning) to reach
   Back. No top Back, no heading semantics on titles, focus is never moved to the new screen title;
   `go()` only speaks the destination name via game TTS (double-speech risk with TalkBack on).
4. **Non-scrollable screens**: SETUP, LOGIN, TICKET, GATE (6 checks + Start + Back), REPORT,
   SETTINGS, HELP, LOGBOOK are plain `Column`s — overflow/clip at large font scale or landscape.
   Only HOME, SCHOOL, CAREER, PLANNING, HANGAR, ATLAS, SOUNDS, GESTURES, cockpit-buttons scroll.
5. **No selected/disabled states**: language, origin/destination, aircraft, sort — selection is
   spoken once, never marked in the label/semantics; insufficient-coins and incomplete-checklist
   actions stay enabled and fail by speech only. Gate "Start flight" works with 0/6 checks done.
6. **LOGIN is an extra 17th screen** inserted between SETUP and HOME (Stitch: Setup → Home;
   account lives in Help). Its Back goes to HOME (skipping forward), and HELP→LOGIN→Back lands on
   HOME, not back on HELP. Setup's primary button says "Continue to Home" but opens LOGIN.
7. Side effect in composition: `Screen.COCKPIT` with `engine == null` assigns `screen = HOME`
   during composition (MainActivity:265).

## Per-screen: present vs missing controls (exact)

### 1. First-Run Setup — PARTIAL
Present: language choice (English + Urdu, Urdu is beyond Stitch), test voice+sound, continue.
Missing: **speech-speed −0.25x / +0.25x stepper and current rate (1.25x)**, **Run TalkBack/Jieshuo
check** (+ Active status), **offline English (en-GB) TTS check / Test Offline Voice**, **game-only
disclaimer text + explicit Accept** (only a generic welcome line), "Step 1 of 1" progress, selected
state on language, Back. Speaker rate is never set anywhere in the app.

### 2. Flying School — PARTIAL
Present: 8 lesson buttons (Stitch shows 3) that speak lesson body text.
Missing: **Replay/Start/Preview states, Passed/Next-Up/Ready-locked status per lesson**, lesson
descriptions in labels, **interactive gesture practice / sandbox** (lessons are listen-only, no
completion tracking), **Open Gesture Guide** and **Learn Earcon Sounds** links. No progress is saved.

### 3. Home — MOSTLY PRESENT
Present: Continue, Free Flight, Missions, Survival Career, World Atlas, Logbook, Settings,
Flying School, Ticket Booking, Hangar, Sound Library, Gesture Guide, Help & Account; coins/XP/rank
status line (extra, good).
Missing/wrong: **Continue shows no saved route/altitude** ("OPKC → OPLA · Cruise 18,000 ft") and is
misleading — with no persisted flight it silently opens Planning; **Back to Setup**; section
headings ("Primary flight modes", "Training, Fleet & Support") and descriptive aria-labels
("Free Flight: plan route, fuel, and weather" etc. — built labels are bare names). "Missions" and
"Survival Career" open the identical screen.

### 4. Survival Career — THIN
Present: coins/XP/rank line; 10 mission buttons that set origin/dest and jump to Planning.
Missing: **licence tier + instrument endorsement, fictional airline + home base, reputation
(4.6/5, safe landings), virtual-balance ledger wording**, **Accept Contract** as a distinct action
(mission tap = instant route change, no accept/complete/reward-claim flow), **View Passenger
Bookings → Ticket** link, **Hangar & Maintenance** link. Rank exists only as text derived from XP.

### 5. Flight Planning — PARTIAL
Present: origin/destination pickers (full airport list ×2), distance, load real weather, hear route
summary, proceed to Gate.
Missing: **airport search field (ICAO/city)** — user must swipe two complete lists; **runway pair
with magnetic headings (RWY 25L Mag 253° → 36R Mag 358°)**; **required fuel + reserve (kg)**;
**METAR/TAF for both airports with report age and 180-min simulated-fallback rule** (built: one
weather string for destination only); swap origin/destination; origin = destination is allowed;
no aircraft selector / Hangar link; bearing only inside spoken summary, not in the route Info line.

### 6. Ticket Booking — THIN
Present: auto fare from distance, confirm (deducts coins), Go to Gate.
Missing: **Fare −20 / +20 steppers**, **demand/load factor (88% full)**, **confirmed bookings
38/44 seats**, **estimated revenue**, **passenger list** (seat, name, checked-in, baggage, special
assistance, priority boarding), **Confirm Manifest & Open Gate** as one gated action — built
Confirm stays on screen, can be tapped repeatedly (charges every tap), and Go to Gate works without
any ticket. Route cannot be changed from this screen.

### 7. Hangar — PARTIAL
Present: 4 aircraft with price/description, hear engine sound, flat 200-coin repair.
Missing: **active aircraft + condition % (82%), brakes/gear condition, next 100-hour inspection**,
**Repair to 100% priced by damage (1,450)**, **Routine Maintenance (400)**, range/licence-tier
requirements per aircraft, insufficient-credits disabled state. Bug: "buying" never deducts coins
or records ownership — any aircraft is selectable free whenever balance ≥ price, every time.

### 8. Airport Gate — PARTIAL
Present: 6 toggle checks (fuel, doors, seat belt, passengers, weather, headphones) with done-count,
Back to Planning, Start flight.
Missing: **gate/route header (Gate 04 · OPKC → OPLA)**, **quantities** (fuel kg loaded/required,
38/44 boarded, 3 doors locked), **seat-belt sign as a real toggle wired to the sim/report**
(built: a checklist string; report can never deduct for it), **pre-flight checklist block: parking
brake, altimeter QNH, ATC clearance with runway**. Checklist completion does not gate Start.

### 9. Cockpit (3 states) — STRONGEST, still gaps
Present: black gesture area + buttons mode, status speech, throttle/pitch/turn/gear/flaps/brakes/
autopilot/radio/what-now, pause/resume/finish/exit, warnings spoken.
Missing/wrong vs Stitch: **State 1 prep screen** (built: drops straight in, and defaults to
`buttonsMode = true` while the Gate announcement tells the user to suspend TalkBack — contradictory);
**phase-action deck** (contextual numbered actions with current values, e.g. "Retract gear — Down");
**fixed anchor row: Repeat / What Now / Quick Actions / Pause** — **Repeat-last-message and Quick
Actions do not exist** in either mode; **pause menu "Back to Gate"** and saved-state indicator;
**triple-tap repeat** (tap-count is never tracked — a third tap is just another status/silence/radio
tap, so Lesson 1 and the Gesture Guide promise a gesture the code cannot detect); **swipe-and-hold
continuous turn**; **panel navigation** (cabin/navigation/radio are one spoken sentence, no
swipe-to-move/double-tap-select/two-finger-close); keep-awake is set app-wide, but lock/hide
pause-and-save is absent. Exit flight has no confirmation; Finish-now is available from second one.

### 10. Flight Report — PARTIAL
Present: score, income, mistakes, hear report, fly again (extra), return home; flight auto-saved to
logbook on finish.
Missing: **touchdown detail (runway, vertical speed ft/min, centreline offset m, Smooth rating)**,
**income/costs/net breakdown** (passenger+cargo, fuel+landing fees, net profit), **per-mistake
deduction points and corrective guidance** ("enable seat belt sign on Gate screen"), explicit
**Save & Return to Home** (saving is invisible/automatic, so the user cannot tell it happened).

### 11. World Atlas — THIN
Present: nearest 30 airports by distance with km + bearing, tap to hear details.
Missing: **current position (lat/lon/altitude, "Near Multan")** — built shows origin city only;
**sort By Distance / By Direction toggle**; **landmarks** (rivers, K2) — airports only;
**Save to favourites + Favourites section**; **runway details** on speak. Tapping an airport does
not offer "plan flight to here".

### 12. Logbook — THIN
Present: rank/XP/coins, raw log text, hear summary.
Missing: **totals (flights, hours)**, **per-flight entries as controls** (route, aircraft, date,
duration, distance, score), **certificates & badges**, **Add Diary Note** (voice/text), **Black Box
Replay / Play Last Black Box**. Log is one unformatted string blob in a non-scrollable column.

### 13. Sound Library — PARTIAL (exceeds in count, misses the point)
Present: 81 playable cues with name + meaning (Stitch lists 5 earcons).
Missing: the **5 named earcons as such** (Confirmed / Refused / ATC Waiting / Caution / Critical —
no cue carries these names or their pitch/rhythm descriptions), **Earcon Legend & Provenance**
text, stop-playback control, categories/search (81-item flat list). Play and speech fire together,
masking the cue. `altitude_callout_1000/500/100.ogg` are listed but the files do not exist in
assets — those three buttons play a fallback beep.

### 14. Settings — THINNEST
Present: language EN/Urdu, test voice, reset progress (reset is not in Stitch; no confirmation).
Missing: **Screen-Reader Flight Speech toggle**, **Game TTS voice picker (en-GB offline)**,
**three volume controls (Speech & ATC 90%, Earcons 100%, Engine & Cabin 45%)** — no volume is
adjustable anywhere, **Cockpit Gesture Guide link**, **remappable keyboard keys list**
(Arrows, PgUp/PgDn, G/F/B, A/S/D/R/P) — and no keyboard input exists to remap.

### 15. Help & Account — PARTIAL
Present: guest/pilot status, account (local sign-up/in), gesture guide + school links (extra),
about, delete data.
Missing: **Optional Sign-In (cloud sync)**, **Keep Local Guest Save** as explicit choice,
**Send Feedback / bug report**, **web account-deletion link**, delete confirmation. Bug: Delete
clears all prefs (including `setupDone`) but stays on Help with Urdu/engine/report state intact —
next cold start goes to Setup, current session is inconsistent.

### 16. Gesture Guide — MOSTLY PRESENT
Present: 19 gesture rows, tap-to-hear each, hear-full-guide, Back to Home.
Missing: **practice/sandbox mode**, keyboard equivalents section, grouping headings
(Flight Controls / Speech, Status & ATC / Panels). Accuracy: guide promises triple-tap repeat,
swipe-and-hold turn, and panel interaction that the cockpit does not implement (see §9) — the
guide currently over-promises.

## Priority fix order (navigation/controls only)

1. System Back handling per screen + focus-to-title + heading semantics (global, §Global 1/3).
2. Cockpit: prep state, Repeat + Quick Actions anchor row, triple-tap detection, pause→Back to Gate;
   fix buttons-mode default vs Gate announcement.
3. Gate gating: checklist must complete (or warn) before Start; seat-belt state into sim/report.
4. Ticket: single Confirm-Manifest→Gate, no repeat charging; Hangar: actually charge + own aircraft.
5. Cross-links: Career→Ticket/Hangar, School→Gestures/Sounds, Settings→Gestures; Home Continue
   label from real saved state or remove; Setup→Home directly (account stays in Help).
6. Settings volumes + SR-speech toggle + voice picker; Setup speech-speed + TalkBack/offline checks
   + disclaimer accept. Then the content screens (Atlas favourites/sort, Logbook entries/diary/
   black-box, Report breakdown, Career licence/reputation).
