# Sound provenance — Awaz Parwaz

Rule: only CC0 / CC BY sounds with a credit record in
`app/src/main/assets/sounds/credits.csv`, `AUDIT_AND_CREDITS.md` or
`CREDITS-sounds.md`. No Eurofly sounds or assets. Derived/trimmed files are
not labelled original recordings; trimming/conversion is disclosed in the
credits files.

## Removed in this loop (unknown provenance, quarantined out of the app)
- `autopilot_on.ogg` — no credit record found.
- `autopilot_off.ogg` — derivative of the above, no separate credit record.
- `brakes.ogg` — no credit record found.
- `checklist_complete.ogg` — no credit record found.
- `turn_tick.ogg` — no credit record found.

## Credited CC0 replacements now used
- Autopilot on -> `seatbelt_chime.ogg` (Sadiquecat, CC0, Freesound 845146).
- Autopilot off -> `autopilot_disconnect.ogg` (KIZILSUNGUR, CC0, Freesound 203539).
- Brakes -> `brakes_taxi.ogg` (audible-edge, CC0, Freesound 76804).
- Checklist complete -> `success_chime.ogg` (Qvantor, CC0, Freesound 878597).
- Turn tick -> `switch_click.ogg` (loganzsound, CC0, Freesound 877305).

Altitude callouts (1000/500/100 ft) are spoken by TTS in game; the Sound
Library entries point at `master_caution.ogg` only as an attention tone and
must not be presented as recorded callouts.

Remaining honesty note: Freesound API downloads are HQ OGG previews, not
original-quality files (originals need Freesound OAuth). Some early-pack
cues are trimmed derivatives of credited CC0/CC BY sources; exact per-file
mapping for every early cue still needs a final release audit before Play
Store submission.

## Sonniss GameAudioGDC
Licence check recorded in SONNISS_GAMEAUDIOGDC.md (v2.0, effective
27 Aug 2026). No Sonniss file is in the app as of 2026-12-28.
When cues are added, record bundle year, original filename,
vendor/library, download date and licence version here per cue.
