# Awaz Parwaz — Audit 10/16: Career / Economy

Scope: money, licence, company, reputation, missions, hangar buy/repair, ticket
virtual money, persistence. Read-only audit of `app-project` (MainActivity.kt,
content/Content.kt, sim/SimCore.kt, data/Airports.kt, AndroidManifest,
build.gradle.kts, docs/stitch-screens 4/6/7). No code changed. No tests exist
in the project (no `app/src/test` or `androidTest`), so findings are from code
reading + arithmetic on the shipped data.

## Verdict

There is no career economy yet — there are two integers (`coins`, `xp`) and
four disconnected screens that read/write them inconsistently. Licence,
company and reputation do not exist in code at all, although the design
screens promise them (stitch 4: "Licence Tier Commercial Multi-Engine",
"Fictional Airline Indus Air Cargo", "Reputation 4.6/5.0"; stitch 6:
passenger manifest/revenue; stitch 7: condition %, maintenance, licence-gated
aircraft). Two critical money exploits make the currency meaningless, mission
rewards are displayed but never paid, and the hangar never charges for
aircraft. Fix settlement integrity first, then build the missing systems on
one persisted `CareerState`.

What is good and must be kept: virtual-money labelling is honest and repeated
(Home announce, ticket screen title + "Virtual money only. No real payment.",
README); there is no billing/ads dependency in `app/build.gradle.kts`; balance
checks before ticket/repair prevent negative balance; a broke player can
always free-fly and earn, so there is no soft-lock.

---

## P0 — Money integrity exploits (fix before any balancing)

### 1. Infinite coin farm: "Finish flight now" pays 300 coins for not flying
`MainActivity.kt:341-349` (`Cockpit.finish()`):
```kotlin
val income = if (e.state.phase == FlightPhase.CRASHED) 0 else 300 + score * 5
```
`landingScore()` is 0 until touchdown (`SimCore.kt:252-255`), but income still
pays the flat 300. Loop: Gate → Start flight (checklist is optional,
`MainActivity.kt:256-261` never checks `checks`) → Pause → "Finish flight
now" → +300 coins, 0 XP → Fly again → repeat. Seconds per cycle, unbounded.
Same hole pays 300 for finishing mid-air anywhere, and for landing anywhere:
`handleGroundContact` (`SimCore.kt:508-562`) never checks distance to
destination, so a 2-minute hop out of the origin and back earns full
300 + score×5 and full XP. Distance, duration, aircraft and passengers have
zero effect on pay.

Fix: settle only on `PARKED` after a real touchdown within, say, 25 km of the
destination (or an explicitly declared diversion airport); early finish =
abandoned flight, 0 income, 0 XP, logbook entry "abandoned". Income formula
in §Balancing below.

### 2. Hangar never charges: aircraft are free if you can "afford" them
`MainActivity.kt:234-240`: tapping an aircraft checks `coins >= priceCoins`
and sets `aircraftIdx`, but never deducts. Starting balance is 5,000
(`:126`), exactly the Regional Jet price (`SimCore.kt:75`), so on day one the
player selects the jet for free and keeps all 5,000. There is no owned-set,
so "buy" and "select" are the same tap, repeatable forever. `aircraftIdx` is
also not persisted (`:129`, reset to Trainer every launch), so even the
selection is forgotten.

Fix: separate Buy (deduct once, add to `ownedAircraft`, persist) from Select
(owned only). Announce "Bought Turboprop for 1,500. Balance 3,500" vs
"Selected Turboprop". Require confirmation before any deduction (TalkBack
double-tap accidents are real; currently ticket, repair, reset and delete are
all single-tap irreversible).

### 3. Settlement is not idempotent
`finish()` has no guard; it is called from the tick loop on PARKED/CRASHED
(`:359`) and from the paused "Finish flight now" button (`:446`). A race or
double-tap can run `onFinish` twice → coins/XP/logbook credited twice
(`:266-270`). Give every flight a `flightId` (UUID at Gate) and settle once:
`if (flightId in settledIds) return`; persist `lastSettledFlightId` with the
credit in the same edit.

### 4. Mission rewards are advertised but never paid
`Content.kt:170-189` defines `rewardCoins` 100–1,000 and the Career screen
announces them (`MainActivity.kt:196`), but selecting a mission only copies
origin/dest (`:197-199`). No `activeMission` state exists; planning can then
change the route freely; `onFinish` income ignores the mission entirely. The
player is promised 1,000 for Captain's Atlantic and receives the same flat
300–800 as any hop. Either pay it (recommended, §Missions) or stop announcing
it — a blind player cannot see the discrepancy, only hear the promise.

---

## Money / balancing (current numbers)

- Start: 5,000 coins. Income per flight: flat 300 + score×5 (max 800),
  XP = landing score (max 100). No expenses at all: fuel is modelled
  (`fuelBurnKgPerHour`, `SimCore.kt:59-90`) but free; crash costs 0; no
  landing fee, salary, insurance or upkeep. "Survival Career" has no survival
  pressure — balance only grows except voluntary ticket/repair taps.
- Ticket fare = 2 coins/km, min 100 (`MainActivity.kt:226`). Against max
  income 800, almost every real route loses money if the player buys a ticket
  (computed from shipped airport coordinates):

  | Route | km | Fare | Mission reward (unpaid) | Net at score 80 (700) |
  |---|---|---|---|---|
  | LYP–LHE (default) | 135 | 270 | — | +430 |
  | LHE–ISB First Solo Hop | 256 | 513 | 100 | +187 |
  | ISB–PEW Mountain Approach | 155 | 309 | 260 | +391 |
  | LHE–KHI Coast Bound | 1,022 | 2,043 | 180 | −1,343 |
  | KHI–DXB Desert Crossing | 1,188 | 2,376 | 350 | −1,676 |
  | LHE–DOH Gulf Shuttle | 2,330 | 4,661 | 420 | −3,961 |
  | KHI–SIN Night Over the Sea | 4,740 | 9,480 | 550 | −8,780 |
  | LHE–LHR Captain's Atlantic | 6,315 | 12,630 | 1,000 | −11,930 |
  | Longest possible (MAD–WLG) | 19,850 | 39,700 | — | — |

  The pilot is paying passenger fare out of pilot income — the model is
  inverted. In a career game the ticket screen should be *revenue* (passengers
  pay you / your company), as stitch screen 6 actually designs it (38/44 seats
  × 320 = 12,160 revenue). If a personal-travel ticket is wanted as a sink,
  price it ~0.2/km so it never exceeds one flight's pay.
- Mission rewards are internally inconsistent even as design data:
  reward/km ranges 0.116 (KHI–SIN) to 1.682 (ISB–PEW); the same LHE–ISB leg
  pays 100 one way, 120 back; "Medium" ISB–PEW (155 km, 260) out-pays "Easy"
  LHE–KHI (1,022 km, 180). Difficulty labels do not track distance, weather or
  aircraft required, and nothing stops a Student in a Trainer attempting
  LHE–LHR (fuel/speed make it impossible in a Trainer — 6 h fuel at full burn,
  `SimCore.kt:128` — with no warning at selection).
- Rank pacing: XP thresholds 0/100/300/700/1500/3000/6000
  (`Content.kt:200-208`) = at score 80/flight, Trainee in 2 flights, Captain
  in 38, Senior Captain in 75. Reasonable *if* XP required a real completed
  route; today short-hop farming (finding 1) compresses it to an afternoon.

Recommended settlement (single place, `Career.settleFlight(...)`):
```
basePay   = distanceKm * 0.6 * aircraftPayFactor   // Trainer 1.0, TP 1.4, Jet 1.9, Airliner 2.6
quality   = 0.5 + score/100.0                       // 0.5x–1.5x
mission   = activeMission?.rewardCoins if route matches and parked at dest
passenger = ticketRevenue (seats sold x fare) if company mode
expenses  = fuelKgUsed * 0.05 + landingFee(dest) + damageCost
income    = max(0, (basePay*quality) + mission + passenger - expenses)
xp        = round(score * (0.5 + min(distanceKm,3000)/3000))  // long flights teach more
crash     = 0 income, repair bill (below), reputation hit; never below 0 balance (company covers, reputation pays)
```
With this, LHE–ISB in Trainer at score 80 ≈ 256×0.6×1.3 ≈ 200 + mission 100;
LHE–LHR in Airliner ≈ 6,315×0.6×2.6×1.3 ≈ 12,800 — long haul finally pays
more than a hop, and the Airliner's 12,000 price is ~1–2 long hauls, not
15–40 flat-rate hops.

## Licence

Absent. Ranks (`Content.kt:200-208`, `rankFor` `MainActivity.kt:459`) are
licence-sounding titles (Private/Commercial Pilot, Captain) granted by XP
alone: no lesson completion (School lessons give no XP and record nothing,
`MainActivity.kt:188-192`), no checkride, no gating — a Student may select
any aircraft they can "afford" and any Expert mission on day one.

Fix: licence tiers separate from rank titles, e.g.
`STUDENT → PPL (lessons 1–4 + 3 landings score≥60) → CPL (lessons 5–8 +
10 landings + 1 mission) → ATPL (Captain XP + checkride flight)`, with type
ratings per aircraft class (Trainer=PPL, Turboprop=CPL, Jet/Airliner=ATPL +
type checkride). Gate hangar buy/select and mission list by licence, and
announce the exact missing requirement ("Regional Jet needs ATPL. You have
CPL. Complete: 2 more landings score 60 or better."). Keep Free Flight
ungated in the Trainer so nobody is locked out of flying.

## Company

Absent — no airline name, fleet, base, contracts or employees; stitch 4's
"Indus Air Cargo (Virtual), home base OPKC" is design only. This is the
natural home for the ticket screen: company mode turns fares into revenue,
missions into contracts, hangar into fleet.

Minimum viable company (one screen, all virtual): choose company name + home
base at CPL; fleet = owned aircraft with condition; contracts = missions with
deadline/aircraft requirement; ticket screen sets fare per route, demand =
f(distance, reputation, fare), seats sold capped by aircraft size (add
`seats` to `AircraftType`: Trainer 3, Turboprop 48, Jet 90, Airliner 180);
settlement adds passenger revenue and deducts fuel/landing/maintenance.
Announce a spoken P&L after each flight ("Revenue 4,200, fuel 610, landing
150, profit 3,440. Balance …") — that report *is* the career game for a blind
player.

## Reputation

Absent. Mistakes and crashes (`SimCore.mistakes`) affect only that flight's
score; nothing persists. Fix: `reputation` 0–100, start 50; settleFlight
adjusts: score≥80 +2, 60–79 +1, hard landing −2, each mistake −1, crash −10,
mission on-time +2, abandoned −1. Effects: contract reward multiplier
0.8–1.3, ticket demand, and licence checkride eligibility. Announce changes
in the report ("Reputation 62, up 2"). Never let reputation block Free Flight.

## Missions

Current: static list of 10, select = set route, no state. Needed:
`activeMissionId` persisted; completion = parked at mission destination in a
qualifying aircraft; reward paid once via settlement (finding 4); abandon =
no penalty first time, reputation −1 after; completed set persisted with a
spoken "Completed" marker and replay at 50% reward; lock Expert missions
behind licence (above); regenerate rewards from distance
(`reward = round(80 + km*0.35)` gives LHE–ISB ≈170, LHE–LHR ≈2,290) instead
of hand numbers, or keep hand numbers but fix the inversions noted above.
Add `requiredLicence`, `minAircraftIdx`, `passengersOrCargo` to `Mission`.

## Hangar buy / repair

Buy: finding 2 (free, unpersisted). Repair (`MainActivity.kt:242-244`):
flat 200, unlimited repeats, but there is no damage/condition state anywhere
— crash, hard landing and hours flown damage nothing, so repair is a pure
coin sink that does nothing and can be tapped 25 times from starting balance.
Stitch 7 designs condition % per system; implement the simple version:
`condition` 0–100 per owned aircraft, −1 per flight hour, −(score<50 ? 8 : 2)
per landing, crash → 15% and aircraft grounded until repaired; repair cost =
(100−condition) × priceCoins/500 (Trainer free-ish, Airliner up to 2,400);
announce condition in hangar and at Gate ("Airliner condition 41 percent.
Repair recommended, 1,416 coins"); block takeoff below 20% with a spoken
reason. Confirm before charging; disable repair at 100% ("Already fully
repaired").

## Ticket virtual money

Labelling is good; mechanics are not. `MainActivity.kt:225-233`: fare
deducted, but no ticket object exists — no route/date/seat/passenger record,
nothing persisted, "Go to Gate" works without a ticket, ticket is never
checked or consumed, same route can be bought unlimited times, origin=dest
still charges the 100 minimum, no refund/cancel, no confirmation, and the
new balance is not announced. Decide which product this is:
(a) company revenue (recommended, §Company) — player sets fare, passengers
buy, manifest announced; or (b) personal travel sink — then persist
`ticket(route, fare, boughtAt)`, require/consume it at Gate, block
origin=dest, allow refund before Gate, announce balance after purchase.
Either way keep the "virtual money only" wording on the confirm button
itself, e.g. "Confirm virtual ticket, 270 coins. No real payment."

## Persistence

Only `coins`, `xp`, `urdu` are saved (`MainActivity.kt:136`, SharedPreferences
"awaz", `apply()`), plus `setupDone/pilotName/pinHash/guest/logbook` written
ad hoc. Gaps:
- Not persisted: selected/owned aircraft, active/completed missions, ticket,
  origin/dest, condition, licence, reputation, company (mostly because they
  don't exist yet). Every relaunch silently resets aircraft to Trainer.
- Non-atomic settlement: coins/XP saved in one edit (`:267`), logbook in a
  second (`:269`); process death between them desyncs money from record.
  One edit, or one serialized `CareerState` JSON under one key with
  `schemaVersion` + migration — strongly recommended before adding the
  systems above, since prefs keys will otherwise sprawl.
- No validation on load: negative/corrupt `coins`/`xp` accepted as-is
  (`:126-127`); clamp `coerceAtLeast(0)` and cap (Int overflow is reachable
  via finding 1's farm; use Long for coins).
- Reset progress (`:304`) zeroes coins/XP but leaves the logbook, so rank and
  history contradict each other; Delete my data (`:313`) clears prefs but
  in-memory `urdu`/screen state survives and the next `save()` resurrects
  coins/xp/urdu. Both are single-tap, no confirmation, no undo — dangerous
  with TalkBack. Add two-step confirm ("Tap again to confirm reset") and make
  reset/delete clear *all* career state consistently.
- Logbook is one unbounded string in prefs (`:268-269`), re-read and spoken
  whole (`:293`); after hundreds of flights this is slow and unlistenable.
  Store structured entries (date, route, aircraft, score, income, mission),
  cap/rotate, and speak a summary + last 10. Entries currently lack date,
  aircraft, crash/abandon distinction.
- `allowBackup="true"` (AndroidManifest) backs up prefs including `pinHash`
  and career state; acceptable for single-player, but note career state is
  plain-text editable via backup/root — fine offline, must not be trusted if
  leaderboards/accounts ever arrive. No integrity check exists; do not add
  one until there is a server — just don't design rewards around trust.

## Exact fix order

1. `Cockpit.finish()`/`onFinish`: pay only on PARKED-at-destination; early
   finish = abandoned, 0/0; idempotent `flightId` settlement; one atomic
   prefs edit. (Kills both exploits.)
2. Hangar: real buy (deduct + owned set + persist + confirm), select owned
   only, persist selection; repair tied to a new per-aircraft `condition`.
3. `CareerState` (coins:Long, xp, licence, reputation, owned, condition,
   active/completed missions, ticket, company, logbook entries,
   schemaVersion) serialized under one prefs key; migrate existing
   coins/xp/logbook; clamp on load.
4. Missions: active/completed state, reward paid in settlement, licence/
   aircraft requirements, reward formula or corrected table.
5. Licence tiers + checkrides gating aircraft/missions; lessons record
   completion and grant small XP.
6. Ticket → company revenue model (fare setting, demand, seats, manifest,
   spoken P&L), or persisted consumable ticket if kept as a sink.
7. Reputation in settlement + report announcement; confirm dialogs on every
   spend/reset/delete; announce new balance after every transaction.
8. Unit tests for settlement (pure Kotlin, no Android): abandoned=0, crash=0
   + damage, mission paid once, buy deducts once, repair at 100% refused,
   balance never negative. None exist today; `SimCore` is already pure and
   testable — career logic should be extracted the same way, out of
   `MainActivity.kt`.
