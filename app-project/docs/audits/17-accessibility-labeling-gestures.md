# Awaz Parwaz — Audit 17: Accessibility / Labeling / Gestures (applied fixes)

Date: 2026-12-28 · Static code audit only. No Java/Android SDK in this
environment, so nothing was compiled and no TalkBack/device run was done;
items below marked "verify on device" need a real build + TalkBack pass.
Note: other agents were editing `MainActivity.kt` concurrently; fixes were
re-checked present after those edits.

## Applied

### Labeling / semantics (`MainActivity.kt`)
- `BigButton`, drawer items, headings, `Info` live regions, cockpit
  instruments/warning and the gesture area now use
  `semantics(mergeDescendants = true)`: label + role + state + click are one
  TalkBack stop instead of a separate description node plus the control.
  `contentDescription` is only set when it differs from the visible label
  (dropped redundant "Back button" / "Open navigation menu button" /
  duplicated ", selected" in drawer descriptions).
- On/off controls (gate checklist, gear, brakes, autopilot, Pakistan-only
  filters, pause/resume) expose `toggleableState` instead of `selected`;
  radio-like choices (language, region, country, airport, aircraft, mission)
  keep `selected` + `stateDescription`.
- "Choose departure / Choose destination" are now heading semantics.
- Airport/mission descriptions spell codes letter by letter for TTS
  ("code L Y P"); atlas uses "kilometres", not "km". Second cockpit
  instrument line has an expanded description (percent, brakes, paused).
- Gesture area is a merged node with a real TalkBack `onClick` action
  ("Hear speed, altitude and heading") instead of a button role with no action.
- Text fields: correct keyboards (email, password, numeric PIN incl.
  Confirm PIN), IME actions (Next/Done/Search), `singleLine`, 56dp minimum
  height. Atlas search label says what can be searched.
- Settings speech-rate buttons expose the current rate as state and update
  it; reset/delete expose "confirmation needed" state.
- Sound Library speaks the cue name/meaning first and plays the sound after
  1.2s, instead of speech masking the cue.
- Splash: "Skip intro" is now the second TalkBack stop, before the long text.
- System Back announces its destination ("Back to flight planning",
  "Flight left. Home. Continue Flight resumes it.").
- `Speaker`: speech requested before TTS init finishes is queued and spoken
  (first intro line was losable); missing Urdu voice falls back to English
  instead of silence.
- Manifest: `fontScale|locale|layoutDirection` in `configChanges` (changing
  font size/language no longer recreates the activity and loses the flight),
  `windowSoftInputMode="adjustResize"`.

### Cockpit entry / reachability
- Gate → cockpit announcement no longer says "Suspend TalkBack now" while
  the cockpit actually starts in buttons mode; it now says buttons mode,
  TalkBack stays on, suspend only after choosing gestures. Setup text and
  the gesture guide say the same.
- Cockpit buttons mode list now scrolls (15 controls + header clipped on
  small screens / large font); Pause/Exit stay pinned below it.

### Gestures
- Swipe threshold is 48dp, not 90 raw pixels (was ~30dp on high-density
  phones, ~90dp on low-density).
- Multi-finger swipes are measured from the centroid of all fingers, and
  re-centred when a new finger lands, instead of using only the first
  finger's position.
- Holds act while fingers are still down: one-finger hold speaks advice at
  700ms, two-finger hold pauses/resumes at 2s, instead of only on release.
- Haptic confirmation (VIBRATE permission was declared but unused): short
  buzz on tap dispatch, longer on swipe, longest on hold. Verify on device.
- Guide/lessons now match the recogniser: removed unimplemented
  swipe-and-hold continuous turn and browsable "panels", removed ILS-tone /
  altitude-callout / engine-failure claims the sim does not implement,
  documented three-finger swipe left **or down** = navigation status,
  two-finger hold = pause **or resume**, and buttons mode. Spoken
  "Cabin/Navigation panel" renamed to "report/status" to match.

## Not applied — needs device test or a product decision
- No TalkBack focus move to the heading on screen change; "Open navigation
  menu" is the first stop on every screen. Verify on device before adding
  focus requesters.
- Gesture mode has no exit/finish gesture (pause/resume only); a
  TalkBack-suspended pilot must resume TalkBack to leave. Also no
  touch-exploration check warning if TalkBack is still on in gesture mode.
- "Black screen" gesture mode still shows title, instruments, warning text
  and buttons (may be intentional for low-vision pilots).
- Urdu is TTS-only: UI strings stay English, no RTL layout switch; speech
  rate is not persisted across restarts.
- Form validation errors are spoken by game TTS only; fields have no
  `isError`/supporting-text live region for TalkBack.
- Flight Planning is one very long TalkBack list (filters + every country +
  departure and destination airport lists); search helps, but grouped
  headings / jump-to-section would help more.
- ~40 Sound Library cues still have generic "Game sound cue X" meanings,
  and Altitude Callout / ILS Beacon cues are listed but never used in
  flight; fixing labels honestly needs listening to each file.
