# Production audit
- Airports: search/filter API (query, country, region, Pakistan-only, runway), Pakistan expanded, countries/regions derived.
- Auth: guest local + Firebase Anonymous/Email code ready; config placeholder; no account created.
- Accessibility: labelled 56dp buttons, TalkBack menus, cockpit buttons/gestures.
- Risks before Play release: compile on GitHub Actions (no local Java), device TalkBack test, Firebase config by owner, privacy policy/account deletion web page, signed AAB, closed testing 12 testers/14 days for new personal accounts, sound licence credits retained, weather API terms/cache, no Eurofly assets.

## Navigation, intro and account finalization
- Added skippable approximately 15-second intro splash with airport chime/ambience and English TTS script.
- Added Create Account flow: local pilot name + PIN confirmation, optional Firebase email/password, sign-in link and guest mode.
- Added modal navigation drawer outside cockpit/splash: Home first, Settings near the end, About last, Close menu after About.
- Added full About screen.
- Firebase project creation still requires owner Google login; exact steps are in FIREBASE_SETUP.md. No Firebase account/project was created by the agent.
- Local compile still depends on JDK/Android SDK or GitHub Actions; this environment did not provide a verified local Android compile in this pass.
