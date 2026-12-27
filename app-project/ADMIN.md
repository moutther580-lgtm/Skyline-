# Awaz Parwaz Admin

Administrator email: moutther580@gmail.com
Firebase project: awaz-parwaz

## In app
- Navigation drawer first item: My Account
- Second item, only when signed in with admin email: Admin Control
- Admin Control: server/database status spoken, grant coins/XP, unlock aircraft, announcement test, reset progress with confirmation. All controls are labelled 56dp buttons, TalkBack reading order top to bottom, Back at bottom.

## Security research (important)
Client-side email check only hides/shows UI. It is NOT real security: a modified app could bypass it.
Real admin rights must be enforced server-side:
1. Firebase Admin SDK (trusted server / Cloud Function) sets custom claim {admin: true} for moutther580@gmail.com UID only.
2. Firestore/Realtime Database/Storage security rules check request.auth.token.admin == true for admin writes; normal users only own data; guests read-only/no write.
3. Never put service-account keys in the Android app.
4. Enable email verification + strong password for admin; consider App Check.
5. Audit admin actions server-side.

Until custom claims + rules are deployed, Admin Control only changes local device data and shows status; full server/database control is via Firebase Console with the admin Google account.

## Feature flags / staged publishing (added 2026-12-28)
Admin Control now has publish/unpublish toggles: Survival Career and Missions, World Atlas,
Real weather (default published, v1.0 slice); Ticket booking, Hangar aircraft shop,
Sound Library (default not published, later engagement stages). Off = only administrator
sees/tests it; on = all pilots. Presets: "Publish v1.0 public slice only", "Publish everything",
"Hear release status". Flags are stored per-device today (flag_<key> in SharedPreferences);
same keys move to Firebase Remote Config / Firestore config/features once custom claims +
security rules are deployed, so publishing reaches every pilot and users cannot flip flags.
Full plan: ADMIN_RELEASE_PLAN.md.
