# Awaz Parwaz — Audit 02/16: Accessibility / TalkBack

Date: 2026-12-28 · Static code audit only (no device/TalkBack run was performed; runtime items are marked "verify on device").
Scope checked: labels, 48dp targets, heading order, Back-at-bottom, Urdu RTL, 200% font, cockpit TalkBack-suspended flow, black screen.

File shorthand used below:

- `MA` = `app-project/app/src/main/java/com/awazparwaz/app/MainActivity.kt` (471 lines; the entire UI)
- `CT` = `app-project/app/src/main/java/com/awazparwaz/app/content/Content.kt`
- `MF` = `app-project/app/src/main/AndroidManifest.xml`
- There is no `res/` folder, no string resources, and no test source set (`app/src/` contains only `main`).

## Verdict summary

| Area | Verdict |
|---|---|
| Labels | PARTIAL — every control has visible text, no icon-only buttons; but state is never exposed semantically, and one redundant/duplicate semantics pattern runs through every button |
| 48dp | PASS for the button component (56dp), FAIL for reachability — non-scrollable screens clip controls at large font/small height |
| Heading order | FAIL — zero `heading()` semantics in the app; TalkBack heading navigation finds nothing |
| Back at bottom | PARTIAL — visual Back is correctly last/bottom, but system Back exits the app from every screen including mid-flight |
| Urdu RTL | FAIL — Urdu is a TTS-language flag only; UI stays English LTR, no `supportsRtl`, no RTL layout direction |
| 200% font | PARTIAL — `sp` + `heightIn(min=…)` is right, but 7 screens cannot scroll and will clip; font-scale change recreates the activity and loses the flight |
| Cockpit TalkBack-suspended flow | FAIL (P0) — entry announcement tells the user to suspend TalkBack while the cockpit actually starts in buttons mode; pause in gesture mode is a dead end; taught gestures ≠ implemented gestures |
| Black screen | FAIL — "black screen" still shows title, instruments, warning, a white caption and 3 buttons; no brightness/immersive handling |

Good foundations to keep: single-column reading order, visible text on every control, 56dp full-width buttons (`MA:95`), `sp` text everywhere, Back rendered last (`MA:109`), high contrast body text (white on `#16213A` = 16.0:1, white on `#0B1220` = 18.7:1, amber `#FFC857` on `#0B1220` = 12.2:1).

---

## P0 — fix before any blind user tests a flight

### P0-1. Cockpit entry instruction contradicts the actual mode
`MA:259` (Gate → Start flight) announces: *"Cockpit. Suspend TalkBack now. Single tap for speed altitude heading…"* but `MA:334` defaults `buttonsMode = true`, so no gesture area exists on entry. A user who obeys and suspends TalkBack is left tapping unlabelled button positions with no screen reader and no gestures. The sim is also already ticking (`MA:350-360`, ×4 time) while the user fumbles with the TalkBack suspend shortcut.
Fix (pick one, consistently):
- Preferred: add a paused "Ready" state on cockpit entry — flight does not tick until the user confirms mode; announce the real starting mode. E.g. start `paused = true`, announce *"Cockpit, buttons mode. TalkBack stays on. Last button in the list switches to gestures."* and only say "suspend TalkBack now" from `MA:444` (which already does).
- Or default `buttonsMode = false` to match `MA:259` — worse, because first-time users then have no labelled fallback.
Also detect touch exploration (`AccessibilityManager.isTouchExplorationEnabled`) before entering gesture mode and warn if TalkBack is still on; currently nothing checks (`MA:372-426`), so with TalkBack on, TalkBack intercepts the taps/swipes and the raw `pointerInput` gestures never fire — the user is trapped with no explanation.

### P0-2. Gesture-mode pause is a dead end; no gesture exit/resume/finish
Two-finger hold sets `paused = true` (`MA:407`). Resume/Finish then appear only as visual buttons (`MA:448-450`) which a TalkBack-suspended user cannot locate by exploration; repeating the pause gesture just sets `paused = true` again. There is no gesture for exit at all (`MA:454` button only).
Fix: make two-finger hold toggle pause/resume with spoken state; add a documented exit gesture (e.g. three-finger hold 2s → spoken confirm → exit) and finish gesture; announce all three in the `MA:444` entry message and in `CT:60-80` gesture guide.

### P0-3. System Back exits the app everywhere, including mid-flight
No `BackHandler`/`onBackPressed` anywhere; single activity (`MF:6`) with manual `screen` state (`MA:124`). Android Back from any menu, and from the cockpit, finishes the activity and loses the flight/state (all state is plain `remember`, `MA:124-135`, no `rememberSaveable`/ViewModel).
Fix: in `ScreenScaffold` add `BackHandler(enabled = onBack != null) { onBack() }`; in `Cockpit` add `BackHandler { paused = true; speaker.say("Paused. Resume or exit flight.") }` — never exit silently.

### P0-4. Gesture guide teaches gestures the code does not implement
`CT:60-80` vs `MA:394-423`:
- "Triple tap — repeat last announcement" (`CT:69`): code treats 3+ finger tap as radio (`MA:421`). No repeat-last-announcement exists anywhere (no stored last utterance in `Speaker`, `MA:52-62`).
- "Swipe and hold — keep turning" (`CT:64`): code turns a fixed 10° per swipe (`MA:401`); holding is advice/pause (`MA:407-408`).
- "Panels: swipe / double-tap / two-finger tap to close" (`CT:78-79`): no panel state exists; cabin/navigation are one spoken string (`MA:400`, `MA:404`).
- Two-finger swipe up = throttle up is implemented as `dy < 0` (`MA:398`) — consistent with guide, but note one-finger is inverted (swipe down = nose up, `MA:397`); this mix must be taught explicitly in the guide, it currently is not contrasted.
Fix: either implement repeat-last (store last text in `Speaker.say`) and panel state, or rewrite `CT:60-80` to match `MA:394-423` exactly. Do not ship a guide that lies to a blind pilot.

### P0-5. "Black screen" is not black
Gesture mode still renders: title (`MA:363`), speed/altitude/heading (`MA:365-366`), phase/throttle/gear (`MA:367-368`), warning (`MA:369`), white caption *"Gesture area — black screen, TalkBack suspended"* (`MA:424`), and three full buttons (`MA:426`, `MA:452`, `MA:454`). No window brightness dimming, no immersive system-bar hiding anywhere; `FLAG_KEEP_SCREEN_ON` is set for the whole app (`MA:88`).
Fix: in gesture mode render only the gesture `Box` at `fillMaxSize`; move Pause/Exit to gestures (P0-2); set `window.attributes.screenBrightness = 0.01f` + hide system bars via `WindowInsetsController` on entry, restore both in `DisposableEffect` on exit. Keep instrument text only behind an explicit "low-vision cockpit text" setting (default off in gesture mode). Also mention TalkBack Screen Curtain in the entry announcement as the privacy option.

---

## 1. Labels

Pass: zero icon-only controls; every action is a `BigButton` with visible text (`MA:94-101`); text fields have labels (`MA:154`, `MA:156`); sound cues include name + meaning (`MA:297`); checklist state is in the text prefix "Done:/Check:" (`MA:251`).

Fixes:
1. **Duplicate semantics node on every button (verify on device).** `MA:95-96` puts `.semantics { contentDescription = desc }` on the `Button` modifier, outside the button's own merged semantics. This typically creates a separate non-actionable node TalkBack stops on, in addition to the button node with its text. Since `desc` defaults to `label` (`MA:94`), the description is pure duplication. Fix: delete line 96 and rely on visible text; where a richer description is truly needed use `Modifier.semantics(mergeDescendants = true) { contentDescription = … }` and confirm with the semantics tree / TalkBack traversal that each button is exactly one stop.
2. **"Back button" is redundant** (`MA:109`): TalkBack appends the role, so it announces "Back button, button". Fix: `BigButton("Back to Home")` — also make it destination-specific (see §4).
3. **State is never exposed.** No `selected`, `stateDescription`, `toggleable`, or role semantics anywhere in the app:
   - Language choice `MA:143-144`, `MA:301-302` — no selected state (visual or semantic).
   - Checklist `MA:251` — should be checkbox role + checked state, not just a text prefix.
   - Cockpit toggles `MA:437` gear, `MA:440` brakes, `MA:441` autopilot, `MA:431-432` throttle — label never contains current value; the value sits in a separate header text (`MA:367`) the user must leave the button to hear. Fix pattern: `BigButton("Landing gear, currently down. Activate to raise")` plus `stateDescription = "down"`; same for throttle % (`MA:431`), flaps (`MA:438-439`), origin/destination selection (`MA:208`, `MA:210`), aircraft selection (`MA:236`).
4. **Gesture area semantics are a dead stop.** `MA:374` content description is on a non-clickable `Box` with no role, no `onClick`, no custom actions; the inner caption `MA:424` is a second, conflicting stop. With TalkBack on, double-tap activation does nothing. Fix: remove the caption node (`clearAndSetSemantics {}` on `MA:424`), and give the Box `customActions` (Nose up, Nose down, Turn left/right, Throttle up/down, Gear, Status, Pause) so TalkBack users can fly without suspending at all — this is the robust alternative to the suspend-TalkBack requirement. Also update the description: it omits all two/three-finger gestures.
5. **Validation/errors are TTS-only.** `MA:159`, `MA:165` speak errors via app TTS with no `error` semantics, no supporting text under the fields (`MA:154-156`), and `QUEUE_FLUSH` (`MA:59`) can cut them off. Fix: `isError` + `supportingText` on both fields, `keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done)` for the PIN, and a polite live region for the error text.
6. **Double speech on every navigation.** `go()` speaks the destination via app TTS (`MA:137`) while TalkBack simultaneously announces the newly focused element. Fix: drop app-TTS announcements in menus (let TalkBack + pane title do it, §3); reserve `Speaker` for cockpit and explicit "hear…" actions. If kept, gate it on touch-exploration being off.
7. **Destructive actions have no confirmation or warning in the label:** Reset progress (`MA:304`), Delete my data (`MA:312`) execute on single activation. Fix: two-step confirm ("Delete my data" → "Confirm delete all data? This cannot be undone" / "Cancel"), and note `MA:312-314` clears prefs but leaves `urdu`/screen state inconsistent.
8. **Misleading duplicate destinations:** "Survival Career" and "Missions" both go to `Screen.CAREER` (`MA:175-176`); "Continue Flight" with no engine goes to Planning (`MA:172`). Fix labels or destinations so the label predicts the result.
9. **Lesson buttons give no action hint** (`MA:190`): label is only the title; add `onClickLabel = "hear lesson"` semantics (and same for "Hear…" buttons is unnecessary — those already say it).

## 2. 48dp targets

Pass: `BigButton` is full-width × `heightIn(min = 56.dp)` (`MA:95`) — above 48dp in both dimensions, and grows with wrapped text. `OutlinedTextField` defaults are ≥56dp (`MA:154`, `MA:156`). Gesture area is `weight(1f)` (`MA:373`), far above minimum. No small icon buttons, chips, or links exist.

Fail — targets exist but become unreachable (see §6 for the full list):
- `MA:235` Hangar `LazyColumn` has no `weight`, followed by buttons at `MA:241-245`: the lazy list takes the available height and the trailing "Hear engine sound"/"Repair" buttons are pushed/clipped. Same pattern `MA:317` Gestures + trailing button `MA:320`. Fix: `LazyColumn(Modifier.weight(1f))` in both (Planning `MA:206` and Cockpit `MA:428` already do this correctly).
- Non-scrollable screens (§6) clip whole buttons below the fold; a clipped 56dp button is a 0dp target.
- Gesture thresholds are raw pixels, not dp: swipe `> 90` px (`MA:396`, `MA:400`), tap slop `60` px (`MA:394`). On a 3.5×-density phone 90px ≈ 26dp — accidental pitch/turn inputs; on low density the opposite. Fix: convert with `LocalDensity` (e.g. 48.dp swipe threshold, 24.dp tap slop) and expose sensitivity/timing settings; double-tap window 450ms (`MA:394`) and holds 700/1800ms (`MA:407-408`) are fixed with no motor-accessibility adjustment.

## 3. Heading order

Reading order itself is logical (title → content → Back, single column). But:
1. **No heading semantics at all.** Title `MA:106`, cockpit title `MA:363`, and section labels "Choose departure/destination" (`MA:207`, `MA:209`, colour-only distinction) are plain `Text`. TalkBack heading navigation (the main way blind users skim) finds nothing. Fix:
   ```kotlin
   Text(title, …, modifier = Modifier.semantics { heading() })          // MA:106, MA:363
   ```
   and give `Info` an `isHeading: Boolean = false` parameter used at `MA:207`, `MA:209`.
2. **No pane title / focus management on screen change.** When `screen` changes (`MA:138-326`) nothing moves TalkBack focus to the new title; focus can be lost to the top or left on a removed node. Fix: `Modifier.semantics { paneTitle = title }` on the scaffold root (`MA:105`) and/or a `FocusRequester` on the heading requested in `LaunchedEffect(screen)`.
3. **Planning buries the destination heading under ~125 buttons.** Departure list then destination list in one `LazyColumn` (`MA:206-211`): reaching "Choose destination" costs ~125 swipes. Fix: separate departure/destination screens or a search field + "recent/nearby" shortlist; heading semantics (fix 1) at minimum enables heading-jump.
4. **Whole lists are a single lazy item:** Home `MA:170-186` (13 buttons in one `item {}`) and cockpit buttons `MA:429-445` (15 in one `item {}`). Semantics order survives, but TalkBack scroll-into-view and item recycling behave poorly with one giant item. Fix: `items(listOf(…))` with one button per item, stable keys.

## 4. Back at bottom

Pass: `ScreenScaffold` renders Back last, full-width, 56dp (`MA:108-109`); correctly absent on root Setup/Home (`MA:141`, `MA:168`). Cockpit Exit is bottom-most (`MA:454`).

Fixes:
1. System Back — P0-3 above.
2. **Back destination is hardcoded, not history:** Login Back → Home even when arrived from Help (`MA:150` vs `MA:308`); Gestures/School from Help → Home (`MA:316`, `MA:188` vs `MA:309-310`); Gate → Planning (`MA:247`). Fix: keep a simple back stack (`mutableStateListOf<Screen>`) or pass the true return screen; label it ("Back to Help").
3. **Bottom insets:** scaffold/cockpit use flat `padding(16.dp)` (`MA:105`, `MA:362`) with no `navigationBarsPadding()`/`imePadding()`. On gesture-nav devices the Back button can sit under the nav bar; on Login the keyboard can cover Back and the action buttons (no scroll, §6). Fix: `Modifier.fillMaxSize().background(Bg).navigationBarsPadding().imePadding().padding(16.dp)` — note order so the background still fills.
4. In gesture mode the bottom buttons are unreachable-by-exploration (P0-2/P0-5); bottom placement only helps if TalkBack is on.

## 5. Urdu RTL

Fail — Urdu currently changes only the TTS voice:
- `urdu` flag (`MA:125`) affects `Speaker.say` language (`MA:58`) and exactly three strings (`MA:144`, `MA:169`, `MA:302`). Every title, button and `Info` stays English, so an Urdu user hears English UI text read by an Urdu voice — `go()` passes English announcements with `urdu = true` (`MA:137`), and lessons speak English bodies with Urdu TTS (`MA:190`).
- `MF:5` has no `android:supportsRtl="true"`; there are no `values-ur` resources (no `res/` at all); no `LayoutDirection.Rtl` / `LocalLayoutDirection` anywhere; no `textAlign = TextAlign.Start`. Urdu text renders left-aligned in an LTR layout; mixed strings like `MA:144` rely on bidi luck for colon/number placement.
- `Speaker` (`MA:52-62`): `Locale("ur","PK")` with no `isLanguageAvailable` check — if no Urdu voice is installed it silently falls back; `ready` flag is set but never read, so the first announcement can be lost to TTS init race; language is re-set on every utterance.
Fixes, in order:
1. `MF:5`: add `android:supportsRtl="true"`.
2. Wrap the theme content (`MA:138`): `CompositionLocalProvider(LocalLayoutDirection provides if (urdu) LayoutDirection.Rtl else LayoutDirection.Ltr) { … }`. Single-column layout means this is low-risk. Do **not** mirror cockpit gestures — physical left/right turn (`MA:401`) must stay physical in RTL.
3. Move strings to `res/values/strings.xml` + `res/values-ur/strings.xml` (at minimum: titles, buttons, Back, cockpit announcements) and select by `urdu`; until then, do not pass English text to Urdu TTS (`MA:137`, `MA:190`) — speak it as English or provide the Urdu string.
4. `Speaker.say`: check `tts.isLanguageAvailable(locale)` once, announce fallback ("Urdu voice not installed, using English") if `LANG_MISSING_DATA`/`LANG_NOT_SUPPORTED`; queue or drop utterances until init completes instead of losing them.
5. Urdu line height: no `lineHeight` is set anywhere (`MA:98`, `MA:106`, `MA:115`); Nastaliq script clips with default metrics at large font. Set explicit `lineHeight` (≥1.6× font size for Urdu strings) on `Info`/`BigButton` text.

## 6. 200% font

Pass: all text is `sp` (`MA:98` 20sp, `MA:106` 30sp, `MA:115` 19sp, `MA:363-369`), buttons use `heightIn(min=)` not fixed height, no `maxLines`/ellipsis truncation. Long labels (missions `MA:196`, hangar `MA:236`, atlas `MA:284`) wrap and grow inside lazy lists correctly.

Fail:
1. **Seven screens cannot scroll.** Scaffold content is a plain `Column(Modifier.weight(1f))` (`MA:108`) — no `verticalScroll`. At 200% font (button text 40sp, title 60sp) content clips inside the weight box while Back stays visible, so primary actions silently vanish:
   - Gate `MA:247-262` — worst: info + 6 checklist + start = 8 buttons ≈ 8×(≥56+10)dp before font growth.
   - Login `MA:150-167` — info + 2 fields + 3 buttons (+ keyboard).
   - Setup `MA:141-149`, Report `MA:274-279` (unbounded report `Info` pushes Hear/Fly/Return out), Logbook `MA:290-294` (unbounded log text pushes its button out), Settings `MA:300-305`, Help `MA:306-315`, Ticket `MA:225-233`.
   Fix in one place: make scaffold content scrollable —
   ```kotlin
   Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) { content() }  // MA:108
   ```
   Caveat: screens whose content is a `LazyColumn` (Home, School, Career, Atlas, Sounds, Gestures, Hangar) must not nest inside a scrollable column (infinite height crash). So: add a `scrollable: Boolean` parameter to `ScreenScaffold`, true for the screens above, false for lazy-list screens; and apply the `weight(1f)` lazy fixes from §2.
2. **Cockpit header crowds out the gesture area.** Fixed texts `MA:363-369` at 200% wrap to many lines; the gesture `Box` (`MA:373`, `weight(1f)`) shrinks accordingly, and warning text (`MA:369`) appearing mid-flight shifts layout. Fix: P0-5 (hide chrome in gesture mode) solves this; in buttons mode cap header to one status line and let the lazy list scroll (it already can, `MA:428`).
3. **Font-scale / locale change loses everything.** `MF:6` `configChanges` covers orientation/screenSize/keyboard only; changing system font size or language recreates the activity, and all state is `remember` (`MA:124-135`, cockpit `MA:332-335`) — mid-flight, the engine is gone and the user lands on Home/Setup. Fix: `rememberSaveable` for screen/settings, hoist `SimEngine` into a ViewModel; do not just add `fontScale|locale` to `configChanges` as a substitute for saved state.
4. **Contrast failure on primary buttons.** `BigButton` forces `contentColor = Color.White` (`MA:97`) even on amber `Primary` (`MA:50`): white on `#FFC857` = **1.54:1** — illegible for low-vision users on Continue/Sign up/Start flight/Return Home/Resume (`MA:146`, `MA:158`, `MA:256`, `MA:278`, `MA:449`). The design doc's `on-primary #261900` gives 11.2:1. Fix: `contentColor = if (color == Primary) Color(0xFF261900) else Color.White` at `MA:97`.
5. No focus indicator styling, no selected-state visuals (language/aircraft/airport) — colour is the only difference between primary and normal buttons, and selection is invisible. Fix with the state work in §1.3 (selected container colour + checkmark text prefix, never colour alone).
6. **No tests exist** to catch any of this. Add Compose UI tests: semantics assertions (one stop per button, headings present, Back last), `fontScale = 2.0` screenshot/layout tests for Gate/Login/Report, RTL layout test, and a TalkBack-order traversal test per screen.

## 7. Cockpit TalkBack-suspended flow (end-to-end)

Current trace: Gate checklist (TalkBack on, works) → Start (`MA:256-260`) announces "suspend TalkBack" but lands in buttons mode (P0-1) → user must find "Use gestures, black screen" as the 15th button in a lazy list (`MA:444`) → announcement "Gesture mode. Suspend TalkBack now." (`MA:444`) with no how-to, no confirmation, flight already ticking ×4 (`MA:353`) → gestures work if TalkBack really is suspended → pause dead-ends (P0-2) → finish auto-navigates to Report (`MA:358`, `MA:269`) announcing the report but **not** "turn TalkBack back on" (exit does say it, `MA:271`; finish does not) → user is on a buttons screen with TalkBack still suspended.

Additional fixes:
1. `MA:269`: append "Turn TalkBack back on." to the finish announcement, same as `MA:271`. Also stop/duck speech before navigation so the report is not flushed by the next utterance (`MA:59` `QUEUE_FLUSH` on every `say` means status, warnings and confirmations constantly cut each other off; use `QUEUE_ADD` for confirmations and reserve flush for warnings, with an earcon before warning speech instead of simultaneous `master_caution` + TTS at `MA:356`).
2. Warning repetition: dedupe is exact-string only (`MA:356`); warnings containing changing numbers re-speak every 500ms tick. Fix: dedupe by warning type with a minimum re-announce interval (e.g. 5s), and give the visual warning (`MA:369`) `liveRegion = LiveRegionMode.Assertive` for TalkBack-on buttons mode. Conversely the instrument texts (`MA:365-368`) correctly have no live region — keep it that way, but note TalkBack focus parked on them during 500ms recomposition should be verified on device.
3. No haptics despite `VIBRATE` permission (`MF:4`) and unused imports (`MA:9-10`): add distinct vibration patterns for gear lock, stall warning, pause/resume, touchdown — a blind pilot in a noisy environment needs a non-audio channel. Remove the unused imports if not implemented.
4. No audio-focus handling: `SoundPool` uses `USAGE_GAME` (`MA:65`), TTS sets no audio attributes; game TTS, TalkBack, and engine sounds talk over each other with no ducking. Fix: set TTS `AudioAttributes` (`USAGE_ASSISTANCE_ACCESSIBILITY` or `USAGE_GAME`), request transient-duck focus for warnings.
5. Lifecycle: `Speaker` never shuts down TTS, `SoundPlayer` never releases the pool (no `DisposableEffect`/`onDestroy` anywhere); speech can continue after exit. Fix: `DisposableEffect` in `AwazApp` calling `tts.shutdown()` / `pool.release()`. Scope `FLAG_KEEP_SCREEN_ON` (`MA:88`) to the cockpit only.
6. Multi-finger detection fragility (`MA:380-392`): start/end positions come from `changes.first()` only, no handling of cancelled pointers; if the first finger lifts first, `end` jumps. Verify on device with real 2/3-finger gestures; track centroid of pressed pointers instead.
7. Buttons-mode cockpit is genuinely usable with TalkBack (15 labelled 56dp buttons, `MA:430-444`) — keep it as the default and present gesture mode as an option, not the required path. Adding custom actions (§1.4) would make even gesture mode TalkBack-operable.

## 8. Black screen

Covered in P0-5. Summary of exact lines: background is black (`MA:362`, `MA:373`) but content is not — `MA:363`, `MA:365-369`, `MA:424`, `MA:426`, `MA:448-454` all draw bright elements; system bars remain; brightness untouched; keep-screen-on is app-wide (`MA:88`) rather than cockpit-scoped. Buttons mode on black is a legitimate low-vision layout — just stop calling the gesture mode "black screen" until it is one (`MA:424`, `MA:444` labels).

---

## Fix order

1. P0-1, P0-2, P0-3 (entry mode, pause/exit gestures, system Back) — without these a blind tester can get stranded mid-flight.
2. §6.1 scrollable scaffold + §2 lazy `weight` + §6.4 primary-button contrast — one-line-class fixes, large low-vision/200% payoff.
3. §3.1 headings + §3.2 pane title + §1.1 duplicate semantics + §1.2 Back label — TalkBack navigation basics.
4. P0-4 gesture guide truthfulness (or implement repeat-last/panels), P0-5 true black screen.
5. §5 Urdu RTL + strings; §1.3 state semantics; §7 speech queue/haptics/audio focus.
6. §6.6 tests (semantics, 200% font, RTL) before the next audit round.

## Verify on device (not checked statically)

- TalkBack traversal: exactly one stop per `BigButton` (§1.1); focus landing after each screen change (§3.2); focus behaviour on 500ms-updating cockpit texts (§7.2).
- 200% font + smallest supported screen: Gate, Login with keyboard, Report with a long report (§6.1).
- TalkBack suspend/resume shortcuts on the target device and the full Gate → cockpit → pause → resume → finish → Report loop with TalkBack actually suspended (P0-1/P0-2, §7).
- Urdu TTS voice availability and Nastaliq clipping at 200% (§5).
- Jieshuo traversal order (design doc names it as a target reader) — heading/custom-action support differs from TalkBack.
