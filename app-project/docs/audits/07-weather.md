# Awaz Parwaz — Expert Audit 7/16: Weather (Open-Meteo)

Date: 2026-12-28 (PKT) · Scope: read-only audit
Files read: `app-project/app/src/main/java/com/awazparwaz/app/data/Weather.kt` (191 lines),
`.../data/Airports.kt`, `.../MainActivity.kt` (weather use, lines 133, 203–222),
`app/src/main/AndroidManifest.xml`, `app/build.gradle.kts`.
Note: `~/workspace/awaz-parwaz/data/Weather.kt` is a byte-identical duplicate of the
app copy (diff empty) — drift risk, see §9.

## Verdict

Happy path works: real Open-Meteo `current` model weather, no API key, HTTPS,
correct knots unit, complete WMO code table, called off the UI thread
(`Dispatchers.IO`, MainActivity:215), deterministic simulated fallback that is
honestly labelled "Simulated". No P0 crash bug found.

But it is **not METAR and not an observation**, the spoken pressure is the wrong
kind for aviation, the report has **no age and no airport identity**, a loaded
report silently survives a destination change, every failure is mislabelled
"Offline", and required CC-BY attribution is missing from the UI.
Overall: **P1 fixes needed before calling this "real weather" to a blind pilot.**

What is genuinely good (keep):
- `wind_speed_unit=kn` and "wind **from** …" wording are correct.
- All Open-Meteo WMO codes are mapped (0,1,2,3,45,48,51,53,55,56,57,61,63,65,
  66,67,71,73,75,77,80,81,82,85,86,95,96,99).
- Compass maths is correct at boundaries (22°→north, 23°→north-east,
  337°→north-west, 338°→north); direction is normalised to 0–359.
- 8 s connect + 8 s read timeouts; `disconnect()` in `finally`; reader closed via `use`.
- No location permission needed or requested — coordinates come from `Airports.kt`.
  Only the airport's coordinates + device IP leave the phone (disclose in privacy policy).
- `INTERNET` permission is present (Manifest line 3); it is a normal permission,
  no runtime prompt. `ACCESS_NETWORK_STATE` is absent and **not** required —
  only add it if a pre-flight connectivity check is implemented.

---

## P1 — Correctness / trust

### 1. Surface pressure spoken like QNH (Weather.kt:41, 56, 86–88)
`surface_pressure` is pressure **at ground elevation**; it falls with altitude.
At Skardu (7,316 ft), Quetta (5,267 ft), Denver, Bogotá, Mexico City the app will
speak roughly 700–850 hPa as plain "pressure … hectopascals". A pilot hears that
as QNH (≈1013) and the number looks broken/dangerous. The simulated fallback
meanwhile invents 995–1030 hPa, so live and simulated use different definitions.
Open-Meteo docs: "`pressure_msl` … reduced to mean sea level … Typically pressure
on mean sea level is used in meteorology. Surface pressure gets lower with
increasing elevation."

**Exact fix:** request `pressure_msl` instead of (or in addition to)
`surface_pressure`, and speak it labelled:
```kotlin
"pressure_msl" // in current= list, replacing surface_pressure
parts.add("sea level pressure ${pressure.roundToInt()} hectopascals")
```
If both are kept, label the second "station pressure" explicitly.

### 2. No report age, no timezone, no airport in the sentence (Weather.kt:33–96)
- No `timezone` parameter → Open-Meteo defaults to GMT; `current.time` and
  `current.interval` (900 s = 15-min model step) are returned but never parsed.
- The spoken sentence contains no airport/city and no time. In MainActivity the
  `weather` string (line 133) is **not invalidated when destination changes**
  (lines 208–210), and "Hear route summary" (line 221) then speaks the *old*
  destination's weather for the *new* route. It also never expires during a session.
- Only the destination is fetched; departure weather is never loaded, yet the
  Gate checklist asks "Weather heard" (line 248).

**Exact fix:** add `&timezone=auto&timeformat=unixtime` to the URL; parse
`current.time` (epoch seconds) and return a structured result, not a bare String:
```kotlin
data class WeatherReport(
    val airportCode: String, val text: String,
    val validAtEpochSec: Long,   // current.time
    val fetchedAtMs: Long, val simulated: Boolean
)
```
Speak e.g. `"Lahore weather, reported 12 minutes ago: …"`; compute age as
`now - validAt`, warn if > 60 min ("this report is over an hour old"), and treat
> 3 h as stale. In MainActivity: set `weather = "Weather not loaded yet"` inside
every destination/departure change, and store the code the report belongs to;
route summary must refuse/mismatch-announce if `report.airportCode != dest.code`.
Fetch departure too (two calls, or one multi-coordinate call) and label each.

### 3. "Real weather" / `fetchMetarLike` overclaims (Weather.kt:14–22, MainActivity:212)
Open-Meteo `current` is **15-minutely weather-model data** interpolated to the
model grid point nearest the coordinates (returned `latitude/longitude/elevation`
differ from the airport's and are ignored) — not a station observation, not METAR.
In mountains (Skardu, Gilgit, Kathmandu) grid elevation can differ greatly from
the airfield, skewing temperature/pressure. There is also no visibility, cloud,
precipitation amount, or dew point — the things a pilot briefing needs most.

**Exact fix:** rename to `fetchCurrentWeather`, button to "Load live weather",
and speak/announce once in Help: "Live weather is a forecast model estimate for
the airport area, not an official METAR and not for real navigation."
Add aviation fields within the ≤10-variable free-tier counting rule, e.g.
`current=temperature_2m,dew_point_2m,relative_humidity_2m,weather_code,cloud_cover,precipitation,wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl`
(visibility is available as a current variable in Open-Meteo; if added, drop
humidity to stay at 10 and speak visibility in kilometres). Optionally pass
`&elevation=<airport elevation in metres>` so the model uses airfield height.

### 4. Every failure is called "Offline" (Weather.kt:51–53, 92–94; MainActivity:216)
Non-200 (400 bad coordinates, 429 rate-limit, 5xx), DNS failure, timeout and
parse failure all collapse to `null`, and the caller always says
"Offline. Simulated: …" — false when the phone is online but the service is
busy/limited. There is no retry, no `Retry-After` handling, no `User-Agent`
identifying the app (Open-Meteo fair-use expects identifiable traffic).

**Exact fix:** return a sealed result and speak the true cause:
```kotlin
sealed interface WeatherResult {
    data class Ok(val report: WeatherReport) : WeatherResult
    data class Http(val code: Int) : WeatherResult      // 429 -> "service busy, try again in a minute"
    data object Network : WeatherResult                  // -> "could not reach weather service"
    data object Parse : WeatherResult                    // -> "weather reply could not be read"
}
connection.setRequestProperty("User-Agent", "AwazParwaz/0.1 (blind-first flight simulator)")
```
Retry once with ~1.5 s backoff on network/5xx only; never auto-retry 429.
Fallback order should be: fresh live → **last cached live report with its age
spoken** → simulated. Today a failed reload *replaces* a good live report with
simulated weather; cache per airport code (15 min in memory is enough and also
cuts API calls).

### 5. Attribution / licence (no UI credit anywhere)
Open-Meteo free API: non-commercial only, <10,000 calls/day, 5,000/hour,
600/minute; data is CC BY 4.0 — attribution is mandatory. The app credits
Open-Meteo only in a code comment and README, never on screen/by voice.
**Exact fix:** add to Planning screen and Help, visible + speakable:
"Weather data by Open-Meteo.com, CC BY 4.0." If the app ever carries ads, paid
features or a price, the free endpoint must be replaced by the commercial
`customer-api.open-meteo.com` endpoint with a key — and that key must not ship
extractable in the APK; proxy it. (Current virtual-money-only design is fine.)

---

## P2 — Parsing robustness (Weather.kt:148–155)

The regex approach works on today's response, and the comment is right that
`current_units` string values (`"temperature_2m":"°C"`) are skipped because a
number is required after the colon. Verified against the documented response
shape. Remaining hazards:

1. **First-match wins, unscoped.** `numberField` searches the whole body. The
   moment `hourly=`/`daily=`/`minutely_15=` is added, or Open-Meteo reorders
   blocks, a same-named field elsewhere can be read as "current" (hourly arrays
   happen to be safe today only because `[` follows the colon).
2. **Exponent truncation:** `1.23e1` parses as `1.23`. **`.5`** and `null` do not
   match at all. Open-Meteo normally emits plain decimals, so this is latent.
3. **Temperature is all-or-nothing:** if `temperature_2m` is null/missing the
   whole fetch fails to simulated even if wind/pressure are present; conversely
   missing wind/code/humidity are silently omitted, so a blind user cannot tell
   "calm" from "not reported" (unknown code becomes vague "Weather reported").
4. **No range validation:** a corrupt/changed response could speak humidity
   4,000% or wind 9,999 knots. Coordinates are also unvalidated — `NaN`/out-of-range
   lat/lon format into the URL and fail as a misleading "Offline".
5. **Unbounded body:** `readText()` with no size cap.

**Exact fix:** Android already bundles `org.json` — no new dependency needed.
Parse the `current` object properly (unit tests then need the `org.json` test
dependency or Robolectric), or at minimum scope the regex to the substring after
`"current":{`. Validate: lat −90..90, lon −180..180, both finite; temperature
−90..60, humidity 0..100, wind/gust 0..250 kt, direction 0..360,
`pressure_msl` 870..1085, weather_code in the known set. Cap the body read at
64 KB. Speak "wind not reported" / "condition not reported" instead of omitting.
Also close/consume `errorStream` on non-200 before `disconnect()`.

Small speech fixes: direction `0` should be spoken as **360** (also in
`simulated`, where `next(36)*10` yields 0); negative temperatures should be
spoken "minus 5" explicitly rather than relying on TTS reading "-5"; gust test
should use raw values (`windGusts >= windSpeed + 8`) not rounded ones, and the
"wind calm … gusting to 9 knots" contradiction (calm ≤1 kt with a gust) should
be suppressed or reworded. Weather text is English-only and spoken with
`speaker.say(weather)` without the Urdu flag (MainActivity:217) — in Urdu mode
it is read by the English voice; localise the sentence template or at least pass
the mode through.

Race condition: repeated taps / changing destination mid-fetch launch concurrent
requests; whichever finishes last wins and is spoken, possibly for the wrong
airport. Keep the `Job`, cancel the previous fetch, snapshot `dest` before
launch, and only assign/speak if the snapshot code is still selected. Announce
a loading state that TalkBack can find, and ignore taps while loading.

## P2 — Offline simulated fallback (Weather.kt:109–142)

Strengths: deterministic (Java `hashCode` + LCG, stable across devices), always
labelled simulated twice by the caller, all 125 airport codes produce distinct
tuples (verified by reimplementing the generator). Weaknesses:

- **Same weather forever** for an airport, every day, every season: e.g. LYP is
  permanently "Scattered showers, 5 °C, wind 100° at 19 kt"; ISB permanently
  33 °C. A regular user memorises it; it teaches nothing.
- **Unrealistic ranges/correlations:** temperature always 5–35 °C (never frost
  in Reykjavík, never 45 °C in Dubai/Karachi), wind always 2–19 kt (never calm,
  never storm), humidity 25–85%, pressure 995–1030 (MSL-like, inconsistent with
  live surface pressure — fixed by §1), visibility 4–20 km even in rain, rain
  with 25% humidity, clear sky with 85%. No fog/thunder/snow/heavy rain ever.
- `seedCode.trim().uppercase()` uses the device locale — in Turkish locale
  `ISB`/`SIN` uppercase differently, breaking the "same on every device" claim.
  Use `uppercase(Locale.ROOT)` (same bug in `Airports.byCode`).
- Empty/blank code silently yields a fixed invented report instead of an error.

**Exact fix:** seed with `code + ISO date` (keep a pure-code seed parameter for
tests/replay), derive temperature band from latitude + month, correlate
condition→humidity/visibility (rain ⇒ humidity ≥70, visibility ≤8 km; fog ⇒
visibility ≤1 km), allow calm and occasional strong wind/gusts, and add
fog/thunderstorm to the condition list. Keep the double "Simulated" labelling.

## P3 — Integration gaps

- Weather never reaches the simulator: `SimCore.kt` has no wind/weather input
  ("ignoring wind", line 250), so live wind does not affect groundspeed, drift,
  landing difficulty, or rain/thunder sounds. Passing at least wind
  direction/speed/gust + condition into `SimEngine` would make the feature real.
- No caching, no tests (no test source set exists). Add unit tests for
  `numberField`/parser with a recorded Open-Meteo JSON fixture, compass
  boundaries, simulated determinism, and the dest-change invalidation.
- Duplicate `data/Weather.kt` outside the app project (§Verdict) — delete it or
  generate it; two copies will drift.
- Add `&forecast_days=1` explicitly so a future edit cannot silently pull a
  7-day payload; coordinates at `%.4f` (~11 m) are more than precise enough.

## Suggested fix order

1. `pressure_msl` + label (§1) — one-line change, biggest trust win.
2. Structured report with airport + age; invalidate on route change (§2).
3. True error messages + cache-then-simulated fallback (§4).
4. Attribution line in UI/Help (§5); rename "real/METAR" wording (§3).
5. `org.json` parsing + validation + race guard (P2).
6. Simulated realism + `Locale.ROOT` (P2); feed wind into `SimCore` (P3).

Sources: Open-Meteo forecast API docs (current = 15-minutely model data,
timezone default GMT, `pressure_msl` vs `surface_pressure`, `current.time`/
`interval`): https://open-meteo.com/en/docs · Terms/licence (free =
non-commercial, 10,000/day, CC BY 4.0 attribution):
https://open-meteo.com/en/terms , https://open-meteo.com/en/pricing
No live API call was made from the app; response-shape checks were against the
documented schema and a local replica of the regex/generator.
