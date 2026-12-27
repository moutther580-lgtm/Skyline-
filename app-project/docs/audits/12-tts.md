# Awaz Parwaz — Expert 12/16: TTS / Voice Audit (English + Urdu)

Scope: read-only audit of `app-project` (MainActivity.kt 471 lines, SimCore.kt, Content.kt). No code changed. Line refs = MainActivity.kt unless stated.

## Verdict / Faisla

**Not safe to fly by voice yet.** The whole voice layer is 10 lines (`Speaker`, L53–62): one `QUEUE_FLUSH` for everything, no priority, no rate control, no repeat, no language check, no shutdown. In a blind-first sim, speech *is* the instrument panel — today a routine announcement can silently erase a stall warning, and a continuous stall is announced exactly once and then never again.

**Abhi awaz par bharosa karke urna mehfooz nahi.** Poora voice system sirf 10 lines hai: har baat ek hi `QUEUE_FLUSH` se boli jati hai, koi priority nahi, speed control nahi, repeat nahi, Urdu voice check nahi, band karne (shutdown) ka code nahi. Aam announcement stall warning ko khamoshi se kaat sakti hai, aur musalsal stall sirf ek dafa bol kar hamesha ke liye chup ho jata hai.

---

## P0 — Warnings can be lost / Warnings gum ho sakti hain

### 1. No priority: last speaker wins, even over stall
Every one of the 69 `speaker.say(...)` calls uses `QUEUE_FLUSH` with the same utterance id `"awaz"` (L59). Consequences:
- In one sim tick, `events.forEach { speaker.say(ev) }` (L355–357) flushes each event with the next — only the **last** is heard. SimCore `tick()` appends in order fuel → warnings (stall, overspeed, bank, sink, gear) → **phase last** (SimCore L306–317). So "Phase: approach" literally overwrites "Stall warning: nose down, add power" in the same tick.
- Any gesture feedback ("Throttle 60 percent", "Nose up", status L398–417) kills a warning mid-sentence; any warning kills a lesson/report the user asked for. There is no queue, no resume, no "you missed X".
- Back-to-back calls self-destruct: "Welcome pilot $name" then `go(HOME,"Home")` (L160, L163) — welcome is flushed before it is heard. Same pattern on sign-in.

**Fix:** typed priority (see Exact Fixes): `CRITICAL` (stall/sink/gear/crash) flushes only lower priorities; `WARNING` queues behind critical; `INFO`/status replaces only pending info; user-requested long text (lesson/report) is `READING` — warnings pause-and-resume or queue after current sentence, never silently delete. Per tick, speak only the highest-severity event; queue the rest.

**Urdu:** Har announcement pichli ko kaat deti hai. Ek hi tick mein "Phase: approach" stall warning ko mita deta hai. Throttle ki awaz warning ko beech mein kaat deti hai. Priority system lazmi hai: critical warning sab se upar, aam status sab se neeche.

### 2. Continuous warning spoken once, then silence forever
Cockpit dedup is a single string: `if (ev != lastWarning)` (L356). SimCore re-emits a warning every 10 sim-seconds (SimCore `warn()`, L648–654; at tick 500 ms / dt 2.0 that is every 2.5 real seconds), but if nothing else intervenes, `ev == lastWarning` blocks every repeat — **forever**. If the pilot missed it, silenced it (two-finger tap, L416), or it was flushed by a throttle callout, a still-stalling aircraft never warns again. The inverse bug also exists: alternating A-B-A events re-speak every 2.5 s and flush each other, with `master_caution.ogg` on *every* event including "Phase:" and "Airborne" (L356) — the chime plays *after* `say()` starts, masking the first syllable, and the same sound means both "phase changed" and "you are stalling".

**Fix:** per-warning-code cooldown in real time (critical repeat every 6–8 s while condition persists, warning every 12 s), cleared when condition clears; distinct earcons per severity played *before* speech (or 200 ms silent utterance first); silencing speech must not silence future critical repeats.

**Urdu:** Stall musalsal ho to warning sirf pehli dafa bolti hai, phir kabhi nahi — agar pilot ne miss kar di ya awaz band kar di, to khamoshi hi khamoshi. Aur har event par ek hi caution sound speech ke pehle lafz ko daba deta hai. Har warning ka apna cooldown aur apni sound honi chahiye.

### 3. Repeat does not exist; triple tap does something dangerous instead
Content promises "triple tap to hear it again" (Content.kt L17) and the gesture guide lists "Triple tap — Repeat the last announcement" (Content.kt L64). The gesture handler (L385–421) only detects double tap (450 ms window) and fires the single-tap action immediately on first tap. So a triple tap = single action + double action: with one finger it speaks status then "Confirmed. Tower answered"; with two fingers it silences speech then **toggles the landing gear**; with three fingers, radio then **toggles brakes**. No `lastAnnouncement` is stored anywhere. Silence (two-finger tap → `speaker.stop()`, L416) works in gesture mode only; menus and buttons mode have no Stop and no Repeat button at all, and Pause/Exit don't stop speech (L407, L452, L455).

**Fix:** store last announcement + priority in Speaker; implement true triple-tap (wait ~350 ms before firing single-tap action, or use a dedicated repeat gesture and fix the guide); add visible "Repeat" and "Stop speech" buttons in buttons mode and menus; `stop()` on pause/exit/screen change.

**Urdu:** Triple tap repeat ka wada hai lekin code mein hai hi nahi — triple tap karne se gear ya brakes toggle ho sakte hain. Ye khatarnak hai. Last announcement save karke asal repeat banana lazmi hai.

---

## P1 — Speech speed, length, stale numbers

### 4. No speech-rate/pitch/voice control at all
No `setSpeechRate`, `setPitch`, `setVoice` anywhere; Settings (L300–305) has only language/test/reset. Blind users commonly listen at 1.5–2×; others need slower for Urdu. Default engine rate also varies by device, so timing is untested per phone. Long status (L340, ~25 words: speed/altitude/heading/phase/distance) takes ~10 s at 1.0× while the sim runs at 4× speed (L353) — numbers are stale before the sentence ends.

**Fix:** Settings: rate 0.8 / 1.0 / 1.25 / 1.5 / 1.75 / 2.0 (default 1.0 English, 0.95 Urdu until device-tested), persisted in prefs, applied on init and on change, with a real test sentence. Shorten routine callouts: single tap = "120 knots, 3,000 feet, heading 090" only; phase/distance on long-press/advice. Warnings stay at user rate (intelligibility) but get shorter text: "Stall. Nose down, power up."

### 5. Long text: no chunking, no pause, hard length limit
Lessons are 612–785 chars each (Content.kt L17–45) spoken as one utterance (L190); full gesture guide is one joined string (L321); logbook summary grows unbounded (L293) and will eventually exceed Android's max speech input length (~4,000 chars, `TextToSpeech.getMaxSpeechInputLength()`) and fail silently — `speak()` return value is never checked (L59). One accidental tap flushes a 60-second lesson with no way back to the place.

**Fix:** chunk by sentence (≤180 chars), `QUEUE_ADD` with unique ids, `UtteranceProgressListener` to track progress, support stop/resume/repeat-last-sentence; check every `speak()` return and surface errors by vibration + on-screen text.

**Urdu:** Speed ka koi control nahi — jo blind user 1.5× par sunta hai, us ke liye bhi default hi chalega. Lambi lessons ek hi saans mein boli jati hain; ek galat tap se poori lesson gayab, wapas sunne ka tareeqa nahi. Logbook lamba hota gaya to ek din awaz bilkul band ho jayegi aur pata bhi nahi chalega.

---

## P1 — Urdu is a label, not a language / Urdu sirf naam ki hai

### 6. 63 of 69 calls force English
Only 4 calls pass `urdu`, 2 pass `true`; the other 63 default to `urdu=false` (L57), so with Urdu selected the cockpit, warnings, status, advice, menus and errors still speak English. Worse, lessons (English body text) are spoken *with the Urdu voice* when Urdu is on (L190), and "Test voice" speaks English text in Urdu voice (L145, L303) — garbled either way. There are exactly two Urdu strings in the app ("اردو منتخب", "اردو") plus one welcome line (L169). No bilingual string table exists.

### 7. Urdu voice availability never checked
`tts?.language = Locale("ur","PK")` return value ignored (L58); no `isLanguageAvailable` / `LANG_MISSING_DATA` handling, no install prompt, no fallback. On many phones (especially non-Google TTS engines) there is no Urdu voice: result is silence or wrong-language reading, with zero feedback to a blind user. Language is also re-set on every utterance, which can reset voice/rate on some engines. `Locale.ENGLISH` is generic; number/unit pronunciation ("XP", "km", phase enum `GATE` in status L340 and report, airport codes) is unformatted for speech.

**Fix:** check language result on init and on switch; if Urdu data missing, say so once in Roman Urdu via English voice ("Urdu voice is phone mein nahi hai…") and offer the TTS install intent; fall back to Roman Urdu text + English voice (understandable) rather than silence. Build a bilingual callout table for cockpit/warnings/status first (highest value), then menus. Speech-format numbers: heading as "zero nine zero", altitude with thousands, expand XP/km, never speak raw enum names.

**Urdu:** Urdu select karne par bhi cockpit, warnings aur status English mein bolte hain — 69 mein se sirf 6 calls Urdu bhejti hain. Aur agar phone mein Urdu voice hi na ho to app chup ho jati hai, wajah bhi nahi batati. Pehle check, phir Roman Urdu fallback, phir har warning/status ka Urdu tarjuma — yehi tartib hai.

---

## P1 — Lifecycle leaks and audio focus

### 8. TTS (and SoundPool) never released; speech outlives the screen
`Speaker(ctx)` is `remember`ed with the Activity context (L122, `LocalContext.current`), but there is no `DisposableEffect`, no `onDestroy`/`onPause`, no `tts.shutdown()` — in fact no lifecycle code at all in the file. Same for `SoundPlayer`: `SoundPool` and `ToneGenerator` never released (L64–80). Effects: Activity leak via the TTS service binding; speech keeps talking after Exit, Home button, or screen off (screen is force-kept-on, L88, which hides this in cockpit but not menus); a recreated Activity can stack a second TTS engine over the first. `ready` (L55) is a plain Boolean never read — `say()` before init completes (first-run setup/test voice, L142–145) is silently dropped, init failure (`status != SUCCESS`) is ignored with no retry or fallback, and there is no pending-utterance queue. No `AudioFocus` request/ducking and no `AudioAttributes` on utterances (params `null`, L59): TTS, engine/caution sounds (`USAGE_GAME`, L67), TalkBack and the user's music all talk over each other; headphone unplug does not pause speech.

### 9. TalkBack double-speech in menus/buttons mode
Menus rely on TalkBack (L142) but every button activation also fires game TTS with the same or similar text, and `go()` announces the screen (L137) while TalkBack announces focus/title. No live-region/accessibility announcement API, no TalkBack detection. In buttons-mode cockpit the pilot hears everything twice, offset — which also flushes/delays warnings. Pick one voice per mode: menus = TalkBack only (game TTS only for results TalkBack can't know), gesture cockpit = game TTS only, buttons cockpit = one of them, user-selectable.

**Urdu:** App band karne ya screen se nikalne par bhi awaz chalti rehti hai; TTS kabhi shutdown nahi hota — ye leak hai. Shuru mein voice ready hone se pehle boli gayi baat khamoshi se gum ho jati hai. Menus mein TalkBack aur game voice dono ek hi baat bolte hain — dohari awaz. Har mode mein ek hi awaz rakho.

---

## Exact fixes (implementation order)

1. **Replace `Speaker` with a priority speaker** (single file change, L53–62):
   ```kotlin
   enum class Pri { READING, INFO, WARNING, CRITICAL }
   class Speaker(ctx: Context) {
       private val appCtx = ctx.applicationContext
       private var tts: TextToSpeech? = null
       private var ready = false
       private val pending = ArrayDeque<Pair<String, Pri>>() // until ready
       var lastAnnouncement: String = ""; private set
       var rate = 1.0f // from prefs; apply in onInit + setter
       init { tts = TextToSpeech(appCtx) { st ->
           if (st == TextToSpeech.SUCCESS) { applyLanguageAndRate(); ready = true; flushPending() }
           else { /* vibrate + set error state shown on screen; retry once */ }
       } }
       fun say(text: String, pri: Pri = Pri.INFO, urdu: Boolean = false) {
           lastAnnouncement = text
           if (!ready) { pending.add(text to pri); return }
           val mode = if (pri == Pri.CRITICAL) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
           // INFO replaces pending INFO only: track utterance ids per priority,
           // drop stale INFO via listener bookkeeping; never flush WARNING/CRITICAL/READING
           val rc = tts?.speak(text, mode, paramsFor(pri), "awaz-$pri-${System.nanoTime()}")
           if (rc == TextToSpeech.ERROR) { /* chunk + retry once, else vibrate */ }
       }
       fun repeat() = say(lastAnnouncement, Pri.INFO)
       fun stop() { tts?.stop() }
       fun shutdown() { tts?.stop(); tts?.shutdown(); tts = null }
   }
   ```
   Chunk `READING` text by sentence ≤180 chars before `say`. Set an `UtteranceProgressListener` for done/error/ducking.
2. **Wire lifecycle:** `DisposableEffect(speaker) { onDispose { speaker.shutdown(); sounds.release() } }`; `speaker.stop()` on pause, exit, and screen change; request transient audio focus (duck game sounds, not speech) for WARNING/CRITICAL; pause speech on `ACTION_AUDIO_BECOMING_NOISY`.
3. **Typed sim events:** SimCore returns `FlightEvent(code, severity, message)` instead of `List<String>`; cockpit speaks highest severity per tick, queues others; per-code real-time cooldown (critical 7 s, warning 12 s) replacing the single `lastWarning` string; severity earcon *before* speech; phase/airborne = INFO with soft chime or none.
4. **Repeat/silence:** true triple-tap repeat (delay single-tap action ~350 ms to disambiguate, or reassign and correct Content.kt L17/L64 to match reality); Stop + Repeat buttons in buttons mode and menus; silencing never cancels future critical repeats.
5. **Rate + settings:** rate steps 0.8–2.0 persisted, test sentence in selected language, verbosity toggle (short/long status), warning-repeat interval. Apply rate in `onInit` and on change — not language on every utterance.
6. **Urdu done properly:** check `setLanguage`/`isLanguageAvailable` result; missing-data → Roman Urdu spoken notice + install intent + Roman Urdu/English-voice fallback; bilingual table for warnings/status/advice/cockpit first, then menus; stop passing English text to Urdu voice (L145, L190, L303) — translate or speak with English voice explicitly.
7. **One voice per mode:** menus TalkBack-only; remove duplicate `go()` announcements where TalkBack already speaks, or suppress game TTS when TalkBack is on outside gesture cockpit.
8. **Speech formatting:** heading digits, thousands separators, expanded units, no raw enums/codes; shorten warnings to action-first ("Stall. Nose down, power up.").

## Test checklist before release
- Stall + phase change same tick → stall heard, phase queued/dropped, never vice versa.
- Continuous stall 30 s → critical repeats ~every 7 s; silence once → next repeat still arrives; alternating stall/overspeed → no 2.5 s flush war.
- Triple tap (1/2/3 fingers) → repeats last announcement, gear/brakes unchanged.
- Cold start, tap Test Voice immediately → queued and spoken after init, not lost.
- Phone without Urdu TTS data → spoken Roman Urdu notice + fallback, never silence.
- Rate 0.8/1.5/2.0 persists across restart; status at 1.5× still intelligible.
- Lesson playing + warning arrives → warning heard, lesson resumes or repeat offered.
- Exit/Home/screen-off mid-sentence → speech stops; return → single TTS engine, no double voice.
- TalkBack on in menus/buttons mode → each fact spoken once.
- Logbook with 50 flights → summary chunked, fully spoken.

## What is already right / Jo pehle se theek hai
SimCore throttles warnings per key and records stall/overspeed once per episode (SimCore L146–152, L648) — the intent is correct, the cockpit dedup defeats it. Two-finger silence gesture exists. PIN is never spoken. Airport callouts speak city names, not codes. These should be kept while fixing the layer above them.
