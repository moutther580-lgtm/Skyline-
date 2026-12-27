# Awaz Parwaz — SimCore Physics Audit (Expert 5/16)

**Scope (read-only):** `app-project/app/src/main/java/com/awazparwaz/app/sim/SimCore.kt` (701 lines; identical copy at `~/workspace/awaz-parwaz/sim/SimCore.kt`), plus its only caller `MainActivity.kt` for tick rate/context. No code was changed. No unit tests exist anywhere in the project.

**Method:** line-by-line read + a faithful Python replica of the exact formulas/order of operations, run at the app's real tick (`tick(2.0)` every 500 ms, `MainActivity.kt:353`, i.e. 4× time acceleration), also dt=0.5/1.0. Autopilot flown gate→destination for all 4 aircraft × 5/10/30/100/300/1000 km; scripted manual/stall/crash/fuel/score scenarios. Numbers below are from that replica, not estimates, unless marked "approx".

**Verdict in one line:** takeoff and cruise work; **autopilot landing is broken for 3 of 4 aircraft (it circles the destination forever and never lands)**, the Trainer only lands after ~20 min of circling into a stalled hard touchdown, phase logic can crash a gentle touchdown or accept a landing 297 km from the destination, and stall/landing-score/fuel have exploitable holes. All are fixable inside SimCore with small, exact changes (a validated autopilot fix is given in §1.4).

---

## 1. P0 — Autopilot never lands (Turboprop / Regional Jet / Airliner)

### 1.1 Evidence (autopilot on at gate, dt=2.0, 240 sim-min cap)

| Aircraft | 30 km | 100 km | 300 km | 1000 km | Orbit state when capped |
|---|---|---|---|---|---|
| Trainer | PARKED 30 min, score 77 | PARKED 51 min, score 77 | PARKED 109 min, score 78 | still CRUISE at 240 min (175 km left) | — |
| Turboprop | **never lands** | **never lands** | **never lands** | **never lands** | circles at ~220–235 ft, 101–103 kt, pitch ≈ 0° |
| Regional Jet | **never lands** | **never lands** | **never lands** | **never lands** | circles at ~480–575 ft, 154–156 kt, pitch ≈ 0° |
| Airliner | **never lands** | **never lands** | **never lands** | **never lands** | circles at ~575–655 ft, 176–178 kt, pitch ≈ 0° |

Same result at dt=0.5 and dt=1.0, and at 5/10 km. It is not a tick-rate artifact. Fuel does not save the player either: after 240 min of circling the Airliner still has ~10,200/15,600 kg — the flight effectively never ends unless the player takes over manually or exits. For a blind player relying on autopilot + spoken events, this is a soft-lock.

Side effect: Turboprop/Regional orbit altitude straddles 500 ft, so phase flips APPROACH↔LANDING hundreds of times (362 phase changes in the 100 km Turboprop run). `tick()` emits `"Phase: …"` on every flip (SimCore.kt:316–322) and the caller speaks every event + plays `master_caution.ogg` (`MainActivity.kt:356`), so the player hears an endless "Phase: approach / Phase: landing" loop.

### 1.2 Root causes (three compounding controller bugs, `runAutopilot` 569–637)

1. **Pitch is pure proportional on altitude error, with no glide feedforward** (line 622: `pitch = (altError/400).coerceIn(-8, 12)`). On the glidepath (`altError = 0`) pitch is 0° = level flight, while the target altitude `distanceKm * 300` (line 604) keeps falling. The aircraft therefore settles ~3,000 ft **above** the glidepath (the error needed to command the descent pitch). Trainer trace, 100 km: at 3 km out it is at 3,602 ft (glidepath: 900 ft), crosses the destination at 2,791 ft, then circles descending for ~20 min before it gets low enough to land. Jets cross at ~2,990 ft and never get down to the flare window.
2. **Throttle feedforward is wrong, so approach speed never reaches target** (lines 632–634: `throttle = 0.55 + speedError/maxSpeed`). Equilibrium speed is far above `targetSpeedKt`: final-approach target is `stall × 1.25`, actual settled speed is **1.65× stall (Trainer, 63 kt) and 1.94× stall (Turboprop 102 kt, Regional 155 kt, Airliner 178 kt)**. At 178 kt with bank capped at 25° (line 641), turn radius is ~1.8 km, so the Airliner orbits 1–2.9 km from the destination point forever and the flare condition `distanceKm < 0.3 && alt < 150` (line 623) is never met. Same flaw in cruise: target 0.85×max, settled speed ≈ 0.70×max (Trainer cruises at 112 kt, throttle 0.70) — every flight is ~20 % slower than intended.
3. **Flare is a stall, not a flare** (lines 623–627: pitch −2°, throttle 0.1). When the Trainer finally enters the window at 63 kt, speed collapses 63 → 25 kt (below the 38 kt stall) and it touches down at **25 kt, sink 536 fpm, "hard"** — yet records **no mistake and score 77**, because sink < 600 and slow speed is never penalised (see §4). Autopilot's best landing in the game is a stalled drop-in.

Also: glide slope `300 ft/km` = 5.2° (line 604), much steeper than a normal 3° (~172 ft/km), which worsens the lag in (1). And there is **no missed-approach/go-around logic**: once it overshoots, `steerTowardDestination()` (639–642) just banks toward the point, producing the orbit.

### 1.3 What does work: autopilot takeoff

Full throttle, flaps 1, rotate at stall speed, pitch 10° (lines 576–586) works for all four. But with dt=2.0 the speed response is so fast (see §7.1) that by the first airborne tick speed is already ~2× stall (Trainer airborne at t=6 s, 87 kt vs stall 43 kt, roll ≈195 m; Airliner t=4 s, 201 kt vs stall 102 kt, roll ≈324 m). No taxi phase in practice — GATE→TAXI→TAKEOFF in 2 ticks — and takeoff heading is simply the bearing to destination (init line 155, steer on ground only sets bank, which does nothing on the ground, line 352), i.e. there is no runway alignment at all (runway heading exists in `Airports.kt` but SimCore never receives it).

### 1.4 Exact fix (validated in replica: all 4 aircraft land, 30/100/300 km, score 93, no mistakes)

Replace the pitch/throttle computation in `runAutopilot` (lines 603–636) with a vertical-speed controller with glide feedforward + throttle feedforward:

```kotlin
val glideFtPerKm = 180.0                                  // ~3 degrees, was 300
val targetAltFt = min(aircraft.cruiseAltFt.toDouble(), distanceKm * glideFtPerKm)
val altError = targetAltFt - alt
// ... targetSpeedKt / gear / flaps unchanged, except final target stall*1.3 ...

// Desired vertical speed: glide feedforward + proportional correction.
val onGlide = distanceKm * glideFtPerKm < aircraft.cruiseAltFt
var desiredVs = (if (onGlide) -state.speedKt * 5.56 else 0.0) +   // 180 ft/km at current speed
    (altError * 0.8).coerceIn(-800.0, 2000.0)
if (altError > 1000.0) desiredVs = max(desiredVs, 1200.0)
desiredVs = desiredVs.coerceIn(-1800.0, 2500.0)
if (distanceKm < 3.0 && alt < 120.0) desiredVs = -150.0   // flare: settle, don't stall
val denom = max(state.speedKt, stall) * 101.27 * 0.7
state.pitchDeg = radToDeg(asin((desiredVs / denom).coerceIn(-0.9, 0.9)))
    .coerceIn(-8.0, 12.0)                                  // needs kotlin.math.asin (already imported)

// Throttle: feedforward for the target speed + proportional trim.
val factor = (if (state.gearDown && alt > 0.0) 0.95 else 1.0) * (1.0 - state.flaps * 0.03)
val feedforward = targetSpeedKt / (aircraft.maxSpeedKt * factor)
state.throttle = (feedforward + (targetSpeedKt - state.speedKt) / aircraft.maxSpeedKt)
    .coerceIn(0.05, 1.0)
if (altError > 1000.0 && state.throttle < 0.8) state.throttle = 0.8
if (distanceKm < 3.0 && alt < 120.0) state.throttle = min(state.throttle, 0.25)
```

Replica results with exactly this logic (dt=2.0): Trainer 100 km PARKED in 29 min (was 51), Turboprop 18 min, Regional 12 min, Airliner 11 min; touchdown sink −150 fpm, touchdown speed ≈1.3× stall, score 93, zero mistakes, all distances. Jets touch down ~1 km short of the point (rollout ends 0.8–1.5 km from destination) — acceptable for the game, or offset the glide target by `distanceKm - 1.0` if exact arrival matters. Add a missed-approach guard as belt-and-braces: if `distanceKm` increases for >20 s while `alt < 1000`, climb to 1,500 ft and re-intercept — and a phase-event debounce (§2.3) regardless.

---

## 2. Flight phases (`updatePhase`, 477–506)

Phase is derived each tick from altitude/speed/vertical-speed/distance-to-destination only. It has no memory of intent, which causes most of the bugs below.

### 2.1 P1 — Gentle touchdown can crash; landing anywhere can succeed

`handleGroundContact` (508–562) decides crash partly by **current phase**: touchdown is only a landing if phase is APPROACH/LANDING/DESCENT (lines 512–518). Verified in replica:

- Trainer, 100 ft, 55 kt, pitch −1°, gear down, flaps 3, 297 km from destination, phase CLIMB (because level flight below cruise retains CLIMB, §2.2): **"Crashed: flew into the ground"** on a ~60 fpm touchdown.
- Identical state but phase DESCENT: **"Touchdown: smooth landing", score 97**, 297 km from the destination, then ROLLOUT→PARKED and full income. There is **no airport/runway proximity check anywhere** — descend gently anywhere on Earth in DESCENT/APPROACH/LANDING phase and it counts as a successful arrival. This is also a score/income exploit: take off, climb a little, descend, park.

**Fix:** judge ground contact on physics + place, not phase: crash if sink/bank/gear/speed criteria fail (see §5); successful *arrival* only if `distanceToDestKm() < ~3 km` (or within runway length of destination); a gentle touchdown elsewhere = "landed away from destination" (ROLLOUT→PARKED, score capped, no full income), not a crash and not a success.

### 2.2 P1 — Stale phases (the `else -> state.phase` fallthrough, line 503)

- Level flight below 0.85×cruise with |VS| ≤ 200 fpm keeps whatever phase it had: verified Trainer level at 5,000 ft (cruise 8,000) stays **CLIMB** indefinitely, and a gentle −122 fpm descent still says CLIMB. The spoken phase (the blind player's main instrument) is simply wrong.
- DESCENT requires alt < 0.85×cruise **and** VS < −200 (line 497); CRUISE requires alt ≥ 0.9×cruise (line 499) regardless of VS — descending through cruise altitude still announces CRUISE, climbing through it announces CRUISE before levelling. The 0.85–0.9 band with gentle VS retains the old phase.
- APPROACH = `distance < 20 km && alt < 4000` (line 496) regardless of direction or VS: on an 8 km route the aircraft announces APPROACH while climbing away on takeoff (verified: alt 329 ft, VS +863, phase APPROACH). LANDING = alt < 500, VS < 0, distance < 10 (line 494) — any descent near the destination, including the autopilot orbit, hence the APPROACH↔LANDING flapping in §1.1.
- TAXI vs TAKEOFF on the ground is purely speed vs 0.8×stall (lines 490–491); after an aborted takeoff roll to a stop it goes back to GATE (line 489, `!hasBeenAirborne`), never PARKED — fine, but then there is no way to "finish" an aborted flight except exit.
- ROLLOUT is latched (lines 486–488) and liftoff is explicitly blocked in ROLLOUT (line 371): **go-around / touch-and-go after touchdown is impossible.** Verified: after touchdown, full throttle + pitch 15° for 60 s → still ROLLOUT, alt 0, speed 146 kt, driving across the map forever, never PARKED (speed never < 5) and never airborne. A player who touches down long/fast and tries to go around soft-locks.
- PARKED triggers at rollout speed < 5 kt regardless of throttle/brakes (line 485), and PARKED/CRASHED freeze `tick()` forever (line 290) with no reset API — one flight per `SimEngine`, which the caller happens to respect, but any "fly again" feature needs a new engine.
- Duplicate event: PARKED adds `"Parked. Landing score: …"` (line 486) and then `tick()` also adds `"Phase: parked"` (PARKED is not in the suppression list, lines 316–320). Verified in replica event list. Suppress PARKED there too, or drop the phase event when a specific event was already emitted.

### 2.3 Exact phase fixes

```kotlin
// Order matters: ground, then arrival, then vertical regime with hysteresis.
state.phase = when {
    state.phase == ROLLOUT && speed < 5.0 -> PARKED          // + event, suppress dup
    state.phase == ROLLOUT && speed >= stallSpeedKt() && state.pitchDeg > 2.0 -> TAKEOFF // go-around: allow liftoff (also remove ROLLOUT block at line 371, set hasBeenAirborne, landed=false)
    state.phase == ROLLOUT -> ROLLOUT
    alt <= 0.0 && speed < 5.0 && !hasBeenAirborne -> GATE
    alt <= 0.0 && speed < stallSpeedKt() * 0.8 -> TAXI
    alt <= 0.0 -> TAKEOFF
    distanceKm < 10.0 && alt < 500.0 && state.verticalSpeedFpm < 0.0 -> LANDING
    distanceKm < 20.0 && alt < 4000.0 && state.verticalSpeedFpm < 100.0 -> APPROACH  // not while climbing away
    state.verticalSpeedFpm < -200.0 -> DESCENT                 // any altitude
    state.verticalSpeedFpm > 200.0 -> CLIMB
    alt >= aircraft.cruiseAltFt * 0.9 -> CRUISE
    else -> if (state.phase in listOf(CLIMB, DESCENT)) CRUISE else state.phase // level = cruise-ish, never stale CLIMB/DESCENT
}
```
Plus: only emit a phase event if the phase has been stable for ≥2 ticks (or ≥5 sim-seconds) — kills APPROACH/LANDING speech spam even if the underlying state oscillates.

---

## 3. Stall (`stallSpeedKt` 159–163, `updateVertical` 364–400, warnings 436–475)

Stall speeds: clean 45.0 / 61.6 / 94.6 / 107.8 kt (Trainer/Turboprop/Regional/Airliner); flaps 3 → ×0.85 → 38.2 / 52.4 / 80.4 / 91.6 kt. Reasonable game values. The physics around them is not:

- **P1 — You can climb while stalled.** Vertical speed is `speed × 101.27 × sin(pitch) × 0.7` minus a stall penalty of only `(stall − speed) × 35` fpm (lines 389–395). At pitch 25° and 0.9×stall, every aircraft still climbs: Trainer +1,056 fpm, Airliner +2,529 fpm. Verified exploit: Trainer, full throttle, pitch 25°, gear down → settles at **27 kt (stall 45) climbing at +179 fpm indefinitely** (until fuel ends). The comment says "the nose drops" (line 392) but pitch is never changed; there is no buffet, roll-off, or nose-drop. Stall is a warning sound, not a flight regime.
- **Stall warning is suppressed exactly where it matters:** `checkWarnings` requires alt > 20 ft **and phase != LANDING** (lines 437–440). A stalled final approach in LANDING phase gets no warning and no "Stall" mistake — which is how the autopilot's 25 kt touchdown (§1.2) records a clean sheet. (The caller's own advice has the same blind spot pattern.) Remove the LANDING exclusion; keep a small alt floor (e.g. > 5 ft) only to avoid ground noise.
- Liftoff needs only `speed >= stall && pitch > 2°` (line 370) — rotation at exactly stall speed with no margin, and at pitch 25° the model happily climbs away stalled (above). Require `speed >= stall * 1.05` for liftoff, or make the stall penalty dominate pitch lift (below).
- No stall speed increase with bank/load factor: turning at bank 25–30° stalls at the same speed as wings-level. Minor for a game, but the turn-while-slow case is exactly where blind players will stall. Cheap fix: `stallSpeedKt() / sqrt(cos(bank))` capped at ×1.3.
- **Exact stall-physics fix:** make lift, not pitch, produce climb below stall:
  ```kotlin
  var vs = state.speedKt * 101.27 * sin(degToRad(state.pitchDeg)) * 0.7
  if (state.speedKt < stall) {
      val deficit = stall - state.speedKt
      vs = min(vs, 0.0) - deficit * 60.0        // stalled wing cannot climb; sink grows fast
      state.pitchDeg = max(state.pitchDeg - dt * 4.0, -5.0)  // nose actually drops; recovery = pitch down + power
  }
  ```
  With deficit×60, Trainer at 27 kt sinks at −1,080 fpm instead of climbing; recovery still works because pitch-down gains speed (line 339) and removes the penalty.

---

## 4. Landing score (`landingScore`, 265–280)

Formula: 100 − sink penalty (sink/1200×50, cap 50) − fast penalty (0.5/kt above 1.3×stall, cap 25) − 4 per mistake (cap 20). The KDoc promises gear/flaps/wings-level are scored (lines 258–263); the code scores none of them directly.

- **P1 — Score uses *current* flaps, not touchdown flaps:** `idealSpeed = stallSpeedKt() * 1.3` (line 274) reads live flap state. Verified: Airliner touchdown 153 kt scores **71 with flaps 3, then 81 after retracting flaps during rollout**. Store `touchdownFlaps`/`touchdownStallKt` in `handleGroundContact` and score against that. (Same for the "too fast" mistake threshold, line 551, which is at least evaluated at touchdown — keep that one.)
- **Too slow is free:** no penalty below ideal speed. Autopilot's 25 kt stalled touchdown: score 77, no mistake. A 17 kt, 684 fpm drop-in scores 67. Add a slow penalty, e.g. `if (touchdownSpeedKt < stallAtTouchdown) score -= min(25, (stallAtTouchdown - touchdownSpeedKt) * 1.0)` and a "Touched down below stall speed" mistake.
- **Very fast is cheap:** verified Airliner touchdown at **407 kt**, sink 504 fpm → successful landing, score 50, one mistake. There is no speed-based crash/gear-collapse criterion (see §5). At minimum scale the fast penalty so >2×stall approaches 0; better, crash criterion in §5.
- **Smooth landings can't score near 100:** sink 150 fpm ("smooth" boundary) already costs 6.25 points; a typical good −200 fpm arrival with zero mistakes scores ~91, and the fixed autopilot's −150 fpm scores 93. Only a ~0 fpm touchdown (level flight into the ground) scores 100. Soften: `score -= ((sink - 100).coerceAtLeast(0) / 1100 * 50)`.
- **Double counting:** hard landing costs sink points **and** −4 mistake; fast touchdown costs fast points **and** −4. Either is defensible, but combined with the cap it makes the mistake list (spoken to the player) not match the score drop. Pick one channel per fault.
- Score is live during ROLLOUT and can still change (e.g. an overspeed episode during a fast rollout adds a mistake after touchdown, lines 451–459 have no airborne condition). Freeze the score at touchdown (compute once, store), or exclude ground-rollout warnings from mistakes.
- No credit/penalty for touchdown point, runway alignment, or centreline — there is no runway in the model (§2.1). If arrival distance is added (§2.1 fix), score it: full marks < 1 km from destination, scaling to 0 at 5 km.

---

## 5. Crash model (`handleGroundContact`, 508–562)

Crash iff: phase not in {APPROACH, LANDING, DESCENT} **or** sink < −1,200 fpm **or** |bank| > 30° **or** gear up (lines 515–518).

- Phase-based crash: §2.1 (gentle touchdown crashes; distant touchdown succeeds). **Remove phase from the crash decision.**
- **Bank crash and bank warning are unreachable:** manual turns cap bank at 30° (lines 184/191), autopilot at 25° (line 641), bank only decays otherwise — so `|bank| > 30` crash (line 517) and `|bank| > 35` warning (line 462) are dead code via the public controls. Either allow larger bank from repeated turn inputs (accumulate instead of overwrite, §7.3) or lower thresholds to reachable values (warn > 25°, crash > 28° at touchdown).
- **No speed/pitch crash:** 407 kt touchdown succeeds (above); pitch −15° nose-first at 50 kt only crashes because sink exceeds −1,200, not because of attitude. Add: crash if `touchdownSpeed > stall * 2.2` (gear collapse / runway overrun) or `pitch < -8°` or `pitch > 20°` at contact. Keep −1,200 fpm as the hard-impact limit (it is generous — real hard-landing inspection thresholds are ~−600 fpm — but right for a forgiving game; "hard landing" mistake at −600, line 550, is well placed).
- Gear-up is always a full crash even at −50 fpm on a runway. For a forgiving audio game, consider "belly landing" = heavy score penalty + mistake, crash only if sink/bank/speed also bad. Design choice — but currently the gear warning only fires in APPROACH phase below 1,500 ft (lines 469–473), so a gear-up arrival in DESCENT/LANDING phase gets **no warning at all** before the crash. Widen gear warning to `alt < 1500 && VS < 0 && distance < 25 km && !gearDown`, any phase.
- Crash zeroes speed/throttle (lines 521–522) but leaves pitch/bank/fuel/autopilot as-is and freezes tick; controls still mutate state after CRASHED/PARKED (no gating in any control function, 169–230) — harmless today because the caller ends the flight, but `toggleAutopilot()` after crash clearing brakes etc. is a latent trap. Gate controls on `phase != CRASHED && phase != PARKED`.
- Touchdown detection itself is sound: `wasAirborne` captured before integration (line 299), altitude clamped at 0 (line 398), contact judged the same tick — a gentle descent from a few feet registers correctly. One flaw: sink/speed are sampled at **end of tick**, not at contact; with dt=2.0 and sink −1,200 fpm the aircraft travels 40 ft vertically and up to ~0.5 km horizontally past the contact point before judgement. Acceptable at dt=2, but sub-stepping (§7.4) fixes it properly.

---

## 6. Fuel (`burnFuel` 415–434, initial fuel line 141)

- Initial fuel = 6 h at full-throttle burn (270 / 2,700 / 8,400 / 15,600 kg). Burn = `burn × (0.15 + 0.85 × throttle)` (lines 425–426): idle endurance 40 h, autopilot cruise (throttle ~0.70) endurance ~8 h. Range at max speed/full throttle ≈ 1,780 / 3,110 / 4,780 / 5,445 km. **Fuel is never a constraint on any plausible route**, there is no fuel quantity choice, no weight effect, no reserve concept. If fuel is meant to matter (career/economy), initial fuel should be route-based: `distanceKm / (0.7×maxSpeed) × burn × ~1.3` with a spoken low-fuel decision point. If it is meant to be background flavour, current numbers are fine but then the warnings below still need fixing.
- **P1 — Empty fuel on the ground is silent:** the "Fuel empty" event + mistake require `hasBeenAirborne` (line 419). Verified: fuel runs out at the gate (idle burn 15 % runs from the moment the flight starts — there is no engine start/stop) → no event, no mistake, throttle does nothing (`updateSpeed` line 327), phase stuck at GATE/TAXI forever with no explanation spoken. Same if it empties during taxi before first flight. Fix: warn on empty regardless of airborne; only the *mistake* should require airborne. Also don't burn fuel at GATE before first throttle input (engine-off state), or add an explicit engine start.
- Low-fuel warning threshold is `burn/6` = 10 min at **full** throttle (lines 429–432) but at cruise throttle that's ~13 min and at idle 67 min — the "ten minutes" name misleads; more importantly it fires only if airborne at/after crossing and only once ever (`lowFuelWarned` never resets, line 150). For a blind player, repeat low-fuel every 5 min and speak remaining endurance (`fuelKg / currentBurnRate`). Same one-shot pattern for empty (line 151) — acceptable for empty, not for low.
- Empty in the air: one tick of grace (fuel checked in `updateSpeed` before `burnFuel` runs, order lines 306–311), then target speed 0 and speed decays with the fast 8-second time constant (§7.1) — verified Trainer glide from 1,000 ft/60 kt ends in a 10 kt, 1,013 fpm drop-in, score 45. A real glide (pitch for best-glide speed) is barely possible because pitch 0 + idle = stall drop (§7.2). With the §3 stall fix + slower speed decay, engine-out landing becomes a playable emergency instead of a guaranteed hard arrival.
- Fuel burn ignores gear/flaps/altitude/weight and continues during ROLLOUT until PARKED; after PARKED/CRASHED tick freezes so burn stops. Minor.

---

## 7. Core physics notes

### 7.1 Speed model (`updateSpeed`, 325–348)
- Exponential approach to `throttle × maxSpeed` with time constant ~8.3 s for **every** aircraft (line 334): a 490 kt airliner and a trainer spool/accelerate identically; takeoff roll ~200–325 m for all (§1.3); cutting throttle at 100 kt decays to stall in ~7 s. Add per-aircraft response (e.g. Trainer 0.12, Airliner 0.04) — one field in `AircraftType`.
- Pitch trades speed at a flat `pitch × 0.6 kt/s` (line 339) regardless of aircraft/speed: pitch −20° adds 12 kt/s until the 1.35×max cap (line 347) — verified Trainer dive reaches cap 216 kt (overspeed mistake recorded once per episode, good) with no structural consequence. Overspeed should at least shake/warn continuously and, past ~1.2×max sustained, risk damage; currently it's a free way to go fast.
- Gear drag only −5 % target speed and only airborne (line 330); flaps −3 %/notch (line 331); brakes in the air act as speedbrakes at 2 kt/s with no warning (lines 342–345) — players toggling brakes airborne get silent drag. Announce or ignore brakes airborne.
- No ceiling: verified Trainer pitch 10°, full throttle, 30 min → **45,678 ft** and climbing at 1,256 fpm, phase CRUISE. Cap climb performance above cruise altitude (thrust lapse: scale target speed / VS by `cruiseAlt/alt` above cruise) or hard-cap altitude at ~1.15×cruise with a warning.

### 7.2 Vertical model (`updateVertical`, 364–400)
- Pitch = flight-path angle (×0.7 fudge, line 389): pitch 0 = perfectly level at any speed/throttle until stall. There is no glide: idle + pitch 0 from 100 kt decays speed to 0 and sink to −1,575 fpm within 2 min (verified). Players must learn "nose down to descend, nose up to climb, level = level" — which is actually a *good* simplification for audio-first play, but descent planning and engine-out behaviour (§6) need the stall fix (§3) to stay believable.
- Altitude datum is 0 ft at both airports: airport elevation (e.g. Skardu 7,316 ft in `Airports.kt`) and runway heading/length are never passed to `SimEngine` (constructor lines 120–126). All arrivals/departures are sea-level. Passing origin/dest elevation + runway heading would enable real AGL callouts and alignment scoring later; at minimum document that altitude is AGL-everywhere.

### 7.3 Turns (`turnLeft/Right` 182–193, `updateTurn` 350–362)
- **"Turn 10 degrees" turns 18–24°.** The control instantly adds 10° heading **and** sets bank 20°, then `updateTurn` keeps turning from bank. At dt=2.0 bank is wiped after one tick (decay `1 − dt×0.5` = 0, line 358) but that tick applies full turn rate for 2 s: verified total heading change 18.1° at 100 kt, 24.2° at 45 kt. The spoken confirmation ("Turn right 10 degrees", caller) is wrong by ~2× at approach speed — serious for a blind pilot navigating by heading. Fix: either instant-heading only (bank purely cosmetic/audio, no `updateTurn` contribution for manual turns), or bank-only with a target-heading capture. For audio-first, instant + spoken new heading is the honest model; keep bank for sound/feel but decay it without heading effect, or subtract the bank-turn integral from the instant step.
- Turn rate formula `1091 × tan(bank) / speedKt` (line 353) is the standard approximation and correct. Autopilot bank ∝ heading error capped 25° (line 641) gives the large turn radius behind the orbit (§1.2); with the §1.4 fix it no longer matters on a straight-in arrival, but a missed-approach turn will still be wide — cap approach speed (done via throttle fix) rather than raising bank.
- Repeated turn inputs overwrite bank instead of accumulating, and turns work identically on the ground/at gate (instant heading change while parked). Gate manual turns to airborne or taxi speed, or announce heading after every turn (caller does in buttons mode).

### 7.4 Integration / dt handling (`tick`, 286–323)
- dt is capped at 5 s (line 298) and elapsed time only advances by the capped value — a stalled UI silently slows game time. dt ≤ 0 is a no-op (good). **NaN dt poisons the whole state** (`NaN <= 0` is false, `min(NaN, 5)` is NaN in Kotlin, everything becomes NaN forever, phase comparisons all false → phase frozen). Same for NaN control inputs (`setThrottle(NaN)`, `pitchUp(NaN)` — `coerceIn` propagates NaN). Add `require(dtSec.isFinite())` / sanitize inputs, and validate constructor args (lat/lon range, aircraft values > 0; a custom `AircraftType` with maxSpeed 0 or negative burn currently produces nonsense, e.g. negative burn *adds* fuel).
- Physics is dt-sensitive by design (explicit Euler, end-of-step sampling): results at dt=0.5 vs 2.0 differ in touchdown sink/speed and turn totals (§7.3). The caller uses dt=2.0. Sub-step internally (`repeat(ceil(dt/0.25)) { step(0.25) }`) so behaviour is tick-rate independent and touchdown sampling is accurate; cost is trivial.
- `FlightState` is fully public mutable (89–107): any caller can teleport altitude/speed/fuel/phase, bypassing every invariant above (e.g. gear-up on ground, bank 90°). That's how several "unreachable" states become reachable. Make setters internal or expose read-only snapshots if SimCore is to be trusted by future code.
- Position integration (403–413) is a flat-earth approximation with longitude wrap and latitude clamp — adequate for the game; at the poles `lonScale` floor 0.1 (line 408) makes longitude race, and latitude clamps at ±90 while heading continues (stuck at pole). Origin = destination gives bearing 0° (`atan2(0,0)`) and autopilot will take off and orbit its own airport — guard same-airport selection in caller or engine. `etaMinutes()` returns `POSITIVE_INFINITY` below 10 kt (line 254) — ensure the caller never speaks "Infinity minutes".

### 7.5 Warnings summary (`checkWarnings`, 436–475)
Good: 10 s throttle per warning type (648–654), one mistake per stall/overspeed episode (flags 147–148). Gaps: stall suppressed in LANDING (§3), gear warning phase-gated (§5), bank warning unreachable (§5), sink-rate warning only below 3,000 ft and −2,500 fpm (lines 465–468) — a −2,400 fpm descent at 2,900 ft on approach is silent until impact judgement; consider −1,500 fpm below 1,000 ft. No terrain, traffic, wind, weather, or runway warnings exist in SimCore (weather data exists elsewhere in the project but is not wired in).

---

## 8. Priority fix list (exact, in order)

| # | Sev | Fix | Where |
|---|---|---|---|
| 1 | P0 | Autopilot pitch/throttle/flare controller (§1.4 code) + glide 180 ft/km | `runAutopilot` 603–636 |
| 2 | P0 | Phase-event debounce (stable ≥5 s) to stop speech spam | `tick` 316–322 |
| 3 | P1 | Ground contact judged on physics + arrival distance, not phase; "landed away" outcome | `handleGroundContact` 508–562 |
| 4 | P1 | Phase logic: DESCENT/CLIMB by VS at any altitude, level ≠ stale CLIMB, APPROACH not while climbing, go-around from ROLLOUT, suppress duplicate PARKED event | `updatePhase` 477–506, liftoff 370–371 |
| 5 | P1 | Stall: no climb while stalled, nose drops, warning also in LANDING, liftoff ≥1.05×stall | `updateVertical` 389–395, `checkWarnings` 439–440, line 370 |
| 6 | P1 | Score: touchdown-flap snapshot, too-slow penalty, softer sink curve, freeze at touchdown | `landingScore` 265–280 |
| 7 | P1 | Crash: add speed >2.2×stall and pitch attitude criteria; widen gear warning; reachable bank thresholds | 515–518, 462, 469–473 |
| 8 | P1 | Fuel: empty warning on ground too, no idle burn before engine start, repeating low-fuel with endurance | `burnFuel` 415–434 |
| 9 | P2 | Turn-10 honesty (instant heading only, or capture target heading) | 182–193, 350–362 |
| 10 | P2 | Per-aircraft speed response, altitude ceiling/thrust lapse, overspeed consequence, brakes-airborne announce | 325–348, `AircraftType` 43–51 |
| 11 | P2 | Input sanitization (NaN/finite, constructor validation), internal sub-stepping ≤0.25 s, gate controls after PARKED/CRASHED, encapsulate `FlightState` | `tick` 286–298, controls 169–230 |
| 12 | P2 | Route-based initial fuel if fuel is meant to matter; pass airport elevation/runway into engine | line 141, constructor 120–126 |

## 9. Tests to add (none exist today)

Pure-Kotlin SimCore is trivially unit-testable; these would have caught every P0/P1 above:
1. Autopilot gate→PARKED for all 4 aircraft × {30, 100, 300 km} at dt=2.0, assert PARKED, score ≥ 80, no mistakes, elapsed < distance-based bound.
2. Phase sequence sanity: no APPROACH before DESCENT on a normal flight; phase changes < 20 per flight; level flight never reports CLIMB/DESCENT.
3. Gentle touchdown far from destination ≠ crash and ≠ full-score arrival; gentle touchdown in any phase with gear down/sink > −600 never crashes.
4. Stall: pitch 25° full throttle Trainer cannot sustain climb below stall; stall warning fires in LANDING phase.
5. Score: retracting flaps in rollout does not change score; below-stall touchdown penalised; 400 kt touchdown crashes or scores near 0.
6. Fuel: empty at gate emits event; low-fuel repeats; engine-out glide from 3,000 ft can reach a survivable touchdown.
7. Turn: `turnRight(10)` changes heading by 10° ± 1° at 45/100/250 kt, dt=0.5 and dt=2.0.
8. Robustness: `tick(NaN)`, `tick(0)`, `tick(60)`, origin = destination, controls after CRASHED/PARKED — no NaN state, no soft-lock.
9. Go-around: touchdown → full throttle + pitch up → airborne again; rollout → stop → PARKED exactly once with one parked event.

*Audit only — no project files were modified. Replica scripts were kept in `/tmp/simcore-audit/`.*
