# Awaz Parwaz Audit 6/16 — Airports / World Atlas

Scope (read-only): `app-project/.../data/Airports.kt` (202 lines), its use in
`MainActivity.kt` (Planning L202–224, Ticket L225–233, Atlas L280–289), missions in
`content/Content.kt` L178–189, duplicate nav math in `sim/SimCore.kt` L235–247,672–688,
and the design intent in `docs/stitch-screens/11._world_atlas/code.html`.
No code was changed. Date: 2026-12-28.

## Verdict

The airport *data* is a good v1: 125 real airports, no duplicate codes, coordinates
generally accurate to airport-reference-point level, correct haversine/initial-bearing
math. The airport *experience* is not yet blind-usable at this size: **no search, no
favourites, no recents, no region filter anywhere**, Planning is one 250-button
TalkBack list in insertion order, and Atlas shows only the nearest 30 (including
yourself at 0 km) with no way to act on an entry. Three data fields
(elevation/runway heading/runway length) are collected but never used, and where
they exist they sometimes mix two different runways. One likely compile error at the
bearing call sites (P0-1).

## 1. Counts and regions

**125 airports, 73 distinct `country` strings.** No duplicate IATA codes, no duplicate
coordinate pairs. Only repeated city+country: London (LHR/LGW) and Tokyo (HND/NRT) —
legitimate. Largest countries: United States 12, Pakistan 10, India 7, Australia 5,
UAE/Saudi Arabia/UK/Canada 4 each; 57 countries have exactly 1.

Region exists **only as source comments** — there is no `region` field, so the app
cannot group, filter or announce by region. Worse, the comment structure breaks at
the end of the list:

| Comment section (Airports.kt) | Count |
|---|---|
| Pakistan (L26–35) | 10 |
| Gulf (L38–47) | 10 |
| India (L50–56) | 7 |
| Europe (L59–78) | 20 |
| Americas (L81–96) | 16 |
| Asia (L99–115) | 17 |
| Africa (L118–127) | 10 |
| Oceania (L130–143) | 7, then **28 more airports appended under the Oceania comment with no new heading** (L144–171) |

The appended 28 (AAN, MED, KBL, IKA, GYD, TAS, ALA, FRU, DYU, MLE, RGN, PNH, VTE,
DPS, BRU, MUC, MAN, EDI, KEF, YYC, YUL, BOS, DEN, LAS, HNL, PTY, ADL, CHC) are
geographically Gulf +2, Central/West/South-East Asia +12, Europe +5, Americas +7,
Oceania +2. Normalised totals (Pakistan/India/Gulf kept separate as the file does):
**Pakistan 10, Gulf 12, India 7, Europe 25, Americas 23, Asia (rest) 29, Africa 10,
Oceania 9 = 125.** Because list order = Planning menu order, the append is user-visible:
Al Ain (UAE) sits after Fiji, Brussels/Manchester/Edinburgh after Bali, Boston/Denver/
Las Vegas near the very end. A TalkBack user swiping for Boston (119th of 125) passes ~118 buttons.

Coverage notes:
- Home market is thin: Pakistan has 10 (LYP LHE KHI ISB MUX PEW UET SKT KDU GIL) but no
  Gwadar (GWD, new airport), Sukkur, Bahawalpur, Rahim Yar Khan, Turbat, Nawabshah.
- No Russia at all; Africa 10 for a continent; South America 5; no small/training
  airfields — shortest runway in the set is GIL 1,646 m, then WLG 2,081 m, EDI 2,556 m;
  everything else ≥2,700 m, so there is almost no short-field/high-altitude challenge
  variety except GIL/KDU/UET/BOG/ADD/MEX by elevation (−11 ft AMS to 8,361 ft BOG).
- All 10 mission routes in Content.kt resolve to real codes in the list (verified).

## 2. Data accuracy spot-check

Method: 8 airports checked against public references (links at end); the rest assessed
for internal consistency. The file header (L9–14) honestly says figures are approximate
and not for real navigation — good — but the UI never repeats that.

What is right:
- **GIL** is exact: 35.9188/74.3336, 4,796 ft, runway 07/25, 1,646 m — all match.
- **LYP** coordinates exact (31.3650/72.9950); heading 35 ≈ true 36° of 03/21.
- **AMS** elevation −11 ft and longest runway 3,800 m correct; **DEN** 4,877 m
  (16R/34L) and ~5,431 ft correct; **ZRH** coords/elevation/longest 3,700 m correct;
  **MAA** elevation 52 ft, heading 70, length 3,658 m correct.
- Current names are used where renamed: AUH "Zayed International", LAS "Harry Reid".

What is wrong or misleading:
1. **MAA latitude is ~8 km off**: file 13.0600 vs reference 12.9822–12.9900
   (lon 80.1700 is fine). Largest coordinate error found; it shifts every MAA
   distance/bearing slightly and would put a "landing" 8 km from the field.
2. **PNH is closed**: Phnom Penh International ceased passenger services
   8 Sep 2025, replaced by Techo International (KTI) on 9 Sep 2025. The list still
   offers PNH as a normal destination and lacks KTI. Data has no "closed/replaced"
   concept or as-of date, so this class of rot is invisible.
3. **Heading and length often describe different runways.** The model implies one
   runway (`runwayHeading` + `runwayLengthM`), but length is usually the *longest*
   runway while heading is another one: AMS heading 60 (06/24, ~3,439 m) + 3,800 m
   (18R/36L, heading 180); ZRH 140 (14/32, 3,300 m) + 3,700 m (16/34); DEN 170 +
   4,877 m (16R/34L); LAS 70 + 4,423 m (08L/26R, now listed 4,522 m). If the sim ever
   uses these for takeoff/landing, it will brief a runway that does not exist.
4. **Heading definition is inconsistent**: most values are runway-designator×10
   (magnetic, rounded), LYP 35 is near-true, LHE 360 / LAX 240 / ACC 210 are the
   reciprocal direction vs the north/eastbound convention used elsewhere, and LYP is
   the only non-multiple-of-10. Nothing states magnetic vs true, yet `bearingDeg`
   returns a *true* great-circle bearing — mixing the two without variation is
   silently wrong by up to ~20° at places like DEN/LAS.
5. Minor: LYP elevation 614 ft vs 591–607 ft in references and length 2,700 m vs
   2,743/2,842 m runways; DPS city "Bali" (island; city is Denpasar); MLE city "Male"
   will be read by TTS as the English word "male" (Malé); IST country "Turkey" vs
   official "Türkiye"; HKG country "China" with no SAR note; ASCII-only names
   (Sao Paulo, Bogota, Vaclav Havel) — consistent, presumably for TTS, but undocumented.
6. No ICAO code, timezone, runway designator (03/21), or aliases. The Atlas design
   mock itself uses ICAO ("OPMT — Multan"), which the data cannot supply. Search
   (when built) will need aliases: e.g. "Madras"→MAA, "Bombay"→BOM, "Peking"→PEK.

## 3. Distance / bearing

`distanceKm` (L181–191) is a correct haversine on R=6,371 km; `bearingDeg`
(L194–201) is the correct initial-bearing formula, normalised 0–359 including the
359.6→0 wrap. Independently recomputed values match, including date-line and
long-haul cases:

| Route | Distance | Initial bearing | Note |
|---|---|---|---|
| LYP→LHE | 135 km | 82° | reverse 263° (not 262 — correct spherical behaviour) |
| LYP→KHI | 918 km | 220° | |
| LHE→DXB | 1,985 km | 254° | |
| LHE→LHR | 6,315 km | 314° | |
| JFK→LHR | 5,540 km | 51° | |
| SYD→LAX | 12,061 km | 61° | |
| NAN→HNL | 5,110 km | 33° | crosses date line correctly |
| LYP→LYP | 0 km | **0°** | same-point bearing is meaningless, returns "north" |

Issues:
- **P0-1 likely compile error**: `bearingDeg` returns `Int`, but both call sites call
  `.roundToInt()` on it (MainActivity L221, L284). `kotlin.math.roundToInt` exists only
  for `Double`/`Float` receivers and no `Int` extension is defined in the project, so
  this should be an unresolved-reference error. Fix: drop `.roundToInt()` at both
  sites. (No Kotlin compiler in this audit environment — confirm with a build.)
- No clamping of `h` to [0,1] before `sqrt(1-h)`: near-antipodal pairs can produce
  NaN from floating-point overshoot. SimCore's duplicate `haversineKm` (L672–682)
  *does* clamp via `asin(min(1.0, sqrt(a)))` — the two implementations should be one
  shared function; today Airports and SimCore can drift apart.
- Same origin=destination is allowed everywhere: Planning permits it, distance 0,
  fare clamps to 100 coins (L226), Atlas lists the origin itself first at "0 km,
  direction 0 degrees", and Gate will start a flight to where you already are.
  Exclude/disable the current origin in destination lists and in Atlas (or label it
  "You are here"), and block Gate when origin == dest with a spoken reason.
- Presentation: bearing is spoken as bare degrees with no compass word
  ("direction 82 degrees", not "east-northeast"); distance only in km (no NM/miles,
  though the design mock uses nm + compass); no estimated flight time in Planning or
  Atlas; route summary says "heading" for what is an initial great-circle bearing
  (it changes en route — LHE→LHR starts 314°, arrives ~80° reciprocal geometry).
- Atlas recomputes `distanceKm` inside `sortedBy` and again per row label and per
  tap (L283–285). Trivial at n=125, but precompute once with `remember(origin)` when
  search/favourites land; also `items(...)` has no stable `key`, which will bite once
  the list is filtered/reordered under TalkBack focus.

## 4. Favourites, recents, search — all absent

Verified by grep across all Kotlin sources: no favourite/favorite/bookmark/recent/
search/filter code at all; the only `sort` is Atlas distance order. SharedPreferences
(`awaz`) stores setup/language/coins/XP/name/PIN/logbook — **not** origin, destination,
favourites or recents, so every app restart resets the route to LYP→LHE (L128–129).

Consequences for a blind user today:
- **Planning (L207–211)**: one LazyColumn with 125 "From …" buttons then 125
  "To …" buttons = 250 stops, insertion order (see §1 append problem), no search
  field, no jump-to-letter, no "nearby", no favourites/recents pinned at top, and
  selecting a departure does not move focus to destinations or announce the new
  distance — it only says "Departure {city}".
- **Atlas (L280–289)**: nearest 30 to the current *origin* only. The other 95
  airports are unreachable here; you cannot change the reference point inside Atlas,
  cannot sort by direction (design mock promises By Distance / By Direction), cannot
  tap an entry to set it as destination or fly there — tap only speaks
  name/city/country/distance (not even the bearing shown in the label, nor
  elevation/runway). No landmarks/favourites as in the mock (Chenab River, K2).
- Button labels carry the IATA code in parentheses; TTS may read e.g. "LYP" as a word.
  Spelling codes letter-by-letter in the content description ("L Y P") would help.
- `byCode` (L175–178) is fine (trim + uppercase, linear scan is OK at 125) but is the
  only lookup: no city/name/country/alias search function exists to build UI on, and
  mission selection silently keeps the old route if a code ever fails to resolve
  (L197–198) while still announcing "Mission selected".

## 5. Exact improvements (priority order)

P0 — correctness/blockers
1. Remove `.roundToInt()` after `bearingDeg(...)` at MainActivity L221 and L284;
   build to confirm. Add unit tests: LYP→LHE 135 km/82°, NAN→HNL date line,
   same-point, antipodal clamp.
2. Fix MAA latitude to ~12.99; replace PNH with KTI (Techo, Phnom Penh) or mark PNH
   closed; add a `dataAsOf` date + source note in the file header and a spoken
   "approximate, for simulation" line in Atlas.
3. Block origin == destination (Planning, Ticket, Gate) with spoken feedback;
   remove/label self-entry in Atlas.
4. Decide runway semantics before any sim use: either (a) one *named* runway per
   airport — `runwayDesignator` ("03/21"), magnetic heading, length of *that* runway —
   or (b) rename fields to `longestRunwayLengthM` + `primaryRunwayHeadingDeg` and
   document magnetic vs true. Fix AMS/ZRH/DEN/LAS pairings under whichever rule.

P1 — blind-first usability (the core gap)
5. Add `region` (enum) + `icao` + `aliases` to `Airport`; move the appended 28 into
   their regions; sort Planning lists by region → country → city, Pakistan first.
6. Search in Planning and Atlas: one text field matching code/ICAO/city/airport
   name/country/alias, case/diacritic-insensitive, with spoken result count
   ("7 airports found") and empty-state speech. This single feature removes most of
   the 250-button burden.
7. Favourites + recents: long-press or a "Save favourite" action per airport,
   persisted in prefs as code list (`favCodes`, `recentCodes` max 10, `originCode`,
   `destCode`); pin Favourites then Recents then Nearby at the top of both Planning
   lists and Atlas; announce "Favourite, Lahore…" in labels. Matches the design mock.
8. Atlas: reference-point picker (default origin), sort toggle Distance/Direction,
   show all 125 (grouped by region) not just nearest 30, compass word + degrees +
   km and NM, and tap actions: "Hear details / Set as destination / Set as departure
   / Save favourite". Details speech should finally use elevation + runway.
9. Use the dead fields or delete them: elevation for arrival altitude/pressure
   flavour, runway length vs aircraft type for a spoken suitability warning
   (e.g. heavy jet into GIL 1,646 m), runway heading for takeoff/landing alignment.
   Currently `elevationFt`, `runwayHeading`, `runwayLengthM` are read nowhere.

P2 — polish
10. Shared nav math: one `Geo` object used by Airports and SimCore, with `h` clamped;
    `bearingDeg` return `Int?`/null for same-point or handle 0 km in UI.
11. Spoken code spelling ("L Y P"), compass points (16-wind), optional NM/miles and
    flight-time estimate in route summary; rename "heading" to "initial direction".
12. Data validation test: unique codes, lat/lon ranges, heading 0–359 (normalise
    LHE 360→0), runway length >0, every mission code resolves, count per region.
13. Coverage additions if growing: Pakistan GWD/Sukkur/Bahawalpur, Russia SVO,
    more Africa/South America, a few short training strips; keep total manageable
    only once search exists.

## Spot-check sources

- Faisalabad LYP: https://en.wikipedia.org/wiki/Faisalabad_International_Airport
- Chennai MAA: https://en.wikipedia.org/wiki/Chennai_International_Airport
- Denver DEN: https://en.wikipedia.org/wiki/Denver_International_Airport
- Zurich ZRH: https://en.wikipedia.org/wiki/Zurich_Airport
- Las Vegas LAS: https://en.wikipedia.org/wiki/McCarran_International_Airport
- Gilgit GIL: https://en.wikipedia.org/wiki/Gilgit_Airport
- Amsterdam AMS: https://en.wikipedia.org/wiki/Amsterdam_Schiphol_Airport
- Phnom Penh PNH closure / Techo KTI: https://en.wikipedia.org/wiki/Pochentong and
  https://en.wikipedia.org/wiki/Techo_International_Airport_(Cambodia)
