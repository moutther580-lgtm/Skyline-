# Awaz Parwaz

A flight simulator you fly by ear, built for blind and low-vision
pilots. Android, Kotlin + Jetpack Compose, offline-first, English only.
Menus and cockpit buttons work with TalkBack; gesture mode is a black
screen with game voice and multi-finger gestures. Guest mode always
works; local pilot account and Firebase email account are optional.
Virtual money only, no real payments.

What is in the build today:

- About 3,350 airports (37 Pakistan airports with province detail,
  merged with OurAirports public-domain data; see AIRPORT_DATA.md).
  Search and filters by text, country, region, Pakistan-only, runway.
- Real weather via Open-Meteo (no key), tagged with airport and load
  time, with an announced simulated fallback when offline.
- 73 honestly-licensed sound files, 81 cues in the Sound Library with
  credits bundled. No Eurofly sounds or assets. See SOUND_DESIGN.md
  and SOUND_PROVENANCE.md.
- Flying School (8 lessons), Survival Career with briefed missions,
  ticket booking, hangar, gate checklist, World Atlas, Logbook,
  Gesture Guide, Settings, Help, About.
- Admin Control for the administrator account only (see ADMIN.md).

Build: GitHub Actions workflow builds a debug APK, or locally
`gradle assembleDebug` with JDK 17 + Gradle 8.9 + Android SDK 35
(compileSdk/targetSdk 35, AGP 8.7.3, Kotlin 2.0.20). Wrapper
properties are in gradle/wrapper/; gradle-wrapper.jar + gradlew still
need generating once via `gradle wrapper --gradle-version 8.9` on a
JDK 17 machine. No APK has been built yet: GitHub push to
moutther580-lgtm/Sky-voice- returns 403, so Actions has not run.

## Navigation and account flow

- App opens with an approximately 15-second English intro splash:
  airport chime and ambience plus spoken introduction. "Skip intro"
  is always available.
- After intro, new users go to Create Account; returning guest or
  signed-in users go Home.
- Create Account supports a local pilot name + confirmed PIN, optional
  Firebase email/password, a sign-in link, and Continue as Guest.
- Every non-cockpit screen has an "Open navigation menu" button.
  Drawer order: My Account first, Admin Control second (administrator
  only), then Home, Free Flight, Flying School, Survival Career,
  World Atlas, Logbook, Sound Library, Gesture Guide, Settings,
  Help and Account, About last, then Close menu.
- About is a full screen with app information, Settings and Help links.

## How the work is run

Director: Moutar Rasool. Linked teams: research/airports, sound
design, accessibility/labeling, sim core, auth/Firebase, QA/audit,
and Human Craft, which reviews every team's output so the app does
not read or sound like generic AI output (see HUMAN_CRAFT.md).
Loop history and honest gaps live in DEVELOPMENT_LOOP.md; release
stages in RELEASES.md.
