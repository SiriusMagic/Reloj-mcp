package com.zirakusa.reloj

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.zirakusa.reloj.data.Sound
import com.zirakusa.reloj.data.SoundAdd
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.Vibration
import com.zirakusa.reloj.mcp.McpMode
import com.zirakusa.reloj.ui.AppActions
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.EditorPage
import com.zirakusa.reloj.ui.Issue
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.RelojApp
import com.zirakusa.reloj.ui.SoundSource
import com.zirakusa.reloj.ui.Tab
import com.zirakusa.reloj.ui.theme.ClockColors
import com.zirakusa.reloj.ui.theme.ClockTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Context
import com.zirakusa.familia.Languages

/** Creates the state, keeps Android's schedule in step, and does what the screens ask (sounds, permissions, copy). */
class MainActivity : ComponentActivity() {
    /** Ajustes › Idioma (family module, as in Stone). */
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Languages.wrap(newBase))

    internal lateinit var state: ClockState
        private set
    private val preview by lazy { Player(this) }
    private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 60) }.getOrNull() }
    private var soundPicked: ((SoundAdd) -> Unit)? = null
    private var asked = 0
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { asked++; checkIssues() }
    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        val done = soundPicked.also { soundPicked = null } ?: return@registerForActivityResult
        if (uri == null) { done(SoundAdd.Cancelled); return@registerForActivityResult }
        lifecycleScope.launch {
            val sound = withContext(Dispatchers.IO) { Sounds.import(this@MainActivity, uri) }
            // A file it cannot use is said on the sound page, under «Añadir nuevo» (not only in a toast).
            done(if (sound == null) SoundAdd.Failed else SoundAdd.Added(sound))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppIcon.load(this)
        enableEdgeToEdge()
        state = ClockState(SharedValues(this), onChanged = { AlarmScheduler.sync(this); checkIssues() })
        McpMode.onChanged = { state.reload() }
        McpMode.load(this)
        AlarmScheduler.sync(this)
        val actions = AppActions(sounds = sounds, addSound = ::addSound, feel = ::feel, tick = { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 40) },
            alarmSaved = ::askNotifications, fix = ::fix, copy = ::copy, openArka = ::openArka, volume = volume)
        if (savedInstanceState == null && order(intent)) return
        setContent {
            ClockTheme(state.themeMode, state.accent) {
                val light = ClockColors.isLight
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
                }
                LaunchedEffect(Ringing.revision) { state.reload() }
                BackHandler(true, ::back)
                RelojApp(state, actions)
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); order(intent) }

    /**
     * Android's standard orders (FAMILIA.md §10): «poner alarma», «poner temporizador», «ver alarmas», «ver temporizadores».
     * «Poner alarma» without «sin mostrar» (EXTRA_SKIP_UI) opens the editor filled in; with it, it saves a new alarm (one
     * already there stays as it is), says so and closes. True when Reloj closed itself.
     */
    private fun order(intent: Intent?): Boolean {
        val skip = intent?.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false) == true
        val message: Int; val arg: String
        when (intent?.action) {
            AlarmClock.ACTION_SET_ALARM -> {
                if (!intent.hasExtra(AlarmClock.EXTRA_HOUR)) { state.newAlarm(); return false }
                val hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1); val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0)
                val done = state.alarmFromOrder(hour, minute, intent.getStringExtra(AlarmClock.EXTRA_MESSAGE),
                    intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS), skip) ?: return false
                if (done == com.zirakusa.reloj.ui.AlarmOrder.OPENED) return false          // the person saves (or not) in the editor
                if (done == com.zirakusa.reloj.ui.AlarmOrder.SAVED) askNotifications()
                message = if (done == com.zirakusa.reloj.ui.AlarmOrder.SAVED) R.string.order_alarm else R.string.order_alarm_exists
                arg = "%02d:%02d".format(hour, minute)
            }
            AlarmClock.ACTION_SET_TIMER -> {
                if (!intent.hasExtra(AlarmClock.EXTRA_LENGTH)) { state.tab = Tab.TIMER; return false }
                val s = intent.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
                when (state.timerFromOrder(s, intent.getStringExtra(AlarmClock.EXTRA_MESSAGE))) {
                    com.zirakusa.reloj.ui.TimerOrder.BAD -> return false
                    // Never replaces a running timer: it says so and stays on «Temporizador», even with «sin mostrar».
                    com.zirakusa.reloj.ui.TimerOrder.BUSY -> { Toast.makeText(this, R.string.order_timer_busy, Toast.LENGTH_LONG).show(); return false }
                    com.zirakusa.reloj.ui.TimerOrder.STARTED -> Unit
                }
                message = R.string.order_timer; arg = "%d:%02d".format(s / 60, s % 60)
            }
            AlarmClock.ACTION_SHOW_ALARMS -> { state.tab = Tab.ALARMS; state.page = Page.MAIN; return false }
            AlarmClock.ACTION_SHOW_TIMERS -> { state.tab = Tab.TIMER; state.page = Page.MAIN; return false }
            // Another app or an assistant asks to stop or snooze: never silently. A ringing alarm opens its screen; snoozed or
            // upcoming ones become a request to confirm here.
            AlarmClock.ACTION_DISMISS_ALARM, AlarmClock.ACTION_SNOOZE_ALARM -> { stopOrder(intent.action == AlarmClock.ACTION_SNOOZE_ALARM); return false }
            ACTION_NEW_ALARM -> { state.newAlarm(); return false }
            ACTION_NEW_TIMER -> { state.page = Page.MAIN; state.tab = Tab.TIMER; return false }
            // Only opens «Cronómetro»: the person starts it (no other app can start or pause it).
            ACTION_STOPWATCH -> { state.page = Page.MAIN; state.tab = Tab.STOPWATCH; return false }
            ACTION_WIDGET_CITIES -> { state.editWidget(intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 0)); return false }
            ACTION_TAB -> {
                state.page = Page.MAIN; state.clearSelection()
                state.tab = when (intent.getStringExtra(EXTRA_TAB)) {
                    TAB_WORLD -> Tab.WORLD; TAB_TIMER -> Tab.TIMER; TAB_STOPWATCH -> Tab.STOPWATCH; TAB_PRAYERS -> if (state.prayersOn) Tab.PRAYERS else Tab.ALARMS
                    else -> Tab.ALARMS
                }
                return false
            }
            else -> return false
        }
        Toast.makeText(this, getString(message, arg), Toast.LENGTH_SHORT).show()
        if (skip) { finish(); return true }
        return false
    }

    override fun onResume() {
        super.onResume()
        state.h24 = DateFormat.is24HourFormat(this)
        state.reload()
        checkIssues()
    }

    override fun onStop() { super.onStop(); preview.stop() }
    override fun onDestroy() { super.onDestroy(); tone?.release() }

    /** Atrás: closes the inner page, the selection, then goes to «Alarma»; there it sends Reloj to the back without closing it. */
    private fun back() {
        when {
            state.page == Page.EDITOR && state.editorPage != EditorPage.MAIN -> state.editorPage = EditorPage.MAIN
            state.page == Page.EDITOR -> state.closeEditor()
            state.page == Page.HOME_CITY || state.page == Page.PRAYER_SETTINGS -> state.page = Page.SETTINGS
            state.page != Page.MAIN -> state.page = Page.MAIN
            state.selected != null -> state.clearSelection()
            state.tab != Tab.ALARMS -> state.tab = Tab.ALARMS
            else -> moveTaskToBack(true)
        }
    }

    /** «Detener alarma» / «Posponer alarma» from outside: see [order]. */
    private fun stopOrder(snooze: Boolean) {
        state.page = Page.MAIN; state.tab = Tab.ALARMS
        val ringing = Ringing.current
        if (ringing != null) { startActivity(Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
        if (snooze) return
        val values = SharedValues(this)
        val asks = com.zirakusa.reloj.data.AskStore(values)
        val now = java.time.ZonedDateTime.now()
        val snoozed = state.alarms.filter { it.enabled && it.snoozedUntil > System.currentTimeMillis() }
        val other = getString(R.string.other_app)
        if (snoozed.isNotEmpty()) asks.add(com.zirakusa.reloj.data.AskKind.DISMISS, snoozed.map { it.id }, System.currentTimeMillis(), other)
        else com.zirakusa.reloj.data.Schedule.soonest(state.alarms, now, state.holiday)?.takeIf { com.zirakusa.reloj.data.Upcoming.orderMaySkip(it.second, now) }?.let {
            asks.add(com.zirakusa.reloj.data.AskKind.SKIP, listOf(it.first.id), System.currentTimeMillis(), other)
        }
        AlarmScheduler.sync(this); state.reload()
    }

    private fun copy(text: String) {
        getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.tab_stopwatch), text))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    /** Ajustes › Volumen de alarma: Android's alarm stream. */
    private val volume = object : com.zirakusa.reloj.ui.AlarmVolume {
        private val audio get() = getSystemService(AudioManager::class.java)
        override fun max() = audio?.getStreamMaxVolume(AudioManager.STREAM_ALARM) ?: 7
        override fun level() = audio?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 5
        override fun set(level: Int) { runCatching { audio?.setStreamVolume(AudioManager.STREAM_ALARM, level, AudioManager.FLAG_PLAY_SOUND) } }
    }

    private val sounds = object : SoundSource {
        private val system by lazy { Sounds.system(this@MainActivity) }
        override fun system() = system
        override fun custom() = Sounds.custom(this@MainActivity)
        override fun defaultName() = Sounds.defaultName(this@MainActivity)
        override fun preview(sound: Sound) = preview.play(sound, loop = false)
        override fun stop() = preview.stop()
        override fun remove(sound: Sound) { preview.stop(); Sounds.remove(this@MainActivity, sound) }
    }

    /**
     * «Añadir nuevo»: our Filem opens when it is installed; otherwise the phone offers the file apps it has (or its own
     * document picker). The chosen file is copied into Reloj.
     */
    private fun addSound(done: (SoundAdd) -> Unit) {
        preview.stop()
        soundPicked = done
        val pick = Intent(Intent.ACTION_GET_CONTENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE)
        val filem = Intent(pick).setPackage(FILEM)
        val intent = when {
            filem.resolveActivity(packageManager) != null -> filem
            pick.resolveActivity(packageManager) != null -> Intent.createChooser(pick, getString(R.string.pick_sound_with))
            else -> Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE)
        }
        try { picker.launch(intent) } catch (_: ActivityNotFoundException) {
            soundPicked = null; done(SoundAdd.NoFileApp)
        }
    }

    private fun feel(v: Vibration) {
        if (v == Vibration.NONE) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        vibrator?.vibrate(VibrationEffect.createWaveform(v.pattern + v.pattern.drop(1), -1))
    }

    private fun notificationsOff() = !NotificationManagerCompat.from(this).areNotificationsEnabled()

    /** The card on «Alarma» when alarms would not ring well; only while some alarm or the timer is on. */
    private fun checkIssues() {
        val needed = state.alarms.any { it.enabled } || state.timer.running
        val alarms = getSystemService(AlarmManager::class.java)
        val notifications = getSystemService(NotificationManager::class.java)
        state.issue = when {
            !needed -> null
            notificationsOff() -> Issue.NOTIFICATIONS
            Build.VERSION.SDK_INT >= 34 && notifications?.canUseFullScreenIntent() == false -> Issue.FULL_SCREEN
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarms?.canScheduleExactAlarms() == false -> Issue.EXACT
            else -> null
        }
    }

    /** After the first alarm: ask for notifications (Android 13+), which carry the ringing screen. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && asked < 2 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun fix(issue: Issue) {
        val app = "package:$packageName".toUri()
        val intent = when (issue) {
            Issue.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33 && asked < 2) { askNotifications(); return }
                else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            Issue.FULL_SCREEN -> if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app) else return
            Issue.EXACT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app) else return
        }
        try { startActivity(intent) } catch (_: ActivityNotFoundException) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)) }
    }

    /** «Modo MCP» in Ajustes: it is turned on, allowed on the phone and given tokens in Arka, so this opens Arka. */
    private fun openArka() {
        val open = packageManager.getLaunchIntentForPackage("com.zirakusa.gatewayhub")
        if (open != null) startActivity(open) else Toast.makeText(this, R.string.mcp_no_arka, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val FILEM = "com.zirakusa.filem"
        const val ACTION_TAB = "com.zirakusa.reloj.action.TAB"
        const val EXTRA_TAB = "tab"
        const val TAB_ALARMS = "alarms"
        const val TAB_PRAYERS = "prayers"
        const val TAB_WORLD = "world"
        const val TAB_TIMER = "timer"
        const val TAB_STOPWATCH = "stopwatch"
        const val ACTION_NEW_ALARM = "com.zirakusa.reloj.action.NEW_ALARM"
        const val ACTION_NEW_TIMER = "com.zirakusa.reloj.action.NEW_TIMER"
        const val ACTION_STOPWATCH = "com.zirakusa.reloj.action.STOPWATCH"
        const val ACTION_WIDGET_CITIES = "com.zirakusa.reloj.action.WIDGET_CITIES"
    }
}
