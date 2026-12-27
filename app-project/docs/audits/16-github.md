# Awaz Parwaz — Expert 16/16: GitHub / Actions / APK Audit

Date: 2026-12-28 (PKT). Read-only audit; nothing pushed, no code changed.
Project: `~/workspace/awaz-parwaz/app-project`
Repo: `moutther580-lgtm/Sky-voice-` (trailing hyphen is part of the name)

## Verdict in one line

Workflow is basically correct and would probably build a debug APK **once the
code is actually in the repo**, but right now the repo contains no app code at
all, there is no Actions run and no APK artifact, one required config file is
missing locally, and the Muse GitHub push route can never deliver the 78 `.ogg`
sounds — so any APK built from a Muse text push will be a beep-fallback test
APK, not the full-sound app. Coordinator must say exactly that.

## 1. Remote repo state (verified read-only via GitHub connector)

- `github status`: connected, account `moutther580-lgtm` (default). This proves
  OAuth only — **not** that `Sky-voice-` is selected for the Muse GitHub App.
- Repo exists, **public**, default branch `main`, created 2026-12-27T18:55Z,
  last updated 2026-12-27T18:56Z.
- Root contains exactly 2 files: `code.html` (14,616 B) and `screen.png`
  (92,268 B). Only 2 commits (`4c2971a`, `db5c79b`, "Create code.html/screen.png
  via GitHub by Tech For VI").
- No `.github/workflows/build.yml`, no `app/`, no Gradle files remotely.
  Therefore: **no Actions run has ever happened for this app, no artifact
  exists, no APK exists.** Do not tell the owner an APK is building/ready.
- Read calls succeeding proves nothing about write access: the repo is public,
  so anyone can read it. The earlier 403 (per coordinator handoff: Muse GitHub
  App not selected for this repo) remains the best evidence on write access.
  This audit did not re-attempt a push (read-only instruction).

## 2. Workflow correctness (`.github/workflows/build.yml`, local)

```yaml
name: Build Awaz Parwaz APK
on: [push, workflow_dispatch]
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17' }
      - uses: gradle/actions/setup-gradle@v3
        with: { gradle-version: '8.7' }
      - run: gradle assembleDebug --stacktrace
      - uses: actions/upload-artifact@v4
        with: { name: AwazParwaz-debug-apk, path: app/build/outputs/apk/debug/app-debug.apk }
```

What is right:

- YAML parses; triggers on any push + manual dispatch. Good.
- Toolchain match: AGP 8.5.2 + Kotlin/Compose plugin 2.0.20 + compileSdk 34
  requires JDK 17 and Gradle 8.7+ — workflow supplies exactly Temurin 17 and
  Gradle 8.7. GitHub-hosted `ubuntu-latest` runners ship the Android SDK
  (API 34 included) with licenses accepted, so no SDK setup step is needed.
- No Gradle wrapper in the project (`gradlew`, `gradle/wrapper/` absent) —
  workflow correctly works around this by installing Gradle and calling
  `gradle`, not `./gradlew`. (Local README claim "`gradle assembleDebug` with
  JDK 17 + Android SDK 34" is consistent.)
- Artifact path is the exact AGP debug output:
  `app/build/outputs/apk/debug/app-debug.apk`. Artifact name
  `AwazParwaz-debug-apk` is fine. Debug APK is debug-signed: installable by
  sideload, **not** Play-Store ready. Say so if asked.
- Manifest needs no `res/` (platform theme, no icon/string refs, `exported`
  declared) — missing `res/` and launcher icon will not break the build
  (default Android icon instead).

Gaps / hardening (fix in the same text push, before first run):

1. **BLOCKER-ish: no `gradle.properties`.** Project uses AndroidX/Compose
   everywhere but lacks `android.useAndroidX=true` (the successful TactileBand
   project has it, plus `org.gradle.jvmargs` and `android.nonTransitiveRClass`).
   On AGP 8.5 this at minimum warns ("contains AndroidX dependencies, but the
   `android.useAndroidX` property is not enabled") and is a known build-failure
   cause in this configuration. Add the file before pushing; do not spend the
   first Actions run discovering it.
2. No `.gitignore` — after any local build, `app/build/`, `.gradle/`,
   `local.properties` could be swept into a snapshot manifest. Add standard
   Android `.gitignore` and select files explicitly anyway.
3. `kotlinx.coroutines` is imported in `MainActivity.kt` but not declared in
   `app/build.gradle.kts`; it currently only arrives transitively
   (activity-compose → lifecycle). Probably compiles, but fragile — declare
   `kotlinx-coroutines-android` explicitly.
4. Workflow hardening (copy the proven TactileBand pattern): add
   `permissions: contents: read`, `concurrency` cancel-in-progress,
   `timeout-minutes: 20`, and on upload-artifact
   `if-no-files-found: error` + `retention-days: 30`. Without
   `if-no-files-found: error`, a missing APK can produce a green run with no
   artifact — exactly the false-success trap to avoid. Optionally add a
   `ls -lh app/build/outputs/apk/debug/` step so the log proves APK size.
5. `ubuntu-latest` / action majors are unpinned but current; acceptable.
   Keep `gradle-version: '8.7'` pinned (no wrapper to fall back on).
6. No local build has ever been done here: no JDK/Gradle on this VM, no
   `app/build/` output. Kotlin compile errors, if any, will first surface in
   Actions. First run is a compile test, not a guaranteed APK.

## 3. The binary-sounds problem (the real constraint)

- Local project: 128 files, 6.6 MB. Binary files: **78 `.ogg`** in
  `app/src/main/assets/sounds/` (4,963,661 B total, real Ogg/Vorbis verified)
  + **16 `screen.png`** in `docs/stitch-screens/` (1,231,545 B).
- Muse `push_files` snapshot (per connector snapshot-push reference):
  UTF-8 text only, ≤2,000 files / ≤16 MiB; **any non-UTF-8 file rejects the
  whole snapshot — nothing is pushed.** Including even one `.ogg`/`.png`
  fails the entire push. This is a connector limit, not a repo-selection
  issue: selecting the repo in the GitHub App fixes the 403, it does **not**
  make binary push possible.
- Consequence of a text-only push: code + workflow + credits text go up,
  Actions builds an APK with **zero sound files**. Code degrades gracefully:
  `SoundPlayer` lists `assets/sounds`, catches failures, and `play()` falls
  back to a `ToneGenerator` beep (MainActivity.kt:65-81). TTS voice still
  works. So the APK runs and is testable for menus/gestures/TTS, but every
  engine/gear/warning cue is a beep. That must be labelled honestly:
  "test APK, sounds abhi nahi, beep fallback" — never "full app ready".
- `docs/stitch-screens/*/screen.png` are not needed to build; exclude all
  PNGs from any push manifest (keep or drop the docs HTML/MD text — harmless).
- A full-project ZIP already exists:
  `~/workspace/your_files/awaz-parwaz-android-project.zip` (4.8 MB, 144
  entries, all 78 `.ogg`, workflow included, no PNGs, paths at ZIP root).
  That is the only existing artefact that can produce a full-sound APK, via a
  route that accepts binaries (GitHub web upload / user's computer `git push`
  / AI-Studio-style upload like TactileBand). Warn: extracting on phone and
  drag-uploading can silently drop the hidden `.github/` folder — then code
  lands but no workflow runs. Verify `.github/workflows/build.yml` exists
  remotely after any such upload before promising a build.

## 4. What the coordinator should attempt (in order)

1. **Fix text files first** (coordinator/other expert, not this audit):
   add `gradle.properties` (`android.useAndroidX=true` etc.), `.gitignore`,
   explicit coroutines dependency, workflow hardening from §2. Rebuild the
   project ZIP afterwards so the ZIP and repo routes carry the same fixes.
2. **One** repo-selection step only, framed honestly: present the GitHub
   connector `install-url` ("Select repositories") once, explaining in simple
   Roman Urdu that this lets Muse push **code text** to `Sky-voice-`, and
   that sounds still cannot go through Muse. Do not loop the owner through
   repeated select/login taps (TactileBand lesson / open repair). If he
   selects it, verify with a read of a pushed file after the push, not by
   assuming.
3. Push a **text-only manifest** (explicit file list; exclude `*.ogg`,
   `*.png`, sync-record JSONs; respect snapshot-push divergence checks —
   remote currently has only `code.html`/`screen.png` at root, which do not
   collide with project paths; leave them or agree removal, snapshot push
   cannot delete). Expect: one commit on `main`, Actions run triggered.
4. Watch the Actions run to completion (browser agent if needed — artifacts
   on a public repo still need login to download). Report run number,
   conclusion, and any compile error verbatim-ish in Roman Urdu. A queued/
   running run is not a built APK.
5. If green: download artifact `AwazParwaz-debug-apk` (it arrives as a ZIP),
   extract, and **verify before delivering**:
   `unzip -l app-debug.apk | grep -c 'assets/sounds/.*\.ogg'` — expect **0**
   for the text-push route, **78** only for the binary route. Deliver the
   direct `.apk` file to the owner (his stated preference), not a ZIP and
   not "Actions se download kar lo".
6. For the **full-sound** APK, offer the binary route explicitly as his
   choice: (a) he uploads the fixed project ZIP contents via GitHub web /
   computer, or (b) accept the beep-fallback test APK for now and do sounds
   later. Do not invent a third route (no PAT/gh-auth workarounds — connector
   rules forbid them; no hosting sounds on expiring links into CI without
   his explicit approval and a licensing check).

## 5. Honest reporting lines for the owner (Roman Urdu, ready to adapt)

- "Repo `Sky-voice-` mein abhi sirf 2 files hain, app code abhi upload nahi
  hua, is liye APK abhi bana hi nahi."
- "Muse GitHub se code bhej sakta hai, lekin 78 sound files (ogg) is route
  se nahi ja sakti — ye Muse ki limit hai, aap ki ghalti nahi."
- "Agar sirf code push karun to test APK banega: voice (TTS) chalegi, lekin
  engine/gear ki awaz ki jagah beep ayegi. Full awaz wala APK tab banega jab
  poora project ZIP GitHub par upload hoga."
- Never say: APK ready / sounds included / build chal raha hai (unless a run
  was actually seen) / repo select karne se sab ho jayega.

## 6. Evidence summary

- Local: workflow, Gradle files, manifest, README read in full; 128 files;
  78 ogg = 4,963,661 B; 16 png = 1,231,545 B; no wrapper, no
  `gradle.properties`, no `.gitignore`, no `res/`, no `app/build/`, no
  JDK/Gradle on VM (no local build attempted — read-only audit).
- Remote (connector read tools, 2026-12-28): repo public, `main`,
  root = `code.html` + `screen.png` only, 2 commits, workflow path absent.
- Connector docs: snapshot push is UTF-8-only, whole-snapshot rejection on
  binary; OAuth connected ≠ repo selected.
- ZIP check: `awaz-parwaz-android-project.zip` contains 78 ogg + workflow,
  no `gradle.properties` yet (rebuild after §4 step 1).
