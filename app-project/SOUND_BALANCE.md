# Sound balance (throttle / flight mix)

Audio-first rule: the mix itself is flight information. Engine = power,
wind = speed, drag noise = gear/flaps out, ground rumble = rolling,
cabin hum = airborne. Speech and warnings always win.

- Spool lag: jet throttle-up glides slowly, prop answers faster,
  throttle-down is heard sooner. No volume/pitch stepping.
- Perceptual power curve (smoothstep) so equal throttle steps sound
  like equal power steps; jet idle layer crossfades into cruise layer.
- Headroom: engine (max ~0.50) + wind (max 0.34) + cabin (0.07) +
  drag/roll stay under clipping; warnings duck all loops to 35%
  for 2.5 s so voice stays intelligible at full throttle.
- Wind silent below 25 kt; ground-roll rumble follows ground speed
  and stops airborne; gear/flaps add drag noise in the air.

Sonniss GameAudioGDC: licence allows use inside the finished game
only. Raw Sonniss files never go in the public repo or source ZIP,
never in the standalone Sound Library list, never for AI training.
No Sonniss cue is integrated yet (bundle download pending); current
mix uses credited CC0/CC BY recordings only. See
SONNISS_GAMEAUDIOGDC.md.

## Measured loudness rebalance (gameplay simulation, 2026-12-28)
Loop gains are set from measured file mean/peak, not volume numbers:
jet idle mean -13.5 dB / cruise -22.7 dB (old mix got quieter with
throttle), propeller loop -13.7 dB, wind_rush -25.7 dB (peak -9.3),
wind_cockpit -27.8 dB, cabin -17.7 dB, taxi_engine -13.7 dB,
ils_beacon -10.9 dB. New worst-case summed peak ~0.82 jet / ~0.73 prop.
One-shot cues are capped with fade-out (SoundPlayer maxMs) and
sequenced with delayMs; warnings use stream priority 3. Full test:
GAMEPLAY_SIMULATION_TEST.md.
