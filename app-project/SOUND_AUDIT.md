# Awaz Parwaz — Sound Audit (technical, metadata only)
Date: 2026-12-28 (Asia/Karachi). Scope: the 73 existing `.ogg` files in `app/src/main/assets/sounds/` at audit start. No code edited, no sound file added or deleted by this audit, no ZIP rebuilt. I cannot listen to the files; content judgements below are only from duration/peak/silence metadata.
## Method and rules applied
- Measured every file with `ffprobe` (codec, sample rate, channels, duration) and `ffmpeg volumedetect` (peak/mean dB), plus decoded-PCM analysis for leading silence (first sample above -50 dBFS) and true float peak.
- Trimmed leading silence only when >50 ms, keeping 5 ms (`atrim` + `asetpts`). Trailing silence was NOT trimmed (not in instructions), only reported.
- Normalized peak to about -1.5 dB only when peak was below -6 dB or above -0.3 dB, using `volume` filter, re-encoding mono 44.1 kHz OGG Vorbis q4 (`libvorbis -q:a 4`). Files with no defect were left byte-identical.
- Ambience set (by filename): airport_ambience, birds_airport, boarding_passengers, cabin_ambience, city_ambience, desert_wind, hail, mountain_wind, ocean_coast, rain, rain_on_aircraft, thunderstorm, wind_cockpit, wind_rush, radio_static. Ambience was never boosted above a -12 dB peak: ambience below -12.5 dB was boosted only to about -12 dB, ambience already between -12 and -6 dB was not boosted. Ambience that was clipping (> -0.3 dB) was reduced to about -1.5 dB rather than forced down to -12 dB, to avoid making it inaudible; this is the one interpretation call in this audit.
- Loops/ambience duration was not changed except leading-silence trim.
- Important find: `volumedetect` caps at 0.0 dB, but several Vorbis files decode to true float peaks above 0 dBFS (up to +3.13 dB, button_click_ui). After the first pass 11 files still had float peak above -0.3 dB, so a second pass applied extra gain to bring them to about -1.5 dB float peak. Final check: no file in the 73 has float peak above -0.3 dB and none has leading silence >50 ms at -50 dBFS.

## Summary counts
| Item | Count |
|---|---|
| Files audited (at start) | 73 |
| Format before: Vorbis, mono, 44100 Hz | 73 |
| Duration exactly 10.000 s | 38 |
| Duration exactly 8.000 s | 8 |
| Duration exactly 15.000 s | 4 |
| Peak below -6 dB (volumedetect, before) | 33 |
| Peak above -0.3 dB (volumedetect, before) | 18 |
| Leading silence >50 ms (before) | 26 |
| Files changed in place | 56 |
|   trim only | 12 |
|   gain only | 30 |
|   trim + gain | 14 |
| Files left alone (byte-identical) | 17 |
| Ambience boosted to about -12 dB cap (city_ambience, desert_wind, hail) | 3 |
| Second-pass extra gain for true float peak > -0.3 dB | 11 |
| Final ffprobe decode OK | 73 |
| Final float peak above -0.3 dB | 0 |
| Final leading silence >50 ms | 0 |
| Fully silent files | 0 |

## Files changed and why (56)
Backup: originals of exactly these 56 files were copied before editing to `/tmp/awaz-parwaz-sound-backup-2026-12-28/` (ephemeral /tmp; the list below with SHA-256 prefixes is the durable backup list). Peak = volumedetect dB; lead = leading silence ms at -50 dBFS.

| File | Duration before→after (s) | Peak before→after (dB) | Lead before→after (ms) | Total gain (dB) | Why |
|---|---|---|---|---|---|
| applause_passengers.ogg | 10.000→9.763 | -7.1→-1.6 | 242.2→3.7 | +5.60 | leading silence 242.2ms trimmed to 5ms; peak -7.1dB normalized +5.6dB to about -1.5dB |
| atc_radio.ogg | 10.000→3.159 | -0.0→-0.5 | 6846.5→4.5 | -1.50 | leading silence 6846.5ms trimmed to 5ms; peak -0.0dB normalized -1.5dB to about -1.5dB |
| baggage_cart.ogg | 10.000→9.864 | -27.6→-1.7 | 141.0→0.0 | +26.10 | leading silence 141.0ms trimmed to 5ms; peak -27.6dB normalized +26.1dB to about -1.5dB |
| birds_airport.ogg | 10.000→9.712 | -1.9→-2.1 | 292.5→5.0 | +0.00 | leading silence 292.5ms trimmed to 5ms |
| brakes_taxi.ogg | 10.000→9.941 | -5.0→-4.5 | 64.2→5.0 | +0.00 | leading silence 64.2ms trimmed to 5ms |
| button_click_ui.ogg | 2.568→2.568 | 0.0→-1.2 | 0.0→0.0 | -4.57 | peak 0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 1.57dB (volumedetect capped at 0.0), extra -3.07dB to about -1.5dB |
| button_tap.ogg | 2.568→2.568 | 0.0→-1.6 | 0.0→0.0 | -4.66 | peak 0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 1.66dB (volumedetect capped at 0.0), extra -3.16dB to about -1.5dB |
| cabin_ambience.ogg | 10.000→10.000 | -0.2→-1.3 | 0.6→0.6 | -1.30 | ambience clipping peak -0.2dB reduced -1.3dB to about -1.5dB |
| cabin_chime.ogg | 5.033→5.033 | 0.0→-1.0 | 0.0→0.0 | -1.50 | peak 0.0dB normalized -1.5dB to about -1.5dB |
| cabin_door_close.ogg | 10.000→10.000 | -21.0→-1.6 | 1.8→0.5 | +19.50 | peak -21.0dB normalized +19.5dB to about -1.5dB |
| city_ambience.ogg | 10.000→10.000 | -16.7→-12.2 | 18.6→13.7 | +4.70 | ambience peak -16.7dB boosted +4.7dB to about -12dB cap |
| cockpit_alarm.ogg | 3.677→3.677 | -11.4→-1.8 | 0.0→0.0 | +9.90 | peak -11.4dB normalized +9.9dB to about -1.5dB |
| compass_beep.ogg | 8.099→8.099 | -9.8→-1.3 | 1.2→1.0 | +8.30 | peak -9.8dB normalized +8.3dB to about -1.5dB |
| crash_impact.ogg | 10.000→9.837 | -0.0→-2.2 | 167.6→5.0 | -1.50 | leading silence 167.6ms trimmed to 5ms; peak -0.0dB normalized -1.5dB to about -1.5dB |
| desert_wind.ogg | 10.000→10.000 | -18.2→-12.0 | 0.0→0.0 | +6.20 | ambience peak -18.2dB boosted +6.2dB to about -12dB cap |
| emergency_siren.ogg | 10.000→9.952 | -34.9→-1.3 | 52.7→0.9 | +33.40 | leading silence 52.7ms trimmed to 5ms; peak -34.9dB normalized +33.4dB to about -1.5dB |
| engine_cruise.ogg | 15.000→15.000 | -8.3→-1.4 | 0.0→0.0 | +6.80 | peak -8.3dB normalized +6.8dB to about -1.5dB |
| engine_idle.ogg | 15.000→14.905 | 0.0→-1.4 | 99.8→5.0 | -4.23 | leading silence 99.8ms trimmed to 5ms; peak 0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 1.23dB (volumedetect capped at 0.0), extra -2.73dB to about -1.5dB |
| engine_start.ogg | 8.000→7.655 | -0.6→-0.4 | 349.7→5.0 | +0.00 | leading silence 349.7ms trimmed to 5ms |
| engine_takeoff.ogg | 8.000→7.592 | -1.2→-1.1 | 413.0→4.8 | +0.00 | leading silence 413.0ms trimmed to 5ms |
| flaps.ogg | 4.100→4.100 | -18.7→-0.5 | 0.0→0.0 | +17.20 | peak -18.7dB normalized +17.2dB to about -1.5dB |
| flaps_moving.ogg | 4.100→4.100 | -18.3→-0.8 | 0.0→0.0 | +16.80 | peak -18.3dB normalized +16.8dB to about -1.5dB |
| fuel_truck.ogg | 10.000→10.000 | -0.0→-1.3 | 0.0→0.0 | -1.50 | peak -0.0dB normalized -1.5dB to about -1.5dB |
| gear_down.ogg | 10.000→9.883 | -2.3→-2.4 | 121.7→5.1 | +0.00 | leading silence 121.7ms trimmed to 5ms |
| gear_locked.ogg | 4.008→4.008 | -0.0→-1.0 | 0.0→0.0 | -3.17 | peak -0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 0.17dB (volumedetect capped at 0.0), extra -1.67dB to about -1.5dB |
| gear_moving.ogg | 8.000→7.883 | -2.9→-3.0 | 121.7→5.1 | +0.00 | leading silence 121.7ms trimmed to 5ms |
| gear_up.ogg | 4.008→4.008 | -0.0→-1.4 | 0.0→0.0 | -3.43 | peak -0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 0.43dB (volumedetect capped at 0.0), extra -1.93dB to about -1.5dB |
| gpws_warning.ogg | 9.409→8.781 | -14.4→-1.6 | 633.2→4.9 | +12.90 | leading silence 633.2ms trimmed to 5ms; peak -14.4dB normalized +12.9dB to about -1.5dB |
| hail.ogg | 10.000→10.000 | -40.3→-11.7 | 0.9→0.0 | +28.30 | ambience peak -40.3dB boosted +28.3dB to about -12dB cap |
| jet_engine_idle.ogg | 10.000→9.905 | 0.0→-1.4 | 100.3→4.8 | -4.12 | leading silence 100.3ms trimmed to 5ms; peak 0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 1.12dB (volumedetect capped at 0.0), extra -2.62dB to about -1.5dB |
| jet_engine_start.ogg | 10.000→9.655 | -0.4→-0.4 | 349.7→5.0 | +0.00 | leading silence 349.7ms trimmed to 5ms |
| landing_touchdown.ogg | 10.000→9.883 | -2.3→-2.4 | 121.7→5.1 | +0.00 | leading silence 121.7ms trimmed to 5ms |
| level_up.ogg | 10.000→9.629 | -8.3→-1.8 | 375.9→4.2 | +6.80 | leading silence 375.9ms trimmed to 5ms; peak -8.3dB normalized +6.8dB to about -1.5dB |
| lightning.ogg | 10.000→8.873 | 0.0→-2.1 | 555.9→5.0 | -3.92 | leading silence 555.9ms trimmed to 5ms; peak 0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 0.92dB (volumedetect capped at 0.0), extra -2.42dB to about -1.5dB, extra leading-silence trim 384.5ms; third pass: re-encode left 196.3ms below -50dB at start, trimmed extra 191.3ms |
| master_caution.ogg | 0.883→0.880 | -25.1→-1.8 | 0.0→0.0 | +23.60 | peak -25.1dB normalized +23.6dB to about -1.5dB |
| mountain_wind.ogg | 10.000→9.791 | -10.8→-11.1 | 213.7→5.0 | +0.00 | leading silence 213.7ms trimmed to 5ms; ambience peak -10.8dB not boosted (already at/above -12dB cap) |
| ocean_coast.ogg | 10.000→10.000 | 0.0→-1.7 | 12.5→12.9 | -4.12 | ambience clipping peak 0.0dB reduced -1.5dB to about -1.5dB; second pass: true float peak was 1.12dB (volumedetect capped at 0.0), extra -2.62dB to about -1.5dB |
| overspeed_warning.ogg | 10.000→9.863 | -9.4→-1.8 | 142.1→0.0 | +7.90 | leading silence 142.1ms trimmed to 5ms; peak -9.4dB normalized +7.9dB to about -1.5dB |
| propeller_engine_loop.ogg | 4.000→4.000 | 0.0→-1.7 | 0.0→0.0 | -4.48 | peak 0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 1.48dB (volumedetect capped at 0.0), extra -2.98dB to about -1.5dB |
| propeller_engine_start.ogg | 4.000→4.000 | -0.0→-0.4 | 0.0→0.0 | -1.50 | peak -0.0dB normalized -1.5dB to about -1.5dB |
| radio_click.ogg | 8.000→7.853 | 0.0→-2.1 | 151.6→5.6 | -4.53 | leading silence 151.6ms trimmed to 5ms; peak 0.0dB normalized -1.5dB to about -1.5dB; second pass: true float peak was 1.53dB (volumedetect capped at 0.0), extra -3.03dB to about -1.5dB |
| radio_static.ogg | 10.000→9.852 | 0.0→-1.5 | 152.6→4.5 | -4.20 | leading silence 152.6ms trimmed to 5ms; ambience clipping peak 0.0dB reduced -1.5dB to about -1.5dB; second pass: true float peak was 1.20dB (volumedetect capped at 0.0), extra -2.70dB to about -1.5dB |
| reverse_thrust.ogg | 10.000→10.000 | -19.6→-2.1 | 0.0→0.0 | +18.10 | peak -19.6dB normalized +18.1dB to about -1.5dB |
| seatbelt_chime.ogg | 5.033→5.033 | 0.0→-0.9 | 0.0→0.0 | -1.50 | peak 0.0dB normalized -1.5dB to about -1.5dB |
| splash_water.ogg | 10.000→10.000 | -10.0→-1.2 | 37.9→13.5 | +8.50 | peak -10.0dB normalized +8.5dB to about -1.5dB |
| spoilers_airbrake.ogg | 10.000→10.000 | -8.6→-1.4 | 47.8→45.6 | +7.10 | peak -8.6dB normalized +7.1dB to about -1.5dB |
| stall_warning.ogg | 9.621→9.621 | -12.0→-0.8 | 19.3→16.0 | +10.50 | peak -12.0dB normalized +10.5dB to about -1.5dB |
| success.ogg | 4.269→4.269 | -6.6→-1.6 | 1.5→1.1 | +5.10 | peak -6.6dB normalized +5.1dB to about -1.5dB |
| success_chime.ogg | 4.269→4.269 | -6.3→-1.6 | 1.2→1.0 | +4.80 | peak -6.3dB normalized +4.8dB to about -1.5dB |
| switch_click.ogg | 8.773→8.773 | -13.6→-1.0 | 7.1→6.3 | +12.10 | peak -13.6dB normalized +12.1dB to about -1.5dB |
| takeoff_roll.ogg | 10.000→10.000 | -14.6→-1.4 | 8.2→2.0 | +13.10 | peak -14.6dB normalized +13.1dB to about -1.5dB |
| taxi_engine.ogg | 10.000→10.000 | -11.2→-1.3 | 0.0→0.0 | +9.70 | peak -11.2dB normalized +9.7dB to about -1.5dB |
| terrain_warning.ogg | 8.000→7.372 | -14.7→-1.3 | 633.2→4.1 | +13.20 | leading silence 633.2ms trimmed to 5ms; peak -14.7dB normalized +13.2dB to about -1.5dB |
| throttle_takeoff.ogg | 10.000→9.592 | -1.4→-1.3 | 413.1→4.5 | +0.00 | leading silence 413.1ms trimmed to 5ms |
| touchdown.ogg | 8.000→7.883 | -2.9→-3.0 | 121.7→5.1 | +0.00 | leading silence 121.7ms trimmed to 5ms |
| wind_rush.ogg | 15.000→14.791 | -9.1→-9.3 | 213.7→5.0 | +0.00 | leading silence 213.7ms trimmed to 5ms; ambience peak -9.1dB not boosted (already at/above -12dB cap) |

### Backup list (changed files, SHA-256 of original before edit, first 16 hex chars)

- `applause_passengers.ogg` — `7f9c9a83e58563ec…`
- `atc_radio.ogg` — `6d0e72bcb698081e…`
- `baggage_cart.ogg` — `22ae8f1eb69900eb…`
- `birds_airport.ogg` — `d0a76a51222c047a…`
- `brakes_taxi.ogg` — `9698f7e8eb26260e…`
- `button_click_ui.ogg` — `15cffa8e671de797…`
- `button_tap.ogg` — `b063f6ad511505c9…`
- `cabin_ambience.ogg` — `b9e75707e5ef1378…`
- `cabin_chime.ogg` — `f233497053e43975…`
- `cabin_door_close.ogg` — `abdde304874c4321…`
- `city_ambience.ogg` — `cee0607a6d3515f0…`
- `cockpit_alarm.ogg` — `c76e664dc5779468…`
- `compass_beep.ogg` — `8f0c541699d1e5ca…`
- `crash_impact.ogg` — `0ba038ae8770acf0…`
- `desert_wind.ogg` — `3a64eef45842ed53…`
- `emergency_siren.ogg` — `bbaa7b29ce72310e…`
- `engine_cruise.ogg` — `a62e24429d12e90b…`
- `engine_idle.ogg` — `9371a7ac0abd21a1…`
- `engine_start.ogg` — `5a9a2f5ba8b7e463…`
- `engine_takeoff.ogg` — `b9ee2d3542692238…`
- `flaps.ogg` — `528ca6415647f487…`
- `flaps_moving.ogg` — `d175dd6b4c0a1050…`
- `fuel_truck.ogg` — `be9e5ddc59908480…`
- `gear_down.ogg` — `408a740ba8844e2c…`
- `gear_locked.ogg` — `a109a9db3c30d79b…`
- `gear_moving.ogg` — `4a6c16991d7eac19…`
- `gear_up.ogg` — `8caf8300498428e9…`
- `gpws_warning.ogg` — `4e37306457294346…`
- `hail.ogg` — `3e3f7cee6bf8a62b…`
- `jet_engine_idle.ogg` — `66e13dd157190b2b…`
- `jet_engine_start.ogg` — `d299eecab989d07e…`
- `landing_touchdown.ogg` — `e3e07bdcb1b33028…`
- `level_up.ogg` — `1700e977c90392fc…`
- `lightning.ogg` — `ebf463c694f4a465…`
- `master_caution.ogg` — `44d0d9b2b5232a71…`
- `mountain_wind.ogg` — `6ebdc65c5ad58663…`
- `ocean_coast.ogg` — `770297dec382d8fc…`
- `overspeed_warning.ogg` — `0e7592fd71f71f47…`
- `propeller_engine_loop.ogg` — `64a94c115be74689…`
- `propeller_engine_start.ogg` — `61b70c805cf8f8ac…`
- `radio_click.ogg` — `5288ee6eebd74903…`
- `radio_static.ogg` — `2d5d29bf76892d44…`
- `reverse_thrust.ogg` — `757d5cfe1a670ed1…`
- `seatbelt_chime.ogg` — `3dad6744bec05f7c…`
- `splash_water.ogg` — `a4cf6777a767cf5f…`
- `spoilers_airbrake.ogg` — `27f00020b9c3aaaa…`
- `stall_warning.ogg` — `5c84bb2ca4f9403e…`
- `success.ogg` — `c15ffc6aa0b8a01e…`
- `success_chime.ogg` — `0b86c47e9da628da…`
- `switch_click.ogg` — `b333377754f4ebbe…`
- `takeoff_roll.ogg` — `9c9a11dbb81f6005…`
- `taxi_engine.ogg` — `5b6f12d71a60709e…`
- `terrain_warning.ogg` — `fb780176b765a372…`
- `throttle_takeoff.ogg` — `f784d0d789a3b4c3…`
- `touchdown.ogg` — `d70771907847f75d…`
- `wind_rush.ogg` — `0678ba0dbafa0ba0…`

## Files left alone (17)

| File | Duration (s) | Peak (dB) | Mean (dB) | Lead (ms) | Reason |
|---|---|---|---|---|---|
| airport_ambience.ogg | 10.000 | -9.6 | -23.7 | 0.0 | ambience peak -9.6dB not boosted (at/above -12 dB ambience cap, not boosted) |
| airport_announcement_chime.ogg | 10.000 | -0.7 | -18.8 | 9.2 | peak and leading silence within limits |
| apu_start.ogg | 10.000 | -4.3 | -31.6 | 0.0 | peak and leading silence within limits |
| autopilot_disconnect.ogg | 1.374 | -0.7 | -8.3 | 0.0 | peak and leading silence within limits |
| boarding_passengers.ogg | 10.000 | -12.1 | -28.9 | 0.0 | ambience peak -12.1 dB, within 0.1 dB of -12 dB cap, not boosted |
| coin_reward.ogg | 1.890 | -1.8 | -21.0 | 0.0 | peak and leading silence within limits |
| failure.ogg | 2.430 | -3.7 | -20.3 | 0.8 | peak and leading silence within limits |
| failure_buzz.ogg | 2.430 | -3.7 | -20.3 | 1.0 | peak and leading silence within limits |
| fire_alarm.ogg | 10.000 | -2.5 | -30.1 | 0.0 | peak and leading silence within limits |
| ils_beacon.ogg | 1.917 | -2.3 | -10.9 | 0.0 | peak and leading silence within limits |
| jet_engine_cruise.ogg | 10.000 | -4.7 | -22.7 | 0.0 | peak and leading silence within limits |
| rain.ogg | 15.000 | -10.3 | -27.3 | 0.0 | ambience peak -10.3dB not boosted (at/above -12 dB ambience cap, not boosted) |
| rain_on_aircraft.ogg | 10.000 | -10.5 | -27.9 | 0.0 | ambience peak -10.5dB not boosted (at/above -12 dB ambience cap, not boosted) |
| thunder.ogg | 8.000 | -1.3 | -15.6 | 8.0 | peak and leading silence within limits |
| thunderstorm.ogg | 10.000 | -1.3 | -16.3 | 8.0 | peak and leading silence within limits |
| turbulence_rattle.ogg | 8.000 | -4.2 | -25.0 | 0.0 | peak and leading silence within limits |
| wind_cockpit.ogg | 10.000 | -10.5 | -27.8 | 0.0 | ambience peak -10.5dB not boosted (at/above -12 dB ambience cap, not boosted) |

## Suspicious by metadata/duration only (cannot listen — verify content)

- **atc_radio.ogg** — worst defect: 6,846.5 ms of leading silence in a 10 s file; only the last ~3.15 s had audio. Trimmed to 3.159 s. Verify the remaining tail is complete ATC audio and not a cut-off fragment.
- **hail.ogg** — quietest file: peak -40.3 dB, mean -53.7 dB. Boosted +28.3 dB to the -12 dB ambience cap (final peak -11.7 dB). A boost this large also raises any noise floor; verify it really contains hail and is not a near-silent/wrong file.
- **Very large boosts (noise floor raised with signal):** emergency_siren +33.4 dB (was peak -34.9, mean -50.2), baggage_cart +26.1 dB (peak -27.6, mean -45.5), master_caution +23.6 dB (peak -25.1), cabin_door_close +19.5 dB (peak -21.0, and 10 s long for a door close), reverse_thrust +18.1 dB, flaps/flaps_moving about +17 dB. Peaks are now correct, but if these sources were noisy/quiet recordings they will now sound hissy — a listening check by the owner is the only way to confirm.
- **switch_click.ogg** — 8.773 s for a click, mean -46.3 dB before (sparse/quiet content, final mean about -34.3 dB). Peak normalized, but duration suggests sparse clicks with long gaps, not a single UI click. Same pattern, less extreme: radio_click 8.000 s, compass_beep 8.099 s, button_click_ui/button_tap 2.568 s each, cabin_chime/seatbelt_chime 5.033 s, gear_locked/gear_up 4.008 s, success/success_chime 4.269 s.
- **Short files:** master_caution 0.883 s (only file under 1 s), autopilot_disconnect 1.374 s, coin_reward 1.890 s, ils_beacon 1.917 s. Plausible as one-shots; flagged only because they are the shortest.
- **Batch-length pattern:** 38 files are exactly 10.000 s, 8 are exactly 8.000 s, 4 are exactly 15.000 s (engine_cruise, engine_idle, rain, wind_rush). This suggests batch trimming. One-shot-sounding names at 10 s (cabin_door_close, level_up, airport_announcement_chime, applause_passengers, crash_impact, fire_alarm, gear_down, landing_touchdown) will play/overlap for up to ~10 s unless the app stops them; not changed here because duration changes beyond silence trim were out of scope.
- **Trailing silence >500 ms (reported, not trimmed):** airport_announcement_chime 2,401 ms, stall_warning 2,458 ms before boost (about 1,761 ms after), success/success_chime 1,049 ms, terrain_warning 733 ms, coin_reward 682 ms.
- **Near-duplicate metadata groups** (same/very similar duration, peak, mean and leading silence — may be intentional variants or accidental duplicates; no exact byte duplicates in the final 73): button_click_ui/button_tap; cabin_chime/seatbelt_chime; failure/failure_buzz; gear_locked/gear_up; success/success_chime; thunder/thunderstorm; gear_down/landing_touchdown/touchdown/gear_moving; gpws_warning/terrain_warning (same 633.2 ms lead); engine_start/jet_engine_start/throttle_takeoff (about 350–413 ms lead); mountain_wind/wind_rush (same 213.7 ms lead).
- **lightning.ogg** — gradual onset: leading content stayed below -50 dBFS for 555.9 ms originally and re-encoding kept pushing the -50 dB crossing later, so it needed three trims (total about 1,127 ms removed, final 8.873 s, lead 5.0 ms). Only sub--50 dB rumble was removed, but if that quiet rumble was intended, restore from backup.
- No file was fully silent, corrupt, stereo, or off-sample-rate: all 73 were Vorbis mono 44100 Hz before and after.

## Concurrent change noticed during audit (not by this audit)

While this audit was running, 3 new files appeared in the sounds folder (folder now has 76 `.ogg` files): `pushback_tug.ogg`, `jet_bridge.ogg`, `ground_power_unit.ogg` (all 8.000 s, mono 44100 Hz). They were not part of the 73-file scope, so they were measured read-only and NOT modified, to avoid racing whoever added them: ground_power_unit float peak -3.07 dB, lead 5.1 ms (OK); pushback_tug float peak -1.96 dB, lead 4.4 ms (OK); **jet_bridge float peak -0.19 dB, lead 2.0 ms — slightly above the -0.3 dB clipping threshold, recommend a -1.3 dB gain pass once the adding work is finished.**

## Verification

- Every one of the original 73 files decodes with `ffprobe` after changes: 73/73 OK, all Vorbis mono 44100 Hz.
- Final leading silence >50 ms: none. Final float peak above -0.3 dB: none.
- Changed files were re-encoded mono 44.1 kHz OGG q4 as instructed; unchanged files are byte-identical to before.
