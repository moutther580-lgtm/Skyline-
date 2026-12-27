# Firebase setup — CONFIGURED (2026-12-28)

Firebase project `awaz-parwaz` created on the owner's account. `app/google-services.json` is integrated, the Google Services Gradle plugin is enabled, and `FirebaseConfig` in `FirebaseAuthManager.kt` is filled from that file, so Firebase guest (Anonymous) and Email/Password account creation/sign-in are active in the app. Guest mode and the local pilot-name/PIN account still work offline. Remaining owner check in Firebase Console: Authentication > Sign-in method — confirm **Anonymous** and **Email/Password** are enabled; if a sign-in fails with a configuration error, enable them there. Never commit a Firebase service-account/private key.

## Owner steps
1. Open https://console.firebase.google.com and sign in with the owner's Google account.
2. Create a project named `Awaz Parwaz` (Analytics is optional).
3. Add an Android app with package name `com.awazparwaz.app`.
4. Download `google-services.json` when offered.
5. In Firebase Console, open Authentication > Sign-in method.
6. Enable **Anonymous** for Firebase guest sign-in.
7. Enable **Email/Password** for account creation and sign-in.
8. Copy these values from `google-services.json` into `FirebaseConfig` in `app/src/main/java/com/awazparwaz/app/auth/FirebaseAuthManager.kt`:
   - `current_key` -> `API_KEY`
   - `mobilesdk_app_id` -> `APPLICATION_ID`
   - `project_id` -> `PROJECT_ID`
   - `storage_bucket` -> `STORAGE_BUCKET`
9. Rebuild the APK. Test Create Firebase account, Firebase sign in, Firebase guest sign in, sign out and delete account.
10. Never commit a Firebase service-account/private key. The Android API key/app ID config is not a service-account secret, but keep project access limited to trusted owners/editors.

Alternative: place the real `google-services.json` in `app/` and enable the Google Services Gradle plugin. The current code intentionally uses manual `FirebaseConfig` initialization so the app still builds and guest/local mode works before Firebase setup.

## Current app flow
Intro splash (about 15 seconds, skippable) -> Create Account for new users -> Home. Returning guest/signed-in users go from intro to Home. Navigation drawer is available outside the cockpit, with Home first and About last.
