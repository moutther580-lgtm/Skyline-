# Awaz Parwaz — Audit 14/16: Performance & APK Size

Scope: `~/workspace/awaz-parwaz/app-project` (read-only audit; this report is the only file written).
Method: full source read (5 Kotlin files, 1,779 lines), Gradle/manifest/workflow read, `ffprobe` on all
78 `.ogg` assets (duration/rate/channels/bitrate), SHA-256 duplicate check, `silencedetect` spot checks,
size accounting with `du`/`ls`. No build was run (no Gradle wrapper in repo; CI uses system Gradle 8.7),
so APK figures marked *estimate* are reasoned, not measured. PCM figures are exact arithmetic from
measured durations: `duration × 44,100 Hz × 1 ch × 2 bytes` (16-bit), which is how SoundPool stores
decoded samples.

## Verdict

The app is small and the simulation core is cheap. Performance risk is concentrated in **one decision:
eagerly decoding the entire sound library into SoundPool at startup** — 619 seconds of audio,
**52.1 MiB of decoded PCM held in native memory for the life of the process**, to serve gameplay code
that only ever plays **8 files (3.7 MiB PCM)**. Everything else (recomposition, APK size, startup) is
secondary and mostly a matter of missing release-build configuration rather than bad code. Fix the
sound loading strategy and turn on R8; the rest is polish.

| # | Finding | Severity |
|---|---------|----------|
| P1 | All 78 sounds (52.1 MiB PCM) decoded into SoundPool in `remember{}` on main thread at first composition | **Critical** |
| P2 | No `OnLoadCompleteListener` — early `play()` calls silently dropped; no release/shutdown anywhere (pool, tone, TTS) | **High** |
| P3 | Gameplay one-shots are 4.3–8.0 s long; streams occupied for seconds, no `stop()`, `maxStreams=8` exhaustible | **High** |
| P4 | Cockpit `tick` state is written every 500 ms but never read — instrument text does not refresh from the tick | **High** (correctness + perf) |
| P5 | No release build type: R8 minify/shrink off, CI builds only `assembleDebug` (debuggable, unshrunk, slow Compose) | **High** |
| P6 | 41,679 B of credits/docs packaged inside `assets/sounds/` and fed to `pool.load()` | Medium |
| P7 | Monolith `AwazApp`: all state at top, no item keys, Atlas sort+haversine in composition, prefs reads in composition | Medium |
| P8 | `FLAG_KEEP_SCREEN_ON` for whole app incl. menus; weather refetch uncached, parallel taps race | Low |
| P9 | Sim/weather/content code itself: negligible CPU; a few repeated trig/regex computations | Low / OK |

---

## 1. Measured asset inventory

```
app-project total            6.6 MB   (docs/stitch-screens 1.5 MB — NOT packaged, correct)
app/src/main                 5.1 MB
app/src/main/assets/sounds   5,005,340 B  (4.77 MiB)  ← 98% of everything that ships
  78 × .ogg                  4,963,661 B  (4.73 MiB)
  5 × credits/docs              41,679 B  (AUDIT_AND_CREDITS.md 10,425; CREDITS-sounds.json 12,724;
                                           credits.csv 12,339; CREDITS-sounds.md 5,990; README.txt 201)
Kotlin source                ~104 KB, 1,779 lines (MainActivity 471, SimCore 701, Content 208,
                             Airports 202, Weather 197)
res/                         does not exist — no icon, no fonts, no drawables (size: excellent)
```

Audio format (all 78 files, uniform): **Ogg Vorbis, mono, 44,100 Hz**, bitrate 12–222 kbps,
median 67 kbps. Mono is the right call for this app.

Duration distribution is the problem, not bitrate:

```
total duration     619.0 s  (10.3 minutes of audio)
median file         10.0 s        39 files are exactly ~10 s, 10 files ~8 s, 4 files 15 s
55 files ≥ 7 s     = 4.23 MiB of the 4.73 MiB ogg, and 46.1 MiB of the 52.1 MiB decoded PCM (88.5%)
largest ogg        engine_cruise.ogg 134,627 B / 15.0 s; rain.ogg 133,476 B / 15.0 s;
                   engine_idle.ogg 130,069 B / 15.0 s; wind_rush.ogg 121,488 B / 15.0 s
                   (each = 1.26 MiB decoded PCM)
shortest           turn_tick.ogg 0.25 s (but 222 kbps — over-encoded for a tick)
exact duplicates   none (SHA-256). Near-duplicate pairs exist by size/duration, e.g.
                   gear_down.ogg = landing_touchdown.ogg = 70,467 B;
                   gear_moving.ogg = touchdown.ogg = 57,486 B;
                   failure.ogg/failure_buzz.ogg both 2.43 s; engine_* vs jet_engine_* sets;
                   rain/rain_on_aircraft, thunder/thunderstorm/lightning, brakes/brakes_taxi.
```

`soundCues` in `Content.kt` lists 81 cues; 78 files exist. Missing: `altitude_callout_100.ogg`,
`altitude_callout_500.ogg`, `altitude_callout_1000.ogg` (library taps on these fall through to the
`ToneGenerator` beep — see §2.4). Every file on disk is referenced by a cue; there are no orphan files.

Spot-check of "short" UI sounds shows the library was cut to uniform lengths, not to content:
`button_tap.ogg` is **2.57 s** for a tap; `switch_click.ogg` is **8.77 s** of repeated clicks
(silence-detect shows click/silence alternation throughout); `radio_click.ogg` and
`compass_beep.ogg` are **8.0 s / 8.1 s**. These are loop/ambience-length files being used as one-shots.

## 2. SoundPool loading — the main finding

`MainActivity.kt:64–81`:

```kotlin
class SoundPlayer(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(8)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build()
    private val ids = mutableMapOf<String, Int>()
    private val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
    init {
        try {
            ctx.assets.list("sounds")?.forEach { name ->
                try { ids[name] = pool.load(ctx.assets.openFd("sounds/$name"), 1) } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }
    fun play(file: String) {
        val id = ids[file]
        if (id != null) pool.play(id, 1f, 1f, 1, 0, 1f)
        else tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
    }
}
```

Instantiated at `MainActivity.kt:123`: `val sounds = remember { SoundPlayer(ctx) }` — i.e. during
first composition, on the main thread, before first frame is guaranteed.

### 2.1 Memory: 52.1 MiB PCM for 8 used sounds (P1, Critical)

SoundPool decodes every loaded sample to uncompressed PCM and keeps it resident; that is its design
(low-latency short clips). Here:

- All 78 files: **619 s → 52.07 MiB PCM** (16-bit mono 44.1 kHz), plus per-sample overhead, held in
  native memory (counts toward PSS, not Java heap — so heap profilers will not show it, but the
  low-memory killer will). On a 2 GB device with TalkBack + a TTS engine also resident, 52 MiB of
  mostly-idle audio is a real LMK/process-death risk, and process death mid-flight loses the flight
  (no `rememberSaveable`/saved state anywhere).
- Gameplay code references exactly **8 files** (`engine_start`, `success`, `failure`,
  `master_caution`, `gear_moving`, `brakes`, `autopilot_on`, `radio_click` — grep of
  `MainActivity.kt`): **369 KiB ogg, 44.1 s, 3.71 MiB PCM**. The other 70 files (48.4 MiB PCM) are
  reachable only from the Sound Library screen, one tap at a time — yet all are decoded up front.
- Even the 8 gameplay files are bloated: `brakes`, `engine_start`, `gear_moving`, `radio_click`
  are each 8.0 s; `autopilot_on` 4.53 s; `success` 4.27 s. Trimmed to content (≤2 s), gameplay PCM
  drops to roughly 1.2 MiB.
- 15 s files at 1.26 MiB PCM each are far outside SoundPool's intended short-clip use. Long
  ambience/engine/wind material belongs in a streaming player (`MediaPlayer`, or Media3/ExoPlayer
  if it grows) that decodes on the fly from the compressed file — near-zero resident cost — or as
  short seamless loops in SoundPool with `loop = -1`. Note the current code never loops anything
  (`pool.play(..., loop = 0, ...)`), so the 10–15 s ambience files aren't even functioning as loops;
  if played, they play once and stop. The length buys nothing today.

### 2.2 Startup / main-thread cost (P1)

The constructor runs inside `remember{}` during first composition: `assets.list()` + 83
`openFd()` + 83 `pool.load()` calls on the UI thread, competing with TTS engine binding
(`Speaker`, line 53, also constructed in `remember{}` at line 122), SharedPreferences reads, and
first Compose frame. `pool.load()` decode itself is asynchronous on SoundPool's thread, but 83
file-descriptor opens and load submissions on the main thread, plus 619 s of Vorbis decode burning
CPU in the background during the first seconds, will show up as slow/janky cold start on low-end
hardware — exactly the hardware a blind-first free app should assume. `AssetFileDescriptor`s from
`openFd()` are never closed (no `.use {}`); 83 descriptors are left to GC/finalisation.

It also loads the 5 non-audio files (`credits.csv`, `*.md`, `*.json`, `README.txt`) into the pool.
Those loads fail, `pool.load` returns 0, and `ids["credits.csv"] = 0` is stored. Harmless today only
because nothing plays them; if anything ever did, `id != null` is true for 0, so it would call
`pool.play(0, …)` and silently do nothing instead of falling back to the tone. Filter by extension
and check `id != 0`.

### 2.3 No load-complete handling — first sounds silently dropped (P2, High)

There is no `setOnLoadCompleteListener` anywhere. `pool.play()` on a sample that has not finished
decoding returns 0 and plays nothing, with no error. All loads use priority 1, so decode order is
effectively submission order (`assets.list` order is unspecified). The Setup screen's
"Test voice and sound" button and an early `engine_start.ogg` are precisely the sounds a first-run
user taps within the first seconds — while 78 files are still decoding — and they can simply not
play. For a blind user, a silently missing confirmation sound reads as "the app didn't respond."
Fix: track loaded IDs in the load-complete callback; if `play()` is called before load completes,
either queue it, play the tone fallback, or (best) preload only the small gameplay set first with
higher priority so it is ready in well under a second.

### 2.4 No lifecycle release — leak on every recreation (P2, High)

`grep` for `release()|shutdown|DisposableEffect|onPause|onStop|onDestroy|autoPause|autoResume`
across all sources: **none**. Consequences:

- `SoundPool` (52 MiB native PCM), `ToneGenerator`, and `TextToSpeech` are never released/shut down.
  `remember{}` ties them to composition, not to the Activity lifecycle, with no `DisposableEffect`
  cleanup. `configChanges="orientation|screenSize|keyboardHidden"` in the manifest prevents
  rotation recreation, but theme/font-scale/locale changes, multi-window, or process restart still
  recreate the Activity — each time constructing a new `Speaker` + `SoundPlayer` while the old pool's
  52 MiB and the old TTS binding linger until GC/finalisers run. Transient double-load ≈ 104 MiB PCM.
- No `autoPause()`/`autoResume()` or audio-focus handling: sounds keep playing (8-second one-shots!)
  when the app is backgrounded or a call comes in, and game audio + TTS + TalkBack all talk over
  each other with no ducking. `AudioAttributes` sets only `USAGE_GAME`; add
  `CONTENT_TYPE_SONIFICATION` for UI/warning cues, and request audio focus (or at minimum duck
  under speech) — for this audience, speech intelligibility is the product.
- `ToneGenerator` is created eagerly even though it is only a fallback for 3 missing files; create
  it lazily. It also uses `STREAM_MUSIC` while the pool uses `USAGE_GAME` — inconsistent routing/
  volume behaviour.

### 2.5 Stream exhaustion from long one-shots (P3, High)

`maxStreams = 8`, every `play()` is `loop = 0`, priority 1, full volume both channels, and there is
no `stop(streamId)` API at all (return value of `pool.play` is discarded). With 8-second
`gear_moving`/`brakes`/`radio_click`/`engine_start`, a user toggling gear/brakes/autopilot a few
times, plus `master_caution` on warnings, can saturate all 8 streams; SoundPool then steals the
lowest-priority/oldest stream — which may be the warning the user needed to hear. All priorities
being equal (1) means warnings get no protection. Fixes: trim one-shots to content (gear clunk
≤1.5 s, radio click ≤0.5 s), give warnings higher priority (e.g. `master_caution`/stall = 2–3,
UI = 0–1), keep stream IDs for anything long and stop/restart rather than stacking, and consider
`maxStreams` 12–16 once clips are short (cheap when clips are short).

### 2.6 Exact fix: tiered loading

```kotlin
class SoundPlayer(ctx: Context) {
    private val appCtx = ctx.applicationContext
    private val pool = SoundPool.Builder().setMaxStreams(12)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()
    private val ids = mutableMapOf<String, Int>()
    private val loaded = mutableSetOf<Int>()
    private var tone: ToneGenerator? = null

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loaded += sampleId
        }
        // Tier 1: only what gameplay plays. ~3.7 MiB PCM today, ~1.2 MiB after trimming.
        GAMEPLAY_SOUNDS.forEach { load(it, priority = 2) }
    }

    private fun load(file: String, priority: Int = 1): Int {
        ids[file]?.let { return it }
        val id = try {
            appCtx.assets.openFd("sounds/$file").use { pool.load(it, priority) }
        } catch (_: Exception) { 0 }
        if (id != 0) ids[file] = id
        return id
    }

    /** Sound Library: decode on first tap, keep cached; or unload on leaving the screen. */
    fun play(file: String, priority: Int = 1) {
        val id = load(file, priority)
        if (id != 0 && id in loaded) pool.play(id, 1f, 1f, priority, 0, 1f)
        else beep() // not decoded yet / missing file: audible feedback, never silence
    }

    fun release() { pool.release(); tone?.release(); tone = null }

    companion object {
        val GAMEPLAY_SOUNDS = listOf(
            "engine_start.ogg", "success.ogg", "failure.ogg", "master_caution.ogg",
            "gear_moving.ogg", "brakes.ogg", "autopilot_on.ogg", "radio_click.ogg",
            "button_tap.ogg", "stall_warning.ogg" // add as gameplay starts using them
        )
    }
}
```

And bind lifetime to the composition/Activity:

```kotlin
val sounds = remember { SoundPlayer(ctx) }
val speaker = remember { Speaker(ctx) }
DisposableEffect(Unit) {
    onDispose { sounds.release(); speaker.shutdown() } // Speaker needs tts?.shutdown()
}
```

Long ambience/engine/wind/rain (anything meant to run continuously) should move to a single
streaming `MediaPlayer` (looping, volume tied to throttle/speed — which is also better game feel
than one-shot 15 s clips), not SoundPool at all. That removes the 4 × 15 s files and most 10 s
ambience from PCM entirely.

Expected result: resident audio PCM **52.1 MiB → ~1–4 MiB**, startup decode work down ~95%,
first-tap sounds reliable.

## 3. Recomposition & UI performance

Overall the UI is simple (buttons and text, no images, no animations) and will run fine on low-end
devices once the debug build is gone (§5). Issues found, in order:

### 3.1 Cockpit tick never invalidates the UI (P4, High)

`MainActivity.kt:329–361`: `var tick by remember { mutableIntStateOf(0) }`, and the
`LaunchedEffect(paused)` loop does `delay(500); val events = e.tick(2.0); tick++`. But **`tick` is
never read anywhere in the composition** — the instrument `Text`s read `e.state` directly, and
`FlightState` is a plain mutable class, not snapshot state. A snapshot-state write only invalidates
composables that read it, so the speed/altitude/heading/phase text does **not** refresh every
500 ms; it refreshes only incidentally when `paused`, `buttonsMode`, or `lastWarning` changes.
(Speech output is unaffected, which is why this can go unnoticed in audio-first testing — but
low-vision users reading the big text get stale instruments.)

Fix without recomposing the whole cockpit twice a second: read `tick` only in a small header
composable, and keep the 15-button `LazyColumn` in a separate composable that does not read it
(buttons already capture `e` and read `e.state` inside click lambdas, which is fine). Better
long-term: expose flight state as `StateFlow`/snapshot state from the engine. Also note the loop
is `delay(500)` + work, so game time drifts slower than the intended ×4; use a deadline-based loop
if timing accuracy matters. `LaunchedEffect(paused)` restarting on pause toggle is acceptable.
`finish()` being called from inside the effect (which mutates `coins`/`xp`/`screen` in the parent)
works but is fragile; a `LaunchedEffect(phase)` or callback is cleaner.

### 3.2 Monolith state hoisting (P7, Medium)

`AwazApp()` (line 119) holds every piece of state (`screen`, `urdu`, `coins`, `xp`, `origin`,
`dest`, `aircraftIdx`, `engine`, `report`, `weather`) and contains all 17 screens in one `when`.
Any state change recomposes the current screen branch. `BigButton` takes `String`/`Color`/lambda;
the lambdas capture state, so they are new instances each recomposition and `BigButton` cannot skip.
At this UI size (≤ ~30 visible buttons) the cost is small — but it is multiplied by the debug build
(§5) and by TalkBack traversal. Cheap wins:

- Extract each screen to its own `@Composable` function taking only the state it needs.
- `MaterialTheme(colorScheme = darkColorScheme(...))` (line 139) allocates a new `ColorScheme` on
  every recomposition of `AwazApp`; hoist to a top-level `val`.
- `BigButton` builds `ButtonDefaults.buttonColors(...)` and a `semantics{}` lambda per call per
  recomposition; hoist the two colour schemes to top-level vals.
- Add `key =` to every `items(...)`: airports `key = { it.code }`, cues `key = { it.fileName }`,
  lessons/missions/gestures by title. Currently no keys anywhere, so list identity is positional.
- HOME's `LazyColumn { item { /* 13 BigButtons */ } }` composes all 13 buttons eagerly inside one
  item — laziness bought nothing; either use a scrolling `Column` or one `item` per button.
  PLANNING puts `Airports.all` (≈126 entries) into one `LazyColumn` twice (from/to) — lazy
  composition keeps this OK, but with keys + extracted row composable it gets cheaper and TalkBack
  behaviour more predictable.
- ATLAS (line 283): `Airports.all.sortedBy { Airports.distanceKm(origin, it) }.take(30)` runs in
  composition — 126 haversines + a sort on every recomposition of that screen — and each visible
  row recomputes `distanceKm` + `bearingDeg` again in composition and a third time in the click
  lambda. Wrap in `remember(origin) { ... }` computing `(airport, km, bearing)` triples once.
  Similarly HANGAR's `aircraftTypes.withIndex().toList()` allocates per recomposition;
  `itemsIndexed(aircraftTypes)` avoids it. `rankFor(xp)` (linear scan of 7 ranks) and PLANNING's
  `distanceKm` in composition are trivial; leave them.
- `prefs.getString("logbook", …)` is read in composition (lines 292–293) and in `onFinish`
  (line 268). SharedPreferences reads are in-memory after first load, so this is not disk I/O per
  frame — but the logbook is an **unbounded growing string**: every flight appends a line, the whole
  string is laid out in one `Info(...)` Text and spoken whole on request. After hundreds of flights
  that is a large text layout and an unusable speech dump. Cap it (e.g. last 50 flights) or store
  per-flight entries. `save()` uses `apply()` — correct, async.
- LOGIN and GATE keep `remember` state (`name`, `pin`, `checks`) inside `when` branches, so it is
  discarded when leaving and returning to the screen. Not a perf bug, but the checklist resetting
  on back-navigation will feel like one. Hoist or use `rememberSaveable`.
- `Screen.COCKPIT` null-engine branch writes state during composition
  (`if (e == null) { screen = Screen.HOME }`, line 264) — a side effect in composition causing an
  extra recomposition pass; move to `LaunchedEffect`.
- No `rememberSaveable` anywhere: process death (more likely with 52 MiB PCM resident, §2.1) loses
  screen, route, and in-progress flight. Persist at least screen/route/aircraft.

### 3.3 Gesture handling — OK

`pointerInput(Unit)` with a manual `awaitPointerEventScope` loop is fine; per-event allocation is
minimal. `System.currentTimeMillis()` calls are cheap. No issue.

## 4. Memory summary

| Consumer | Size | Notes |
|----------|------|-------|
| SoundPool decoded PCM | **52.07 MiB native** | 619 s × 88,200 B/s. The dominant cost; §2 fix → 1–4 MiB |
| TTS engine | external process | Bound, never shut down; recreation leaks binding |
| Compose + Material3 runtime | few MiB | Normal; debug build inflates (§5) |
| Airports (126) + Content (81 cues, 8 lessons…) | < 200 KB | Static lists, fine |
| Logbook string | unbounded growth | Cap entries (§3.2) |
| Bitmaps/images | 0 | No `res/`, no image loading — excellent |
| Sim engine | negligible | `events` list + warning map per tick |

`SimCore.tick()` allocates one `MutableList` + occasional strings every 500 ms, and calls
`distanceToDestKm()` (haversine) 2–3× per tick (autopilot, phase update, advice/status) plus
`bearingToDest()` in steering. At 2 ticks/sec this is unmeasurable; if tick rate ever rises to
per-frame, cache distance/bearing once per tick. Weather fetch correctly runs on `Dispatchers.IO`
with 8 s timeouts; it recompiles 7 `Regex` objects per fetch (`numberField`) and reads the whole
(small) body with `readText()` — both negligible at tap frequency. Real weather issues are
behavioural: no cache (every tap refetches), no in-flight guard (double-tap launches parallel
fetches racing to write `weather`), and no cancellation when leaving PLANNING. Add a simple
`remember`ed last-fetch timestamp + `Job` guard.

Battery: `FLAG_KEEP_SCREEN_ON` (line 88) is set for the whole app including menus/settings —
restrict it to the cockpit (set on entering COCKPIT, clear on exit), especially since gesture mode
is a black screen where the display is pure battery cost. (A future "screen curtain" via
`WindowManager.LayoutParams.screenBrightness = 0f` in gesture mode would help further.)

## 5. APK size & build configuration (P5, High)

`app/build.gradle.kts` has **no `buildTypes` block at all** — so release defaults apply:
`isMinifyEnabled = false`, `isShrinkResources = false`, no ProGuard/R8, no resource shrinking, no
baseline profile. And `.github/workflows/build.yml` runs only `gradle assembleDebug` and uploads
`app-debug.apk`. So the only artifact ever produced is a **debuggable, unshrunk** APK: largest
possible dex, Compose runtime with debug checks, slower recomposition, `android:debuggable=true`.
If that debug APK is what testers/users install, both size and runtime performance are at their worst.

Dependencies are lean and appropriate (Compose BOM 2024.09.00, `activity-compose` 1.9.2,
material3, ui, foundation — the explicit `foundation` line is redundant since material3 brings it
transitively, but Gradle dedupes, so it costs 0 bytes). No image/network/JSON libraries — good.
No native libraries, so ABI splits are irrelevant; no `res/`, so density/language splits buy almost
nothing. Estimated sizes (*estimate*, no build run): debug APK ≈ 13–17 MB (4.73 MiB assets stored
near-uncompressed — Vorbis doesn't recompress — plus unshrunk Compose/Material3 dex); release with
R8 ≈ 7–8.5 MB, of which sounds are ~4.8 MB, i.e. **assets become ~60–65% of the shipped size** and
the only meaningful lever left. Ship an AAB to Play; keep a universal APK for direct sharing.

Exact fix:

```kotlin
// app/build.gradle.kts
android {
    // ... existing config ...
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
        // assets are already-compressed ogg; don't waste build time recompressing
        // (aapt2 already stores .ogg uncompressed by default — verify, don't assume)
    }
}
```

Plus: empty `app/proguard-rules.pro` to start (Compose/Material3 consumer rules handle themselves;
this app has no reflection/serialization to keep), CI job for `assembleRelease`/`bundleRelease`
alongside debug, and a Baseline Profile (`androidx.profileinstaller` + generated profile) once
there is a release build — worthwhile for Compose cold start on low-end devices. Also add
`gradle.properties` (`org.gradle.jvmargs`, `android.nonTransitiveRClass=true`,
`kotlin.code.style=official`) and commit the Gradle wrapper (`gradlew` + `gradle/wrapper/`) so
builds are reproducible instead of depending on CI's pinned Gradle 8.7.

Asset-side size levers, quantified from measured durations (ogg saving assumes same bitrate;
PCM saving is exact):

| Change | Ogg size | Decoded PCM | Saving |
|--------|----------|-------------|--------|
| Today (78 files, 619 s) | 4.73 MiB | 52.1 MiB | — |
| Cap every file at 6 s (trim tails) | ~3.05 MiB | 33.7 MiB | −1.69 MiB APK, −18.4 MiB RAM |
| Cap every file at 4 s | ~2.18 MiB | 24.2 MiB | −2.55 MiB APK, −27.9 MiB RAM |
| Cap every file at 3 s | ~1.68 MiB | 18.6 MiB | −3.05 MiB APK, −33.5 MiB RAM |
| Resample ambience/wind/rain to 22.05 kHz | small (bitrate-bound) | halves those files | e.g. all-file 22.05 kHz → 26.0 MiB PCM |
| Re-encode at ≤48 kbps mono (from median 67) | ~3.7 MiB | unchanged | ~−1.0 MiB APK |
| Move 5 credits/docs out of `assets/` | −41,679 B | — | also stops `pool.load` on text files |
| Drop near-duplicate variants (gear/touchdown, failure pair, engine vs jet set…) | −0.3…0.6 MiB | −3…6 MiB | needs listening check, not just sizes |

Recommended combination: trim one-shots to content (clicks ≤0.5 s, gear/brakes ≤1.5 s, chimes
≤2 s), cut ambience to 4–6 s seamless loops or stream them, 32 kHz for ambience/wind/rain
(37.8 MiB PCM if applied to everything; perceptually fine for noise-like material), keep 44.1 kHz
for warnings/chimes. Realistic end state: **assets ≈ 2.0–2.5 MiB, resident PCM ≈ 1–4 MiB** with
tiered loading, release APK ≈ 4.5–5.5 MB (*estimate*).

Do **not** switch to Opus-in-Ogg to save space while `minSdk = 26`: SoundPool/MediaExtractor Opus
support is not reliable on API 26–28. Vorbis mono is the right format here; the win is duration,
not codec.

## 6. Priority fix list (exact, in order)

1. **Tiered sound loading** (§2.6): preload only the 8 gameplay sounds; decode library sounds on
   first tap; stream/loop long ambience via `MediaPlayer` instead of SoundPool.
   *52.1 → ~1–4 MiB RAM; startup decode −95%.*
2. **`setOnLoadCompleteListener` + audible fallback** when a sound isn't decoded yet — never silent
   failure for a blind user. Filter non-`.ogg` in loader; treat `id == 0` as failure.
3. **Release everything**: `DisposableEffect` → `pool.release()`, `tone.release()`,
   `tts.shutdown()`; `autoPause/autoResume` + audio focus/ducking under speech.
4. **Trim one-shots to content** (radio_click 8.0 s → ≤0.5 s, gear_moving/brakes 8.0 s → ≤1.5 s,
   button_tap 2.57 s → ≤0.3 s, switch_click 8.77 s → single click); warning priority > UI priority;
   keep stream IDs and `stop()` instead of stacking.
5. **Release build**: R8 `isMinifyEnabled` + `isShrinkResources`, CI `bundleRelease`/`assembleRelease`,
   stop shipping the debug APK; add wrapper + `gradle.properties`; Baseline Profile after.
6. **Cockpit tick**: read `tick` in a small header composable only (or StateFlow from engine) so
   instruments refresh at 2 Hz without recomposing 15 buttons.
7. **Move credits/docs out of `assets/sounds/`** (−41,679 B, stops loading text into SoundPool);
   surface credits in-app from `Content.kt` if attribution must ship.
8. **Recomposition hygiene**: hoist `ColorScheme`/button colours to vals, `key=` on all `items()`,
   `remember(origin)` for Atlas distances, extract screen composables, cap logbook, move
   `screen = HOME` out of composition, `rememberSaveable` for route/screen.
9. **Battery/behaviour**: `FLAG_KEEP_SCREEN_ON` only in cockpit; weather cache + single-flight guard.

## 7. What is already good

Mono Vorbis throughout; no images/fonts/`res` bloat; `docs/` screenshots not packaged; lean
dependency set with no JSON/image/network libraries; weather on IO dispatcher with timeouts and
offline fallback; `apply()` not `commit()`; `pointerInput(Unit)`; sim core is allocation-light and
platform-free; `configChanges` avoids rotation recreation (trade-off noted in §2.4/§3.2); minSdk 26
is a sensible floor. The performance story of this app is one loading-strategy fix plus turning on
the release build — not a rewrite.
