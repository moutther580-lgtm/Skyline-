# Awaz Parwaz — Expert Audit 8/16: Sounds

Scope (read-only): `app-project/app/src/main/assets/sounds/` + `content/Content.kt`, with `MainActivity.kt` SoundPlayer checked because it decides how the files are actually loaded/played. Method: file/cue cross-reference, `ffprobe` on all 78 OGGs, decoded-PCM maths, RMS/peak measurement, and waveform cross-correlation between files to detect duplicates/derivatives. No audio was changed. No Eurofly sound was used as a reference or comparison.

## Verdict: NOT release-ready (3 blockers)

1. **License proof is incomplete.** Only 55 of 78 shipped files have a credit row (all CC0). 23 files have no provenance row; 19 of those are measurable derivatives of credited CC0 files, but **4 have no identifiable source at all** (`autopilot_on.ogg`, `brakes.ogg`, `checklist_complete.ogg`, `turn_tick.ogg`). Until those 4 are proven CC0/CC BY (or replaced), the pack cannot honestly be called "CC0/CC BY only", and it cannot be proven Eurofly-free either. No file is named or credited as Eurofly; every credited source is Freesound CC0.
2. **SoundPool is misused for long audio.** All 78 files (619 s total) are pre-decoded into RAM at startup: ~52 MiB of 16-bit PCM. The 4 files of 15 s exceed SoundPool's 1 MB-per-sound decoded limit and are silently truncated. There is no looping, stopping, volume, rate, priority, load-complete check, or release — so engine/wind/ambience cannot work as continuous flight audio, and a 10 s sound, once started, cannot be stopped.
3. **Cue identity is unreliable for a blind player.** 9 pairs of differently-named cues are the same recording (correlation > 0.987), loudness spans 48.7 dB RMS, several sources do not match their cue name (e.g. ILS beacon = Morse SOS; wind cockpit = geese + winter wind), and 3 referenced altitude callouts do not exist.

## 1. Inventory counts

| Item | Count |
|---|---:|
| `SoundCue` entries in `Content.kt` (`soundCues`, lines 86–168) | 81 |
| OGG files in `assets/sounds/` | 78 |
| Referenced cues with a file present | 78 |
| **Referenced but missing** | **3** |
| **Files unreferenced by Content.kt** | **0** |
| Non-audio files also in `assets/sounds/` | 5 (41,679 B) |
| Distinct files actually played outside Sound Library | 8 |
| Files reachable only via Sound Library list | 70 |

- Missing referenced files: `altitude_callout_1000.ogg`, `altitude_callout_500.ogg`, `altitude_callout_100.ogg` (Content.kt lines 109–111). Nothing in the code triggers altitude callouts either, so these are dead cues that play the fallback beep in Sound Library.
- Unreferenced = 0 only because Content.kt lists everything. Functionally, `MainActivity.kt` plays just 8 distinct files in game/UI (`engine_start`, `success`, `failure`, `master_caution`, `autopilot_on`, `gear_moving`, `brakes`, `radio_click`); the other 70 exist only as Sound Library buttons. The flight itself has no engine loop, wind, stall, touchdown, weather, or ambience playback.
- 49 of 81 cue meanings are placeholder text (`"Game sound cue …"`), so Sound Library announces no useful meaning for them. Several names are also mis-cased for TTS (`Apu Start`, `Atc Radio`, `Gpws Warning`, `Button Click Ui`).

## 2. Sizes and format

- Total OGG size: **4,963,661 B = 4.73 MiB**; median file 71.1 KiB; largest `engine_cruise.ogg` 131.5 KiB, then `rain.ogg` 130.3 KiB, `engine_idle.ogg` 127.0 KiB, `wind_rush.ogg` 118.6 KiB; smallest `turn_tick.ogg` 6.7 KiB, `master_caution.ogg` 8.3 KiB. APK size is not a problem; decoded RAM is (below).
- All 78 are Vorbis, **44.1 kHz mono**, bitrates 12–222 kbps. Mono is correct for SoundPool memory but removes any stereo/spatial cueing (left/right traffic, wind side, ILS deviation pan). `atc_radio.ogg` at 12 kbps is audibly degraded and its first ~6.9 s are below −45 dBFS (near-silence before chatter) — useless as an instant cue.
- Durations are suspiciously uniform: 38 files exactly 10.00 s, 9 files 8.00 s, 4 files 15.00 s; median 10.0 s; 67 files > 3 s; only 2 files < 1 s. This is blind first-N-seconds trimming of much longer sources (e.g. `apu_start` source 162 s → 10 s, `cabin_door_close` 97 s → 10 s, `gear_down`/`landing_touchdown` 94 s → 10 s, `reverse_thrust` 140 s → 10 s), not cue editing. Consequences: `switch_click.ogg` is 8.77 s for a click, `button_click_ui`/`button_tap` 2.57 s, `radio_click.ogg` 8 s of radio static, `airport_announcement_chime.ogg` 10 s with a 2.6 s near-silent tail, `stall_warning.ogg` 9.62 s with 2.9 s tail. One-shots must be re-trimmed to the event (target 0.1–3 s, warnings as short loopable patterns).

## 3. Credits / licenses (CC0/CC BY only)

Three conflicting credit sets ship inside `assets/sounds/`:

| File | Entries | Matches shipped files? |
|---|---:|---|
| `credits.csv` (+ `AUDIT_AND_CREDITS.md`, same data) | 58 cues: 55 OK + 3 NOT_FOUND | 55/55 OK rows match a shipped file |
| `CREDITS-sounds.json` / `CREDITS-sounds.md` | 30 | **0** — paths like `airport_ambience/591233_terminal3_wav.ogg` do not exist in the app |
| `README.txt` | — | generic instruction, now stale |

- All 55 credited rows are **CC0** (`creativecommons.org/publicdomain/zero/1.0`), Freesound HQ OGG previews. **No CC BY file is currently credited**, so no attribution duty arises from the credited set — but there is also **no credits screen in the app** (no credit/license text anywhere in Kotlin), which becomes a licence breach the moment any CC BY file is added.
- `credits.csv` NOT_FOUND rows: `turbulence`, `pushback_tug`, `jet_bridge`. Yet `turbulence_rattle.ogg` ships anyway (see derivative table), and pushback/jet-bridge have no cue or file — the audit pack and Content.kt disagree.
- The 23 files with **no credit row**: `autopilot_off`, `autopilot_on`, `brakes`, `button_tap`, `cabin_chime`, `checklist_complete`, `engine_cruise`, `engine_idle`, `engine_start`, `engine_takeoff`, `failure`, `flaps_moving`, `gear_locked`, `gear_moving`, `radio_click`, `rain`, `success`, `terrain_warning`, `thunder`, `touchdown`, `turbulence_rattle`, `turn_tick`, `wind_rush` (all `.ogg`). No OGG metadata tags exist to recover provenance from the files themselves.
- Cross-correlation shows 19 of the 23 are re-trimmed/processed derivatives of credited CC0 files (same start, correlation 0.68–1.00): `autopilot_off←autopilot_disconnect`, `button_tap←button_click_ui`, `cabin_chime←seatbelt_chime`, `engine_cruise←taxi_engine`, `engine_idle←jet_engine_idle`, `engine_start←jet_engine_start`, `engine_takeoff←throttle_takeoff`, `failure←failure_buzz`, `flaps_moving←flaps`, `gear_locked←gear_up`, `gear_moving←gear_down`, `radio_click←radio_static`, `rain←rain_on_aircraft`, `success←success_chime`, `terrain_warning←gpws_warning`, `thunder←thunderstorm`, `touchdown←gear_down`, `turbulence_rattle←jet_engine_cruise`, `wind_rush←mountain_wind`. Correlation is strong evidence, not a licence chain: each still needs a `derived_from` credit row verified against the build/download history before release.
- **Unknown provenance (quarantine/replace): `autopilot_on.ogg`, `brakes.ogg`, `checklist_complete.ogg`, `turn_tick.ogg`.** Two of these are actually used in flight (`autopilot_on`, `brakes`), so this is not theoretical.

### Duplicate recordings under different cue names (correlation > 0.987)

`gear_down` = `landing_touchdown` (1.000, same Freesound #447826 credited twice), `gear_moving` = `touchdown` (1.000), `cabin_chime` = `seatbelt_chime` (0.9999), `button_click_ui` = `button_tap` (0.9995), `autopilot_disconnect` = `autopilot_off` (0.9992), `success` = `success_chime` (0.9978), `failure` = `failure_buzz` (0.9971), `gear_locked` = `gear_up` (0.9915), `flaps` = `flaps_moving` (0.9872). For a blind player, gear-locked sounding identical to gear-up, and touchdown identical to gear-moving, destroys the information the cue exists to carry. Keep one name per recording; record/synthesize genuinely distinct cues for the other meaning (e.g. gear locked = single solid clunk, touchdown = tyre chirp + thump).

### Source/cue mismatches to replace (from `credits.csv` source titles)

`ils_beacon` = "Morse SOS" (wrong signal, and SOS semantics); `wind_cockpit` = "Geese Flying Plus Icy Winter Wind"; `birds_airport` = jungle/forest ambience; `spoilers_airbrake` = truck brakes; `brakes_taxi` = Volvo handbrake turn; `fuel_truck` = diesel van; `baggage_cart` = wooden cart on wood; `splash_water` = horse in water; `crash_impact` = hitting a metal fence; `stall_warning` = fire-alarm panel beep; `cockpit_alarm` = missile-lock warning; `compass_beep` = satellite beeps; `cabin_door_close` = unidentified "Original" (97 s source); `atc_radio`/`boarding_passengers`/`cabin_ambience` contain real PA/radio voices (unintelligible, possibly identifiable people, and they fight the game TTS). Also `jet_engine_start`/`takeoff_roll` are F-16 recordings — wrong aircraft class for a civil sim and likely to mislead engine-state judgement.

## 4. Loudness (measured RMS, dBFS)

Range **−7.6 dB (`propeller_engine_start`) to −56.3 dB (`switch_click`)** — a 48.7 dB spread with no normalisation. Critical cues are among the quietest: `master_caution` −36.7 dB RMS / −25.1 peak (the only in-flight warning sound actually played), `turn_tick` −31.6/−22.8, `gpws_warning` −30.2, `terrain_warning` −30.5, `stall_warning` −25.4, while UI clicks sit at −10.2 dB and several files peak above 0 dBFS on decode (`button_click_ui`/`button_tap` +3.0, `radio_click`/`radio_static` +2.9, `engine_idle` +2.7) i.e. clipping. Also near-inaudible: `hail` −53.9, `emergency_siren` −50.2, `baggage_cart` −45.5, `flaps`/`flaps_moving` −34.5, `reverse_thrust` −34.3, `takeoff_roll` −35.1. Fix: loudness-normalise by class (warnings loudest, then confirmations, then ambience), true-peak ceiling −1 dBTP, and verify on a phone speaker, not only headphones.

## 5. SoundPool limits vs current loader (`MainActivity.kt` SoundPlayer, ~lines 64–82)

Android SoundPool pre-decodes to 16-bit PCM and **truncates each sound at 1 MB decoded** (≈11.9 s at 44.1 kHz mono; ≈5.6 s stereo). Current state:

- **Truncated:** `engine_cruise`, `engine_idle`, `rain`, `wind_rush` (15 s = 1.26 MiB decoded each) lose their last ~3 s in SoundPool. The other 74 fit individually (10 s mono = 0.84 MiB).
- **RAM:** loading all 78 at startup pre-decodes 619 s ≈ **52 MiB PCM** (plus overhead) before the first screen, on every launch, including 70 library-only sounds. Low-end phones will jank/OOM; decode time also delays first sound.
- **Loads non-audio:** `assets.list("sounds")` feeds all 83 entries to `pool.load`, including the 5 credit/README text files; failures are swallowed by empty `catch`, and a failed load stores id 0 which `play()` then treats as valid (silent no-op, no beep fallback).
- **No load-complete handling:** `play()` before async decode finishes is silently dropped — the "Test voice and sound" button can appear broken on first launch.
- **No stream control:** `play(id,1,1,1,0,1f)` always — loop=0 (engine/wind/ambience play once and stop), priority always 1 (a warning can be stolen by ambience when the 8 streams fill), volume/rate fixed (no throttle→pitch/volume, no speed→wind, no ducking under TTS), stream id discarded (nothing can be stopped/paused — tapping several 10 s library sounds stacks unstoppable audio), no `release()` (leak on activity recreation), `AssetFileDescriptor` never closed.
- **Wrong-sound bugs:** autopilot toggle plays `autopilot_on.ogg` for both ON and OFF (lines 400, 441); gear up/down both play `gear_moving`; brakes plays an 8 s file. `ToneGenerator` fallback beep masks missing files instead of surfacing them in testing.
- Audio attributes set only `USAGE_GAME` with no content type; no audio-focus handling, so calls/other apps will fight the sim.

## 6. Exact fixes (in order)

**P0 — licence & honesty**
1. Quarantine `autopilot_on`, `brakes`, `checklist_complete`, `turn_tick`: find source proof or replace with documented CC0/CC BY (or own synthesis, labelled synthesized). Do not ship them unprovenanced.
2. One manifest only (e.g. `sounds-manifest.csv` outside `assets/sounds/`, generated into an in-app Credits screen): columns `file,cue,source_id,source_url,author,license,derived_from,edit,sha256`. Add the 19 `derived_from` rows above after verifying against download history; delete stale `CREDITS-sounds.json/.md` (30 entries, 0 shipped) and move `AUDIT_AND_CREDITS.md`/`credits.csv`/`README.txt` out of `assets/sounds/` so the loader and APK stop carrying docs as pseudo-sounds.
3. Altitude callouts: delete the 3 dead cues and speak callouts with the existing TTS at 1000/500/100 ft thresholds (better: localised, no licence risk), or add own-recorded files + trigger code. Remove the beep fallback in debug builds so missing files fail loudly in tests.

**P1 — playback architecture**
4. Split audio: SoundPool only for short one-shots/warnings (trim to ≤3 s, warnings 1–2 s loopable); engine/wind/rain/ambience loops via MediaPlayer/ExoPlayer (streamed, crossfaded) or AudioTrack synthesis. Never preload all 78; load per phase (gate/cockpit/library) and `unload` on exit. Budget: ≤8 MiB decoded PCM resident.
5. Loader: filter `name.endsWith(".ogg")`, close AFDs, `setOnLoadCompleteListener` + ready-set before `play`, check `load() != 0`, keep `streamId` map with `stop/pause/setVolume/setRate`, priorities warnings > confirmations > ambience, `release()` in `onDestroy`/`DisposableEffect`, audio-focus request + ducking under TTS.
6. Wire the flight soundscape: engine loop pitch/volume from throttle/RPM, wind from airspeed, stall/GPWS/overspeed looping warnings until condition clears, gear/flaps/touchdown/brakes/reverse one-shots, autopilot on/off distinct sounds, turn tick + compass beep, weather ambience from weather state. Fix autopilot-off and gear up/down sounds.

**P2 — cue quality**
7. De-duplicate the 9 identical pairs; replace the mismatched sources listed in §3; re-trim every one-shot to its event with 5–10 ms fades; make loops seamless (equal-power crossfade, check loop point by ear + waveform).
8. Normalise by class (suggested integrated targets: warnings −14 LUFS, confirmations/UI −18, one-shot effects −20, ambience/loops −26; ceiling −1 dBTP), then re-measure and record RMS/peak in the manifest.
9. Rewrite the 49 placeholder meanings and fix TTS casing (APU, ATC, GPWS, UI); Sound Library should also announce duration and stop the previous sound when a new one is tapped.

**Acceptance tests (automatable)**
- Script asserts: every `soundCues` file exists; every `.ogg` is referenced; every `.ogg` has exactly one manifest row with CC0/CC BY licence and sha256 match; no two files correlate > 0.95 unless whitelisted as intentional variants; one-shots ≤3 s and ≤1 MB decoded; RMS within ±3 dB of class target; peak ≤ −1 dBFS; lead silence ≤100 ms. Run in CI on every sound change.
- On-device: cold-start first sound < 1 s after tap; 8+ simultaneous cues never steal a warning; leaving cockpit stops all loops; TalkBack + game TTS remain intelligible over ambience (ducking verified).

## Appendix — all 78 files (duration, size, RMS, credit)

| File | s | KiB | RMS dBFS | Credit |
|---|---:|---:|---:|---|
| airport_ambience.ogg | 10.00 | 60.1 | -23.7 | CC0 #591234 ToXXuS |
| airport_announcement_chime.ogg | 10.00 | 45.7 | -18.8 | CC0 #816010 melliug |
| applause_passengers.ogg | 10.00 | 105.5 | -30.8 | CC0 #324891 deleted_user_2104797 |
| apu_start.ogg | 10.00 | 84.4 | -31.9 | CC0 #704945 C-V |
| atc_radio.ogg | 10.00 | 15.3 | -26.3 | CC0 #243069 deleted_user_2906614 |
| autopilot_disconnect.ogg | 1.37 | 9.1 | -8.3 | CC0 #203539 KIZILSUNGUR |
| autopilot_off.ogg | 1.37 | 9.7 | -8.3 | **NO CREDIT ROW** |
| autopilot_on.ogg | 4.53 | 40.1 | -15.9 | **NO CREDIT ROW** |
| baggage_cart.ogg | 10.00 | 82.6 | -45.5 | CC0 #518790 Sonicquinn |
| birds_airport.ogg | 10.00 | 89.5 | -25.8 | CC0 #644989 seventhsamurai |
| boarding_passengers.ogg | 10.00 | 85.2 | -28.9 | CC0 #404961 kyles |
| brakes.ogg | 8.00 | 71.7 | -33.7 | **NO CREDIT ROW** |
| brakes_taxi.ogg | 10.00 | 84.4 | -26.3 | CC0 #76804 audible-edge |
| button_click_ui.ogg | 2.57 | 15.2 | -10.2 | CC0 #343002 ZenithInfinitiveStudios |
| button_tap.ogg | 2.57 | 16.2 | -10.2 | **NO CREDIT ROW** |
| cabin_ambience.ogg | 10.00 | 83.1 | -16.3 | CC0 #868886 SMKoski02 |
| cabin_chime.ogg | 5.03 | 11.4 | -9.1 | **NO CREDIT ROW** |
| cabin_door_close.ogg | 10.00 | 75.7 | -36.3 | CC0 #798338 AlienXXX |
| checklist_complete.ogg | 2.42 | 20.0 | -23.5 | **NO CREDIT ROW** |
| city_ambience.ogg | 10.00 | 84.5 | -29.5 | CC0 #689715 felix.blume |
| cockpit_alarm.ogg | 3.68 | 25.3 | -19.2 | CC0 #882940 Qvantor |
| coin_reward.ogg | 1.89 | 16.6 | -21.0 | CC0 #883410 SignatureSoundsOrg |
| compass_beep.ogg | 8.10 | 56.6 | -18.6 | CC0 #883520 Qvantor |
| crash_impact.ogg | 10.00 | 66.8 | -25.2 | CC0 #724194 KVV_Audio |
| desert_wind.ogg | 10.00 | 80.1 | -30.4 | CC0 #697217 dhallcomposer |
| emergency_siren.ogg | 10.00 | 80.6 | -50.2 | CC0 #834507 RutgerMuller |
| engine_cruise.ogg | 15.00 | 131.5 | -22.3 | **NO CREDIT ROW** |
| engine_idle.ogg | 15.00 | 127.0 | -9.1 | **NO CREDIT ROW** |
| engine_start.ogg | 8.00 | 68.0 | -18.9 | **NO CREDIT ROW** |
| engine_takeoff.ogg | 8.00 | 63.8 | -14.7 | **NO CREDIT ROW** |
| failure.ogg | 2.43 | 27.1 | -20.4 | **NO CREDIT ROW** |
| failure_buzz.ogg | 2.43 | 25.2 | -20.4 | CC0 #881277 Qvantor |
| fire_alarm.ogg | 10.00 | 90.7 | -31.9 | CC0 #438205 craigsmith |
| flaps.ogg | 4.10 | 33.5 | -34.5 | CC0 #425274 77Pacer |
| flaps_moving.ogg | 4.10 | 37.0 | -34.5 | **NO CREDIT ROW** |
| fuel_truck.ogg | 10.00 | 86.7 | -13.2 | CC0 #453993 kyles |
| gear_down.ogg | 10.00 | 68.8 | -17.5 | CC0 #447826 courter |
| gear_locked.ogg | 4.01 | 23.4 | -10.8 | **NO CREDIT ROW** |
| gear_moving.ogg | 8.00 | 56.1 | -18.9 | **NO CREDIT ROW** |
| gear_up.ogg | 4.01 | 22.6 | -10.8 | CC0 #425273 77Pacer |
| gpws_warning.ogg | 9.41 | 81.3 | -30.2 | CC0 #412197 OutofPhaze |
| hail.ogg | 10.00 | 75.2 | -53.9 | CC0 #201595 vumseplutten1709 |
| ils_beacon.ogg | 1.92 | 13.1 | -10.9 | CC0 #54847 Izkhanilov |
| jet_engine_cruise.ogg | 10.00 | 80.0 | -22.7 | CC0 #806562 marc.om |
| jet_engine_idle.ogg | 10.00 | 83.8 | -9.4 | CC0 #333104 wmquincy101 |
| jet_engine_start.ogg | 10.00 | 79.2 | -19.4 | CC0 #322178 ikbenraar |
| landing_touchdown.ogg | 10.00 | 68.8 | -17.5 | CC0 #447826 courter |
| level_up.ogg | 10.00 | 70.6 | -17.8 | CC0 #156447 BustedEarLobes |
| lightning.ogg | 10.00 | 81.6 | -25.9 | CC0 #361772 kingsrow |
| master_caution.ogg | 0.88 | 8.3 | -36.7 | CC0 #784980 SoundsofTheMachine |
| mountain_wind.ogg | 10.00 | 78.6 | -34.8 | CC0 #877968 Qvantor |
| ocean_coast.ogg | 10.00 | 81.3 | -13.0 | CC0 #427086 Black_River_Phonogram |
| overspeed_warning.ogg | 10.00 | 81.9 | -26.6 | CC0 #789602 Optimus97 |
| propeller_engine_loop.ogg | 4.00 | 36.9 | -9.7 | CC0 #607776 TheRandomSoundByte2637 |
| propeller_engine_start.ogg | 4.00 | 33.5 | -7.6 | CC0 #737571 TheRandomSoundByte2637 |
| radio_click.ogg | 8.00 | 58.9 | -11.3 | **NO CREDIT ROW** |
| radio_static.ogg | 10.00 | 76.3 | -12.1 | CC0 #759967 LukaCafuka |
| rain.ogg | 15.00 | 130.3 | -27.3 | **NO CREDIT ROW** |
| rain_on_aircraft.ogg | 10.00 | 86.1 | -28.0 | CC0 #685745 tapochqa |
| reverse_thrust.ogg | 10.00 | 75.4 | -34.3 | CC0 #315661 Hoscalegeek |
| seatbelt_chime.ogg | 5.03 | 11.6 | -9.1 | CC0 #845146 Sadiquecat |
| splash_water.ogg | 10.00 | 85.0 | -27.2 | CC0 #479696 craigsmith |
| spoilers_airbrake.ogg | 10.00 | 84.5 | -23.3 | CC0 #192170 KnapfordMaster98 |
| stall_warning.ogg | 9.62 | 83.8 | -25.4 | CC0 #874697 loganzsound |
| success.ogg | 4.27 | 38.7 | -25.8 | **NO CREDIT ROW** |
| success_chime.ogg | 4.27 | 35.5 | -25.8 | CC0 #878597 Qvantor |
| switch_click.ogg | 8.77 | 48.1 | -56.3 | CC0 #877305 loganzsound |
| takeoff_roll.ogg | 10.00 | 78.9 | -35.1 | CC0 #275990 Sandermotions |
| taxi_engine.ogg | 10.00 | 84.6 | -23.4 | CC0 #504722 flood-mix |
| terrain_warning.ogg | 8.00 | 69.1 | -30.5 | **NO CREDIT ROW** |
| throttle_takeoff.ogg | 10.00 | 77.6 | -14.9 | CC0 #758194 freemaster2 |
| thunder.ogg | 8.00 | 74.9 | -15.6 | **NO CREDIT ROW** |
| thunderstorm.ogg | 10.00 | 85.6 | -16.4 | CC0 #243776 bastipictures |
| touchdown.ogg | 8.00 | 56.1 | -18.9 | **NO CREDIT ROW** |
| turbulence_rattle.ogg | 8.00 | 65.3 | -25.1 | **NO CREDIT ROW** |
| turn_tick.ogg | 0.25 | 6.7 | -31.6 | **NO CREDIT ROW** |
| wind_cockpit.ogg | 10.00 | 84.4 | -27.9 | CC0 #551448 kvgarlic |
| wind_rush.ogg | 15.00 | 118.6 | -33.9 | **NO CREDIT ROW** |
