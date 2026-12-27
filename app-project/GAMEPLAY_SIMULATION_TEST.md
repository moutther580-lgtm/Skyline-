# Gameplay simulation test + sound-design check (2026-12-28)

Director asked: play the game properly, manage it, then check the sound
designing. No Java/Android SDK on this machine, so the flight model was
ported faithfully to a script (SimCore physics/autopilot/warnings/phases)
and flown with the cockpit's real timing: `tick(2.0)` every 500 ms real
time (x4 acceleration), events mapped through the cockpit cue logic, cue
durations measured with ffprobe. This checks gameplay flow and sound
behaviour; it does not replace listening on a phone with TalkBack.

## Flights flown

| Scenario | Result | Score | Real time |
|---|---|---|---|
| Autopilot Trainer Faisalabad->Lahore | PARKED at dest (0.23 km) | 93 | 9.3 min |
| Autopilot Turboprop Faisalabad->Lahore | PARKED (0.51 km) | 93 | 5.7 min |
| Autopilot Regional Jet Faisalabad->Lahore | PARKED (1.14 km) | 93 | 3.8 min |
| Autopilot Airliner Faisalabad->Lahore | PARKED (1.43 km) | 93 | 3.4 min |
| Autopilot Turboprop Lahore->Karachi | PARKED | 93 | 35.8 min |
| Autopilot Regional Jet Lahore->Dubai | PARKED | 93 | 45.1 min |
| Autopilot Airliner Lahore->London | PARKED | 93 | 124.6 min |
| Manual scripted Trainer Faisalabad->Lahore | PARKED (2.32 km), 1 stall | 83 | 17.5 min |
| Stall, nose up, power off | CRASHED (hard impact) | 0 | - |
| Overspeed dive, Regional Jet | CRASHED (gear up) | 0 | - |
| Gear-up approach | CRASHED (gear up), gear warnings heard | 0 | - |
| Idle at gate / ground roll no rotate | GATE / TAKEOFF, no false events | - | - |

Gameplay verdict: autopilot completes every route in every aircraft,
manual flight is flyable, warnings/crash paths trigger correctly.
Note: autopilot skips TAXI (speed jumps past it in one 2 s tick), and
rollout-to-parked takes about 1 real second, so touchdown sounds and
applause land almost together (now sequenced, see below).

## Sound bugs found by simulation (all fixed)

1. **Touchdown played GPWS, crash played touchdown.** Cue mapping used
   `contains()` in the wrong order: the touchdown event text contains
   "sink ... feet per minute", so it matched the sink-rate GPWS cue and
   the touchdown/spoilers/reverse sequence never played on a good
   landing. A gear-up crash ("Landed with gear up") matched "landed"
   and played the touchdown sequence instead of crash impact.
   Fix: exact-prefix mapping (Touchdown/Crashed/Airborne/Parked/Phase)
   before any contains() warning checks.
2. **Normal phase changes sounded like a caution.** Climb, approach and
   landing fell through to master_caution; applause played twice
   (Parked event + Phase: parked). Fix: phase-specific cues or speech
   only, applause once, delayed 1.2 s past the touchdown sequence.
3. **Speech cut itself off.** Several events in one tick were each spoken
   with QUEUE_FLUSH, so only the last was heard (Airborne + Phase +
   Tower). Fix: warnings joined into one utterance first, then info.
4. **Long recordings buried everything.** Most cues are 8-10 s files;
   switch_click (8.77 s) played on every pitch/turn press, stall warning
   (9.62 s) repeated every 2.5 real seconds, radio played static + ATC
   voice recording + click + TTS together. Overspeed dive reached 10
   overlapping one-shots, past SoundPool's 8 streams.
   Fix: `SoundPlayer.play(file, volume, maxMs, delayMs, priority)` caps
   cues with a 150 ms fade-out, sequences touchdown -> spoilers ->
   reverse thrust, warnings get stream priority 3. Re-simulation peak
   overlap: 10 -> 4 (the intentional touchdown sequence), stall 5 -> 2.
   Throttle-up button no longer plays a 9.6 s takeoff recording over
   the engine loop; the loop itself is the power cue.
5. **Jet got quieter as it throttled up.** Measured loudness:
   jet_engine_idle mean -13.5 dB vs jet_engine_cruise -22.7 dB, so the
   old crossfade reduced total loudness with power. Wind (-25.7 dB) and
   drag (-27.8 dB) loops were too quiet to work as speed/config cues,
   ILS beacon (-10.9 dB) was too loud at 0.35, and summed loop volume
   could reach 1.12-1.15 (clipping). Fix: gains rebalanced from
   measured mean/peak (see SOUND_BALANCE.md), summed peak under ~0.85.
6. **ILS loop only updated when an event fired**, and stopped at
   LANDING. Fix: driven every soundscape tick in APPROACH and LANDING.
7. **Ducking restore race:** back-to-back warnings let an earlier timer
   un-duck loops under newer speech. Fix: cancel previous restore.
8. **Silence gesture** used pool.autoPause() with no resume. Fix: stop
   tracked streams, pause+resume so later cues still play.
9. Engine loops now respect engines off (shutdown actually goes quiet).

## Honest gaps

- Not listened to on a device; balance is from measured loudness and
  simulation, TalkBack + speaker/headphone check still required.
- Local compile/APK test not run (no Java/Android SDK); first build is
  GitHub Actions, push still blocked (403).
- Sonniss cues still not integrated (bundle download pending); no
  Eurofly sound used. Current set is credited CC0/CC BY recordings.
