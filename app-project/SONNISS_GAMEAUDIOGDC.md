# Sonniss #GameAudioGDC — licence check for Awaz Parwaz (2026-12-28)

Source given by director: https://share.google/sWfNvWmAGLSsDevSR
(archive page, bundles 2015-2024; GDC 2026 has its own page,
7.47 GB, 347+ files). Licence read in full:
https://sonniss.com/gdc-bundle-license/ — Version 2.0,
effective 27 August 2026 (applies to downloads on/after that date).

## Verdict: ALLOWED inside the finished game, with hard limits

Allowed:
- Worldwide, non-exclusive, royalty-free, lifetime, unlimited projects.
- Personal AND commercial projects (paid Play Store game is fine).
- Modify/edit/layer/pitch the sounds; no attribution required.
- Synchronize in games/apps/interactive projects; finished project
  may be shared, published and sold normally.
- Share the raw files with people in our own team/organisation who
  work on Awaz Parwaz.

NOT allowed:
- Do NOT distribute/publish/supply the sounds AS sound effects to
  anyone else — unmodified, modified or re-designed — on their own
  or inside a sound library, sample/asset pack, project template,
  SDK or similar. => Raw Sonniss files must NEVER go into the public
  GitHub repo (Sky-voice-), a public source ZIP, or a sounds pack.
  They may only ship incorporated inside the built game (APK/AAB).
- Do NOT sell the sounds as they come.
- Do NOT claim authorship of the original recordings.
- Do NOT use for AI/ML training or AI sound generation, ever.
- Copyright stays with the original creators; English law applies.

## Consequences for Awaz Parwaz (binding on all teams)
1. Sonniss cues are gameplay-synchronized only. They must NOT be
   added to the in-app Sound Library standalone Play list, because
   that supplies the sound effect itself rather than a synchronized
   project moment. (Existing CC0/CC BY cues stay in the Library.)
2. Raw Sonniss files live outside git: `sonniss-raw/` is gitignored.
   Only trimmed/converted derivatives incorporated in the game build
   ship, and the public repo must build without them (fallback to
   existing CC0 cues) or the repo must stay private.
3. Provenance still recorded per cue (bundle year, original filename,
   library/vendor, licence version + download date) in
   SOUND_PROVENANCE.md, even though attribution is not required.
   Never label a Sonniss recording as our own original recording.
4. Project ZIPs sent only to the director/team are team sharing;
   any public ZIP/repo must exclude Sonniss raw/derivative files.

## Status 2026-12-28: no Sonniss cue integrated yet — honestly
Download could not be completed from this machine: gdc.sonniss.com
returns a Cloudflare challenge (403) to direct download, and the
bundle is multi-GB parts (2026: 7.47 GB; archive years 9-48 GB).
No file was faked or substituted. Next step: director/team downloads
one bundle part from the official page in a normal browser, or
grants the downloaded ZIP to the team; then cues are auditioned
against the target list below, trimmed mono 44.1 kHz OGG, wired to
gameplay events only, and provenance recorded before release.

## Target cues to audition first (gaps/upgrades, gameplay only)
- Per-aircraft engine loops (trainer prop, turboprop, jet) — upgrade
- Pushback tug + jet bridge movement (real, not generic)
- Cockpit switch/lever Foley, seatbelt buckle, tray/door latches
- Cabin walla/boarding ambience, airport terminal ambience
- Wind/rain/hail/thunderstorm layers for weather effects
- UI confirm/cancel/reward designed cues (gameplay moments only)
- Ground vehicles: baggage, fuel truck, follow-me, GPU
