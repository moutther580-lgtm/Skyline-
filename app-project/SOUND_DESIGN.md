# Sound design — audio-first, royalty-free real sounds
73 real recorded cues bundled (CC0/CC BY, credits in assets/sounds/),
no Eurofly or copyrighted audio. No fixed cap: add cues per feature.
Teams: engine/airframe, airport/cabin ambience, warnings/GPWS, radio/ATC,
weather, UI/rewards, ground vehicles. Missing honest gaps: Urdu ATC/cabin
voice (TTS now), per-aircraft engine loops, pushback tug/jet bridge.
New sounds only from CC0/CC BY sources (Freesound API), trimmed mono
44.1kHz OGG, provenance recorded before release.

## Looping cockpit soundscape + rewards (Team B)
One-shot cues use SoundPool; continuous layers use one looping MediaPlayer
per channel in SoundPlayer (`setLoop`/`pauseLoops`/`resumeLoops`/`stopLoops`,
fade-out on stop), because SoundPool truncates long samples. In the cockpit
`updateSoundscape()` runs every sim tick with smoothed values: propeller
aircraft loop `propeller_engine_loop.ogg` (volume/rate follow throttle);
jets crossfade `jet_engine_idle.ogg` -> `jet_engine_cruise.ogg` with
throttle; `wind_rush.ogg` volume/rate follow airspeed (silent below 25 kt);
`cabin_ambience.ogg` fades in above 50 ft. Flight pause and app
backgrounding pause the loops; finishing/exiting fades them out. The
two-finger silence gesture stops speech/one-shots only, not the soundscape.
Rewards: `coin_reward.ogg` after a paid landing/mission, `level_up.ogg`
(quiet, it is a 10 s cue) on rank-up and aircraft purchase,
`success_chime.ogg` on repair. Honest gap: `wind_rush.ogg` is an early-pack
cue whose exact per-file credit mapping still needs the final audit noted in
SOUND_PROVENANCE.md; the credited `wind_cockpit.ogg` was not used because
its source recording also contains geese.

## Gameplay wiring loop (sound-design focus)
Audit found only 35 of 73 cues actually played in gameplay; 38 lived
only in the Sound Library. This loop wired the library into the game
(56 of 73 cues now play in gameplay):
- Gate: baggage-cart ramp ambience on entry; each checklist item has
  its own real sound (fuel truck, door closing, seat-belt chime,
  passengers boarding, announcement chime, UI click). Uncheck = click.
- Engine start matches the aircraft: APU + jet spool-up for jets,
  propeller cranking for props (gate start, hangar select, hear-engine).
- Phase sounds: taxi rumble, takeoff roll, cabin chime at cruise
  (seat-belt sign off), seat-belt chime at descent.
- Touchdown sequence: tyres + spoilers + reverse thrust.
- Terrain warning split from GPWS sink/pull-up (different recordings).
- ILS beacon loops only on approach: the audible centreline.
- Radio: static + ATC chatter layer under the tower voice.
- Turns beep the compass, not a generic switch click.
- Weather load is heard: rain, heavy rain on the airframe, thunderstorm.
- Ticket booking: announcement chime with the success cue.
Still library-only, honestly staged: emergency siren / fire alarm (no
fire event in the sim yet), hail / lightning / turbulence (needs sim
weather effects), terrain ambiences (city/desert/mountain/ocean/birds),
generic engine idle/cruise and duplicate flaps/touchdown recordings.

## Sonniss GameAudioGDC (director source, 2026-12-28)
Licence v2.0 checked in full — see SONNISS_GAMEAUDIOGDC.md.
Allowed inside the finished commercial game, modified, no
attribution; NOT allowed as redistributed raw SFX (public repo/ZIP/
sound pack) or AI training. Sonniss cues will be gameplay-only,
never Sound Library standalone plays, raw files gitignored.
Download blocked from this machine (Cloudflare 403, multi-GB
bundle); no Sonniss cue integrated yet, none faked. Existing
73 CC0/CC BY cues remain the shipped set until a bundle part is
downloaded by the team and auditioned.
- Missing-sounds team: pushback_tug, jet_bridge, ground_power_unit
  downloaded (all CC0, credits.csv). Honest: Freesound has no real
  aircraft tug/jetway CC0 recording, so these are close real proxies
  (slow diesel tractor, creaking skywalk bridge, diesel generator),
  labelled truthfully in credits. Wired: GPU at gate entry, jet bridge
  + tug at flight start before engine start. Now 76 ogg, 59 in gameplay.
- Audio audit team (SOUND_AUDIT.md): 73 files measured; 56 fixed in
  place (leading silence trimmed to 5 ms, peaks normalized to about
  -1.5 dB, ambience capped at -12 dB, true float-peak clipping fixed
  incl. button_click_ui at +3.13 dB). jet_bridge gain pass done after.
