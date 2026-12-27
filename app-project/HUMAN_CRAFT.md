# Human Craft team — Awaz Parwaz must not feel AI-generic

Owner instruction, 2026-12-28: add a team whose job is to stop the app
looking and sounding like generic AI output. It should feel made by
people who fly, who listen, and who know blind pilots.

This is a review function inside the development loop, not a claim that
outside human testers have approved anything. Real blind-pilot feedback
is still required before Play Store release, and this team prepares the
build for that feedback instead of replacing it.

## Where the team sits

Director: Moutar Rasool. Under the director, the linked teams are
research/airports, sound design, accessibility/labeling, sim core,
auth/Firebase, QA/audit — and now Human Craft, which reviews the output
of every other team before a release is called done. Human Craft can
send work back. A feature that works but reads like a template is not
finished.

## Roles inside the team

1. **Voice writer** — every spoken line: co-pilot, tower, cabin,
   lessons, mission briefings, error messages. Writes the way a calm
   instructor talks, with the actual numbers in the sentence.
2. **Blind-pilot reviewer** — listens to the flow without looking at
   code. Flags anything that only makes sense on a screen, any
   announcement that arrives too late, and any place the pilot is left
   guessing what just happened.
3. **Sound editor's ear** — checks that each cue means one thing, that
   similar cues are distinguishable blindfolded, and that no sound is
   decoration pretending to be information.
4. **Copy editor** — hunts template text: repeated sentence shapes,
   placeholder descriptions, marketing words, stale facts in docs.
5. **Local ear** — Pakistan routes, city names, and the way pilots here
   actually talk about Lahore, Karachi, Faisalabad, the Gulf run.
   Specific beats generic every time.

## The rules

- **Specific or delete.** If a line could belong to any app, rewrite it
  with this flight's numbers, this route's cities, this phase of
  flight. "Passengers calm" is generic. "Cruise. Seat belt sign off,
  drinks going round" is a moment.
- **No marketing voice.** Banned in app copy: journey, seamless,
  unlock your potential, world-class, cutting-edge, elevate, delve,
  "the sky is waiting", "welcome to the future", exclamation-mark
  enthusiasm. The co-pilot is crew, not an advert.
- **Vary the rhythm.** Lessons and briefings must not all be the same
  length with the same opening shape. A real instructor rambles on
  takeoff and is terse on emergencies.
- **Name the mistake plainly.** Reports and warnings say what happened
  and what to do next. No "oops", no "something went wrong", no praise
  the flight did not earn.
- **Honest labels.** If a sound is a chime and the number is spoken,
  the library says so. If weather is simulated, the app says simulated.
  Craft never covers a gap with pretty words.
- **Docs tell the truth today.** README and loop notes carry current
  airport counts, drawer order and language policy. Stale docs are a
  generic-AI tell and a release blocker.
- **One meaning per sound.** A cue reused for two jobs must be
  disclosed in the Sound Library description.

## Release gate (every loop)

1. Grep user-facing strings for banned words and template phrases
   ("Game sound cue", "Welcome to", "journey", "seamless", "oops").
2. Read every new spoken line aloud in order, as a pilot hears it.
3. Check each new screen: could a blind pilot say what just happened
   and what happens next, without seeing anything?
4. Check docs against the build: counts, order, names, policies.
5. Record what was rewritten in DEVELOPMENT_LOOP.md, with before/after
   examples, so the next loop does not reintroduce template text.

## First pass, 2026-12-28

- 49 Sound Library descriptions were template text ("Game sound cue
  apu start"). All 49 rewritten individually: what it is, when it
  plays, what the pilot should do. Names fixed: APU, ATC, GPWS.
- Altitude callouts now admit the file is a chime and the co-pilot
  speaks the number.
- All 8 Flying School lessons rewritten in instructor voice with
  varied length, concrete mistakes, and a Faisalabad–Lahore first hop.
- Splash lost "Your journey begins now. Captain, the sky is waiting
  for your voice." It now says what the app is and where to start.
- Cabin report and tower lines are phase-aware instead of one canned
  sentence each; co-pilot advice carries the actual speed, altitude
  and distance.
- Missions gained one-line briefings a pilot hears before accepting.
- Aircraft descriptions and gate checklist items rewritten as crew
  language, not catalogue copy.
- README and strings.xml header corrected: English only, My Account
  first in the drawer, ~3,350 airports, 73 sound files.
