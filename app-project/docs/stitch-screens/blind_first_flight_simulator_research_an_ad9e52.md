# Blind-First Flight Simulator: Research and Architecture Blueprint

Prepared for Moutar Rasool. Research date: 27 December 2026. Working title only; no brand name chosen.

## Read this first

**Limit of this blueprint:** Plan (1).txt was not attached. Every \[PLAN-DERIVED\] item comes from the source plan summary in your prompt. Reconcile the gates against the full plan before Phase 0 lock.

**Tags:** \[VERIFIED-BY-SEARCH\] has a source number (S1 to S20, listed at the end). \[PLAN-DERIVED\] comes from your summary. \[ARCHITECTURAL-INFERENCE\] is my design proposal, including all numeric budgets. \[UNVERIFIED-NEEDS-CHECK\] must be confirmed before you rely on it.

**Findings that change the plan:**

1. On Android 17, background audio needs a visible activity or a suitable foreground service, whatever your target API. \[VERIFIED-BY-SEARCH: S5\]
2. New apps and updates must target API 37 from August 2027, so API 36 is only the launch floor. \[VERIFIED-BY-SEARCH: S4\]
3. From 1 February 2027, updates lacking 16 KB page support cannot be released. This matters if you add native code such as Oboe. \[VERIFIED-BY-SEARCH: S7\]
4. Android 16 deprecates announceForAccessibility. Do not build speech on it. \[VERIFIED-BY-SEARCH: S6\]
5. Explore by Touch captures taps and swipes before an audio game sees them. Core play must work with ordinary accessible controls and a keyboard. \[VERIFIED-BY-SEARCH: S18\]
6. OurAirports runway headings are true, not magnetic. \[VERIFIED-BY-SEARCH: S16\]
7. Cloud Functions needs the paid Blaze plan, so zero budget means no server-side anti-cheat. \[VERIFIED-BY-SEARCH: S12\]

## 1. Eurofly feature and UX decomposition (clean-room)

### 1.1 What is publicly documented

- Eurofly is a Windows flight simulator and digital world atlas for blind users, by Stefan Kiss (Kissoft). \[VERIFIED-BY-SEARCH: S1, S20\]
- It has task packs, certificates, badges, joystick support, downloadable voices and language packs, and live pilot traffic. \[VERIFIED-BY-SEARCH: S1\]
- Players set radio frequencies; without the right one they do not hear dispatchers or their transponder code. \[VERIFIED-BY-SEARCH: S3\]
- A version 3 has been discussed for years. Its current release state is unclear. \[UNVERIFIED-NEEDS-CHECK\]
- Its internal mechanics (economy formulas, emergency logic, flight model) are not known to this research and must not be guessed or reverse engineered. \[UNVERIFIED-NEEDS-CHECK\]

### 1.2 Original design paradigm: the Phase Deck

One screen, three fixed zones, in this focus order. \[ARCHITECTURAL-INFERENCE\]

1. **Status strip:** phase, altitude, speed, heading. Read on demand, never auto-announced.
2. **Phase actions:** a short list that changes with flight phase (parked, taxi, takeoff, climb, cruise, descent, approach, landing). Maximum seven items.
3. **Anchor row:** Repeat, What now, Quick actions, Pause. Never moves.

Quick actions is a plain list, also exposed as TalkBack custom actions. A radial or swipe layer is an optional extra for players who suspend their screen reader, never the only path. \[ARCHITECTURAL-INFERENCE\]

### 1.3 Feature mapping and release gates

| Category | Original audio-first pattern \[ARCHITECTURAL-INFERENCE\] | Gate |
| --- | --- | --- |
| Airport search and route | Search by city or ICAO; result list gives name, distance, bearing | v1.0 |
| Explorable atlas | Radius and bearing explorer: “what is around me” | v1.3 |
| Core aircraft systems | Throttle, flaps, gear, brakes, autopilot; each change has a distinct earcon plus short value | v1.0 |
| Deeper systems (fuel planning, failures) | Checklist list with confirm sounds; spoken fault tree | v1.2 |
| Scripted ATC | Text-keyed phrases, readback by choosing from a list, repeat key | v1.0 |
| Radio tuning and transponder | Stepped frequency picker with detent clicks | v1.1 |
| Approach guidance | Stereo pan for left or right, pitch for high or low, spoken mono alternative | v1.0 |
| Free, training, charter, scheduled flights | Mission cards read as one sentence each | v1.0 |
| Career and logbook | Linear rank ladder, logbook list with filters | v1.0 |
| Airline economy | Company ledger, contracts, costs; fictional companies only | v1.3 |
| Live weather | METAR/TAF briefing in plain Urdu or English, age always stated | v1.0 |
| Emergencies | Two scripted, opt-in scenarios first; full set later | v1.2 |
| Cabin ambience | Original chimes and crew lines, separate volume | v1.1 |
| Time acceleration | 1x, 4x, 8x; auto-drops to 1x on any alert | v1.0 |
| Task packs | Signed, versioned data files, no executable content | v1.3 |
| Leaderboards | Opt-in, clearly labelled unverified | v1.2 or deferred |
| Live multiplayer and shared radar | Needs a new cost and moderation design | v2.0+ |
| External joystick | Android game controller mapping | v1.1 |

All gates are proposals. The plan summary fixes the core v1 list but not the contents of each later release. \[PLAN-DERIVED\]

### 1.4 Earcon vocabulary

| Meaning | Sound shape \[ARCHITECTURAL-INFERENCE\] |
| --- | --- |
| Confirmed action | Single short rising tick |
| Refused action | Two low taps |
| Value limit reached | Dull thud |
| ATC message waiting | Soft two-note chime |
| Caution | Three mid pulses, then speech |
| Critical warning | Repeating high-low pair until acknowledged |
| Phase change | Short three-note figure |

Compose all of these yourself. Include a “learn sounds” menu. No information may depend on stereo, colour or vibration alone. \[ARCHITECTURAL-INFERENCE\]

### 1.5 Keyboard layer

| Keys | Action |
| --- | --- |
| Up, Down | Pitch |
| Left, Right | Bank |
| Page Up, Page Down | Throttle |
| G, F, B | Gear, flaps, brakes |
| A, S, D | Altitude, speed, direction readout |
| R, H | Repeat last, What now |
| P | Pause |

&#91;ARCHITECTURAL-INFERENCE\] All keys must be remappable. Do not use screen reader modifier combinations. Whether TalkBack or Jieshuo intercept any of these on a given keyboard is \[UNVERIFIED-NEEDS-CHECK\].

## 2. Technical and compliance research matrix

### 2.1 Architecture overview

Text description: input flows into a view model, which feeds commands to the pure simulation engine. The engine returns new state and events. Events go to the audio director; state goes to storage and UI. Data and weather enter only through adapters.

```text
Touch or keyboard or controller -> FlightViewModel -> SimulationEngine (pure Kotlin)
SimulationEngine -> SimState -> Compose semantics UI
SimulationEngine -> SimState -> Room snapshot -> optional Firestore sync
SimulationEngine -> SimEvents -> AudioDirector
AudioDirector -> SpeechArbiter -> TTS or screen reader
AudioDirector -> EarconPlayer and EngineSoundMixer
Airport database -> DataAdapter -> SimulationEngine
Aviation Weather Center -> WeatherAdapter (cache, fallback) -> SimulationEngine
```

Modules: `:core-sim`, `:core-data`, `:core-audio`, `:sync`, `:app`. `:core-sim` has no Android imports. \[ARCHITECTURAL-INFERENCE\]

### 2.2 Audio technology comparison

| Option | Use it for | Decision |
| --- | --- | --- |
| Platform TextToSpeech | Game speech in Urdu and English | v1.0 \[PLAN-DERIVED\] |
| SoundPool | Short preloaded earcons | v1.0 \[ARCHITECTURAL-INFERENCE\] |
| AudioTrack, low-latency mode | Continuous engine and wind loops, pan and pitch | v1.0 \[VERIFIED-BY-SEARCH: S8\] for the mode; use here is \[ARCHITECTURAL-INFERENCE\] |
| Media3 (ExoPlayer, MediaSessionService) | Long ambience and background session | Session in v1.1 \[VERIFIED-BY-SEARCH: S5\] |
| Oboe or AAudio | Lowest latency, native C++ | Defer unless device tests fail the budget \[VERIFIED-BY-SEARCH: S8\] |

Native code adds the 16 KB alignment duty. A pure Kotlin or Java app with no native libraries already complies; check every SDK with APK Analyzer. \[VERIFIED-BY-SEARCH: S7\]

### 2.3 Speech without collisions

Rule: only one voice owns any moment. \[ARCHITECTURAL-INFERENCE\]

- **Menus:** the screen reader speaks. Game TTS stays silent.
- **In flight:** game TTS speaks events. Focus stays still and changing numbers are not live regions.
- **Option:** “Let my screen reader speak flight events” switches to sparing polite live regions and turns game TTS off. Live regions are the recommended replacement for announcements, used sparingly. \[VERIFIED-BY-SEARCH: S6\]
- **Critical alerts:** earcon first, then speech.
- Assume the app cannot detect when TalkBack or Jieshuo finishes speaking. \[UNVERIFIED-NEEDS-CHECK\] Avoid overlap by ownership, not by timing.
- Urdu voice availability and offline quality vary by device and engine. \[UNVERIFIED-NEEDS-CHECK\] Check it at first run, offer the installer, and offer the screen reader option as fallback.
- Declare the TTS service query in the manifest (needed since Android 11 targets). \[VERIFIED-BY-SEARCH: Android TextToSpeech class reference, S21\]

```kotlin
enum class SpeechPriority { CRITICAL, ATC, ADVISORY, AMBIENT }

data class Utterance(
    val textKey: String,          // resolved to ur or en resources
    val args: List<String>,
    val priority: SpeechPriority,
    val dedupeKey: String,        // newer replaces older
    val expiresAtTick: Long       // stale speech is dropped
)

interface SpeechArbiter {
    fun submit(u: Utterance)
    fun repeatLast()
    fun silence()
}
```

Queue rules: CRITICAL interrupts; ATC is never cut by ADVISORY; queue depth at most three; AMBIENT is dropped when anything else waits. \[ARCHITECTURAL-INFERENCE\]

**Android 17 background rule (decision needed).** A foreground service must not be of the short type, and apps targeting 37 also need while-in-use capability. \[VERIFIED-BY-SEARCH: S5\]

- Option A: v1.0 keeps the activity visible (keep screen on, black screen mode) and saves then pauses when hidden or locked.
- Option B: v1.0 ships a mediaPlayback foreground service so flights continue with the screen locked.
- **Default: A for v1.0, B in v1.1.** Choose B now if wave A testers say locked-screen flight is essential. \[ARCHITECTURAL-INFERENCE\]

**Direct touch.** NVGT Bridge and the Backtalk fork offer direct touch for audio games. \[VERIFIED-BY-SEARCH: S18, S19\] Treat them as optional extras, never a requirement. Whether an ordinary app can request this from stock TalkBack is \[UNVERIFIED-NEEDS-CHECK\].

### 2.4 Latency and resource budget

| Measure | Target on low-RAM device \[ARCHITECTURAL-INFERENCE\] |
| --- | --- |
| Key press to earcon | 95th percentile under 120 ms, wired or speaker |
| Event to start of speech | Under 500 ms |
| Simulation tick cost | Under 5 ms |
| App memory (PSS) | Under 200 MB |
| Battery, one hour of flight | Under 10 percent on reference device |
| Install size | Under 100 MB |

Measure Bluetooth separately and do not promise a figure for it.

### 2.5 Simulation engine contract

```kotlin
interface SimulationEngine {
    // Pure: no clock, no I/O, no Android types
    fun step(state: SimState, input: ControlInput): StepResult
}

data class SimState(
    val schemaVersion: Int,
    val engineVersion: Int,
    val datasetVersion: String,
    val tick: Long,
    val rngState: Long,
    val aircraft: AircraftState,
    val environment: Environment,
    val plan: FlightPlan,
    val phase: FlightPhase
)

data class StepResult(val state: SimState, val events: List<SimEvent>)
```

All of the following are \[ARCHITECTURAL-INFERENCE\].

- Fixed step of 50 ms (20 Hz). Time acceleration runs more steps, never a larger step.
- One seeded generator whose whole state is one saved number (SplitMix64 style). No `Math.random`.
- Use `StrictMath` in the engine so golden flights match across devices.
- Weather and airport facts are copied into state at flight start, so data updates cannot change a saved flight.
- Golden flight: seed plus input log gives a fixed state hash.

**Save and migration**

- Room holds the last three snapshots; write in one transaction with a checksum.
- Autosave on phase change, every 30 seconds, and when hidden.
- Migrations are pure functions from version n to n+1, with a stored fixture for every released version.
- A save that fails to load is kept, never overwritten; fall back to the previous snapshot and say so.
- DataStore holds settings only.

### 2.6 Airport data pipeline

- Source files include airports, runways, frequencies and navaids CSVs, updated daily. \[VERIFIED-BY-SEARCH: S17\]
- OurAirports releases its data to the public domain with no accuracy guarantee. \[VERIFIED-BY-SEARCH: datahub core airport-codes, S22\]
- Run ingestion at build time and ship a prebuilt database. \[ARCHITECTURAL-INFERENCE\]

Cleaning rules, all \[ARCHITECTURAL-INFERENCE\] unless tagged:

1. Drop closed sites. Exclude heliports, seaplane bases and balloonports in v1.0.
2. Require at least one open runway with a recorded length.
3. Primary key is the OurAirports `id`, which stays stable when codes change. \[VERIFIED-BY-SEARCH: S16\]
4. `ident` is not always ICAO; read `icao_code` and `iata_code` separately and allow empty values. \[VERIFIED-BY-SEARCH: S16\]
5. Duplicate ICAO or IATA codes go to a review report. Never merge silently.
6. `le_heading_degT` and `he_heading_degT` are true. \[VERIFIED-BY-SEARCH: S16\] If missing, derive from end coordinates.
7. Precompute magnetic variation at build time: magnetic = true minus east declination. Record the magnetic model version. \[UNVERIFIED-NEEDS-CHECK\]
8. Flag a runway if magnetic heading differs from runway number times ten by more than 20 degrees, or the two ends are not 180 degrees apart within 5.

### 2.7 Weather pipeline

- No key is needed. Set a custom User-Agent, stay within 100 requests per minute, and do not poll an endpoint more than once a minute per thread. \[VERIFIED-BY-SEARCH: S15\]
- Example METAR request: `https://aviationweather.gov/api/data/metar?ids=KMCI&format=json`. Bulk cache files exist. \[VERIFIED-BY-SEARCH: S15\] S15 is the testbed copy of the page; confirm on production.
- Fetch only departure, destination and alternate. Minimum 10 minutes between refetches of one station. \[ARCHITECTURAL-INFERENCE\]

| Report age | Behaviour \[ARCHITECTURAL-INFERENCE\] |
| --- | --- |
| Up to 60 minutes | Use as current; state age |
| 60 to 180 minutes | Use, say it is old |
| Over 180 minutes, missing or unreadable | Seeded synthetic weather; say “simulated weather” |
| TAF outside validity | Ignore |

Parser test cases \[ARCHITECTURAL-INFERENCE\]: calm and variable wind, gusts, knots and metres per second, CAVOK, metric and statute-mile visibility including fractions, negative temperatures, QNH and inches, AUTO, COR, NIL, missing groups, remarks; TAF FM, BECMG, TEMPO, PROB, amendments, cancellation and month rollover. An unknown token is skipped and logged, never a crash. Keep the raw text.

### 2.8 Firebase Spark guardrails

- Daily free Firestore use includes 50,000 reads and 20,000 writes. Authentication and Crashlytics are available on Spark. \[VERIFIED-BY-SEARCH: S12\]
- Stored data is free up to 1 GiB. \[VERIFIED-BY-SEARCH: S13\]
- At 10 writes per active user per day, writes cap near 2,000 daily users. At 30 reads each, reads cap near 1,600. \[ARCHITECTURAL-INFERENCE\]
- No SMS sign-in. \[PLAN-DERIVED\]

| Path | Content and limit \[ARCHITECTURAL-INFERENCE\] |
| --- | --- |
| `users/{uid}` | Settings and profile, under 4 KB |
| `users/{uid}/career/main` | One career summary, under 16 KB |
| `users/{uid}/logbook/{yyyymm}` | Monthly chunk, at most 200 entries |
| `boards/{board}/entries/{uid}` | One entry per user per board |

Security rules: default deny; owner-only access under `users`; allow only known fields with type and range checks; board entries writable only by their owner; no client-writable admin flags. Test with the emulator. \[ARCHITECTURAL-INFERENCE\]

Circuit breaker: on a quota error, stop all sync, keep a local queue, retry after the next daily reset with random delay, and tell the player once. Play never depends on the cloud. \[ARCHITECTURAL-INFERENCE\]

App Check with Play Integrity reduces abuse but does not remove it, and the standard tier allows 10,000 calls a day. \[VERIFIED-BY-SEARCH: S14\] Do not enforce it until metrics show honest users pass.

**Leaderboard anti-cheat (decision needed)**

- Option A: no public leaderboard in v1.0; add an unverified community board in v1.2 with range rules.
- Option B: server verification with Cloud Functions on Blaze, which breaks zero budget. \[VERIFIED-BY-SEARCH: S12\]
- **Default: A.** Never attach rewards to an unverified rank. \[ARCHITECTURAL-INFERENCE\]

**Account deletion**

Google requires both an in-app deletion path and a web link for requests. \[VERIFIED-BY-SEARCH: S10\] Order: re-authenticate; delete board entries; delete logbook chunks; delete career and profile; delete the sign-in account; clear cloud identifiers locally. Ask separately whether to keep the offline guest save. Make each step repeatable. The web page needs an email or form route that you handle manually. \[ARCHITECTURAL-INFERENCE\]

### 2.9 Google Play readiness checklist

| Item | Status tag |
| --- | --- |
| Target API 36 at launch; plan 37 before August 2027 | \[VERIFIED-BY-SEARCH: S4\] |
| New personal account: 12 testers opted in for 14 continuous days (accounts created after 13 November 2023) | \[VERIFIED-BY-SEARCH: S9\] |
| US$25 one-time registration fee | \[PLAN-DERIVED\] |
| Account deletion in app and on web | \[VERIFIED-BY-SEARCH: S10\] |
| Package registered for developer verification; global rollout begins January 2027 | \[VERIFIED-BY-SEARCH: S11\] |
| 16 KB support if any native library | \[VERIFIED-BY-SEARCH: S7\] |
| Orientation and large-screen support, mandatory at target 37 | \[VERIFIED-BY-SEARCH: S4\] |
| Privacy policy, content rating, store declarations | \[UNVERIFIED-NEEDS-CHECK\] |
| Foreground service declaration if Option B | \[UNVERIFIED-NEEDS-CHECK\] |
| Edge-to-edge and predictive back behaviour | \[UNVERIFIED-NEEDS-CHECK\] |

**Data safety mapping** (form category names are \[UNVERIFIED-NEEDS-CHECK\]; mapping is \[ARCHITECTURAL-INFERENCE\])

| Data | When it leaves the device | Purpose |
| --- | --- | --- |
| Email and user ID | Only if signed in | Account and sync |
| Career and logbook | Only if signed in | Restore progress |
| Crash logs and device identifiers | If Crashlytics is on | Stability |
| Station codes and IP address | Weather request | Briefing |
| Device location | Never; do not request it | Not needed |

**Non-visual store listing** \[ARCHITECTURAL-INFERENCE\]: lead the text with screen reader and keyboard support; give screenshots large captions and alt text; add a short captioned video with real game audio; provide an Urdu listing.

**Closed-test evidence log template**

| Field | Example |
| --- | --- |
| Tester code (no real names) | T07 |
| Opt-in date and checks on day 1, 7, 14 | Yes, yes, yes |
| Device, Android version, RAM | Fill in |
| Screen reader and version | TalkBack or Jieshuo |
| TTS engine and language | Fill in, ur or en |
| Sessions and tasks completed | Count |
| Feedback, fix version, retest result | Short text |

## 3. Phased update schedule and rollout blueprint

Cadence from your plan: hotfix in 24 to 72 hours, weekly beta, closed or open test of one to two weeks, monthly feature release for six months, quarterly major, quarterly data and policy review with an August API check. \[PLAN-DERIVED\] Staged rollout is 10, 25, 50, then 100 percent. \[PLAN-DERIVED\] Release contents, KPIs and thresholds below are \[ARCHITECTURAL-INFERENCE\] unless tagged.

### v1.0: a complete solo flight loop

- **Deliverables:** guest play, training, free, charter and scheduled flights, three control styles, scripted ATC, airports, weather with fallback, career, logbook, save and resume, time acceleration, Urdu and English, original sounds. \[PLAN-DERIVED\]
- **Entry:** Phase 0 locked; golden flights and migration tests in place.
- **Exit:** crash-free rate at least 99.5 percent \[PLAN-DERIVED\]; zero save-loss bugs open; a blind tester completes first flight without sighted help in both languages; Play closed test satisfied.
- **KPIs:** crash-free users, first-flight completion, tester-reported speech overlaps.
- **Defer if late:** scheduled flights first, then cloud sync. Never defer offline play, save safety or deletion.

### v1.1: comfort and depth of the same loop

- **Deliverables:** background foreground service, radio tuning, cabin ambience, game controller mapping, key remap presets.
- **Entry:** v1.0 at 100 percent for two weeks with no open save or speech blocker.
- **Exit:** locked-screen flight passes on Android 17 and on one older version.
- **KPIs:** flights resumed successfully, silent-audio reports, battery reports.
- **Kill or defer:** drop background flight if any silent-audio defect cannot be fixed in two betas; keep pause on hide.

### v1.2: challenge

- **Deliverables:** fuel planning, scripted failures and emergencies (opt-in), optional unverified community board.
- **Entry:** quota dashboard reviewed for one month.
- **Exit:** emergencies can be completed by ear; peak writes below 50 percent of the daily quota.
- **KPIs:** scenario completion, daily reads and writes, opt-out rate.
- **Kill or defer:** remove the board if writes pass 70 percent or abuse needs manual moderation beyond your capacity.

### v1.3: world and career

- **Deliverables:** radius and bearing atlas, fictional airline economy, signed offline task packs.
- **Entry:** dataset update process has run cleanly twice.
- **Exit:** old saves load with new packs and a new dataset.
- **KPIs:** pack completion, atlas sessions, migration failures (target zero).
- **Kill or defer:** economy moves out if it needs server authority.

### v2.0 and later: shared skies

- **Deliverables:** shared radar or multiplayer, community packs.
- **Entry:** a funded backend, moderation rules, privacy review and reporting and blocking tools.
- **Exit:** load test and abuse drill pass.
- **Kill or defer:** stays deferred while the budget is zero.

### Gate rule for new ideas

A new feature must name its release, its test, its offline behaviour, its Urdu and English strings and its rollback switch. If any is missing, it goes to the backlog. Rollback order: halt the staged rollout, switch the feature off in a local default or remote flag, then ship a hotfix with a higher version code. Saves must remain readable by the hotfix.

### Bilingual changelog and community trust protocol

Every release note has the same five parts in both languages: what is new, what is fixed, what is still broken, what happens to your save, how to report. Write both before the rollout starts. Say which problems testers reported, without naming them unless they agree. Reply to reports within three days, even if only to say it is logged. Never promise dates for deferred items.

**English template**

> Version 1.0.1. Fixed: flight speech could overlap the screen reader on the pause menu. Known problem: some phones have no offline Urdu voice. Your saved flights are safe. Report problems from Help, then Send feedback.

**اردو نمونہ**

> ورژن 1.0.1۔ درست کیا گیا: وقفے کے مینو میں پرواز کی آواز اسکرین ریڈر کے ساتھ ٹکرا سکتی تھی۔ معلوم مسئلہ: کچھ فونز میں آف لائن اردو آواز موجود نہیں۔ آپ کی محفوظ پروازیں سلامت ہیں۔ مسئلہ بتانے کے لیے مدد کھولیں، پھر رائے بھیجیں منتخب کریں۔

## 4. Sound provenance, legal and anti-clone audit

### 4.1 Asset register schema

| Field | Rule \[ARCHITECTURAL-INFERENCE\] |
| --- | --- |
| `asset_id`, `file`, `sha256` | One row per shipped file |
| `type` | earcon, engine, ambience, voice, text, data |
| `creator`, `source_url`, `obtained_on` | Never blank |
| `licence`, `licence_copy` | Licence name and saved copy of the terms |
| `ai_tool`, `plan_terms` | If generated: tool, date, terms saved |
| `modifications` | What you changed |
| `consent_ref` | Signed permission for each voice performer |
| `attribution_text` | Exactly what appears in Credits |

The build should fail if a file in the sound folder has no row. \[ARCHITECTURAL-INFERENCE\]

### 4.2 Licensing rules

All rules are \[ARCHITECTURAL-INFERENCE\]; this is not legal advice.

- Prefer your own recordings and synthesis, then CC0, then CC BY with credit.
- Reject non-commercial, share-alike you cannot meet, “free for personal use”, unknown origin, and anything taken from another game, film or live ATC recording.
- Check TTS engine terms before shipping pre-rendered speech. \[UNVERIFIED-NEEDS-CHECK\]

### 4.3 Names and clean-room rules

- Use class names: light trainer, twin turboprop, regional jet, narrow-body airliner. \[ARCHITECTURAL-INFERENCE\]
- Use fictional airlines and liveries. Real manufacturer, model and airline names raise trademark questions. \[UNVERIFIED-NEEDS-CHECK\]
- Do not install Eurofly to copy wording, timings, sound files, mission lists or databases. Work from your own written requirements. Keep dated design notes as evidence of independent creation. \[ARCHITECTURAL-INFERENCE\]
- Do not use “Eurofly” in the app name, listing, keywords or screenshots. \[PLAN-DERIVED\]
- IATA and ICAO may hold rights in their code lists; check before commercial use. \[VERIFIED-BY-SEARCH: S22\] notes that their terms were not reviewed by that dataset’s publisher.

### 4.4 Disclaimer copy (show at first run and in About)

**English:** This is a game and a simplified simulation. Do not use it for real flight training, navigation, flight planning or safety decisions. Airport, runway and weather data may be wrong or out of date. Not affiliated with any airline, aircraft maker, aviation authority or other simulator.

**اردو:** یہ ایک گیم اور سادہ سمیولیشن ہے۔ اسے حقیقی پرواز کی تربیت، نیویگیشن، فلائٹ پلاننگ یا حفاظتی فیصلوں کے لیے استعمال نہ کریں۔ ہوائی اڈوں، رن وے اور موسم کا ڈیٹا غلط یا پرانا ہو سکتا ہے۔ اس کا کسی ایئر لائن، طیارہ ساز کمپنی، ہوابازی کے ادارے یا کسی دوسرے سمیولیٹر سے کوئی تعلق نہیں۔

### 4.5 Takedown-prevention checklist

- [ ] Brand name searched on Google Play, the web and trademark registers
- [ ] Every asset has a register row and saved licence
- [ ] Voice consent forms stored
- [ ] Credits screen covers OurAirports (courtesy) and Aviation Weather Center, without implying endorsement
- [ ] Store listing has no competitor names
- [ ] Privacy policy and deletion page are live
- [ ] A contact address for rights complaints is published

## 5. Verification and red-team critique

Thresholds are \[ARCHITECTURAL-INFERENCE\].

### 5.1 Audio latency

- **Failure:** controls feel late on low-RAM or Bluetooth.
- **Automated test:** timestamp input, sound submission and speech start; fail on budget regression.
- **Human test:** wave testers flare and land by ear on speaker, wired and Bluetooth.
- **Block release if:** wired 95th percentile exceeds 120 ms for earcons.

### 5.2 Speech overlap

- **Failure:** game voice talks over TalkBack or Jieshuo, or two game messages collide.
- **Automated test:** fire random event storms at the arbiter; assert one active utterance, bounded queue, no expired speech.
- **Human test:** 20-minute flight with incoming notifications, menus and repeat key, in both readers.
- **Block release if:** any critical alert is lost or inaudible.

### 5.3 Save corruption

- **Failure:** process killed mid-write, failed migration or dataset change destroys a career.
- **Automated test:** kill during writes; corrupt bytes; load fixtures from every old version.
- **Human test:** swipe away, reboot, low storage, update over an old build.
- **Block release if:** any single case loses all snapshots.

### 5.4 Stale or wrong weather

- **Failure:** old METAR presented as live; parser invents calm wind.
- **Automated test:** fixture corpus, random token fuzzing, fake clock across TTL edges and month end.
- **Human test:** airplane mode before and during a flight; tester states whether weather was live.
- **Block release if:** age or simulated status is ever not spoken.

### 5.5 Quota spikes

- **Failure:** a sync loop or abuse uses the daily writes.
- **Automated test:** emulator rule tests; assert writes per flight stay under three; inject quota errors.
- **Human test:** play signed in with the network flapping.
- **Block release if:** a quota error affects offline play or retries in a loop.

### 5.6 Tester churn

- **Failure:** opted-in testers drop below 12 and the 14 days are lost. The 12 tester, 14 day condition is \[VERIFIED-BY-SEARCH: S9\].
- **Automated check:** a dated reminder on days 1, 4, 7, 10 and 14.
- **Human test:** recruit 18 to 20; wave A early playability, wave B language and device spread, wave C release candidate. Waves are \[PLAN-DERIVED\]; their split here is a proposal.
- **Block application if:** fewer than 12 have stayed opted in continuously.

### 5.7 Scope creep

- **Failure:** atlas, economy and multiplayer arrive before the landing works.
- **Automated check:** every task carries a release tag; v1.0 branch rejects other tags.
- **Human test:** weekly ten-minute gate review against section 3.
- **Block start of v1.1 if:** v1.0 exit gates are not all met.

### 5.8 Internal audit pass

| Check | Result |
| --- | --- |
| No copied IP or assets | Only public feature categories used; all patterns, names and sounds are to be original. Legal review not done. |
| Urdu and English parity | Designed, not tested. Urdu TTS availability is the main open risk. |
| Battery and latency on low-RAM | Targets set, nothing measured yet. |
| Match with plan gates | Checked against the summary only; Plan (1).txt not seen. |

Parity rules to add to tests \[ARCHITECTURAL-INFERENCE\]: every text key exists in both languages; layouts mirror for right-to-left but **stereo cues never mirror**; ICAO codes, frequencies, runway numbers and altitudes have their own spoken formatting tests in each language.

## Immediate next actions for Phase 0

1. **Lock the contract (one sitting).** Compare this with Plan (1).txt, decide background audio (default A), leaderboard (default A) and no native code, then write each v1.0 gate as a pass or fail line.
2. **Run an audio and accessibility spike before any simulation code.** On a low-RAM phone and the Galaxy reference device, test Urdu and English TTS, TalkBack and Jieshuo ownership, keyboard keys, earcon latency and, if available, Android 17 screen lock.
3. **Start the slow items now.** Open and verify the Play Console account, reserve the package name, choose an original brand, and begin recruiting 18 to 20 blind testers.

## Sources

- S1: https://www.eurofly.stefankiss.sk/
- S2: https://audiogames.net/db.php?id=Eurofly
- S3: https://forum.audiogames.net/viewtopic.php?id=20778
- S4: https://developer.android.com/blog/posts/google-play-adaptive-quality-standards
- S5: https://developer.android.com/about/versions/17/changes/bg-audio
- S6: https://developer.android.com/about/versions/16/behavior-changes-all
- S7: https://developer.android.com/guide/practices/page-sizes
- S8: https://source.android.com/docs/core/audio/latency/app
- S9: https://support.google.com/googleplay/android-developer/answer/14151465
- S10: https://support.google.com/googleplay/android-developer/answer/13327111
- S11: https://developer.android.com/blog/posts/android-developer-verification-2027
- S12: https://firebase.google.com/docs/projects/billing/firebase-pricing-plans
- S13: https://firebase.google.com/pricing
- S14: https://firebase.google.com/docs/app-check
- S15: https://testbed.aviationweather.gov/data/api/
- S16: https://ourairports.com/help/data-dictionary.html
- S17: https://github.com/davidmegginson/ourairports-data
- S18: https://github.com/aaron-gh/backtalk
- S19: https://github.com/trypsynth/NVGTBridge
- S20: https://ddt.one/en/games/eurofly
- S21: https://learn.microsoft.com/en-us/dotnet/api/android.speech.tts.texttospeech?view=net-android-37.0
- S22: https://datahub.io/core/airport-codes
