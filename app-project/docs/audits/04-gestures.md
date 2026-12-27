# Awaz Parwaz — Expert Audit 4/16: Gestures

**Scope:** read-only audit of `~/workspace/awaz-parwaz/app-project`, against the required gesture set. No app code was changed.
**Code audited:** `app/src/main/java/com/awazparwaz/app/MainActivity.kt` (gesture recogniser, lines 372–426; `Cockpit`, lines 330–456), `content/Content.kt` (gesture guide, lines 55–74; lessons 1, 2, 5, 8), `sim/SimCore.kt` (controls, lines 164–226). There are no tests anywhere in the project (no `test`/`androidTest` source sets).

## Verdict in one paragraph

The recogniser is a single hand-rolled `pointerInput` loop that classifies **only after all fingers lift**. The basic swipe/tap mapping is mostly present and directions are correct, but three required behaviours are **missing outright** — 1-finger swipe-and-hold continuous turning, triple-tap repeat, and panels (cabin/navigation/radio as navigable item lists) — even though the in-app Gesture Guide (`Content.kt:55-74`) and lessons promise all three. Four more are **partial/fake**: double-tap "confirm" confirms nothing (no pending-action state), 3-finger tap "radio" and 3-finger swipes to cabin/navigation only speak one canned sentence (no panel state), and 2-finger hold pause fires on release at 1.8 s, cannot resume by gesture, and flight controls still work while paused. Multi-touch tracking uses the first pointer's raw pixel positions, thresholds are in pixels (density-dependent), there is a 60–90 px dead zone that falls through to tap actions, 4+ fingers are silently treated as 3, cancellation is ignored, and there is no haptic feedback at all (`Vibrator`/`VibrationEffect` are imported at `MainActivity.kt:9-10` and never used).

---

## 1. Required vs implemented

Legend: ✅ implemented · ⚠️ partial / misleading · ❌ missing. Line refs are `MainActivity.kt` unless stated.

### 1-finger

| Required | Status | Evidence / defect |
|---|---|---|
| Swipe **down** = nose up | ✅ | L398: `dy > 0 → e.pitchUp()`, speaks "Nose up". Fires only on release; fixed 2° step (`SimCore.kt:174`) regardless of swipe length; at pitch limit (25°) it still says "Nose up" although nothing changed; no sound. |
| Swipe **up** = nose down | ✅ | L398: `dy < 0 → e.pitchDown()`. Same caveats; clamped at −20° silently. |
| Swipe **left** = turn left 10° | ✅ | L403: `dx < 0 → e.turnLeft(10.0)`. But heading is **not** announced (buttons mode does, L435-436), no `turn_tick.ogg` (asset exists), and actual heading change exceeds 10° because `turnLeft` also sets bank −20° (`SimCore.kt:182`) and `updateTurn` keeps turning while bank decays. |
| Swipe **right** = turn right 10° | ✅ | L403: `dx > 0 → e.turnRight(10.0)`. Same caveats. |
| Swipe left/right **and hold** = keep turning until release | ❌ | Impossible in current design: classification happens after `ev.changes.all { !it.pressed }` (L390). Swipe-and-hold for 5 s produces exactly one 10° turn on release. Worse, the swipe branch (L402) is checked **before** the hold branch (L408), so a held swipe can never be seen as a hold. Guide (`Content.kt:59`) and Lesson 2 promise this. |
| Tap = status (speed/altitude/heading) | ✅ | L415: speaks `status()` (L337-340: speed, altitude, heading, phase, distance). Fires immediately on first tap, so it also fires as the first half of every double/triple tap (see §2.2). Phase is spoken as raw enum name (e.g. "Phase TAKEOFF"). |
| Double tap = confirm / answer tower | ⚠️ | L410: speaks "Confirmed. Tower answered." + status. There is **no pending confirmation anywhere** — no ATC question, checklist item or clearance state exists to confirm; it is a canned sentence with no effect on the sim. First tap already spoke full status, then this flushes it (`QUEUE_FLUSH`, L56). |
| Triple tap = repeat last announcement | ❌ | No triple-tap logic and `Speaker` (L50-59) stores no last announcement. Sequence today: tap 1 = status, tap 2 = "Confirmed…", tap 3 = status again (L409 resets `lastTapAt = 0`). Guide (`Content.kt:64`) and Lesson 1 promise repeat. |
| Hold = advice ("what should I do now?") | ⚠️ | L408: `dur >= 700 && maxPointers == 1 → adviceFor(e)` (L461-471). But it fires **on release**, not while holding — a blind user holding and hearing nothing will lift early or keep holding indefinitely. A hold with 60–90 px drift also lands here instead of being rejected. No haptic/sound cue that the hold registered. |

### 2-finger

| Required | Status | Evidence / defect |
|---|---|---|
| Swipe **up** = throttle + | ✅ | L399: `dy < 0 → throttle + 0.2`, announces %. At 100% it re-announces "100 percent" with no limit feedback/sound. |
| Swipe **down** = throttle − | ✅ | L399: `dy > 0 → throttle − 0.2`. Same limit caveat at 0%. |
| Swipe **right** = flaps down (more) | ✅ | L404: `dx > 0 → e.flapsDown()`, announces notch 0–3. At full flaps re-announces "Flaps 3"; no `flaps_moving.ogg` (asset exists). |
| Swipe **left** = flaps up (less) | ✅ | L404: `dx < 0 → e.flapsUp()`. Same caveats. |
| Double tap = gear toggle | ⚠️ | L411 works in the air. On the ground `toggleGear()` refuses to raise gear (`SimCore.kt:196-198`) but UI still plays `gear_moving.ogg` and says "Gear down" as if it cycled — misleading. First tap of the pair also triggers silence (L416). No `gear_locked.ogg` confirmation. |
| Tap = silence speech | ⚠️ | L416: `speaker.stop()` — TTS only. SoundPool sounds keep playing (`SoundPlayer`, L61-78, has no stop), and the next sim event re-speaks. Also fires as first half of 2-finger double tap (gear). No confirmation cue (by design silent, but a short haptic would prove it registered). |
| Hold 2 s = pause | ⚠️ | L407: `dur >= 1800 && maxPointers >= 2`. Four defects: (a) threshold is 1.8 s, not 2 s; (b) fires on **release**, so holding 10 s pauses only when you let go, with no countdown haptics; (c) `>= 2` means a 3-finger hold also pauses (unspecified collision); (d) **no gesture resume** — repeating it just says "Paused" again; resume requires TalkBack buttons below the gesture box (L449), contradicting "suspend TalkBack". Also, while paused the gesture box still mutates the sim (throttle/gear/etc. all still work; only the tick loop stops, L350). |

### 3-finger

| Required | Status | Evidence / defect |
|---|---|---|
| Double tap = brakes toggle | ⚠️ | L412 works, plays `brakes.ogg`. But first tap triggers the radio announcement (L417), which is then flushed by "Brakes on/off" — user hears a radio fragment on every brake action. Brakes can be toggled in the air with no distinction (sim applies a small drag, `SimCore.kt:342-345`); acceptable if intended as speed-brake, but speech should say so. |
| Tap = radio | ⚠️ | L417: plays `radio_click.ogg`, speaks "Radio. Tower: Awaz Parwaz, " + status. Not a radio panel: no items, no weather/traffic/clearance choices, no state. Also the unavoidable first half of brakes double-tap. |
| Swipe **up** = autopilot toggle | ⚠️ | L400 toggles and announces on/off, but always plays `autopilot_on.ogg` even when switching **off** (`autopilot_off.ogg` exists in assets and in `Content.kt:108`). |
| Swipe **right** = cabin panel | ❌ (fake) | L405: speaks one canned line "Cabin panel. Seat belt sign on. Passengers calm." No panel opens; seat-belt state does not exist in the sim; nothing is selectable. |
| Swipe **left** = navigation panel | ❌ (fake) | L405: speaks "Navigation panel. " + `status()`. Missing the actual navigation data the sim already has: bearing to destination (`bearingToDest()`, `SimCore.kt:240`), ETA (`etaMinutes()`, L253), fuel (`state.fuelKg`). No panel opens. |
| Swipe down (not required) | — | L400: speaks "Navigation. " + status. Undocumented extra; harmless but inconsistent (down = nav status while left = "nav panel", same content). Decide: keep as nav shortcut and document, or remove. |

### Panels

| Required | Status | Evidence |
|---|---|---|
| In panels: swipe = move between items, double tap = select, 2-finger tap = close | ❌ | No panel state, item list, or focus index exists anywhere (grep for `panel` finds only the two canned strings and content text). If a user believes Lesson 5 / guide line `Content.kt:72-73` and swipes inside a "panel", the swipe **flies the plane** (pitch/turn/throttle), double tap "confirms", and 2-finger tap silences speech instead of closing. This is the most dangerous gap: documented behaviour actively misleads. |

### Entry / exit / discoverability

- Gesture mode is **not** the default: `buttonsMode` starts `true` (L334); user must tap "Use gestures, black screen" (L444), then suspend TalkBack manually. Entry announcement (L259) mentions only tap/double-tap. Acceptable as a safe default, but the full-screen claim is false: header text, "Use buttons instead", Pause and Exit buttons remain on screen around the gesture box (L363-370, L426, L448-454), shrinking the gesture area and leaving TalkBack-focusable controls inside a "TalkBack suspended" flow.
- The semantics description (L374) is wrong/incomplete: "…double tap confirm, long press pause" — long press is actually advice (1 finger) and pause is 2-finger 2 s; throttle/flaps/gear/brakes/autopilot/panels unmentioned. No custom accessibility actions as a TalkBack-native alternative (buttons mode is the mitigation).
- No haptics anywhere; several existing sounds unused by gestures: `turn_tick.ogg`, `flaps_moving.ogg`, `gear_locked.ogg`, `autopilot_off.ogg`, `cabin_chime.ogg`, `button_tap.ogg`.

---

## 2. Recogniser defects (all in L375-422)

1. **Release-only classification.** Nothing happens while fingers are down: no hold-to-turn, no hold advice/pause at threshold, no live feedback. This single design choice causes three of the gaps above.
2. **Tap disambiguation is broken.** Single-tap action fires immediately (L414-418); double-tap is detected retrospectively (`now - lastTapAt < 450`, L395) where `now` is the *release* of the second tap, so the effective window shrinks by the second tap's duration. Previous tap position is not stored — two taps at opposite corners count as a double. Triple tap is structurally impossible. Side effects: status→confirm, silence→gear, radio→brakes fragments on every double tap.
3. **First-pointer tracking.** `start`/`end` are `changes.first().position` (L383, L388). For multi-finger gestures the "first" change can switch identity when a finger lifts, producing position jumps; fingers landing staggered mean `start` is one finger's landing point while `end` may be another's. No centroid, no pointer-id tracking.
4. **Pixel thresholds.** Swipe > 90 px, tap < 60 px (L395-402) — on a high-density phone 90 px ≈ 30 dp (hair-trigger, accidental swipes); on low density ≈ 90 dp (hard swipe). Must be dp via `density`.
5. **Dead zone falls through.** Movement of 60–90 px is neither swipe nor valid double-tap, but the `else` branch (L414) has no movement check, so an 80 px failed swipe speaks status / silences / opens radio. Slow 2-/3-finger taps (700–1799 ms) also fall through to tap actions; a 3-finger hold ≥1800 ms pauses.
6. **Finger-count handling.** `maxPointers` counts the maximum simultaneous pressed (good), but `else` branches treat 4+ fingers as 3 (palm/resting fingers will toggle brakes/autopilot). A finger that lands late (after movement started) silently upgrades the gesture (e.g. intended 1-finger turn becomes 2-finger flaps).
7. **No cancellation / event-type checks.** `PointerEventType` and `change.isCanceled` are never inspected; a system cancel (notification shade, TalkBack gesture intercept, incoming call) is classified as a normal release and can fire an action. The initial `down` event's changes are not consumed.
8. **Diagonal ambiguity.** Vertical wins whenever `abs(dy) > 90 && abs(dy) >= abs(dx)`; horizontal has no dominance requirement, so a mostly-vertical swipe with `dy = 85, dx = 95` turns the plane. No axis-lock once a direction is established.
9. **No state guards in feedback.** Pitch/throttle/flaps at limits, gear on ground, controls while paused — all announce success identically (see table). `pointerInput(Unit)` captures the first composition's `dest`/`status()` closure; fine today because `dest` never changes inside Cockpit, but it will bite if panels/route changes are added — key it on the state it reads.

---

## 3. Exact code plan

Order is dependency order. Steps 1–3 are P0 (missing required gestures + recogniser rewrite they depend on); 4–6 P1; 7 P2 polish. All changes are in `MainActivity.kt` plus one new file; `SimCore.kt` needs only the two small additions in step 5. `Content.kt` guide text is already correct for the target behaviour — do not change it; make the code match it (except documenting 3-finger swipe down if kept).

### Step 1 — Extract a pure gesture classifier (new file `gestures/GestureEngine.kt`)

Replace the inline `when` (L396-419) with a testable state machine fed by pointer snapshots. This is what makes hold-turn, triple-tap and panels possible.

```kotlin
package com.awazparwaz.app.gestures

enum class Dir { UP, DOWN, LEFT, RIGHT }
sealed interface Gesture {
    data class Swipe(val fingers: Int, val dir: Dir) : Gesture
    data class SwipeHoldStart(val dir: Dir) : Gesture   // 1-finger L/R crossed threshold, still down
    data object SwipeHoldEnd : Gesture                  // released after hold-turn
    data class Tap(val fingers: Int, val count: Int) : Gesture  // count 1..3, emitted after window
    data class Hold(val fingers: Int) : Gesture         // fired AT threshold while still down
    data object Cancelled : Gesture
}

class GestureClassifier(
    private val swipeThresholdPx: Float,      // pass 48.dp.toPx() from Compose
    private val tapSlopPx: Float,             // 24.dp.toPx()
    private val tapWindowMs: Long = 400,      // multi-tap grouping window
    private val holdMs: Long = 700,           // 1-finger advice
    private val pauseHoldMs: Long = 2000,     // 2-finger pause (exactly 2s, exactly 2 fingers)
    private val clock: () -> Long = System::currentTimeMillis,
) {
    // Feed every PointerEvent as (pressedCount, centroidX, centroidY, cancelled).
    // Returns gestures to dispatch. Internal states: Idle, Tracking, HoldTurning,
    // PendingTaps(fingers, count, deadline). Rules:
    // - Track centroid of pressed pointers, not changes.first().
    // - Lock finger count 120ms after first down (staggered landing grace);
    //   a later extra finger => Cancelled (ignore), 4+ fingers => Cancelled.
    // - Axis lock: once |dx| or |dy| crosses threshold with 1.4x dominance, dir is fixed.
    // - 1-finger L/R: emit SwipeHoldStart at threshold; caller repeats turn while
    //   down; on release <350ms after crossing and no repeat yet => single 10deg Swipe.
    // - Holds fire from a timer check (onTick()) while still pressed, once.
    // - Taps: count same-finger taps within tapWindowMs; emit Tap(fingers,count)
    //   on window expiry or immediately at count==3. EXCEPTION: 2-finger tap
    //   (silence) emits immediately on first tap AND still counts toward double
    //   (silence-then-gear is harmless); 3-finger tap must wait (radio vs brakes).
    // - Movement between tapSlop and swipeThreshold on release => nothing (no fall-through).
    // - cancelled=true => Cancelled, reset, dispatch nothing.
}
```

Compose side (`Cockpit`, replacing L375-422): `pointerInput(panel, paused)` → `awaitPointerEventScope`, compute centroid of `changes.filter { it.pressed }`, feed classifier, `consume()` all changes including the first down, and run a `withFrameMillis`/delay loop calling `classifier.onTick()` so holds and tap-window expiry fire while fingers are down / after release. Dispatch table is step 3/4. Thresholds from `LocalDensity`: swipe 48 dp, tap slop 24 dp.

*Trade-off to accept explicitly:* 1-finger status and 3-finger radio now speak ~400 ms after the tap (waiting to rule out double/triple). That is the standard price for unambiguous triple-tap; keep the window at 400 ms and add an instant `button_tap.ogg` + haptic tick on tap release so the user knows it registered.

### Step 2 — Speaker: last announcement + real silence (`MainActivity.kt:50-78`)

```kotlin
class Speaker(ctx: Context) {
    var lastAnnouncement: String = ""; private set
    fun say(text: String, urdu: Boolean = false, record: Boolean = true) {
        if (record) lastAnnouncement = text
        // ... existing TTS call
    }
    fun repeatLast() { if (lastAnnouncement.isNotEmpty()) say(lastAnnouncement, record = false) }
    fun stop() { tts?.stop() }
}
class SoundPlayer(ctx: Context) {
    private val streamIds = mutableListOf<Int>()   // record pool.play() return
    fun play(file: String) { /* store stream id */ }
    fun stopAll() { streamIds.forEach { pool.stop(it) }; streamIds.clear() }
}
```

2-finger tap then does `speaker.stop(); sounds.stopAll()` + haptic. Note: sim warnings re-speak on next event — that is correct behaviour after silence; same-warning dedupe already exists (L355).

### Step 3 — Dispatch: fix the partial gestures (`Cockpit`)

```kotlin
fun onGesture(g: Gesture) {
    if (panel != Panel.NONE) { onPanelGesture(g); return }        // step 4
    if (paused && g != Gesture.Hold(2)) { speaker.say("Paused. Hold two fingers to resume."); return }
    when (g) {
        is Gesture.Swipe -> when (g.fingers to g.dir) {
            1 to Dir.DOWN -> { val before = e.state.pitchDeg; e.pitchUp()
                speaker.say(if (e.state.pitchDeg > before) "Nose up" else "Nose up limit") }
            1 to Dir.UP   -> { /* symmetric, "Nose down limit" */ }
            1 to Dir.LEFT -> turnStep(-10.0)   // turnLeft + turn_tick + "Heading NNN"
            1 to Dir.RIGHT -> turnStep(+10.0)
            2 to Dir.UP   -> throttleStep(+0.2) // announce % or "Throttle full/idle" at limit
            2 to Dir.DOWN -> throttleStep(-0.2)
            2 to Dir.RIGHT -> flapsStep(+1)     // flaps_moving.ogg; "Flaps full" at 3
            2 to Dir.LEFT  -> flapsStep(-1)     // "Flaps up" at 0
            3 to Dir.UP   -> { val on = e.toggleAutopilot()
                sounds.play(if (on) "autopilot_on.ogg" else "autopilot_off.ogg")
                speaker.say("Autopilot " + if (on) "on" else "off") }
            3 to Dir.RIGHT -> openPanel(Panel.CABIN)
            3 to Dir.LEFT  -> openPanel(Panel.NAV)
            3 to Dir.DOWN  -> speaker.say(navStatus())  // keep, and add to guide; or drop
            else -> {}
        }
        is Gesture.SwipeHoldStart -> holdTurnDir = g.dir   // LaunchedEffect loop below
        Gesture.SwipeHoldEnd -> { holdTurnDir = null; speaker.say("Heading ${e.state.headingDeg.roundToInt()}") }
        is Gesture.Tap -> when (g.fingers to g.count) {
            1 to 1 -> speaker.say(status())
            1 to 2 -> confirmPending()          // step 5
            1 to 3 -> speaker.repeatLast()      // NEW: triple tap
            2 to 1 -> { speaker.stop(); sounds.stopAll(); haptic() }
            2 to 2 -> gearToggle()              // ground guard message, gear_locked after delay
            3 to 1 -> openPanel(Panel.RADIO)
            3 to 2 -> brakesToggle()            // "Brakes on/off"; in air: "Speed brakes on/off"
            else -> {}
        }
        is Gesture.Hold -> when (g.fingers) {
            1 -> speaker.say(adviceFor(e))      // now fires at 700ms while held
            2 -> { paused = !paused; speaker.say(if (paused) "Paused" else "Resumed") }  // toggle = resume
            else -> {}
        }
        Gesture.Cancelled -> {}
    }
}

// Hold-to-turn repeat (NEW): while SwipeHoldStart active and finger down
LaunchedEffect(holdTurnDir) {
    val dir = holdTurnDir ?: return@LaunchedEffect
    delay(350)                                   // flick window: quick release = one 10deg step
    while (true) {
        if (dir == Dir.LEFT) e.turnLeft(5.0) else e.turnRight(5.0)
        sounds.play("turn_tick.ogg"); hapticTick()
        delay(250)                               // 20 deg/sec; tune with blind testers
    }
}
```

Also fix `turnLeft/turnRight` overshoot: either announce heading after bank settles, or (better) in `SimCore` make the 10° step exact by not adding bank-turn on top for step turns — add `fun turnStep(deg)` that sets heading only, and reserve bank for hold-turn. Minimal version: keep sim as-is, announce actual heading (truthful), and note in guide "about 10 degrees". Recommended: exact step, since blind users navigate by announced heading arithmetic.

Gear guard: `if (e.state.altitudeFt <= 0.0 && e.state.gearDown) speaker.say("Gear stays down on the ground")` and do not play `gear_moving.ogg`.

### Step 4 — Panels (NEW state machine in `Cockpit`)

```kotlin
enum class Panel { NONE, RADIO, CABIN, NAV }
var panel by remember { mutableStateOf(Panel.NONE) }
var panelIndex by remember { mutableIntStateOf(0) }

data class PanelItem(val label: String, val action: () -> String) // returns spoken result
fun panelItems(p: Panel): List<PanelItem> = when (p) {
    Panel.RADIO -> listOf(
        PanelItem("Answer tower") { confirmPending(); "" },
        PanelItem("Request weather") { weather /* pass into Cockpit */ },
        PanelItem("Request traffic") { "No traffic reported. " + status() },
        PanelItem("Declare emergency") { "Emergency declared. Tower: land at nearest airport." },
    )
    Panel.CABIN -> listOf(
        PanelItem("Seat belt sign") { seatBelt = !seatBelt; sounds.play("seatbelt_chime.ogg")
            "Seat belt sign " + if (seatBelt) "on" else "off" },
        PanelItem("Cabin announcement") { sounds.play("cabin_chime.ogg"); "Cabin crew, prepare for the next phase." },
        PanelItem("Passenger status") { "Passengers calm. Cabin secure." },
    )
    Panel.NAV -> listOf(   // read-only items; select = hear detail
        PanelItem("Heading and bearing") { "Heading ${h}. Bearing to ${dest.city} ${e.bearingToDest().roundToInt()} degrees." },
        PanelItem("Distance and time") { "${e.distanceToDestKm().roundToInt()} kilometres. " +
            if (e.etaMinutes().isFinite()) "About ${e.etaMinutes().roundToInt()} minutes." else "Speed too low for time estimate." },
        PanelItem("Fuel") { "Fuel ${e.state.fuelKg.roundToInt()} kilograms." },
        PanelItem("Full status") { status() },
    )
    Panel.NONE -> emptyList()
}

fun openPanel(p: Panel) { panel = p; panelIndex = 0
    speaker.say("${p.name.lowercase().replaceFirstChar { it.uppercase() }} panel. " +
        "${panelItems(p).size} items. Swipe up or down to move, double tap to select, two finger tap to close. " +
        panelItems(p)[0].label) }

fun onPanelGesture(g: Gesture) {
    val items = panelItems(panel)
    when (g) {
        is Gesture.Swipe -> if (g.fingers == 1) {           // flight controls suspended in panel
            panelIndex = (panelIndex + if (g.dir == Dir.DOWN) 1 else -1).mod(items.size)
            sounds.play("button_tap.ogg"); speaker.say(items[panelIndex].label)
        } // other swipes ignored (or 3-finger L/R switches panel — optional)
        is Gesture.Tap -> when (g.fingers to g.count) {
            1 to 1 -> speaker.say(items[panelIndex].label)  // re-hear focused item
            1 to 2 -> speaker.say(items[panelIndex].action().ifEmpty { items[panelIndex].label + " done" })
            1 to 3 -> speaker.repeatLast()
            2 to 1 -> { panel = Panel.NONE; sounds.play("radio_click.ogg"); speaker.say("Panel closed. Flying.") }
            else -> {}
        }
        is Gesture.Hold -> if (g.fingers == 1) speaker.say(adviceFor(e))
        else -> {}
    }
}
```

Requires: `seatBelt` state in `Cockpit` (or `FlightState`), and passing `weather` into `Cockpit` (currently only in `AwazApp`, L139). While a panel is open the sim keeps flying (autopilot or trimmed flight) — announce that on open if autopilot is off and airborne: "Autopilot off, aircraft still flying" warning. Emergency exit from panel: 2-finger hold pause must still work inside panels — handle `Hold(2)` before panel routing.

### Step 5 — Real confirm (pending action) + sim additions

```kotlin
// Cockpit: set by ATC/checklist events; cleared on confirm or timeout
var pendingConfirm by remember { mutableStateOf<String?>(null) }  // e.g. "Tower: cleared for takeoff. Double tap to confirm."
fun confirmPending() {
    val p = pendingConfirm
    if (p == null) speaker.say("Nothing to confirm. " + status())
    else { pendingConfirm = null; sounds.play("radio_click.ogg"); speaker.say("Confirmed. " + p) }
}
```

Wire at least: gate→cockpit entry ("Tower: cleared to start. Double tap to confirm"), takeoff clearance at runway speed, landing clearance on approach (phase transitions from `e.tick` events, L353-356, are the hook: map event strings to `pendingConfirm`). SimCore additions: `turnStep(deg)` exact-heading (step 3) and optionally `seatBelt` in `FlightState`. Nothing else in sim needs changing — bearing/ETA/fuel already exist.

### Step 6 — Feedback & entry fixes

- Haptics: obtain `Vibrator` via `LocalContext` (imports already present, L9-10; `ctx` at L331 currently unused). Short tick (30 ms) on tap registered / panel move / hold-turn step; double tick on hold threshold and pause; long buzz (200 ms) on rejected/limit action.
- Sounds: wire existing assets — `turn_tick.ogg` (turn step + hold repeat), `flaps_moving.ogg`, `gear_locked.ogg` ~1.5 s after gear toggle, `autopilot_off.ogg`, `cabin_chime.ogg`/`seatbelt_chime.ogg` (panel), `button_tap.ogg` (tap registered, panel move).
- Semantics text (L374): replace with accurate summary: "Gesture flying area. One finger swipe down nose up, up nose down, left or right turn, swipe and hold keep turning. Two fingers swipe throttle and flaps. Three fingers swipe up autopilot, right cabin panel, left navigation panel. Tap status, double tap confirm, triple tap repeat, hold advice, two finger tap silence, two finger hold pause, three finger tap radio."
- Entry announcement (L259): add "Triple tap repeats. Hold for advice. Two finger hold pauses and resumes."
- Keep buttons mode as the TalkBack alternative; when gesture mode is on, hide Pause/Exit buttons (gesture pause + panel close cover it) or keep only "Use buttons instead" — decide with testers, but do not leave 3 focusable buttons inside a suspended-TalkBack screen.

### Step 7 — Tests (none exist today)

1. **Unit tests for `GestureClassifier`** (pure Kotlin, fake clock): table-drive all 19 guide gestures; staggered finger landing; late extra finger → cancelled; 4 fingers → cancelled; diagonal axis-lock; 60–90 px-equivalent dead zone → no gesture; tap window expiry; triple tap emits once with no status/confirm leakage; hold fires at threshold while down, once; swipe-hold start/end; cancel mid-gesture → nothing.
2. **Dispatch tests** with a fake `SimEngine`/speaker: limit announcements (pitch/throttle/flaps/gear-on-ground), pause blocks controls and resumes, panel navigation wraps, panel suspends flight swipes, confirm with/without pending.
3. **Manual blind-tester script** (TalkBack suspended, real device): each guide gesture once, plus recovery drills — accidental panel open → close; pause → resume; silence during warning; hold-turn 90° and stop on heading. Record success rate per gesture; tune 48 dp / 400 ms / 250 ms constants from that, not from guesswork.

---

## 4. Priority summary

| Pri | Item | Why |
|---|---|---|
| P0 | Panels state machine (step 4) | Documented behaviour currently flies the plane instead — safety/trust. |
| P0 | Classifier rewrite: centroid, dp thresholds, dead-zone, cancel, finger-count lock (step 1) | Foundation for hold-turn/triple/panels; fixes accidental actions. |
| P0 | Swipe-and-hold continuous turn (step 3) | Required, promised in guide + Lesson 2, missing. |
| P0 | Triple-tap repeat + `lastAnnouncement` (steps 1–2) | Required, promised, missing; core blind usability. |
| P1 | Pause toggle/resume at exactly 2 s while held; block controls while paused | Currently one-way without TalkBack. |
| P1 | Real pending-confirm; radio as panel; autopilot-off sound; gear-on-ground message | Removes fake/canned behaviours. |
| P1 | Hold advice fires while held; limit feedback for pitch/throttle/flaps | Feedback honesty. |
| P2 | Haptics, unused sounds, semantics/entry text, exact 10° turn step | Polish + discoverability. |
| P2 | Classifier unit tests + blind-tester script | No tests exist; gestures are the primary interface. |

**Bottom line:** ~11 of 19 guide gestures work basically, 5 are partial or canned, 3 (hold-turn, triple-tap, panels) are missing despite being documented in-app. The fix is one recogniser rewrite plus a panel state machine — no sim rewrite needed.
