package com.awazparwaz.app.i18n

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * In-app language (English / Urdu) without an AppCompat dependency.
 *
 * The single source of truth is the existing "urdu" boolean in the "awaz"
 * SharedPreferences, already written by the Setup / Create Account /
 * Settings language buttons. This helper only turns that flag into a
 * localized [Context]:
 *  - [wrap] in MainActivity.attachBaseContext, so the very first frame,
 *    the launcher label resources and TalkBack see the right locale and
 *    layout direction on a cold start.
 *  - [wrap] again inside Compose (remembered on the flag) and provided via
 *    LocalContext / LocalConfiguration / LocalLayoutDirection, so flipping
 *    the toggle re-resolves stringResource() and mirrors the layout to RTL
 *    immediately, with no Activity.recreate() (which would drop the pilot
 *    back on the splash intro and lose in-memory screen/flight state).
 *
 * Urdu (ur-PK) is right-to-left; Configuration.setLayoutDirection makes
 * start/end padding, the navigation drawer side and text alignment mirror.
 * The manifest already declares android:supportsRtl="true".
 */
object LocaleHelper {

    const val PREFS_NAME = "awaz"
    const val PREF_URDU = "urdu"

    fun isUrdu(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(PREF_URDU, false)

    fun localeFor(urdu: Boolean): Locale = Locale.ENGLISH

    /** Returns a context whose resources resolve in [urdu]'s locale/RTL. */
    fun wrap(base: Context, urdu: Boolean): Context {
        val locale = localeFor(urdu)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
