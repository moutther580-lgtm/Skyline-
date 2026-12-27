package com.awazparwaz.app

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import com.awazparwaz.app.i18n.LocaleHelper
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.awazparwaz.app.content.lessons
import com.awazparwaz.app.content.gestureGuide
import com.awazparwaz.app.content.soundCues
import com.awazparwaz.app.content.missions
import com.awazparwaz.app.content.careerRanks
import com.awazparwaz.app.data.Airport
import com.awazparwaz.app.data.Airports
import com.awazparwaz.app.data.WeatherClient
import com.awazparwaz.app.auth.FirebaseAuthManager
import com.awazparwaz.app.sim.aircraftTypes
import com.awazparwaz.app.sim.AircraftLight
import com.awazparwaz.app.sim.FlightPhase
import com.awazparwaz.app.sim.SimEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt

val Bg = Color(0xFF0B1220); val Surface = Color(0xFF16213A)
val Primary = Color(0xFFFFC857); val Success = Color(0xFF5EE6A8); val Danger = Color(0xFFFF6B6B)

class Speaker(ctx: Context) {
    private var tts: TextToSpeech? = null
    var ready = false
    private var pendingText: String? = null
    private var pendingUrdu = false
    init { tts = TextToSpeech(ctx) {
        if (it == TextToSpeech.SUCCESS) {
            tts?.language = Locale.ENGLISH; ready = true
            pendingText?.let { text -> pendingText = null; say(text, pendingUrdu) }
        }
    } }
    var lastAnnouncement: String = ""
    var speechRate: Float = 1.0f
    fun say(text: String, urdu: Boolean = false, flush: Boolean = true) {
        lastAnnouncement = text
        if (!ready) { pendingText = text; pendingUrdu = urdu; return }
        tts?.setSpeechRate(speechRate)
        val result = tts?.setLanguage(if (urdu) Locale("ur", "PK") else Locale.ENGLISH)
        // No Urdu voice installed: speak in English instead of staying silent.
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.language = Locale.ENGLISH
        }
        tts?.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "awaz")
    }
    fun repeatLast() { if (lastAnnouncement.isNotEmpty()) say(lastAnnouncement) }
    fun shutdown() { tts?.stop(); tts?.shutdown() }
    fun stop() { tts?.stop() }
}

/**
 * One-shot cues go through SoundPool (low latency, short files).
 * Continuous cockpit layers (engine, wind, cabin) are long OGGs, so each
 * named loop channel gets its own looping MediaPlayer instead: SoundPool
 * decodes whole samples into memory and truncates long ones. Callers drive
 * loops with [setLoop] (same key + file just updates volume/rate, so it is
 * safe to call every sim tick), [pauseLoops]/[resumeLoops] for flight
 * pause, and [stopLoops] when leaving the cockpit.
 */
class SoundPlayer(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(8)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build()
    private val ids = mutableMapOf<String, Int>()
    private val streams = mutableMapOf<String, Int>()
    private val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
    private val appCtx = ctx.applicationContext
    private val loaded = mutableSetOf<Int>()
    private data class PendingCue(val file: String, val volume: Float, val maxMs: Long, val priority: Int)
    private val pending = mutableMapOf<Int, PendingCue>()

    private class Loop(val file: String, val player: MediaPlayer) {
        var ready = false
        var volume = 0f
        var rate = 1f
        var appliedRate = -1f // last rate actually sent to the player
    }
    private val loops = mutableMapOf<String, Loop>()
    private var loopsPaused = false
    private var released = false
    // Speech/warning ducking: loops drop to 35% so voice stays intelligible
    // over full-throttle engine noise, then recover automatically.
    private var duckFactor = 1f
    private var duckRestore: Runnable? = null
    fun duckLoops(ms: Long = 2500) {
        if (released) return
        // Cancel the previous restore: back-to-back warnings must not let
        // an earlier timer un-duck the loops under the newest speech.
        duckRestore?.let { handler.removeCallbacks(it) }
        duckFactor = 0.35f; loops.values.forEach { applyLoop(it) }
        val restore = Runnable { duckFactor = 1f; loops.values.forEach { applyLoop(it) } }
        duckRestore = restore; handler.postDelayed(restore, ms)
    }
    private val handler = Handler(Looper.getMainLooper())

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            handler.post {
                if (!released && status == 0) {
                    loaded.add(sampleId)
                    pending.remove(sampleId)?.let { play(it.file, it.volume, it.maxMs, 0, it.priority) }
                }
            }
        }
        // Preload short one-shot cues only; long ambience/weather loops load lazily or via MediaPlayer.
        listOf("engine_start.ogg","cockpit_alarm.ogg","master_caution.ogg","gear_moving.ogg","brakes_taxi.ogg","radio_click.ogg","success.ogg","failure.ogg","seatbelt_chime.ogg","airport_announcement_chime.ogg","success_chime.ogg","autopilot_disconnect.ogg","switch_click.ogg","stall_warning.ogg","overspeed_warning.ogg","gpws_warning.ogg","touchdown.ogg","crash_impact.ogg","flaps_moving.ogg","gear_down.ogg","gear_up.ogg","gear_locked.ogg","button_tap.ogg","failure_buzz.ogg","coin_reward.ogg","level_up.ogg","applause_passengers.ogg","cabin_door_close.ogg","apu_start.ogg","reverse_thrust.ogg","spoilers_airbrake.ogg","terrain_warning.ogg","radio_static.ogg","compass_beep.ogg","cabin_chime.ogg","button_click_ui.ogg","atc_radio.ogg").forEach { load(it) }
    }
    private fun load(name: String): Int? {
        if (released) return null
        ids[name]?.let { return it }
        return try { appCtx.assets.openFd("sounds/$name").use { fd -> pool.load(fd, 1).also { ids[name]=it } } } catch (_: Exception) { null }
    }
    /**
     * Play a one-shot cue. Many recordings are 8-10 s long; [maxMs] caps a
     * cue with a short fade-out so a switch click or warning does not ring
     * over the next several announcements (gameplay simulation found up to
     * 10 overlapping one-shots, past SoundPool's 8 streams). [delayMs]
     * sequences cues (touchdown -> spoilers -> reverse thrust). Higher
     * [priority] streams survive when the pool is full: warnings 3, normal
     * cues 1, UI clicks 0.
     */
    fun play(file: String, volume: Float = 1f, maxMs: Long = 0, delayMs: Long = 0, priority: Int = 1) {
        if (released) return
        if (delayMs > 0) { handler.postDelayed({ play(file, volume, maxMs, 0, priority) }, delayMs); return }
        val id = load(file)
        if (id != null) {
            if (id !in loaded) { pending[id] = PendingCue(file, volume, maxMs, priority); return }
            val v = volume.coerceIn(0f, 1f)
            val stream = pool.play(id, v, v, priority, 0, 1f)
            if (stream != 0) {
                streams[file] = stream
                if (maxMs > 0) {
                    // Fade the last 150 ms instead of cutting dead.
                    handler.postDelayed({
                        var step = 0
                        fun fadeStep() {
                            step++
                            val fv = v * (1f - step / 3f)
                            try { pool.setVolume(stream, fv, fv) } catch (_: Exception) {}
                            if (step >= 3) { try { pool.stop(stream) } catch (_: Exception) {} }
                            else handler.postDelayed({ fadeStep() }, 50)
                        }
                        fadeStep()
                    }, (maxMs - 150).coerceAtLeast(0))
                }
            }
        }
        else tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
    }
    fun stop(file: String) { streams.remove(file)?.let { try { pool.stop(it) } catch (_: Exception) {} } }
    // Silences one-shot cues only. Engine/wind loops are flight information
    // for a blind pilot, so they keep running; flight pause pauses them.
    fun stopAll() {
        // Stop tracked streams, then pause+resume the pool so cues played
        // after a silence gesture are not left paused.
        streams.values.forEach { try { pool.stop(it) } catch (_: Exception) {} }
        streams.clear()
        try { pool.autoPause(); pool.autoResume() } catch (_: Exception) {}
    }

    /** Start or update a looping layer. Volume 0..1, rate 0.5..2 (pitch follows rate). */
    fun setLoop(key: String, file: String, volume: Float, rate: Float = 1f) {
        val vol = volume.coerceIn(0f, 1f); val r = rate.coerceIn(0.5f, 2f)
        val existing = loops[key]
        if (existing != null && existing.file == file) {
            existing.volume = vol; existing.rate = r; applyLoop(existing); return
        }
        if (existing != null) stopLoop(key, fade = false)
        val player = MediaPlayer()
        val loop = Loop(file, player); loop.volume = vol; loop.rate = r; loops[key] = loop
        try {
            player.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            appCtx.assets.openFd("sounds/$file").use { fd ->
                player.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            player.isLooping = true
            player.setVolume(0f, 0f)
            player.setOnPreparedListener { loop.ready = true; applyLoop(loop) }
            player.setOnErrorListener { _, _, _ ->
                if (loops[key] === loop) loops.remove(key)
                try { player.release() } catch (_: Exception) {}
                true
            }
            player.prepareAsync()
        } catch (_: Exception) {
            if (loops[key] === loop) loops.remove(key)
            try { player.release() } catch (_: Exception) {}
        }
    }
    private fun applyLoop(loop: Loop) {
        if (!loop.ready) return
        try {
            val v = loop.volume * duckFactor; loop.player.setVolume(v, v)
            if (!loopsPaused) {
                // Rate is only applied while (re)starting: setting playback
                // speed on a paused MediaPlayer can resume it by itself.
                // Only re-send rate on a real change: setting playback
                // params every tick can stutter on some devices.
                if (kotlin.math.abs(loop.rate - loop.appliedRate) > 0.02f) {
                    try {
                        loop.player.playbackParams = loop.player.playbackParams.setSpeed(loop.rate)
                        loop.appliedRate = loop.rate
                    } catch (_: Exception) {}
                }
                if (!loop.player.isPlaying) loop.player.start()
            }
        } catch (_: Exception) {}
    }
    fun pauseLoops() {
        loopsPaused = true
        loops.values.forEach { loop ->
            loop.appliedRate = -1f // force rate re-apply on resume
            try { if (loop.ready && loop.player.isPlaying) loop.player.pause() } catch (_: Exception) {}
        }
    }
    fun resumeLoops() {
        loopsPaused = false
        loops.values.forEach { applyLoop(it) }
    }
    fun stopLoop(key: String, fade: Boolean = true) {
        val loop = loops.remove(key) ?: return
        if (!fade || !loop.ready || loopsPaused) { releaseLoop(loop); return }
        val startVol = loop.volume; var step = 0
        fun fadeStep() {
            step++
            val v = (startVol * (1f - step / 6f)).coerceAtLeast(0f)
            try { loop.player.setVolume(v, v) } catch (_: Exception) {}
            if (step >= 6) releaseLoop(loop) else handler.postDelayed({ fadeStep() }, 80)
        }
        handler.postDelayed({ fadeStep() }, 80)
    }
    fun stopLoops(fade: Boolean = true) { loops.keys.toList().forEach { stopLoop(it, fade) } }
    private fun releaseLoop(loop: Loop) {
        try { if (loop.ready && loop.player.isPlaying) loop.player.stop() } catch (_: Exception) {}
        try { loop.player.release() } catch (_: Exception) {}
    }
    fun release() { released = true; handler.removeCallbacksAndMessages(null); pending.clear(); stopLoops(fade = false); try { pool.release(); tone.release() } catch (_: Exception) {} }
}
enum class Screen { SPLASH, SETUP, LOGIN, CREATE_ACCOUNT, ACCOUNT, ADMIN, HOME, SCHOOL, CAREER, PLANNING, TICKET, HANGAR, GATE, COCKPIT, REPORT, ATLAS, LOGBOOK, SOUNDS, SETTINGS, HELP, GESTURES, ABOUT }
const val ADMIN_EMAIL = "moutther580@gmail.com"
fun isAdminEmail(email: String?) = email?.trim()?.lowercase() == ADMIN_EMAIL

/**
 * Staged-release feature flags, controlled by the administrator.
 *
 * The market does not get everything at once: each flag is one publishable
 * slice, so a new feature can be switched on later for fresh engagement
 * without shipping a new build. Flags live in SharedPreferences on this
 * device today; the same keys are the contract for Firebase Remote Config
 * / Firestore `config/features` once server-side admin claims are deployed
 * (see ADMIN.md) — then flipping a flag in Admin Control publishes it to
 * every pilot, and normal users cannot change it.
 *
 * Defaults are the v1.0 public slice: core flight, school, career,
 * atlas, real weather. Ticket booking, hangar shopping and the sound
 * library start OFF and are published in later stages.
 * The administrator always sees every feature (to test before publishing);
 * a flag only hides the feature from non-admin pilots.
 */
enum class FeatureFlag(val key: String, val label: String, val stage: String, val defaultOn: Boolean) {
    CAREER("career", "Survival Career and Missions", "v1.0 public", true),
    ATLAS("atlas", "World Atlas", "v1.0 public", true),
    REAL_WEATHER("realWeather", "Real weather", "v1.0 public", true),
    TICKET_BOOKING("ticketBooking", "Ticket booking", "v1.1 engagement", false),
    HANGAR("hangar", "Hangar aircraft shop", "v1.1 engagement", false),
    SOUND_LIBRARY("soundLibrary", "Sound Library", "v1.2 engagement", false),
}
fun flagOn(prefs: android.content.SharedPreferences, flag: FeatureFlag): Boolean =
    prefs.getBoolean("flag_" + flag.key, flag.defaultOn)
fun setFlag(prefs: android.content.SharedPreferences, flag: FeatureFlag, on: Boolean) {
    prefs.edit().putBoolean("flag_" + flag.key, on)
        .putLong("flag_" + flag.key + "_changedAt", System.currentTimeMillis()).apply()
}

class MainActivity : ComponentActivity() {
    // Cold start in the pilot's saved language (Urdu = RTL) before any UI.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase, false))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Airports.init(this)
        // targetSdk 35 enforces edge-to-edge on Android 15: keep all content
        // (titles, Back/menu buttons) clear of status/navigation bars.
        setContent { Box(Modifier.fillMaxSize().background(Bg).safeDrawingPadding()) { AwazApp() } }
    }
}

@Composable
fun BigButton(label: String, desc: String = label, color: Color = Surface, state: String? = null, selected: Boolean? = null, toggle: Boolean? = null, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        // mergeDescendants: label, role, state and click are ONE TalkBack stop,
        // not a separate description node plus the button itself.
        .semantics(mergeDescendants = true) {
            if (desc != label) contentDescription = desc
            role = Role.Button
            if (state != null) stateDescription = state
            if (selected != null) this.selected = selected
            if (toggle != null) toggleableState = if (toggle) ToggleableState.On else ToggleableState.Off
        },
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = if (color == Primary || color == Success) Color(0xFF261900) else Color.White)) {
        Text(label, fontSize = 20.sp)
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
fun ScreenScaffold(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).padding(16.dp)) {
        Text(title, color = Primary, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics(mergeDescendants = true) { heading() })
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) { content() }
        if (onBack != null) BigButton(stringResource(R.string.action_back)) { onBack() }
    }
}

@Composable
fun Info(text: String, color: Color = Color.White, live: Boolean = false, heading: Boolean = false) {
    Text(text, color = color, fontSize = 19.sp,
        modifier = Modifier.padding(vertical = 6.dp)
            .semantics(mergeDescendants = true) {
                if (live) liveRegion = LiveRegionMode.Polite
                if (heading) heading()
            })
}

@Composable
fun AwazApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("awaz", Context.MODE_PRIVATE) }
    val speaker = remember { Speaker(ctx).also { it.speechRate = prefs.getFloat("speechRate", 1.0f).coerceIn(0.5f, 2.0f) } }
    val sounds = remember { SoundPlayer(ctx) }
    var screen by remember { mutableStateOf(Screen.SPLASH) }
    val urdu = false // English only
    var coins by remember { mutableIntStateOf(prefs.getInt("coins", 5000)) }
    var xp by remember { mutableIntStateOf(prefs.getInt("xp", 0)) }
    var origin by remember { mutableStateOf(Airports.byCode("LYP") ?: Airports.all.first()) }
    var dest by remember { mutableStateOf(Airports.byCode("LHE") ?: Airports.all[1]) }
    var aircraftIdx by remember { mutableIntStateOf(prefs.getInt("aircraftIdx", 0).coerceIn(0, aircraftTypes.lastIndex)) }
    var engine by remember { mutableStateOf<SimEngine?>(null) }
    var report by remember { mutableStateOf("") }
    var weather by remember { mutableStateOf("Weather not loaded yet") }
    var weatherForCode by remember { mutableStateOf("") }
    var weatherLoadedAt by remember { mutableLongStateOf(0L) }
    var weatherJob by remember { mutableStateOf<Job?>(null) }
    fun weatherTag(): String = when {
        weatherForCode.isEmpty() -> "Weather not loaded yet for ${dest.city}."
        weatherForCode != dest.code -> "Weather below is for $weatherForCode, not current destination ${dest.city} ${dest.code}. Load real weather again. $weather"
        else -> {
            val mins = ((System.currentTimeMillis() - weatherLoadedAt) / 60000L).coerceAtLeast(0)
            "Weather for ${dest.city} ${dest.code}, loaded $mins minutes ago. $weather"
        }
    }
    val scope = rememberCoroutineScope()
    var flagsVersion by remember { mutableIntStateOf(0) }
    val firebaseAuth = remember { FirebaseAuthManager(ctx) }
    fun adminNow(): Boolean = isAdminEmail(firebaseAuth.currentEmail())
    // A published feature is visible to everyone; an unpublished one only
    // to the administrator, so it can be tested before it goes live.
    fun featureVisible(flag: FeatureFlag): Boolean { flagsVersion; return adminNow() || flagOn(prefs, flag) }

    fun save() { prefs.edit().putInt("coins", coins).putInt("xp", xp).apply() }
    fun go(s: Screen, announce: String) { screen = s; speaker.say(announce, urdu) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown(); sounds.release() } }
    BackHandler(enabled = screen != Screen.HOME && screen != Screen.SETUP && screen != Screen.SPLASH) {
        if (screen == Screen.GATE) go(Screen.PLANNING, "Back to flight planning")
        else if (screen == Screen.COCKPIT) go(Screen.HOME, "Flight left. Home. Continue Flight resumes it.")
        else go(Screen.HOME, "Back to Home")
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    // Flipping `urdu` re-resolves every stringResource() below and mirrors
    // the layout (RTL for Urdu) in place: no recreate(), no splash replay,
    // no lost screen/flight state. TTS language already follows `urdu`.
    val localizedContext = remember(urdu) { LocaleHelper.wrap(ctx, urdu) }
    MaterialTheme(colorScheme = darkColorScheme(background = Bg, surface = Surface, primary = Primary)) {
      CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
        LocalLayoutDirection provides if (urdu) LayoutDirection.Rtl else LayoutDirection.Ltr
      ) {
      ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = screen !in listOf(Screen.COCKPIT, Screen.SPLASH, Screen.SETUP, Screen.LOGIN, Screen.CREATE_ACCOUNT),
        drawerContent = {
          ModalDrawerSheet(drawerContainerColor = Surface) {
           Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.menu_title), color = Primary, fontSize = 26.sp, fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(16.dp).semantics(mergeDescendants = true) { heading() })
            val isAdmin = adminNow()
            val drawerItems = buildList {
              add(Triple(stringResource(R.string.nav_my_account), Screen.ACCOUNT, stringResource(R.string.nav_my_account)))
              if (isAdmin) add(Triple(stringResource(R.string.nav_admin), Screen.ADMIN, stringResource(R.string.nav_admin)))
              add(Triple(stringResource(R.string.nav_home), Screen.HOME, stringResource(R.string.nav_home)))
              add(Triple(stringResource(R.string.nav_free_flight), Screen.PLANNING, stringResource(R.string.nav_free_flight)))
              add(Triple(stringResource(R.string.nav_school), Screen.SCHOOL, stringResource(R.string.nav_school)))
              if (featureVisible(FeatureFlag.CAREER)) add(Triple(stringResource(R.string.nav_career), Screen.CAREER, stringResource(R.string.nav_career)))
              if (featureVisible(FeatureFlag.ATLAS)) add(Triple(stringResource(R.string.nav_atlas), Screen.ATLAS, stringResource(R.string.nav_atlas)))
              add(Triple(stringResource(R.string.nav_logbook), Screen.LOGBOOK, stringResource(R.string.nav_logbook)))
              if (featureVisible(FeatureFlag.SOUND_LIBRARY)) add(Triple(stringResource(R.string.nav_sounds), Screen.SOUNDS, stringResource(R.string.nav_sounds)))
              add(Triple(stringResource(R.string.nav_gestures), Screen.GESTURES, stringResource(R.string.nav_gestures)))
              add(Triple(stringResource(R.string.nav_settings), Screen.SETTINGS, stringResource(R.string.nav_settings)))
              add(Triple(stringResource(R.string.nav_help), Screen.HELP, stringResource(R.string.nav_help)))
              add(Triple(stringResource(R.string.nav_about), Screen.ABOUT, stringResource(R.string.nav_about)))
            }
            drawerItems.forEach { (label, target, announce) ->
              val itemDesc = stringResource(R.string.menu_item_description, label)
              NavigationDrawerItem(
                label = { Text(label, fontSize = 20.sp) },
                selected = screen == target,
                onClick = { scope.launch { drawerState.close() }; go(target, announce) },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = 56.dp)
                  .semantics(mergeDescendants = true) { contentDescription = itemDesc; selected = screen == target },
                colors = NavigationDrawerItemDefaults.colors(
                  selectedContainerColor = Primary, selectedTextColor = Color(0xFF261900),
                  unselectedContainerColor = Surface, unselectedTextColor = Color.White)
              )
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.padding(horizontal = 16.dp)) {
              BigButton(stringResource(R.string.action_close_menu)) { scope.launch { drawerState.close() }; speaker.say("Menu closed") }
            }
           }
          }
        }
      ) {
        Column(Modifier.fillMaxSize().background(Bg)) {
          if (screen != Screen.COCKPIT && screen != Screen.SPLASH) {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
              BigButton(stringResource(R.string.action_open_menu)) {
                scope.launch { drawerState.open() }; speaker.say("Navigation menu. My Account is first. About is last.")
              }
            }
          }
          Box(Modifier.weight(1f)) {
        when (screen) {

            Screen.SPLASH -> {
                var introDone by remember { mutableStateOf(false) }
                fun finishIntro() {
                    if (introDone) return
                    introDone = true
                    sounds.stop("airport_ambience.ogg"); sounds.stop("airport_announcement_chime.ogg")
                    val next = when { prefs.getBoolean("signedIn", false) || prefs.getBoolean("guest", false) -> Screen.HOME; prefs.getBoolean("setupDone", false) -> Screen.LOGIN; else -> Screen.CREATE_ACCOUNT }
                    go(next, when (next) { Screen.HOME -> "Home"; Screen.LOGIN -> "Sign in, or continue as guest"; else -> "Create account, sign in, or continue as guest" })
                }
                LaunchedEffect(Unit) {
                    sounds.play("airport_announcement_chime.ogg", 0.7f, 3000)
                    sounds.play("airport_ambience.ogg", 0.5f, 12000)
                    delay(700)
                    speaker.say("Awaz Parwaz. A flight simulator you fly by ear, built for blind and low vision pilots.")
                    delay(4200)
                    speaker.say("Engine, wind, tower and co-pilot tell you everything. Menus work with TalkBack.")
                    delay(5200)
                    speaker.say("New here? Start in Flying School. Faisalabad to Lahore is a good first hop.")
                    delay(4900)
                    finishIntro()
                }
                Column(Modifier.fillMaxSize().background(Bg).padding(20.dp)) {
                    Spacer(Modifier.height(48.dp))
                    Text("Awaz Parwaz", color = Primary, fontSize = 42.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics(mergeDescendants = true) { heading() })
                    Spacer(Modifier.height(16.dp))
                    BigButton(stringResource(R.string.splash_skip_intro), color = Primary) { finishIntro() }
                    Info(stringResource(R.string.splash_welcome))
                    Info("Engine, wind, tower and co-pilot tell you everything. Menus work with TalkBack.")
                    Info("New here? Start in Flying School. Faisalabad to Lahore is a good first hop.")
                }
            }
            Screen.SETUP -> ScreenScaffold(stringResource(R.string.title_setup), null) {
                Info("Welcome. This is an audio flight simulator for blind and low vision pilots. Menus and cockpit buttons work with TalkBack. In the cockpit you can switch to gesture mode, then suspend TalkBack and use gestures and game voice.")
                BigButton(stringResource(R.string.setup_test_voice)) { speaker.say("Awaz Parwaz ready. Engine sound test.", urdu); sounds.play("engine_start.ogg", 0.8f, 4000) }
                BigButton(stringResource(R.string.setup_continue), color = Primary) {
                    prefs.edit().putBoolean("setupDone", true).apply(); save(); go(Screen.CREATE_ACCOUNT, "Create account, sign in, or continue as guest.")
                }
            }
            Screen.LOGIN -> ScreenScaffold(stringResource(R.string.title_account), { go(Screen.HOME, "Home") }) {
                var name by remember { mutableStateOf(prefs.getString("pilotName", "") ?: "") }
                var pin by remember { mutableStateOf("") }
                Info("Guest mode needs no account. Optional local sign up saves your pilot name on this phone only. No internet account, no email.")
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.account_pilot_name)) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = pin, onValueChange = { pin = it.filter { c -> c.isDigit() }.take(12) }, label = { Text("PIN, at least 4 digits") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                BigButton("Sign up on this phone", color = Primary) {
                    if (name.isBlank() || pin.length < 4) speaker.say("Enter pilot name and PIN of at least 4 digits")
                    else { if ((prefs.getString("pilotName","") ?: "").isNotEmpty()) { speaker.say("An account already exists on this phone. Sign in with its PIN. Sign up cannot replace its PIN."); return@BigButton }; val salt = System.currentTimeMillis().toString(); prefs.edit().putString("pilotName", name.trim()).putString("pinSalt", salt).putString("pinHash2", pinDigest(salt, pin)).putBoolean("guest", false).putBoolean("signedIn", true).apply(); speaker.say("Welcome pilot $name"); go(Screen.HOME, "Home") }
                }
                BigButton("Sign in on this phone") {
                    val lockUntil = prefs.getLong("pinLockUntil", 0L)
                    val nowMs = System.currentTimeMillis()
                    when {
                        nowMs < lockUntil -> speaker.say("Too many wrong PIN attempts. Wait ${(lockUntil - nowMs + 999) / 1000} seconds, then try again.")
                        name.trim() == (prefs.getString("pilotName", "") ?: "") && pin.isNotEmpty() &&
                            (prefs.getString("pinHash2", "") ?: "").isNotEmpty() &&
                            pinDigest(prefs.getString("pinSalt","") ?: "", pin) == (prefs.getString("pinHash2","") ?: "") -> {
                            prefs.edit().putBoolean("guest", false).putBoolean("signedIn", true)
                                .putInt("pinFailCount", 0).putLong("pinLockUntil", 0L).apply()
                            speaker.say("Signed in. Welcome $name"); go(Screen.HOME, "Home")
                        }
                        else -> {
                            val fails = prefs.getInt("pinFailCount", 0) + 1
                            if (fails >= 5) {
                                prefs.edit().putInt("pinFailCount", 0).putLong("pinLockUntil", nowMs + 60000L).apply()
                                speaker.say("Name or PIN does not match. Sign in locked for 60 seconds.")
                            } else {
                                prefs.edit().putInt("pinFailCount", fails).apply()
                                speaker.say("Name or PIN does not match this phone account. ${5 - fails} attempts left before a 60 second lock.")
                            }
                        }
                    }
                }
                var email by remember { mutableStateOf("") }
                var password by remember { mutableStateOf("") }
                val firebase = remember { FirebaseAuthManager(ctx) }
                Info("Firebase account, optional. Guest mode always works.")
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(stringResource(R.string.account_email_firebase)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text(stringResource(R.string.account_password_firebase)) }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                BigButton("Firebase sign up with email") { firebase.signUp(email, password) { ok, msg -> speaker.say(msg); if (ok) { prefs.edit().putString("firebaseEmail", email.trim().lowercase()).putBoolean("signedIn", true).putBoolean("guest", false).apply(); go(Screen.HOME, "Home") } } }
                BigButton("Firebase sign in with email") { firebase.signIn(email, password) { ok, msg -> speaker.say(msg); if (ok) { prefs.edit().putString("firebaseEmail", email.trim().lowercase()).putBoolean("signedIn", true).putBoolean("guest", false).apply(); go(Screen.HOME, "Home") } } }
                BigButton("Firebase guest sign in") { firebase.guest { ok, msg -> speaker.say(msg); if (ok) { prefs.edit().putBoolean("guest", true).putBoolean("setupDone", true).apply(); go(Screen.HOME, "Home") } } }
                BigButton("Create new account") { go(Screen.CREATE_ACCOUNT, "Create account") }
                BigButton(stringResource(R.string.account_continue_guest)) { prefs.edit().putBoolean("guest", true).putBoolean("setupDone", true).apply(); go(Screen.HOME, "Home. Guest pilot.") }
            }

            Screen.CREATE_ACCOUNT -> ScreenScaffold(stringResource(R.string.title_create_account), { go(Screen.HOME, "Home. Guest pilot.") }) {
                var name by remember { mutableStateOf("") }
                var pin by remember { mutableStateOf("") }
                var confirmPin by remember { mutableStateOf("") }
                var email by remember { mutableStateOf("") }
                var password by remember { mutableStateOf("") }
                val firebase = remember { FirebaseAuthManager(ctx) }
                Info("Create a free account on this phone, use Firebase when it is configured, or continue as guest. Guest mode always works.")
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.account_pilot_name)) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = pin, onValueChange = { pin = it.filter { c -> c.isDigit() }.take(12) }, label = { Text("Create PIN, at least 4 digits") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = confirmPin, onValueChange = { confirmPin = it.filter { c -> c.isDigit() }.take(12) }, label = { Text("Confirm PIN") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                BigButton("Create account on this phone", color = Primary) {
                    when {
                        name.isBlank() || pin.length < 4 -> speaker.say("Enter pilot name and PIN of at least 4 digits")
                        pin != confirmPin -> speaker.say("PIN and confirm PIN do not match")
                        (prefs.getString("pilotName", "") ?: "").isNotEmpty() -> speaker.say("An account already exists on this phone. Sign in instead.")
                        else -> {
                            val salt = System.currentTimeMillis().toString()
                            prefs.edit().putString("pilotName", name.trim()).putString("pinSalt", salt)
                                .putString("pinHash2", pinDigest(salt, pin)).putBoolean("guest", false)
                                .putBoolean("signedIn", true).putBoolean("setupDone", true).apply()
                            sounds.play("success.ogg")
                            go(Screen.HOME, "Account created. Welcome pilot ${name.trim()}. Home")
                        }
                    }
                }
                Info("Firebase email account, optional. It works after the owner creates the Firebase project and adds its config.")
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(stringResource(R.string.account_email_firebase)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text(stringResource(R.string.account_password_firebase)) }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Spacer(Modifier.height(10.dp))
                BigButton("Create Firebase account with email") { firebase.signUp(email, password) { ok, msg -> speaker.say(msg); if (ok) { prefs.edit().putString("firebaseEmail", email.trim().lowercase()).putBoolean("setupDone", true).putBoolean("signedIn", true).putBoolean("guest", false).apply(); go(Screen.HOME, "Home") } } }
                BigButton("I already have an account, sign in") { go(Screen.LOGIN, "Sign in") }
                BigButton(stringResource(R.string.account_continue_guest)) { prefs.edit().putBoolean("guest", true).putBoolean("setupDone", true).apply(); go(Screen.HOME, "Home. Guest pilot.") }
            }
            Screen.ABOUT -> ScreenScaffold(stringResource(R.string.title_about), { go(Screen.HOME, "Home") }) {
                Info("Awaz Parwaz is an original audio-first flight simulator for blind and low-vision pilots.")
                Info("Fly with TalkBack menus, game voice, sounds and gestures. Guest mode works without an account.")
                Info("Airports and weather are for game simulation, not real navigation.")
                Info("Sound credits are included in the app sound library files. No Eurofly sounds or assets are used.")
                BigButton("Hear about Awaz Parwaz") { speaker.say("Awaz Parwaz is an original audio flight simulator for blind and low vision pilots. Guest mode works without an account.") }
                BigButton(stringResource(R.string.nav_settings)) { go(Screen.SETTINGS, "Settings") }
                BigButton(stringResource(R.string.nav_help)) { go(Screen.HELP, "Help and account") }
            }
            Screen.HOME -> ScreenScaffold("Awaz Parwaz", null) {
                Info(stringResource(R.string.home_welcome, coins, xp, rankFor(xp)))
                Column {
                    BigButton(stringResource(R.string.home_continue_flight)) { go(if (engine != null) Screen.COCKPIT else Screen.PLANNING, "Continue flight") }
                    BigButton(stringResource(R.string.nav_free_flight)) { go(Screen.PLANNING, "Plan a free flight") }
                    BigButton(stringResource(R.string.nav_school)) { go(Screen.SCHOOL, "Flying school") }
                    if (featureVisible(FeatureFlag.CAREER)) {
                        BigButton(stringResource(R.string.nav_career)) { go(Screen.CAREER, "Survival career") }
                        BigButton(stringResource(R.string.nav_missions)) { go(Screen.CAREER, "Missions") }
                    }
                    if (featureVisible(FeatureFlag.TICKET_BOOKING)) BigButton(stringResource(R.string.home_book_ticket)) { go(Screen.TICKET, "Ticket booking, virtual money only") }
                    if (featureVisible(FeatureFlag.HANGAR)) BigButton(stringResource(R.string.home_hangar)) { go(Screen.HANGAR, "Hangar") }
                    if (featureVisible(FeatureFlag.ATLAS)) BigButton(stringResource(R.string.nav_atlas)) { go(Screen.ATLAS, "World atlas") }
                    BigButton(stringResource(R.string.nav_logbook)) { go(Screen.LOGBOOK, "Logbook") }
                    if (featureVisible(FeatureFlag.SOUND_LIBRARY)) BigButton(stringResource(R.string.nav_sounds)) { go(Screen.SOUNDS, "Sound library") }
                    BigButton(stringResource(R.string.nav_gestures)) { go(Screen.GESTURES, "Gesture guide") }
                    BigButton(stringResource(R.string.nav_settings)) { go(Screen.SETTINGS, "Settings") }
                    BigButton(stringResource(R.string.nav_help)) { go(Screen.HELP, "Help and account") }
                }
            }
            Screen.SCHOOL -> ScreenScaffold(stringResource(R.string.title_school), { go(Screen.HOME, "Home") }) {
                Column { lessons.forEach { lesson ->
                    BigButton(lesson.title) { speaker.say(lesson.title + ". " + lesson.body, urdu) }
                } }
            }
            Screen.CAREER -> ScreenScaffold(stringResource(R.string.title_career), { go(Screen.HOME, "Home") }) {
                Info("Coins: $coins  XP: $xp  Rank: ${rankFor(xp)}", live = true)
                val activeMission = prefs.getString("activeMission", "") ?: ""
                if (activeMission.isNotEmpty()) Info("Active mission: $activeMission. Land and park at its destination to earn its reward once.", live = true)
                Column { missions.forEach { m ->
                    val done = prefs.getBoolean("missionDone-" + m.title, false)
                    BigButton(
                        "${m.title} — ${m.fromCode} to ${m.toCode}, reward ${m.rewardCoins} coins, ${m.difficulty}" +
                            if (done) ". Completed, reward already paid" else ". Reward paid once after a parked landing",
                        desc = "${m.title}. ${m.briefing} Reward ${m.rewardCoins} coins, ${m.difficulty}",
                        state = when { done -> "completed"; activeMission == m.title -> "active mission"; else -> "not completed" },
                        selected = activeMission == m.title
                    ) {
                        Airports.byCode(m.fromCode)?.let { origin = it }
                        Airports.byCode(m.toCode)?.let { dest = it }
                        prefs.edit().putString("activeMission", m.title)
                            .putString("activeMissionFrom", m.fromCode)
                            .putString("activeMissionTo", m.toCode)
                            .putInt("activeMissionReward", m.rewardCoins).apply()
                        go(Screen.PLANNING, "Mission selected. ${m.title}. ${m.briefing} " +
                            if (done) "Already completed, so no reward this time. Practice flight."
                            else "Reward ${m.rewardCoins} coins after a parked landing at ${m.toCode}.")
                    }
                } }
            }
            Screen.PLANNING -> ScreenScaffold(stringResource(R.string.title_planning), { go(Screen.HOME, "Home") }) {
                val estMinutes = (Airports.distanceKm(origin, dest) /
                    (aircraftTypes[aircraftIdx].maxSpeedKt * 0.85 * 1.852) * 60.0).roundToInt()
                Info("From: ${origin.city} ${origin.code}. To: ${dest.city} ${dest.code}. Aircraft: ${aircraftTypes[aircraftIdx].name}. Distance: ${Airports.distanceKm(origin, dest).roundToInt()} kilometres. Estimated flight time about $estMinutes minutes at cruise speed. Fuel is loaded for this route plus reserve.")
                Info(weatherTag(), live = true)
                var query by remember { mutableStateOf("") }
                var pakistanOnly by remember { mutableStateOf(false) }
                var region by remember { mutableStateOf<String?>(null) }
                var country by remember { mutableStateOf<String?>(null) }
                val filtered = remember(query, country, region, pakistanOnly) { Airports.search(query, country, region, pakistanOnly) }
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search airport, city, country or code") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Info("${filtered.size} airports found. Filter: ${if (pakistanOnly) "Pakistan only" else region ?: country ?: "All countries"}", live = true)
                Column {
                    BigButton(if (pakistanOnly) "Filter: Pakistan only, on" else "Filter: Pakistan only", state = if (pakistanOnly) "on" else "off", toggle = pakistanOnly) { pakistanOnly = !pakistanOnly; speaker.say(if (pakistanOnly) "Pakistan airports only" else "All airports") }
                    BigButton("Filter: All countries and regions", state = if (!pakistanOnly && region == null && country == null) "selected" else "not selected", selected = !pakistanOnly && region == null && country == null) { pakistanOnly = false; region = null; country = null; speaker.say("All countries") }
                    Airports.regions.forEach { r -> BigButton("Region: $r" + if (region == r) ", selected" else "", state = if (region == r) "selected" else "not selected", selected = region == r) { region = r; country = null; pakistanOnly = false; speaker.say("$r region selected") } }
                    Airports.countries.filter { c -> region == null || Airports.search(country = c).any { it.effectiveRegion == region } }.take(if (region == null) 0 else 80).forEach { c -> BigButton("Country: $c" + if (country == c) ", selected" else "", state = if (country == c) "selected" else "not selected", selected = country == c) { country = c; region = null; pakistanOnly = c == "Pakistan"; speaker.say("$c selected") } }
                    Info("Choose departure", Primary, heading = true)
                    filtered.take(60).forEach { a -> BigButton("From ${a.city}, ${a.country} (${a.code})" + if (a.code == origin.code) ", selected departure" else "", desc = "From ${a.city}, ${a.country}, code ${a.code.toList().joinToString(" ")}", state = if (a.code == origin.code) "selected departure" else "not selected", selected = a.code == origin.code) { origin = a; speaker.say("Departure ${a.city} selected") } }
                    Info("Choose destination", Primary, heading = true)
                    filtered.take(60).forEach { a -> BigButton("To ${a.city}, ${a.country} (${a.code})" + if (a.code == dest.code) ", selected destination" else "", desc = "To ${a.city}, ${a.country}, code ${a.code.toList().joinToString(" ")}", state = if (a.code == dest.code) "selected destination" else "not selected", selected = a.code == dest.code) { dest = a; speaker.say("Destination ${a.city} selected. " + weatherTag()) } }
                }
                if (featureVisible(FeatureFlag.REAL_WEATHER)) BigButton("Load real weather") {
                    val target = dest
                    speaker.say("Loading real weather for ${target.city}")
                    weatherJob?.cancel()
                    weatherJob = scope.launch {
                        val w = withContext(Dispatchers.IO) { WeatherClient.fetchMetarLike(target.lat, target.lon) }
                        weather = (w?.let { "Live model weather, updated within 15 minutes. $it Source Open-Meteo." }) ?: ("Offline or weather service unavailable. Simulated weather: " + WeatherClient.simulated(target.code))
                        weatherForCode = target.code; weatherLoadedAt = System.currentTimeMillis()
                        // Hear the destination weather, not only its words:
                        // rain and thunderstorms have their own recordings.
                        when {
                            weather.contains("thunder", true) -> sounds.play("thunderstorm.ogg", 0.5f, 4000)
                            weather.contains("heavy rain", true) -> sounds.play("rain_on_aircraft.ogg", 0.5f, 4000)
                            weather.contains("rain", true) || weather.contains("shower", true) -> sounds.play("rain.ogg", 0.5f, 4000)
                        }
                        speaker.say(weatherTag())
                    }
                }
                BigButton("Hear route summary") {
                    speaker.say("Route ${origin.city} to ${dest.city}, ${Airports.distanceKm(origin, dest).roundToInt()} kilometres, heading ${Airports.bearingDeg(origin, dest)} degrees, about $estMinutes minutes in the ${aircraftTypes[aircraftIdx].name}. " + weatherTag())
                }
                BigButton("Continue to Airport Gate", color = Primary) { if (origin.code == dest.code) speaker.say("Departure and destination are the same. Choose a different destination.") else go(Screen.GATE, "Airport gate checklist") }
            }
            Screen.TICKET -> ScreenScaffold(stringResource(R.string.title_ticket), { go(Screen.HOME, "Home") }) {
                val fare = (Airports.distanceKm(origin, dest) * 2).roundToInt().coerceAtLeast(100)
                Info("Virtual money only. No real payment. Route ${origin.city} to ${dest.city}. Fare: $fare coins. Your coins: $coins.")
                BigButton("Confirm virtual ticket") {
                    val key = "ticket-${origin.code}-${dest.code}"
                    if (prefs.getBoolean(key, false)) speaker.say("Ticket already booked for this route.")
                    else if (coins >= fare) { coins -= fare; prefs.edit().putBoolean(key, true).apply(); save(); sounds.play("airport_announcement_chime.ogg", 0.6f, 2500); sounds.play("success.ogg", 0.8f, 2500); speaker.say("Ticket booked. Fare $fare coins.") }
                    else speaker.say("Not enough coins.")
                }
                BigButton("Go to Gate") { go(Screen.GATE, "Airport gate") }
            }
            Screen.HANGAR -> ScreenScaffold(stringResource(R.string.title_hangar), { go(Screen.HOME, "Home") }) {
                val allUnlocked = prefs.getBoolean("allAircraftUnlocked", false)
                Column { aircraftTypes.withIndex().toList().forEach { (i, a) ->
                    val ownedNow = prefs.getStringSet("ownedAircraft", setOf("0")) ?: setOf("0")
                    val isOwned = allUnlocked || i == 0 || i.toString() in ownedNow
                    BigButton("${a.name} — price ${a.priceCoins} coins. ${a.description}" +
                        when { i == aircraftIdx -> ". Selected aircraft"; isOwned -> ". Owned"; else -> ". Not owned" },
                        state = when { i == aircraftIdx -> "selected aircraft"; isOwned -> "owned, not selected"; else -> "not owned" },
                        selected = i == aircraftIdx) {
                        val owned = prefs.getStringSet("ownedAircraft", setOf("0")) ?: setOf("0")
                        if (allUnlocked || i == 0 || i.toString() in owned) { aircraftIdx = i; prefs.edit().putInt("aircraftIdx", i).apply(); sounds.play(if (a.name.contains("Jet") || a.name == "Airliner") "jet_engine_start.ogg" else "propeller_engine_start.ogg", 0.8f, 3500); speaker.say("${a.name} selected") }
                        else if (coins >= a.priceCoins) { coins -= a.priceCoins; aircraftIdx = i; prefs.edit().putStringSet("ownedAircraft", owned + i.toString()).putInt("aircraftIdx", i).apply(); save(); sounds.play("level_up.ogg", 0.35f, 4000); speaker.say("${a.name} bought and selected") }
                        else speaker.say("Not enough coins for ${a.name}")
                    }
                } }
                BigButton("Hear engine sound") { val n = aircraftTypes[aircraftIdx].name; sounds.play(if (n.contains("Jet") || n == "Airliner") "jet_engine_start.ogg" else "propeller_engine_start.ogg") }
                BigButton("Repair aircraft, 200 coins") {
                    if (coins >= 200) { coins -= 200; save(); sounds.play("success_chime.ogg", 0.8f, 2500); speaker.say("Aircraft repaired") } else speaker.say("Not enough coins")
                }
            }
            Screen.GATE -> ScreenScaffold(stringResource(R.string.title_gate), { go(Screen.PLANNING, "Flight planning") }) {
                // Ramp soundscape on arrival at the gate: baggage carts
                // working below, so the gate feels like a place, not a form.
                LaunchedEffect(Unit) { sounds.play("baggage_cart.ogg", 0.4f, 5000); sounds.play("ground_power_unit.ogg", 0.3f, 5000) }
                var checks by remember { mutableStateOf(setOf<String>()) }
                val itemsList = listOf("Fuel for route plus reserve", "Doors closed", "Seat belt sign on", "Passengers boarded and counted", "Destination weather heard", "Headphones on, volume checked")
                Info("${checks.size} of ${itemsList.size} complete. Route ${origin.city} to ${dest.city}.", live = true)
                itemsList.forEach { item ->
                    BigButton((if (item in checks) "Done: " else "Check: ") + item,
                        state = if (item in checks) "checked, done" else "not checked",
                        toggle = item in checks) {
                        val checking = item !in checks
                        checks = if (checking) checks + item else checks - item
                        // Each checklist item has its own real sound, so a
                        // blind pilot hears the job being done, not a beep:
                        // fuel truck, door closing, seat-belt chime,
                        // passengers boarding. Unchecking is a plain click.
                        if (checking) sounds.play(when {
                            item.startsWith("Fuel") -> "fuel_truck.ogg"
                            item.startsWith("Doors") -> "cabin_door_close.ogg"
                            item.startsWith("Seat belt") -> "seatbelt_chime.ogg"
                            item.startsWith("Passengers") -> "boarding_passengers.ogg"
                            item.startsWith("Destination weather") -> "airport_announcement_chime.ogg"
                            else -> "button_click_ui.ogg"
                        }, 0.7f, 2500) else sounds.play("switch_click.ogg", 0.6f, 600)
                        if (checks.size == itemsList.size) sounds.play("success_chime.ogg", 0.8f, 2500, 600)
                        speaker.say(item + if (item in checks) " done. ${checks.size} of ${itemsList.size} complete." else " unchecked. ${checks.size} of ${itemsList.size} complete.")
                    }
                }
                BigButton("Start flight — go to cockpit", color = Primary) {
                    if (checks.size < itemsList.size) { speaker.say("Checklist incomplete. ${itemsList.size - checks.size} items remaining."); return@BigButton }
                    engine = SimEngine(origin.lat, origin.lon, dest.lat, dest.lon, aircraftTypes[aircraftIdx])
                    // The start sound matches the aircraft: APU then jet
                    // spool-up for jets, propeller cranking for props.
                    // Jet bridge pulls away, tug pushes back, then engines.
                    sounds.play("jet_bridge.ogg", 0.5f, 3000); sounds.play("pushback_tug.ogg", 0.6f, 3500, 500)
                    val acName = aircraftTypes[aircraftIdx].name
                    if (acName.contains("Jet") || acName == "Airliner") {
                        sounds.play("apu_start.ogg", 0.6f, 3000); sounds.play("jet_engine_start.ogg", 0.9f, 5000, 800)
                    } else sounds.play("propeller_engine_start.ogg", 0.9f, 4000, 500)
                    go(Screen.COCKPIT, "Cockpit, buttons mode. TalkBack stays on. Every control is a labelled button. The Use gestures button switches to black screen gestures; suspend TalkBack only after choosing it.")
                }
            }
            Screen.COCKPIT -> {
                val e = engine
                if (e == null) { LaunchedEffect(Unit) { screen = Screen.HOME } }
                else Cockpit(e, dest, speaker, sounds,
                    onFinish = { score, income, parkedAtDest, text ->
                        if (engine == null) return@Cockpit
                        engine = null
                        var missionBonus = 0
                        val mTitle = prefs.getString("activeMission", "") ?: ""
                        val missionAlreadyDone = mTitle.isNotEmpty() &&
                            prefs.getBoolean("missionDone-" + mTitle, false)
                        if (parkedAtDest && mTitle.isNotEmpty() && !missionAlreadyDone &&
                            origin.code == (prefs.getString("activeMissionFrom", "") ?: "") &&
                            dest.code == (prefs.getString("activeMissionTo", "") ?: "")) {
                            missionBonus = prefs.getInt("activeMissionReward", 0)
                            prefs.edit().putBoolean("missionDone-" + mTitle, true).apply()
                        }
                        // Clear the active mission only when it was paid or was
                        // already completed. After a crash or a landing away
                        // from the destination it stays active for a retry,
                        // instead of silently disappearing.
                        val missionKept = mTitle.isNotEmpty() && missionBonus == 0 && !missionAlreadyDone
                        if (!missionKept) {
                            prefs.edit().remove("activeMission").remove("activeMissionFrom")
                                .remove("activeMissionTo").remove("activeMissionReward").apply()
                        }
                        val rankBefore = rankFor(xp)
                        coins += income + missionBonus; xp += score; save()
                        val rankAfter = rankFor(xp)
                        val fullText = text + when {
                            missionBonus > 0 -> " Mission reward: $missionBonus coins for $mTitle."
                            missionKept -> " Active mission kept for retry: $mTitle."
                            else -> ""
                        } + if (rankAfter != rankBefore) " Rank up! You are now $rankAfter." else ""
                        // Reward sounds after the cockpit success/failure cue,
                        // sequenced so they do not bury the spoken report.
                        // level_up.ogg is a long cue, so it plays quietly.
                        val paidCoins = income + missionBonus
                        if (paidCoins > 0 || rankAfter != rankBefore) scope.launch {
                            delay(900)
                            if (paidCoins > 0) sounds.play("coin_reward.ogg", 0.8f)
                            if (rankAfter != rankBefore) {
                                if (paidCoins > 0) delay(1700)
                                sounds.play("level_up.ogg", 0.35f, 4000)
                            }
                        }
                        val logLines = ((prefs.getString("logbook", "") ?: "").lines().filter { it.isNotBlank() } +
                            "${origin.code}-${dest.code} score $score income ${income + missionBonus}").takeLast(200)
                        prefs.edit().putString("logbook", logLines.joinToString("\n")).apply()
                        report = fullText; go(Screen.REPORT, "Flight report. $fullText")
                    },
                    onExit = { go(Screen.HOME, "Exited flight. Turn TalkBack back on.") })
            }
            Screen.REPORT -> ScreenScaffold(stringResource(R.string.title_report), { go(Screen.HOME, "Home") }) {
                Info(report, live = true)
                BigButton("Hear full report") { speaker.say(report) }
                BigButton("Fly again") { go(Screen.PLANNING, "Flight planning") }
                BigButton("Return Home", color = Primary) { go(Screen.HOME, "Home") }
            }
            Screen.ATLAS -> ScreenScaffold(stringResource(R.string.title_atlas), { go(Screen.HOME, "Home") }) {
                var query by remember { mutableStateOf("") }
                var pakistanOnly by remember { mutableStateOf(false) }
                var region by remember { mutableStateOf<String?>(null) }
                val filtered = remember(query, region, pakistanOnly) { Airports.search(query, region = region, pakistanOnly = pakistanOnly) }
                var visibleCount by remember(query, region, pakistanOnly) { mutableIntStateOf(60) }
                val sortedAtlas = remember(filtered, origin) { filtered.sortedBy { Airports.distanceKm(origin, it) } }
                Info("You are at ${origin.city}, ${origin.country}. Showing ${minOf(visibleCount, sortedAtlas.size)} of ${sortedAtlas.size} airports, nearby first.", live = true)
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search atlas by city, country or code") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
                Column {
                    BigButton(if (pakistanOnly) "Pakistan only, on" else "Pakistan only", state = if (pakistanOnly) "on" else "off", toggle = pakistanOnly) { pakistanOnly = !pakistanOnly; speaker.say(if (pakistanOnly) "Pakistan airports only" else "All airports") }
                    BigButton("All regions", state = if (region == null && !pakistanOnly) "selected" else "not selected", selected = region == null && !pakistanOnly) { region = null; pakistanOnly = false; speaker.say("All regions") }
                    Airports.regions.forEach { r -> BigButton("Region: $r" + if (region == r) ", selected" else "", state = if (region == r) "selected" else "not selected", selected = region == r) { region = r; pakistanOnly = false; speaker.say("$r region selected") } }
                    sortedAtlas.take(visibleCount).forEach { a ->
                        BigButton("${a.city}, ${a.country} (${a.code}) — ${Airports.distanceKm(origin, a).roundToInt()} kilometres, direction ${Airports.bearingDeg(origin, a)} degrees",
                            desc = "${a.city}, ${a.country}, code ${a.code.toList().joinToString(" ")}, ${Airports.distanceKm(origin, a).roundToInt()} kilometres away, direction ${Airports.bearingDeg(origin, a)} degrees") {
                            speaker.say("${a.name}, ${a.city}, ${a.country}. ${Airports.distanceKm(origin, a).roundToInt()} kilometres away.")
                        }
                    }
                }
                if (visibleCount < sortedAtlas.size) {
                    BigButton("Show more airports. ${sortedAtlas.size - visibleCount} remaining", color = Primary) {
                        visibleCount += 60
                        speaker.say("Showing ${minOf(visibleCount, sortedAtlas.size)} of ${sortedAtlas.size} airports")
                    }
                } else if (sortedAtlas.isNotEmpty()) {
                    Info("End of list. All ${sortedAtlas.size} airports shown.", live = true)
                }
            }
            Screen.LOGBOOK -> ScreenScaffold(stringResource(R.string.title_logbook), { go(Screen.HOME, "Home") }) {
                Info("Pilot rank: ${rankFor(xp)}. XP: $xp. Coins: $coins.")
                Info(prefs.getString("logbook", "No flights yet.") ?: "No flights yet.")
                BigButton("Hear logbook summary") { speaker.say("Rank ${rankFor(xp)}. Experience $xp. " + (prefs.getString("logbook", "No flights yet.") ?: "")) }
            }
            Screen.SOUNDS -> ScreenScaffold(stringResource(R.string.title_sounds), { go(Screen.HOME, "Home") }) {
                Column { soundCues.forEach { cue ->
                    BigButton("Play: ${cue.name}. ${cue.meaning}") { speaker.say(cue.name + ". " + cue.meaning); scope.launch { delay(1200); sounds.play(cue.fileName) } }
                } }
            }
            Screen.SETTINGS -> ScreenScaffold(stringResource(R.string.title_settings), { go(Screen.HOME, "Home") }) {
                var rate by remember { mutableFloatStateOf(speaker.speechRate) }
                BigButton(stringResource(R.string.settings_speech_slower), state = "current speech rate $rate") { speaker.speechRate = (speaker.speechRate - 0.25f).coerceAtLeast(0.5f); rate = speaker.speechRate; prefs.edit().putFloat("speechRate", rate).apply(); speaker.say("Speech rate $rate") }
                BigButton(stringResource(R.string.settings_speech_faster), state = "current speech rate $rate") { speaker.speechRate = (speaker.speechRate + 0.25f).coerceAtMost(2.0f); rate = speaker.speechRate; prefs.edit().putFloat("speechRate", rate).apply(); speaker.say("Speech rate $rate") }
                BigButton(stringResource(R.string.settings_repeat_last)) { speaker.repeatLast() }
                BigButton(stringResource(R.string.settings_stop_speech)) { speaker.stop(); sounds.stopAll() }
                BigButton(stringResource(R.string.settings_test_voice)) { speaker.say("Voice test. Awaz Parwaz.", urdu) }
                var confirmReset by remember { mutableStateOf(false) }; BigButton(if (confirmReset) stringResource(R.string.settings_reset_confirm) else stringResource(R.string.settings_reset_progress), state = if (confirmReset) "confirmation needed, progress not reset yet" else null) { if (!confirmReset) { confirmReset = true; speaker.say("Tap again to confirm reset") } else { confirmReset = false; coins = 5000; xp = 0; save(); speaker.say("Progress reset") } }
            }

            Screen.ACCOUNT -> ScreenScaffold(stringResource(R.string.title_my_account), { go(Screen.HOME, "Home") }) {
                val emailNow = firebaseAuth.currentEmail() ?: (prefs.getString("firebaseEmail", "") ?: "")
                val isAdmin = adminNow()
                Info(when { isAdmin -> "Administrator account: $ADMIN_EMAIL. Admin Control is available in the navigation menu, second after My Account."
                    emailNow.isNotEmpty() -> "Signed in as $emailNow."
                    prefs.getBoolean("guest", false) -> "Guest pilot. Progress is saved on this phone only."
                    else -> "Pilot: " + (prefs.getString("pilotName", "") ?: "not signed in") }, live = true)
                Info("Coins $coins. Experience points $xp.", live = true)
                if (isAdmin) BigButton("Admin Control", desc = "Admin Control, administrator only") { go(Screen.ADMIN, "Admin control") }
                BigButton(stringResource(R.string.account_sign_up_or_in)) { go(Screen.LOGIN, "Account sign up or sign in") }
                BigButton(stringResource(R.string.account_create)) { go(Screen.CREATE_ACCOUNT, "Create account") }
                BigButton(stringResource(R.string.account_continue_guest)) { prefs.edit().putBoolean("guest", true).remove("firebaseEmail").apply(); go(Screen.HOME, "Home. Guest pilot.") }
                BigButton(stringResource(R.string.account_sign_out)) { prefs.edit().putBoolean("signedIn", false).putBoolean("guest", false).remove("firebaseEmail").apply(); firebaseAuth.signOut(); go(Screen.LOGIN, "Signed out. Sign in, or continue as guest.") }
            }
            Screen.ADMIN -> ScreenScaffold(stringResource(R.string.title_admin), { go(Screen.ACCOUNT, "My account") }) {
                val isAdmin = adminNow()
                if (!isAdmin) {
                    Info("Admin Control is only for the administrator account $ADMIN_EMAIL. Sign in with that email to use it.", live = true)
                    BigButton("Sign in as administrator") { go(Screen.LOGIN, "Sign in with the administrator email") }
                } else {
                    Info("Welcome administrator. Full control of this app data on this device, and Firebase project awaz-parwaz from the Firebase Console.", live = true)
                    BigButton("Hear server and database status") { speaker.say("Firebase project awaz-parwaz. Authentication: email password and anonymous guest enabled. Administrator $ADMIN_EMAIL. Local database: coins $coins, experience $xp, pilot " + (prefs.getString("pilotName", "guest") ?: "guest") + ".") }
                    BigButton("Grant 10000 coins") { coins += 10000; save(); speaker.say("10000 coins granted. Balance $coins coins.") }
                    BigButton("Grant 1000 experience points") { xp += 1000; save(); speaker.say("1000 experience points granted. Total $xp.") }
                    BigButton("Unlock all aircraft") { prefs.edit().putBoolean("allAircraftUnlocked", true).apply(); speaker.say("All aircraft unlocked for the administrator.") }
                    BigButton("Test announcement voice") { speaker.say("Admin announcement test. This voice is the one pilots hear.") }
                    Info("Publish features in stages. On means every pilot gets it. Off means only you, the administrator, can see and test it. Publish a little at a time so pilots keep coming back for something new.", heading = true)
                    FeatureFlag.entries.forEach { flag ->
                        val on = flagOn(prefs, flag)
                        BigButton(
                            (if (on) "Published: " else "Not published: ") + flag.label + ". " + flag.stage,
                            desc = flag.label + ", " + flag.stage + ". " + if (on) "Published, on for all pilots. Tap to unpublish." else "Not published, off for pilots, visible only to you. Tap to publish.",
                            state = if (on) "on, published" else "off, not published",
                            toggle = on
                        ) {
                            setFlag(prefs, flag, !on); flagsVersion++
                            speaker.say(flag.label + if (!on) " published. All pilots can use it now." else " unpublished. Only you can see it now.")
                        }
                    }
                    BigButton("Hear release status") {
                        speaker.say("Release status. " + FeatureFlag.entries.joinToString(". ") {
                            it.label + " " + (if (flagOn(prefs, it)) "published" else "not published") + ", " + it.stage
                        } + ".")
                    }
                    BigButton("Publish v1.0 public slice only") {
                        FeatureFlag.entries.forEach { setFlag(prefs, it, it.defaultOn) }; flagsVersion++
                        speaker.say("v1.0 public slice published. Career, atlas and real weather on. Ticket booking, hangar and sound library held back for later stages.")
                    }
                    BigButton("Publish everything") {
                        FeatureFlag.entries.forEach { setFlag(prefs, it, true) }; flagsVersion++
                        speaker.say("Everything published. All features on for all pilots.")
                    }
                    var confirmResetAdmin by remember { mutableStateOf(false) }
                    BigButton(if (confirmResetAdmin) "Tap again to confirm reset all progress" else "Reset all progress", state = if (confirmResetAdmin) "confirmation needed" else null) {
                        if (!confirmResetAdmin) { confirmResetAdmin = true; speaker.say("Tap again to confirm reset all progress") }
                        else { confirmResetAdmin = false; coins = 5000; xp = 0; save(); speaker.say("All progress reset by administrator.") }
                    }
                    Info("Server control: use Firebase Console project awaz-parwaz for users, database and rules. Real admin rights must be enforced with Firebase custom claims and security rules, not only this email check. See ADMIN.md.")
                }
            }
            Screen.HELP -> ScreenScaffold(stringResource(R.string.title_help), { go(Screen.HOME, "Home") }) {
                Info(if (prefs.getBoolean("guest", true)) "Guest pilot. Progress is saved on this phone only." else "Pilot: " + (prefs.getString("pilotName", "") ?: ""))
                BigButton("Account, sign up or sign in") { go(Screen.LOGIN, "Account") }
                BigButton(stringResource(R.string.nav_gestures)) { go(Screen.GESTURES, "Gesture guide") }
                BigButton("Flying School help") { go(Screen.SCHOOL, "Flying school") }
                BigButton("About Awaz Parwaz") { go(Screen.ABOUT, "About Awaz Parwaz") }
                var confirmDelete by remember { mutableStateOf(false) }
                BigButton(if (confirmDelete) "Tap again to confirm delete all data" else "Delete my data", state = if (confirmDelete) "confirmation needed, data not deleted yet" else null) {
                    if (!confirmDelete) { confirmDelete = true; speaker.say("Tap again to confirm delete all data") }
                    else {
                        val fb = FirebaseAuthManager(ctx)
                        fb.deleteAccount { ok, msg ->
                            prefs.edit().clear().commit(); coins = 5000; xp = 0; engine = null
                            speaker.say(if (ok) "Account and local data deleted" else "Local data deleted. $msg")
                            go(Screen.SETUP, "Setup")
                        }
                    }
                }
                BigButton(stringResource(R.string.account_sign_out)) { prefs.edit().putBoolean("signedIn", false).putBoolean("guest", false).remove("firebaseEmail").apply(); FirebaseAuthManager(ctx).signOut(); go(Screen.LOGIN, "Signed out. Sign in, or continue as guest.") }
            }
            Screen.GESTURES -> ScreenScaffold(stringResource(R.string.title_gestures), { go(Screen.HOME, "Home") }) {
                Column { gestureGuide.forEach { (g, action) ->
                    BigButton("$g — $action") { speaker.say("$g. $action") }
                } }
                BigButton("Hear full gesture guide") {
                    speaker.say(gestureGuide.joinToString(". ") { "${it.first}: ${it.second}" })
                }
            }
          }
        }
      }
      } // CompositionLocalProvider (locale/RTL)
    }
  }
}

@Composable
fun Cockpit(e: SimEngine, dest: Airport, speaker: Speaker, sounds: SoundPlayer,
            onFinish: (Int, Int, Boolean, String) -> Unit, onExit: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var buttonsMode by remember { mutableStateOf(true) }
    var lastWarning by remember { mutableStateOf("") }
    var finished by remember { mutableStateOf(false) }
    val cockpitScope = rememberCoroutineScope()
    val vibrator = remember { ctx.getSystemService(Vibrator::class.java) }
    fun buzz(ms: Long = 30) {
        try { vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)) } catch (_: Exception) {}
    }

    fun status(): String {
        val s = e.state
        return "Speed ${s.speedKt.roundToInt()} knots. Altitude ${s.altitudeFt.roundToInt()} feet. Heading ${s.headingDeg.roundToInt()} degrees. Phase ${s.phase}. Distance to ${dest.city} ${e.distanceToDestKm().roundToInt()} kilometres. Engines ${if (s.enginesOn) "running" else "off"}. Tower stage ${e.atcStage}."
    }
    // Looping soundscape, smoothed so volume/rate glide instead of stepping
    // every tick: engine follows throttle, wind follows airspeed (the main
    // speed cue in gesture mode), cabin hum fades in once airborne.
    var smoothThrottle by remember { mutableFloatStateOf(0f) }
    var smoothSpeedRatio by remember { mutableFloatStateOf(0f) }
    var smoothWindVol by remember { mutableFloatStateOf(0f) }
    var smoothCabinVol by remember { mutableFloatStateOf(0f) }
    fun updateSoundscape() {
        val s = e.state
        val jet = e.aircraft.name.contains("Jet") || e.aircraft.name == "Airliner"
        // Engine spool lag: jets spool up slowly, props answer faster;
        // chopping throttle is heard sooner than adding it, like a real
        // turbine/prop. This is the pilot's main power cue, so it must
        // glide, never step.
        val target = if (s.enginesOn) s.throttle.toFloat() else 0f
        val spool = if (target > smoothThrottle) (if (jet) 0.16f else 0.30f) else 0.45f
        smoothThrottle += (target - smoothThrottle) * spool
        val speedRatio = (s.speedKt / e.aircraft.maxSpeedKt).toFloat().coerceIn(0f, 1.15f)
        smoothSpeedRatio += (speedRatio - smoothSpeedRatio) * 0.3f
        // Wind is the speed cue: silent on ground, capped below engine at
        // takeoff power so it never masks warnings or speech.
        // wind_rush mean is -25.7 dB, far quieter than the engine loops,
        // so it needs more gain to work as the speed cue (peak -9.3 dB
        // keeps the summed peak under clipping, see SOUND_BALANCE.md).
        val windTarget = if (s.speedKt < 25.0) 0f
            else (0.55f * ((s.speedKt - 25.0) / (e.aircraft.maxSpeedKt - 25.0)).toFloat()).coerceIn(0f, 0.55f)
        smoothWindVol += (windTarget - smoothWindVol) * 0.3f
        smoothCabinVol += ((if (s.altitudeFt > 50.0) 0.10f else 0f) - smoothCabinVol) * 0.2f
        // Perceptual curve: equal throttle steps sound like equal power
        // steps. Gains are set from measured file loudness, not volume
        // numbers alone: jet_engine_cruise mean -22.7 dB is much quieter
        // than jet_engine_idle -13.5 dB, so the old mix got *quieter* as
        // a jet throttled up. Summed peak stays under ~0.85 (SOUND_BALANCE).
        val power = smoothThrottle * smoothThrottle * (3f - 2f * smoothThrottle)
        val engineGain = if (s.enginesOn) 1f else 0f
        if (jet) {
            sounds.setLoop("engine", "jet_engine_idle.ogg",
                engineGain * 0.16f * (1f - 0.5f * power), 0.88f + 0.22f * smoothThrottle)
            sounds.setLoop("enginePower", "jet_engine_cruise.ogg",
                engineGain * (0.10f + 0.55f * power), 0.90f + 0.20f * smoothThrottle)
        } else {
            sounds.setLoop("engine", "propeller_engine_loop.ogg",
                engineGain * (0.10f + 0.34f * power), 0.82f + 0.45f * smoothThrottle)
            sounds.stopLoop("enginePower")
        }
        sounds.setLoop("wind", "wind_rush.ogg", smoothWindVol, 0.9f + 0.35f * smoothSpeedRatio)
        sounds.setLoop("cabin", "cabin_ambience.ogg", smoothCabinVol)
        // Gear/flaps drag noise: heard configuration change in the air.
        // wind_cockpit mean -27.8 dB needs this gain to be heard at all.
        val drag = if (s.altitudeFt > 50.0 && (s.gearDown || s.flaps > 0))
            0.10f + 0.20f * smoothSpeedRatio else 0f
        sounds.setLoop("drag", "wind_cockpit.ogg", drag, 0.95f + 0.2f * smoothSpeedRatio)
        // Ground roll rumble follows ground speed, gone once airborne.
        val roll = if (s.altitudeFt <= 50.0 && s.speedKt > 3.0)
            (0.04f + 0.16f * (s.speedKt / 140.0).toFloat()).coerceAtMost(0.20f) else 0f
        sounds.setLoop("roll", "taxi_engine.ogg", roll, 0.9f + 0.3f * smoothSpeedRatio)
        // ILS beacon is the audible centreline on approach and landing.
        // Driven here every tick, not only when an event happens to fire.
        // ils_beacon mean -10.9 dB is loud, so 0.16 is plenty.
        if (s.phase == FlightPhase.APPROACH || s.phase == FlightPhase.LANDING)
            sounds.setLoop("ils", "ils_beacon.ogg", 0.16f)
        else sounds.stopLoop("ils")
    }
    // Leaving the cockpit (report, exit, back) fades the soundscape out;
    // flight pause freezes it, resume restarts it. Covers button and
    // gesture pause alike because both only flip `paused`.
    val pausedNow by rememberUpdatedState(paused)
    DisposableEffect(ctx) {
        // Backgrounding the app must not leave the engine roaring.
        val activity = ctx as? ComponentActivity
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> sounds.pauseLoops()
                Lifecycle.Event.ON_START -> if (!pausedNow) sounds.resumeLoops()
                else -> {}
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose {
            activity?.lifecycle?.removeObserver(observer)
            sounds.stopLoops()
        }
    }
    LaunchedEffect(paused) { if (paused) sounds.pauseLoops() else sounds.resumeLoops() }

    fun finish() {
        if (finished) return
        finished = true
        sounds.stopLoops()
        val score = e.landingScore()
        val parked = e.state.phase == FlightPhase.PARKED
        // PARKED alone is not enough: a gentle landing far from the
        // destination also parks. Income and mission reward need a
        // touchdown near the destination airport.
        val parkedAtDest = parked && e.landedAtDestination()
        val income = if (parkedAtDest) 300 + score * 5 else 0
        val awayNote = if (parked && !parkedAtDest) {
            " Parked ${e.distanceToDestKm().roundToInt()} kilometres from ${dest.city}, so no income or mission reward."
        } else ""
        val text = "Flight finished. Phase ${e.state.phase}. Landing score $score out of 100. Income $income coins." + awayNote + " " +
            if (e.mistakes.isEmpty()) "No mistakes recorded." else "Mistakes: " + e.mistakes.joinToString(", ")
        sounds.play(if (score > 50) "success.ogg" else "failure.ogg", 0.8f, 3000)
        onFinish(score, income, parkedAtDest, text)
    }

    LaunchedEffect(paused) {
        while (!paused) {
            updateSoundscape()
            delay(500)
            val events = e.tick(2.0) // time acceleration x4
            tick++
            if (events.isEmpty()) lastWarning = ""
            // One tick can carry several events (Airborne + Phase + Tower).
            // Speaking each with QUEUE_FLUSH cut the earlier ones off, so
            // warnings are spoken first as one utterance, then the rest.
            val fresh = events.filter { it != lastWarning }
            if (fresh.isNotEmpty()) {
                lastWarning = fresh.last()
                fun isWarning(ev: String) = ev.contains("warning", true) ||
                    ev.startsWith("Crashed") || ev.contains("Engines are off") ||
                    ev.contains("lights check") || ev.contains("light is off")
                val warnings = fresh.filter { isWarning(it) }
                val info = fresh.filter { !isWarning(it) }
                sounds.duckLoops()
                if (warnings.isNotEmpty()) speaker.say(warnings.joinToString(". "))
                if (info.isNotEmpty()) speaker.say(info.joinToString(". "), flush = warnings.isEmpty())
                fresh.forEach { ev ->
                    // Exact-prefix mapping first: the old contains() order
                    // played GPWS on every touchdown (the event text says
                    // "sink ... feet per minute") and the touchdown
                    // sequence on a gear-up crash ("Landed with gear up").
                    // Triple = file, volume, cap ms. Long recordings are
                    // capped so they cannot bury the next announcements.
                    val cue: Triple<String, Float, Long>? = when {
                        ev.startsWith("Touchdown") -> Triple("touchdown.ogg", 0.8f, 2500)
                        ev.startsWith("Crashed") -> Triple("crash_impact.ogg", 0.85f, 4000)
                        ev.startsWith("Airborne") -> Triple("engine_takeoff.ogg", 0.55f, 3000)
                        ev.startsWith("Parked.") -> null // Phase: parked plays applause once
                        ev == "Phase: taxi" -> Triple("taxi_engine.ogg", 0.5f, 3000)
                        ev == "Phase: takeoff" -> Triple("takeoff_roll.ogg", 0.6f, 4000)
                        ev == "Phase: cruise" -> Triple("cabin_chime.ogg", 0.6f, 2500)
                        ev == "Phase: descent" -> Triple("seatbelt_chime.ogg", 0.6f, 2500)
                        ev == "Phase: approach" -> Triple("radio_click.ogg", 0.6f, 800)
                        ev == "Phase: landing" -> Triple("gear_locked.ogg", 0.5f, 1500)
                        ev == "Phase: parked" -> Triple("applause_passengers.ogg", 0.7f, 4000)
                        ev.startsWith("Phase:") -> null // climb/gate: speech is enough, no caution
                        ev.contains("stall", true) -> Triple("stall_warning.ogg", 0.55f, 2200)
                        ev.contains("overspeed", true) || ev.contains("too fast", true) -> Triple("overspeed_warning.ogg", 0.55f, 2200)
                        ev.contains("terrain", true) -> Triple("terrain_warning.ogg", 0.55f, 2200)
                        ev.contains("sink rate", true) || ev.contains("pull up", true) -> Triple("gpws_warning.ogg", 0.55f, 2200)
                        ev.contains("gear warning", true) -> Triple("master_caution.ogg", 0.7f, 900)
                        ev.contains("fuel", true) -> Triple("cockpit_alarm.ogg", 0.55f, 2500)
                        ev.contains("turbulence", true) || ev.contains("chop", true) -> Triple("turbulence_rattle.ogg", 0.5f, 3000)
                        ev.startsWith("Tower:") -> Triple("radio_static.ogg", 0.25f, 900)
                        ev.contains("light", true) -> Triple("switch_click.ogg", 0.6f, 600)
                        ev.contains("feet") || ev.contains("flare", true) ||
                            ev.contains("Rotate") || ev.contains("Positive climb") ||
                            ev.contains("Fifty") || ev.contains("Ten:") ->
                            Triple("compass_beep.ogg", 0.45f, 700)
                        ev.contains("Ground bumps") -> null // buzz below is the cue
                        ev.contains("Smooth air") -> null
                        else -> Triple("master_caution.ogg", 0.6f, 900)
                    }
                    cue?.let {
                        // Rollout is about a second at x4 time, so applause
                        // waits for the touchdown sequence to clear.
                        val delay = if (ev == "Phase: parked") 1200L else 0L
                        sounds.play(it.first, it.second, it.third, delay, if (isWarning(ev)) 3 else 1)
                    }
                    // Flight feeling through the hand: turbulence and
                    // ground bumps buzz, tower calls get a short tap.
                    when {
                        ev.contains("turbulence", true) || ev.contains("chop", true) -> buzz(90)
                        ev.contains("Ground bumps") -> buzz(60)
                        ev.startsWith("Tower:") -> buzz(25)
                        ev.contains("Rotate") || ev.contains("flare", true) -> buzz(50)
                    }
                    // Touchdown is a sequence, not one thump: tyres, then
                    // spoilers, then reverse thrust slowing the aircraft.
                    if (ev.startsWith("Touchdown")) {
                        sounds.play("spoilers_airbrake.ogg", 0.45f, 2500, 350)
                        sounds.play("reverse_thrust.ogg", 0.55f, 3500, 800)
                    }
                }
            }
            if (e.state.phase == FlightPhase.PARKED || e.state.phase == FlightPhase.CRASHED) { finish(); break }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
        Text(stringResource(R.string.title_cockpit, dest.city), color = Primary, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics(mergeDescendants = true) { heading() })
        val s = e.state; val tickRead = tick
        Text("Speed ${s.speedKt.roundToInt()} kt   Altitude ${s.altitudeFt.roundToInt()} ft   Heading ${s.headingDeg.roundToInt()}°",
            color = Color.White, fontSize = 24.sp,
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = status() })
        Text("Phase ${s.phase}  Throttle ${(s.throttle * 100).roundToInt()}%  Gear ${if (s.gearDown) "down" else "up"}  Flaps ${s.flaps}  Autopilot ${if (s.autopilot) "on" else "off"}",
            color = Success, fontSize = 19.sp,
            modifier = Modifier.semantics(mergeDescendants = true) {
                contentDescription = "Phase ${s.phase}. Throttle ${(s.throttle * 100).roundToInt()} percent. " +
                    "Gear ${if (s.gearDown) "down" else "up"}. Flaps ${s.flaps}. " +
                    "Brakes ${if (s.brakes) "on" else "off"}. Autopilot ${if (s.autopilot) "on" else "off"}." +
                    if (paused) " Flight paused." else ""
            })
        if (lastWarning.isNotEmpty()) Text(lastWarning, color = Danger, fontSize = 19.sp)
        Spacer(Modifier.height(8.dp))

        if (!buttonsMode) {
            Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Gesture flying area, black screen. Suspend TalkBack to fly by gesture. One finger swipe down nose up, swipe up nose down, swipe left or right turn 10 degrees. Single tap speed altitude heading. Double tap confirm or answer tower. Triple tap repeat last announcement. One finger hold, what should I do now. Two fingers swipe up or down throttle, left or right flaps, two finger tap silence speech, two finger double tap landing gear, two finger hold 2 seconds pause or resume. Three finger tap radio, three finger double tap brakes, three fingers swipe up autopilot, swipe right cabin, swipe left or down navigation."
                    role = Role.Button
                    onClick(label = "Hear speed, altitude and heading") { speaker.say(status()); true }
                }
                .pointerInput(Unit) {
                    var lastTapAt = 0L; var lastTapPointers = 0; var tapCount = 0; var pendingTap: Job? = null
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitPointerEvent()
                            if (down.changes.none { it.pressed }) continue
                            val startAt = System.currentTimeMillis()
                            var maxPointers = down.changes.count { it.pressed }
                            // Track the centroid of all fingers, not just the first:
                            // a multi-finger swipe is then measured from its centre.
                            fun centroid(changes: List<androidx.compose.ui.input.pointer.PointerInputChange>): Offset {
                                val pressed = changes.filter { it.pressed }
                                val pts = if (pressed.isNotEmpty()) pressed else changes
                                return pts.fold(Offset.Zero) { acc, c -> acc + c.position } / pts.size.toFloat()
                            }
                            var start = centroid(down.changes)
                            var end = start
                            var holdFired = false
                            val swipeThresholdPx = 48.dp.toPx()
                            while (true) {
                                val still = abs(end.x - start.x) <= swipeThresholdPx &&
                                    abs(end.y - start.y) <= swipeThresholdPx
                                val holdAtMs = if (maxPointers >= 2) 2000L else 700L
                                val waitMs = if (!holdFired && still)
                                    (startAt + holdAtMs - System.currentTimeMillis()).coerceAtLeast(1L) else null
                                val ev = if (waitMs == null) awaitPointerEvent()
                                    else withTimeoutOrNull(waitMs) { awaitPointerEvent() }
                                if (ev == null) {
                                    // Hold reached with fingers still down: act now,
                                    // do not make the pilot lift fingers first.
                                    holdFired = true; pendingTap?.cancel(); tapCount = 0; buzz(60)
                                    if (maxPointers >= 2) {
                                        paused = !paused
                                        speaker.say(if (paused) "Paused. Two finger hold again to resume." else "Resumed")
                                    } else speaker.say(adviceFor(e))
                                    continue
                                }
                                val pressedNow = ev.changes.count { it.pressed }
                                if (pressedNow > maxPointers) {
                                    // New finger landed: re-centre so its arrival
                                    // is not mistaken for a swipe.
                                    maxPointers = pressedNow; start = centroid(ev.changes); end = start
                                } else if (pressedNow == maxPointers && pressedNow > 0) {
                                    end = centroid(ev.changes)
                                }
                                ev.changes.forEach { it.consume() }
                                if (ev.changes.all { !it.pressed }) break
                            }
                            val dx = end.x - start.x; val dy = end.y - start.y
                            val dur = System.currentTimeMillis() - startAt
                            val now = System.currentTimeMillis()
                            fun dispatchTap(count: Int, pointers: Int) {
                                buzz(25)
                                when (pointers) {
                                    1 -> when (count) {
                                        1 -> speaker.say(status())
                                        2 -> { sounds.play("radio_click.ogg", 0.6f, 700); speaker.say(e.atcReadback()) }
                                        else -> speaker.repeatLast()
                                    }
                                    2 -> when (count) {
                                        1 -> { speaker.stop(); sounds.stopAll() }
                                        else -> { e.toggleGear(); sounds.play(if (e.state.gearDown) "gear_down.ogg" else "gear_up.ogg", 0.8f, 2600); speaker.say("Gear ${if (e.state.gearDown) "down" else "up"}") }
                                    }
                                    else -> when (count) {
                                        1 -> { sounds.play("radio_static.ogg", 0.25f, 900); sounds.play("radio_click.ogg", 0.6f, 700, 650); speaker.say(e.atcInstruction()) }
                                        else -> { e.toggleBrakes(); sounds.play("brakes_taxi.ogg", 0.7f, 1600); speaker.say("Brakes ${if (e.state.brakes) "on" else "off"}") }
                                    }
                                }
                            }
                            when {
                                holdFired -> { /* hold already acted while fingers were down */ }
                                abs(dy) > swipeThresholdPx && abs(dy) >= abs(dx) -> { pendingTap?.cancel(); tapCount = 0; buzz(40); when (maxPointers) {
                                    1 -> if (dy > 0) { e.pitchUp(); speaker.say("Nose up") } else { e.pitchDown(); speaker.say("Nose down") }
                                    2 -> { e.setThrottle(e.state.throttle + if (dy < 0) 0.2 else -0.2); speaker.say("Throttle ${(e.state.throttle * 100).roundToInt()} percent") }
                                    else -> if (dy < 0) { e.toggleAutopilot(); sounds.play(if (e.state.autopilot) "seatbelt_chime.ogg" else "autopilot_disconnect.ogg", 0.7f, 2000); speaker.say("Autopilot ${if (e.state.autopilot) "on" else "off"}") } else speaker.say("Navigation status. " + status())
                                } }
                                abs(dx) > swipeThresholdPx -> { pendingTap?.cancel(); tapCount = 0; buzz(40); when (maxPointers) {
                                    1 -> { if (dx > 0) { e.turnRight(10.0); speaker.say("Turn right 10 degrees") } else { e.turnLeft(10.0); speaker.say("Turn left 10 degrees") }; sounds.play("switch_click.ogg", 0.7f, 600) }
                                    2 -> if (dx > 0) { e.flapsDown(); speaker.say("Flaps ${e.state.flaps}") } else { e.flapsUp(); speaker.say("Flaps ${e.state.flaps}") }
                                    else -> speaker.say(if (dx > 0) cabinReport(e) else "Navigation status. " + status())
                                } }
                                dur >= 2000 && maxPointers >= 2 -> { pendingTap?.cancel(); tapCount = 0; paused = !paused; speaker.say(if (paused) "Paused. Two finger hold again to resume." else "Resumed") }
                                dur >= 700 && maxPointers == 1 -> { pendingTap?.cancel(); tapCount = 0; speaker.say(adviceFor(e)) }
                                else -> {
                                    // Count taps in a 650 ms window before acting, so a
                                    // triple tap repeats instead of firing single+double first.
                                    tapCount = if (now - lastTapAt < 650 && lastTapPointers == maxPointers) tapCount + 1 else 1
                                    lastTapAt = now; lastTapPointers = maxPointers
                                    val countNow = tapCount; val pointersNow = maxPointers
                                    pendingTap?.cancel()
                                    if (countNow >= 3) {
                                        tapCount = 0
                                        dispatchTap(3, pointersNow)
                                    } else {
                                        pendingTap = cockpitScope.launch {
                                            delay(650)
                                            if (tapCount == countNow) { tapCount = 0; dispatchTap(countNow, pointersNow) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) {
                Text(stringResource(R.string.cockpit_gesture_area), color = Color.White, fontSize = 20.sp)
            }
            BigButton(stringResource(R.string.cockpit_use_buttons), state = "gesture mode on, buttons mode off") { buttonsMode = true; speaker.say("Buttons mode. Turn TalkBack back on if you wish.") }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                BigButton(stringResource(R.string.cockpit_hear_status)) { speaker.say(status()) }
                BigButton(stringResource(R.string.cockpit_throttle_up)) { sounds.play("switch_click.ogg", 0.7f, 600); e.setThrottle(e.state.throttle + 0.2); speaker.say("Throttle ${(e.state.throttle * 100).roundToInt()} percent") }
                BigButton(stringResource(R.string.cockpit_throttle_down)) { sounds.play("switch_click.ogg", 0.7f, 600); e.setThrottle(e.state.throttle - 0.2); speaker.say("Throttle ${(e.state.throttle * 100).roundToInt()} percent") }
                BigButton(stringResource(R.string.cockpit_nose_up)) { sounds.play("switch_click.ogg", 0.7f, 600); e.pitchUp(); speaker.say("Nose up") }
                BigButton(stringResource(R.string.cockpit_nose_down)) { sounds.play("switch_click.ogg", 0.7f, 600); e.pitchDown(); speaker.say("Nose down") }
                BigButton(stringResource(R.string.cockpit_turn_left)) { sounds.play("compass_beep.ogg", 0.5f, 700); e.turnLeft(10.0); speaker.say("Heading ${e.state.headingDeg.roundToInt()}") }
                BigButton(stringResource(R.string.cockpit_turn_right)) { sounds.play("compass_beep.ogg", 0.5f, 700); e.turnRight(10.0); speaker.say("Heading ${e.state.headingDeg.roundToInt()}") }
                BigButton(stringResource(if (s.gearDown) R.string.cockpit_gear_down else R.string.cockpit_gear_up), state = if (s.gearDown) "gear down" else "gear up", toggle = s.gearDown) { e.toggleGear(); sounds.play(if (e.state.gearDown) "gear_down.ogg" else "gear_up.ogg", 0.8f, 2600); speaker.say("Gear ${if (e.state.gearDown) "down" else "up"}") }
                BigButton(stringResource(R.string.cockpit_flaps_more)) { sounds.play("flaps_moving.ogg", 0.7f, 1800); e.flapsDown(); speaker.say("Flaps ${e.state.flaps}") }
                BigButton(stringResource(R.string.cockpit_flaps_less)) { sounds.play("flaps_moving.ogg", 0.7f, 1800); e.flapsUp(); speaker.say("Flaps ${e.state.flaps}") }
                BigButton(stringResource(if (s.brakes) R.string.cockpit_brakes_on else R.string.cockpit_brakes_off), state = if (s.brakes) "brakes on" else "brakes off", toggle = s.brakes) { e.toggleBrakes(); sounds.play("brakes_taxi.ogg", 0.7f, 1600); speaker.say("Brakes ${if (e.state.brakes) "on" else "off"}") }
                BigButton(stringResource(if (s.autopilot) R.string.cockpit_autopilot_on else R.string.cockpit_autopilot_off), state = if (s.autopilot) "autopilot on" else "autopilot off", toggle = s.autopilot) { e.toggleAutopilot(); sounds.play(if (e.state.autopilot) "seatbelt_chime.ogg" else "autopilot_disconnect.ogg", 0.7f, 2000); speaker.say("Autopilot ${if (e.state.autopilot) "on. Flying to ${dest.city}." else "off"}") }
                BigButton(stringResource(R.string.cockpit_advice)) { speaker.say(adviceFor(e)) }
                BigButton(stringResource(R.string.cockpit_radio)) { sounds.play("radio_static.ogg", 0.25f, 900); sounds.play("radio_click.ogg", 0.6f, 700, 650); speaker.say(e.atcInstruction()) }
                BigButton("Read back to tower") { sounds.play("radio_click.ogg", 0.6f, 700); speaker.say(e.atcReadback()) }
                BigButton("Hear flight feeling") { if (s.turbulence > 0.3) sounds.play("turbulence_rattle.ogg", 0.5f, 3000); speaker.say(e.flightFeeling()) }
                BigButton("Hear engine gauges") { speaker.say(e.engineGauges()) }
                BigButton(if (s.enginesOn) "Shut down engines" else "Start engines", state = if (s.enginesOn) "engines running" else "engines off", toggle = s.enginesOn) { val r = e.toggleEngines(); sounds.play(if (e.state.enginesOn) "engine_start.ogg" else "switch_click.ogg", 0.8f, 4000); speaker.say(r) }
                BigButton(if (s.apuOn) "APU off" else "APU on", state = if (s.apuOn) "APU running" else "APU off", toggle = s.apuOn) { sounds.play("apu_start.ogg", 0.6f, 3000); speaker.say(e.toggleApu()) }
                BigButton("Set lights for this phase") { sounds.play("switch_click.ogg", 0.7f, 600); speaker.say(e.setLightsForPhase()) }
                BigButton("Hear lights checklist") { speaker.say(e.lightsStatus()) }
                AircraftLight.values().forEach { light ->
                    val on = e.isLightOn(light)
                    BigButton(light.label, state = (if (on) "on. " else "off. ") + light.purpose, toggle = on) {
                        val nowOn = e.toggleLight(light); sounds.play("switch_click.ogg", 0.7f, 600); buzz(20)
                        speaker.say(light.label + if (nowOn) " on" else " off")
                    }
                }
                BigButton(stringResource(R.string.cockpit_use_gestures), state = "buttons mode on, gesture mode off") { buttonsMode = false; speaker.say("Gesture mode. Suspend TalkBack now.") }
            }
        }
        if (paused) {
            BigButton(stringResource(R.string.cockpit_resume), color = Primary, state = "flight paused", toggle = true) { paused = false; speaker.say("Resumed") }
            BigButton(stringResource(R.string.cockpit_finish_now)) { finish() }
        } else {
            BigButton(stringResource(R.string.cockpit_pause), state = "flight running, not paused", toggle = false) { paused = true; speaker.say("Paused") }
        }
        BigButton(stringResource(R.string.cockpit_exit)) { onExit() }
    }
}


fun rankFor(xp: Int): String = careerRanks.lastOrNull { xp >= it.xpRequired }?.title ?: "Student"

fun adviceFor(e: SimEngine): String {
    val s = e.state
    return when {
        s.phase == FlightPhase.GATE -> "Brakes off first, then throttle up to taxi. Keep the power coming for takeoff."
        s.speedKt < e.stallSpeedKt() && s.altitudeFt > 100 -> "Speed is ${s.speedKt.roundToInt()} knots, below stall. Nose down first, then add throttle."
        e.distanceToDestKm() < 15 && s.altitudeFt > 3000 -> "Only ${e.distanceToDestKm().roundToInt()} kilometres out and still ${s.altitudeFt.roundToInt()} feet up. Throttle back, nose down, gear down."
        e.distanceToDestKm() < 5 && !s.gearDown -> "Gear is still up and the runway is close. Lower it now and wait for the clunk."
        !s.autopilot -> "Destination bears ${e.bearingToDest().roundToInt()} degrees. Steer for that, or engage autopilot with three fingers swipe up."
        else -> "Autopilot has it. ${e.distanceToDestKm().roundToInt()} kilometres to run. Single tap any time for the numbers."
    }
}

/** Cabin report that matches the phase of flight, not one canned line. */
fun cabinReport(e: SimEngine): String {
    val s = e.state
    return when (s.phase) {
        FlightPhase.GATE -> "Cabin report. Passengers boarding, bags still coming up."
        FlightPhase.TAXI, FlightPhase.TAKEOFF -> "Cabin report. Doors closed, seat belts on, cabin ready for departure."
        FlightPhase.CLIMB -> "Cabin report. Climbing, seat belt sign still on, crew seated."
        FlightPhase.CRUISE -> "Cabin report. Cruise. Seat belt sign off, drinks going round, passengers settled."
        FlightPhase.DESCENT -> "Cabin report. Descending. Crew preparing the cabin for landing."
        FlightPhase.APPROACH, FlightPhase.LANDING -> "Cabin report. Final approach. Seat belts tight, cabin secure."
        FlightPhase.ROLLOUT -> "Cabin report. On the ground. Passengers applauding, seat belts still on."
        FlightPhase.PARKED -> "Cabin report. Parked at the gate. Passengers standing, doors about to open."
        FlightPhase.CRASHED -> "Cabin report. Flight ended. See the flight report for what happened."
    }
}

/** Tower line that matches the phase, instead of one generic clearance. */
fun towerLine(e: SimEngine): String {
    // Full ATC sequence lives in SimCore; this is only a phase fallback.
    return e.atcInstruction()
}
fun towerLinePhaseFallback(e: SimEngine): String {
    val s = e.state
    return when (s.phase) {
        FlightPhase.GATE -> "Tower: Awaz Parwaz, pushback approved, taxi to the runway when ready."
        FlightPhase.TAXI -> "Tower: Awaz Parwaz, line up and wait."
        FlightPhase.TAKEOFF -> "Tower: Awaz Parwaz, cleared for takeoff, wind calm."
        FlightPhase.CLIMB -> "Tower: Awaz Parwaz, radar contact, climb as planned."
        FlightPhase.CRUISE -> "Tower: Awaz Parwaz, maintain cruise, report top of descent."
        FlightPhase.DESCENT -> "Tower: Awaz Parwaz, descend and expect vectors for the approach."
        FlightPhase.APPROACH, FlightPhase.LANDING -> "Tower: Awaz Parwaz, cleared to land, runway in use as briefed."
        FlightPhase.ROLLOUT -> "Tower: Awaz Parwaz, vacate when able, taxi to the gate."
        FlightPhase.PARKED -> "Tower: Awaz Parwaz, welcome in. Ground power is on."
        FlightPhase.CRASHED -> "Tower: Awaz Parwaz, emergency services are on their way."
    }
}

fun pinDigest(salt: String, pin: String): String = java.security.MessageDigest.getInstance("SHA-256").digest((salt + ":" + pin).toByteArray()).joinToString("") { "%02x".format(it) }
