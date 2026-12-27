# Awaz Parwaz — Audit 01/16: Compile / Gradle

Date: 2026-12-28. Scope: `~/workspace/awaz-parwaz/app-project` (read-only; no source edited).
Method: static audit of all Gradle files, manifest, workflow, and all 5 Kotlin files
(1,779 lines: MainActivity 471, Content 208, Airports 202, Weather 197, SimCore 701),
cross-checked symbols/imports/assets by script. **No local build was run** — this machine
has no JDK, Gradle, Kotlin compiler, or Android SDK (`java: command not found`), so
"will compile after fixes" is a static judgement, not a proven build. First GitHub Actions
run is the real proof.

## Verdict: WILL NOT COMPILE as-is — 3 blockers, all small fixes

| # | Severity | Where | Problem |
|---|----------|-------|---------|
| B1 | BLOCKER | `gradle.properties` (missing, project root) | No `android.useAndroidX=true`; AGP's AAR-metadata check fails on the AndroidX/Compose dependencies |
| B2 | BLOCKER | `MainActivity.kt:221` | `Airports.bearingDeg(...).roundToInt()` — `bearingDeg` returns `Int` (`Airports.kt:193`); `roundToInt()` exists only on `Double`/`Float` → unresolved reference |
| B3 | BLOCKER | `MainActivity.kt:284` | Same `Int.roundToInt()` error in World Atlas button label |

After B1–B3, no further compile errors were found statically; `gradle assembleDebug`
in the existing workflow is expected to produce the APK.

## Exact fixes (apply in this order)

### B1 — add `app-project/gradle.properties` (new file, project root, next to `settings.gradle.kts`)
```properties
android.useAndroidX=true
android.nonTransitiveRClass=true
org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8
kotlin.code.style=official
```
Why: every dependency in `app/build.gradle.kts:22-26` is AndroidX. Without this flag
AGP 8.5 fails `:app:checkDebugAarMetadata` with "Configuration
`:app:debugRuntimeClasspath` contains AndroidX dependencies, but the
`android.useAndroidX` property is not enabled". This fires before Kotlin compilation,
so it is likely the first error CI would show. (Do **not** add `android.enableJetifier` —
no legacy support libraries are used.)

### B2 — `app/src/main/java/com/awazparwaz/app/MainActivity.kt:221`
Change `heading ${Airports.bearingDeg(origin, dest).roundToInt()} degrees`
→ `heading ${Airports.bearingDeg(origin, dest)} degrees`
(`bearingDeg` already returns a rounded `Int`, `Airports.kt:193-201`.)

### B3 — `MainActivity.kt:284`
Change `direction ${Airports.bearingDeg(origin, a).roundToInt()} degrees`
→ `direction ${Airports.bearingDeg(origin, a)} degrees`

Alternative single-point fix for B2+B3: change `Airports.bearingDeg` return type to
`Double` — **not recommended**; the two call-site edits above are smaller and keep the
already-correct `Int` API. Note `SimEngine.bearingToDest()` (`SimCore.kt:240`) returns
`Double`, so its `.roundToInt()` at `MainActivity.kt:468` is correct and must stay.

## P1 — fix before/with first CI run (not compile blockers, but real)

1. **No Gradle wrapper** (no `gradlew`, `gradlew.bat`, `gradle/wrapper/`).
   CI works because `.github/workflows/build.yml:10-12` installs Gradle 8.7 via
   `gradle/actions/setup-gradle@v3` and calls bare `gradle`. But `README.md:5`
   (`gradle assembleDebug`) fails on any machine without Gradle ≥ 8.7 installed, and
   builds are not reproducible. Fix once, on a machine with Gradle:
   `gradle wrapper --gradle-version 8.7`, commit the 4 wrapper files, change
   workflow line 12 to `./gradlew assembleDebug --stacktrace` (setup-gradle step can
   stay for caching; drop its `gradle-version` input), README to `./gradlew assembleDebug`.
2. **Coroutines used but not declared.** `MainActivity.kt:43-46` imports
   `kotlinx.coroutines.*` (`Dispatchers`, `delay`, `launch`, `withContext`); no
   coroutines dependency in `app/build.gradle.kts:21-27`. It currently resolves only
   transitively (activity-compose → lifecycle-runtime-ktx / compose runtime expose it),
   so it compiles today but breaks silently if those transitives change. Add to
   `app/build.gradle.kts` dependencies:
   `implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")`
   (1.8.1 pairs with Kotlin 2.0.20).
3. **Cockpit display never refreshes** (`MainActivity.kt:332,350-356,364-368`):
   `tick` state is incremented every 500 ms but never *read* in composition, so
   Compose does not recompose and speed/altitude/heading text stays frozen until some
   other state changes. Fix: read it in the `Column`, e.g. add `val t = tick` before
   the status `Text`s (or include `$tick` in a debug line). Compile-adjacent runtime bug.
4. **State write during composition** (`MainActivity.kt:264`):
   `if (e == null) { screen = Screen.HOME }` inside the `when` — compiles, but writing
   snapshot state while composing can loop/warn. Fix:
   `if (e == null) LaunchedEffect(Unit) { screen = Screen.HOME }`.
5. **3 missing sound assets** referenced in `Content.kt:109-111` but absent from
   `app/src/main/assets/sounds/`: `altitude_callout_1000.ogg`,
   `altitude_callout_500.ogg`, `altitude_callout_100.ogg`. Not a compile error
   (assets are runtime-loaded; `SoundPlayer.play` falls back to a beep,
   `MainActivity.kt:76-80`), but Sound Library buttons for these 3 cues will beep
   instead of playing a callout. Either add honestly-licensed files with those exact
   names or remove the 3 `SoundCue` entries. All other 78 `.ogg` files are referenced
   and present (81 cues total, 78 files, ~5.0 MB).
6. **Workflow must sit at repo root.** `.github/workflows/build.yml` only runs if
   `app-project/` **is** the GitHub repo root. If the repo root is `awaz-parwaz/` or
   higher, Actions will never see it, and `gradle assembleDebug` + artifact path
   `app/build/outputs/apk/debug/app-debug.apk` (line 14) would also be wrong.
   Confirm upload layout before first push. Hardening for the same file:
   add `permissions: { contents: read }`, `timeout-minutes: 20`, and
   `if-no-files-found: error` on the upload step (default is warn, which can hide a
   missing APK behind a green run). Runner's preinstalled Android SDK + AGP
   auto-download of platform 34/build-tools 34.0.0 normally works; if CI fails on SDK
   licences, add `android-actions/setup-android@v3` before the Gradle step.

## P2 — warnings / hygiene (compile fine, fix when convenient)

- **Unused imports** `MainActivity.kt:9-10` (`VibrationEffect`, `Vibrator`) — warnings
  only. Note manifest declares `VIBRATE` (`AndroidManifest.xml:4`) but no code vibrates;
  either implement haptics or drop import + permission.
- **Unused variable** `val ctx` in `Cockpit` (`MainActivity.kt:331`).
- **No app icon / no `res/` at all.** Manifest (`AndroidManifest.xml:5`) has no
  `android:icon`/`android:roundIcon`, label is a literal, theme is
  `@android:style/Theme.Material.NoActionBar` (exists in framework, so no missing-resource
  error; there are zero `R.*`/`@string`/`@drawable` references in code). Debug APK gets
  the default Android icon — fine for testing, not for Play/release. Add
  `res/mipmap-anydpi-v26/ic_launcher.xml` + foreground drawable and reference it.
- **No `.gitignore`** — `build/`, `.gradle/`, `local.properties` risk being uploaded.
  Add standard Android `.gitignore` before first push.
- **`allowBackup="true"`** (`AndroidManifest.xml:5`) with pilot PIN hash in
  SharedPreferences (`MainActivity.kt:160`): backup extraction exposes `pinHash`.
  Consider `android:allowBackup="false"` or `dataExtractionRules`. Also no
  `android:supportsRtl` (Urdu UI — add `true`).
- **Resource leaks:** `Speaker` TTS never `shutdown()`, `SoundPlayer` pool/tone never
  released (`MainActivity.kt:53-81`); both are `remember`ed with no `DisposableEffect`.
  `SoundPlayer` init also synchronously loads all 83 files in `assets/sounds/`
  (including `.md`/`.json`/`.txt`/`.csv`, which fail `pool.load` and are caught) on the
  main thread during first composition — filter to `.ogg` and/or load off-main to avoid
  first-frame jank. SoundPool is also a poor fit for long ambience/engine loops
  (decoded-size limits) — runtime concern for the audio audit, not compile.
- **`kotlinOptions { jvmTarget = "17" }`** (`app/build.gradle.kts:18`) is deprecated in
  Kotlin 2.0 in favour of `compilerOptions`, warning only.
- **No release config:** no `buildTypes.release`/signing/`proguard-rules.pro`;
  `assembleRelease` would be unsigned+unminified. Workflow only builds debug — fine
  for now, required before any Play submission.
- **targetSdk 34** (`app/build.gradle.kts:12`): fine for sideload/debug; Play requires
  targetSdk 35 for new apps, and AGP 8.5.2 maxes at API 34 — raising target means
  AGP ≥ 8.6 + Gradle ≥ 8.7 (8.9 for AGP 8.7) + compileSdk 35 together.
- **No tests** (`src/test`, `src/androidTest` absent, no test deps) — `gradle test`
  is NO-SOURCE; workflow has no lint/test step. Optional: add `lintDebug` step later.
- `docs/stitch-screens/` inside the project is not compiled or packaged (outside
  `src/main`) — only repo bloat if pushed.

## Checked and OK (no action)

- **Version matrix is coherent:** AGP 8.5.2 + Gradle 8.7 (AGP 8.5 minimum is exactly
  8.7) + JDK 17 (workflow `build.yml:8-9`, temurin) + compileSdk/targetSdk 34 (AGP 8.5
  max API) + Kotlin 2.0.20 with matching `org.jetbrains.kotlin.plugin.compose` 2.0.20
  (root `build.gradle.kts:2-4`, `apply false` pattern correct) + Compose BOM
  2024.09.00. `buildFeatures { compose = true }` with the Compose compiler plugin —
  no `composeOptions`/compiler-extension version needed. Java/Kotlin target 17 aligned
  (`app/build.gradle.kts:17-18`).
- **Repositories:** `settings.gradle.kts:1-2` — pluginManagement + dependencyResolution
  with `FAIL_ON_PROJECT_REPOS`, google()+mavenCentral() (+gradlePluginPortal for
  plugins). Correct; nothing else needed for these dependencies.
- **Dependencies:** BOM-managed `material3`/`ui`/`foundation` without versions is
  correct; `activity-compose:1.9.2` explicit (not in BOM) correct; `foundation`/`ui`
  are redundant (pulled by material3) but harmless. No `core-ktx` needed — no
  `androidx.core` usage. `namespace` == `applicationId` == package
  `com.awazparwaz.app`, manifest activity `.MainActivity` resolves, `exported="true"`
  present (required targetSdk ≥ 31), INTERNET permission covers Open-Meteo HTTPS
  (no cleartext needed).
- **Imports/symbols:** all cross-file references resolve — `lessons`, `gestureGuide`,
  `soundCues`, `missions`, `careerRanks` (Content), `Airport`/`Airports.all/byCode/
  distanceKm/bearingDeg` (Airports), `WeatherClient.fetchMetarLike/simulated`
  (Weather), `aircraftTypes`, `FlightPhase`, `SimEngine` + every `e.*`/`s.*` member
  used in MainActivity exists in SimCore with matching types. Wildcard imports
  (`material3.*`, `runtime.*`, `layout.*`) cover `darkColorScheme`, `mutableIntStateOf`,
  `LaunchedEffect`, `ColumnScope`, `heightIn`, etc. `OutlinedTextField` is stable in
  material3 1.3 (BOM 2024.09) — no `@OptIn(ExperimentalMaterial3Api)` needed.
  `pointerInput`/`awaitPointerEventScope`/`changes.consume()` usage
  (`MainActivity.kt:377-425`) matches Compose UI 1.7 API. Nested quotes in string
  templates, destructuring in `items(...)`, `remember` inside `when` branches
  (LOGIN/GATE) all compile.
- **Data integrity (compile-adjacent):** 125 airports, no duplicate codes; all 10
  mission from/to codes exist in `Airports.all`; default `LYP`/`LHE` exist so
  `Airports.all.first()`/`all[1]` fallbacks are unreachable but safe. Brace/paren
  balance clean in all 5 files; no `!!`, no TODO/FIXME.
- **Workflow basics:** checkout v4 / setup-java v4 / setup-gradle v3 /
  upload-artifact v4 are valid; artifact path matches AGP debug output name;
  `on: [push, workflow_dispatch]` valid.

## Bottom line for the parent agent

Apply B1 (new `gradle.properties`), B2, B3 (delete two `.roundToInt()`), plus P1.2
(coroutines dependency) in the same edit pass; confirm `app-project/` is the repo root
(P1.6) before pushing. Then the first Actions run is the compile proof this audit
could not run locally. P1.3 (frozen cockpit text) should ride along — it is a one-line
fix a blind pilot would hit immediately in buttons mode.
