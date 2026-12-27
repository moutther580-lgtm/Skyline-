# Awaz Parwaz — Admin, Security, Privacy and Staged Release Plan

Director: Moutar Rasool (administrator account: moutther580@gmail.com)
App: English only. Guest mode always works. No Eurofly sounds/assets.

## 1. Teams (linked, like a real studio)
- Director (Moutar): final decisions, publish on/off, release approval.
- Orchestrator: runs the teams, reports step by step, nothing ships without director approval.
- Research team: airports data, weather, market, competitor features.
- Sound design team: royalty-free real sounds only (CC0/CC BY with credits), audio-first, no cap on cues per feature.
- Development team: Kotlin/Compose, sim core, accessibility/TalkBack, gestures.
- Security & privacy audit team: permissions, data, Firebase rules, Play policy, secrets scan.
- QA team: compile, unit tests, blind tester waves, crash/progress-loss checks.
- Human-craft team: app must not look AI-generic; real wording, real sounds, hand-checked labels.
Teams hand work to each other: research -> development -> sound -> QA -> security audit -> director publish.

## 2. Admin account rights (what exists now)
- Navigation drawer: "My Account" first, "Admin Control" second, only when signed in
  with moutther580@gmail.com. Guests/other emails never see it.
- Admin Control today: server/database status spoken, grant coins/XP, unlock aircraft,
  announcement voice test, reset progress (two-tap confirm), and NEW: publish/unpublish
  features one by one (feature flags), hear release status, publish v1.0 slice, publish everything.
- Administrator always sees unpublished features, to test before pilots get them.

## 3. Staged publishing — do not give the market everything at once
Feature flags in code (FeatureFlag): career, atlas, realWeather, ticketBooking, hangar, soundLibrary.
- v1.0 public slice (default ON): core flight, Flying School, Survival Career/Missions,
  World Atlas, Logbook, Gesture Guide, real weather, Settings, Help, About.
- Held back (default OFF): Ticket booking, Hangar aircraft shop, Sound Library.
- v1.1 engagement: publish Ticket booking + Hangar (admin flips flags, announce in community).
- v1.2 engagement: publish Sound Library + new missions/aircraft/airports.
- v1.3+: online friends/leaderboard/tournaments only after retention + abuse/moderation plan.
- Cadence: hotfix 24-72h, internal beta weekly, closed/open test 1-2 weeks,
  public feature monthly (first 6 months), major quarterly, airport data monthly review.
- Engagement rule: every publish is an event — one new thing, announced, with a reason to return.
  Never publish everything in one day; never publish an untested feature to all pilots.

## 4. Security audit (current state, honest)
Good now:
- Only INTERNET + VIBRATE permissions; no location/camera/mic/contacts/storage.
- allowBackup=false; progress/PIN stay on phone; guest offline works.
- Local PIN: salted digest, sign-up cannot overwrite existing PIN, lockout after wrong tries.
- Weather: HTTPS only, user-tapped, bounded response, range-validated, Open-Meteo attribution spoken.
- No ads/analytics/trackers; virtual money only, labelled as such.
- Firebase: project awaz-parwaz, Email/Password + Anonymous enabled; google-services.json in app
  is a public identifier, not a service-account secret — still restrict the Android API key
  (package + SHA fingerprint) in Google Cloud Console before public release.
Must fix before Play Store public:
1. targetSdk 35 -> 36 (Android 16 rule), AGP/Gradle wrapper pinned, signed AAB, Play App Signing.
2. Privacy policy public HTTPS URL + in-app link; Play Data Safety form matching real behaviour
   (Firebase email if account used; weather sends airport coordinates + IP to Open-Meteo).
3. Real admin security server-side: Firebase custom claim {admin:true} for the admin UID only
   (Admin SDK/Cloud Function), Firestore/Remote Config rules check request.auth.token.admin == true.
   Client email check only hides UI — a modified app can bypass it. Until claims+rules deploy,
   feature flags are per-device; after deploy, the same flag keys publish to every pilot.
4. Admin account: verified email, strong unique password, 2-step verification on the Google account.
5. Never put service-account keys, passwords or OTPs in the app, repo or chat.
6. Account deletion: in-app delete exists; add web deletion URL if Firebase accounts are public.

## 5. Privacy (what pilots are told)
Guest needs nothing. Optional account email is processed by Firebase Authentication.
Pilot name, coins, XP, logbook stay on the phone. Real weather sends the chosen airport's
coordinates (not GPS) to Open-Meteo. No ads, no tracking, no real payments.
Delete data any time in Help. Full text: PRIVACY.md (publish as public URL before launch).

## 6. Publish checklist (each stage)
1. Feature tested by administrator (flag off, admin-only) + blind testers.
2. Security/privacy audit team sign-off; Data Safety/privacy text updated if data changes.
3. Director flips the flag in Admin Control (server-side once Remote Config/rules are live).
4. Announce: what is new, how to reach it by TalkBack, one short community post.
5. Watch crashes/feedback 48h; flag can be switched off instantly if something breaks.
