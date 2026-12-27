# Awaz Parwaz development loop
Original audio-first flight simulator. Guest mode always works; local account and optional Firebase account are available.
Labeling: headings, labelled 56dp buttons, TalkBack menus, gesture cockpit with game voice.
Sounds: 73 OGG cues in assets/sounds with credits; no Eurofly assets.
GitHub issue: push to moutther580-lgtm/Sky-voice- returns 403 Resource not accessible by integration. The Muse GitHub app is not selected for that repository, so Actions cannot build APK until owner selects Sky-voice- in GitHub app settings. Binary OGG files also need ZIP upload route; text push alone would make beep-fallback APK.

## Loop: labeling, provenance, career, atlas, weather, triple-tap, PIN
1. Labeling: BigButton now exposes role, stateDescription and selected state.
   Language, planning/atlas filters, departure/destination, hangar aircraft,
   gate checklist, drawer current item and cockpit gear/brakes/autopilot/
   pause/mode buttons announce their state. Weather, airport counts, career
   coins, checklist progress, flight report and cockpit warnings are live
   regions. Gesture area description lists the full gesture set.
2. Sound provenance: 5 files with no credit record removed from the app
   (autopilot_on, autopilot_off, brakes, checklist_complete, turn_tick) and
   replaced with credited CC0 files. See SOUND_PROVENANCE.md. 73 OGG remain.
3. Career rewards: selecting a mission stores it as active; its rewardCoins
   are paid once, only after a PARKED landing on the mission route, and the
   mission is then marked completed. Crash/gate finish pays no mission reward.
4. Atlas limit: silent 60-airport cap replaced with paging — "Showing X of Y"
   plus a Show more button (+60) until the end-of-list message.
5. Weather tagging: weather is tagged with destination code and load time.
   Changing destination warns that shown weather is for the old airport until
   reloaded; route summary uses the same tag.
6. Triple tap: taps are counted in a 650 ms window before dispatch, so
   single = status, double = confirm, triple = repeat last announcement.
   Previously the second tap fired double-tap and triple tap never repeated.
   Two-finger hold now toggles pause/resume.
7. PIN bypass: sign-up can no longer overwrite an existing account's PIN
   (same-name sign-up was a bypass). PIN fields are digits-only, max 12,
   numeric password keyboard. Five wrong PINs lock sign-in for 60 seconds.
   Sign-out no longer silently becomes guest, and setupDone alone no longer
   skips sign-in on launch; guest entry stays explicit.
8. Compile-risk fix: removed non-existent foundation.lazy.Column/items
   imports and LazyListScope item{} blocks inside plain Column lists.

## Loop: sim/career/airports/weather audit
1. Career settlement: income and mission reward now need a touchdown
   within 10 km of the destination (`SimEngine.landedAtDestination`),
   not PARKED alone — a gentle landing anywhere used to pay. Touchdown
   event/mistakes name a landing away from destination; report explains
   no income. Active mission is kept for retry after crash/far landing
   instead of silently clearing; completed-mission reselect says no
   second reward. Cockpit finish is idempotent.
2. Fuel: loaded for the route at cruise burn + 35% reserve (min 1 hour
   full-throttle) instead of a fixed 6-hour tank that made long career
   routes (e.g. Lahore-London) impossible in every aircraft. Planning
   announces distance, estimated cruise minutes and fuel note.
3. Sim hardening: NaN/Infinity tick and control inputs ignored;
   landing score uses stall speed at touchdown, not later flap setting;
   gentle touchdown below 500 ft is a landing anywhere (reward gated
   separately) instead of a phase-dependent crash.
4. Airports: first 10 Pakistan airports gained provinces (Punjab search
   now finds LYP/LHE/MUX/SKT); Central Asia region added; search matches
   every word across fields ("lahore punjab"); antipodal distance
   clamped against NaN.
5. Weather: fetch validates coordinates, bounds the response body to
   64 KB, drops out-of-range fields, parses exponent numbers. Planning
   captures the destination before fetching and cancels a superseded
   fetch, so weather can no longer be tagged with a newly chosen
   destination or overwritten by a slower older reply.
6. Tests: CoreTest expanded (airport data/search/antipodal, weather
   determinism + invalid coords, career content, NaN inputs, far
   landing parks without completing route, route fuel, autopilot
   lands at destination). No local Java/Kotlin in this environment:
   compile + tests still need GitHub Actions or a JDK 17 machine.
   Python replica of SimCore verified: autopilot touchdown 0.2-1.4 km
   from destination across aircraft; Atlantic/Gulf/Sea missions now
   park with reserve fuel left.

## Loop 2026-12-28 (teams linked)
- Team A compile/QA, Team B sounds/features, Team C accessibility/production audits.
- SoundPlayer: load-complete pending queue (first-play fix), preload 27 cues.
- Cockpit event sounds: stall/overspeed/GPWS/touchdown/crash/takeoff/parked/fuel distinct cues; warning reset.
- Buttons mode: throttle/pitch/turn/flaps sounds; gear up/down distinct.
- Drawer gestures disabled on setup/login/create-account (no account bypass).
- Firebase guest persist; signOut/delete via auth(); email/password validation.
- App icon vector added + manifest icon.
- Remaining: targetSdk 35/36 + AGP upgrade, signing/AAB, Gradle wrapper, privacy URL, device TalkBack test, GitHub push/APK (403).

## Loop 2026-12-28: Human Craft team (anti-generic polish)
Owner added a team role: the app must not look or sound AI-generic.
HUMAN_CRAFT.md defines the team (voice writer, blind-pilot reviewer,
sound editor's ear, copy editor, local ear), its rules, banned
marketing voice, and a per-loop release gate. It reviews every other
team's output and can send work back. It is a review function, not a
claim of outside human testing; real blind-pilot feedback is still
required before Play Store.
First pass fixes:
- 49 Sound Library descriptions were template text ("Game sound cue
  apu start"); all rewritten individually (what/when/what to do).
  APU/ATC/GPWS names fixed. Altitude callouts now disclose chime +
  spoken number.
- 8 Flying School lessons rewritten: instructor voice, varied length,
  concrete mistakes, Faisalabad-Lahore first hop. Gesture facts kept.
- Splash marketing line ("Your journey begins now...") replaced with
  what the app is and where a new pilot starts.
- Cabin report and tower radio are phase-aware (gate/taxi/climb/
  cruise/approach/parked...) instead of one canned line each.
  Co-pilot advice now speaks actual speed/altitude/distance numbers.
- Missions gained briefing lines, heard in the button description and
  on selection. Aircraft descriptions and gate checklist rewritten
  as crew language.
- README/strings header corrected to current truth: English only,
  My Account first + Admin second, ~3,350 airports, 73 sounds, no
  APK built yet (GitHub 403).

## Loop 2026-12-28: Sonniss GameAudioGDC licence
Director supplied Sonniss archive link. Licence v2.0 read in full:
commercial game use allowed, modify, no attribution, lifetime;
raw redistribution as SFX and AI training prohibited. Binding
rules + target cue list in SONNISS_GAMEAUDIOGDC.md; sonniss-raw/
gitignored; Sonniss cues gameplay-only, never Sound Library.
Download blocked here (Cloudflare 403, 7.47 GB 2026 bundle), so
no cue integrated or faked this loop; shipped set remains the
73 CC0/CC BY cues.
- Sound-design loop: gameplay cues 35 -> 59 of 76 ogg (gate checklist
  per-item sounds, aircraft-matched engine start, phase sounds,
  touchdown sequence, ILS approach loop, radio layers, weather heard,
  pushback/jet-bridge/GPU added CC0 proxies, full loudness/silence
  audit SOUND_AUDIT.md). Still library-only: emergency/fire, hail/
  lightning/turbulence, terrain ambiences, generic/duplicates.

## Loop: flight feeling / ATC / engine / lights
Original tower sequence with readback, 8-light panel with phase checklist, engine/APU start-shutdown + gauges, turbulence/buffet/G/ground-bump feeling, rotate + altitude callouts. See FLIGHT_FEELING_ATC_LIGHTS.md.

## Loop 2026-12-28: gameplay simulation + sound-design check
Flew the sim in simulation (autopilot all 4 aircraft + long routes,
manual, stall, overspeed dive, gear-up, idle/taxi) with real cockpit
timing and measured cue durations. Found and fixed: touchdown playing
GPWS and crash playing touchdown sequence (contains() order), phase
changes sounding like master caution, applause twice, same-tick speech
flushing itself, 8-10 s cues overlapping to 10 streams (now capped/
sequenced/prioritised, peak 4), jet mix getting quieter with throttle
(measured loudness rebalance), ILS loop event-dependent, ducking
restore race, silence gesture pausing pool, engine loops ignoring
engines-off. Report: GAMEPLAY_SIMULATION_TEST.md.
