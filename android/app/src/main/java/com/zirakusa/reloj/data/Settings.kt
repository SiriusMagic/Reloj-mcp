package com.zirakusa.reloj.data

import androidx.core.content.edit

/** Where the settings live: the phone's preferences in the app, a map in the tests. */
interface KeyValues {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

class MapValues(private val map: MutableMap<String, String> = mutableMapOf()) : KeyValues {
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
}

/** Every setting of Reloj, typed. Unknown or broken values fall back to the defaults. */
class Settings(private val kv: KeyValues) {
    private fun flag(key: String, default: Boolean) = kv.get(key)?.let { it == "1" } ?: default
    private fun setFlag(key: String, on: Boolean) = kv.put(key, if (on) "1" else "0")

    /** «Días festivos»: repeating alarms do not ring on Ecuador's holidays. */
    var skipHolidays: Boolean get() = flag("holidays", false); set(v) = setFlag("holidays", v)
    /** «Subir el volumen poco a poco». */
    var rising: Boolean get() = flag("rising", true); set(v) = setFlag("rising", v)
    /** «Silenciar tras»: minutes an alarm rings before it snoozes (or stops) by itself. */
    var ringMinutes: Int get() = kv.get("ring_minutes")?.toIntOrNull()?.takeIf { it in RING_MINUTES } ?: 10
        set(v) = kv.put("ring_minutes", v.toString())
    var timerSound: Boolean get() = flag("timer_sound", true); set(v) = setFlag("timer_sound", v)
    var stopwatchSound: Boolean get() = flag("stopwatch_sound", true); set(v) = setFlag("stopwatch_sound", v)
    /** «Reloj mundial»: analog face or digital time with seconds (tap the clock to switch). */
    var analog: Boolean get() = flag("analog", true); set(v) = setFlag("analog", v)
    /** The cities of «Reloj mundial», in the order added. */
    var cities: List<String> get() = kv.get("cities")?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
        set(v) = kv.put("cities", v.joinToString("\n"))
    var timer: CountDown get() = CountDown.parse(kv.get("timer")); set(v) = kv.put("timer", v.json().toString())
    /** The last duration started, so «Temporizador» opens on it. */
    var lastTimer: Long get() = kv.get("last_timer")?.toLongOrNull() ?: 300_000L; set(v) = kv.put("last_timer", v.toString())
    /** «Temporizador»: the saved timers with a name (Reunión 20 min…), shown under the wheels. */
    var presets: List<Preset> get() = kv.get("presets")?.let(Preset::parse) ?: Preset.DEFAULTS
        set(v) = kv.put("presets", Preset.serialize(v))
    /** The timer's sound (the bell button of «Temporizador»). */
    var timerTone: Sound get() = runCatching { Sound.parse(org.json.JSONObject(kv.get("timer_tone")!!)) }.getOrDefault(Sound.DEFAULT)
        set(v) = kv.put("timer_tone", v.json().toString())
    /** The label of the timer that is running («Reunión»), or blank. */
    var timerName: String get() = kv.get("timer_name").orEmpty(); set(v) = kv.put("timer_name", v)
    var stopwatch: Stopwatch get() = Stopwatch.parse(kv.get("stopwatch")); set(v) = kv.put("stopwatch", v.json().toString())
    /** «Aviso de próxima alarma»: minutes before a ring that the notice with «Saltar la próxima» shows (0 = never). */
    var upcomingMinutes: Int get() = kv.get("upcoming")?.toIntOrNull()?.takeIf { it in Upcoming.LEADS } ?: 60
        set(v) = kv.put("upcoming", v.toString())
    /** «Botones de volumen» while something rings (also the camera and headset buttons). */
    var volumeKeys: ButtonAction get() = ButtonAction.from(kv.get("volume_keys"), ButtonAction.SNOOZE); set(v) = kv.put("volume_keys", v.key)
    /** «Botón de encendido» while something rings: turning the screen off with it. Off by default. */
    var powerKey: ButtonAction get() = ButtonAction.from(kv.get("power_key"), ButtonAction.NONE); set(v) = kv.put("power_key", v.key)
    /** The timer vibrates when it ends. */
    var timerVibrate: Boolean get() = flag("timer_vibrate", true); set(v) = setFlag("timer_vibrate", v)
    /** The timer's notification shows on the lock screen. */
    var timerOnLock: Boolean get() = flag("timer_lock", true); set(v) = setFlag("timer_lock", v)
    /** «Inicio de semana»: null = as the phone, or MONDAY, SATURDAY, SUNDAY. */
    var weekStart: java.time.DayOfWeek? get() = kv.get("week_start")?.let { runCatching { java.time.DayOfWeek.valueOf(it) }.getOrNull() }
        set(v) = kv.put("week_start", v?.name)
    /** Snooze of new alarms (minutes, times). */
    var defaultSnoozeMinutes: Int get() = kv.get("snooze_minutes")?.toIntOrNull()?.takeIf { it in Alarm.SNOOZE_MINUTES } ?: 10
        set(v) = kv.put("snooze_minutes", v.toString())
    var defaultSnoozeTimes: Int get() = kv.get("snooze_times")?.toIntOrNull()?.takeIf { it == 0 || it in Alarm.SNOOZE_TIMES } ?: 3
        set(v) = kv.put("snooze_times", v.toString())
    /** «Ciudad de residencia» (a city id of the catalog), for the second clock and the two-zone widget; null = none. */
    var homeCity: String? get() = kv.get("home_city")?.takeIf { it.isNotBlank() }; set(v) = kv.put("home_city", v)
    /** Screensaver: analog face (else digital) and night mode (dim, red). */
    var dreamAnalog: Boolean get() = flag("dream_analog", false); set(v) = setFlag("dream_analog", v)
    var dreamNight: Boolean get() = flag("dream_night", true); set(v) = setFlag("dream_night", v)
    /** «Oraciones»: hidden until switched on in Ajustes. */
    var prayersOn: Boolean get() = flag("prayers", false); set(v) = setFlag("prayers", v)
    var prayers: PrayerConfig get() = PrayerConfig.parse(kv.get("prayer_config")); set(v) = kv.put("prayer_config", v.json().toString())
    /** The three cities of a world-clock widget (by widget id); empty = the defaults. */
    fun widgetCities(widget: Int): List<String> = kv.get("widget_$widget")?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    fun setWidgetCities(widget: Int, ids: List<String>?) = kv.put("widget_$widget", ids?.joinToString("\n"))
    var theme: String? get() = kv.get("theme"); set(v) = kv.put("theme", v)
    var accent: String? get() = kv.get("accent"); set(v) = kv.put("accent", v)

    companion object { val RING_MINUTES = listOf(1, 5, 10, 15, 30) }
}

/**
 * Two stores in one: what must be read to ring alarms before the phone is first unlocked after a restart ([device]:
 * the alarms, holidays, rising volume, «Silenciar tras», the buttons, the upcoming notice, the snooze of new alarms and
 * the plan kept for start-up) and everything else ([private], [PRIVATE] and `widget_*`: places, cities, timers,
 * stopwatch, requests from Arka, look and screensaver), which Android keeps encrypted until unlock. Before unlock [private] may be unreadable: reads give null, writes are
 * dropped. Pure; unit tested.
 */
class SplitValues(private val device: KeyValues, private val private: KeyValues) : KeyValues {
    override fun get(key: String): String? = (if (isPrivate(key)) private else device).get(key)
    override fun put(key: String, value: String?) = (if (isPrivate(key)) private else device).put(key, value)

    /** Moves the private keys an older version left in [device] ([deviceKeys]: all its keys) to [private] (once unlocked). */
    fun migrate(deviceKeys: Collection<String>) {
        deviceKeys.filter(::isPrivate).forEach { key -> device.get(key)?.let { private.put(key, it); device.put(key, null) } }
    }

    companion object {
        /** What never sits in the device-protected storage. */
        val PRIVATE = setOf("prayer_config", "prayers", "home_city", "cities", "timer", "timer_name", "last_timer", "presets", "stopwatch", "asks",
            "theme", "accent", "analog", "dream_analog", "dream_night", "timer_sound", "timer_tone", "timer_vibrate", "timer_lock",
            "stopwatch_sound", "week_start")
        fun isPrivate(key: String) = key in PRIVATE || key.startsWith("widget_")
    }
}

/** Reads and writes that fail before the first unlock (the credential-protected storage is locked) do nothing. */
private class LockedSafe(private val prefs: () -> android.content.SharedPreferences) : KeyValues {
    override fun get(key: String): String? = runCatching { prefs().getString(key, null) }.getOrNull()
    override fun put(key: String, value: String?) {
        runCatching { prefs().edit(commit = true) { if (value == null) remove(key) else putString(key, value) } }
    }
}

/**
 * Reloj's preferences (kept out of backups), read the same by the screens, the alarm receiver and the MCP tools. File
 * «reloj» lives in the device-protected storage with only what ringing needs, so alarms ring after a restart before
 * the first unlock; file «reloj_private» (normal, encrypted until unlock) has the rest ([SplitValues.PRIVATE]). Older
 * versions' values are moved to their place once the phone is unlocked.
 */
class SharedValues(context: android.content.Context) : KeyValues {
    private val app = context.applicationContext
    private val split = SplitValues(
        LockedSafe { storage(app).getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE) },
        LockedSafe { app.getSharedPreferences(PRIVATE_FILE, android.content.Context.MODE_PRIVATE) })

    init { if (!moved) migrate(app) }

    companion object {
        /**
         * Once the phone is unlocked, moves the values older versions kept in the device-protected file to the private
         * one. Does nothing while locked (tried again next time). True when it ran.
         */
        fun migrate(context: android.content.Context): Boolean {
            val app = context.applicationContext
            if (!unlocked(app)) return false
            synchronized(this) {
                val device = storage(app).getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)
                val split = SplitValues(LockedSafe { device }, LockedSafe { app.getSharedPreferences(PRIVATE_FILE, android.content.Context.MODE_PRIVATE) })
                runCatching { split.migrate(device.all.keys.toList()) }
                moved = true
            }
            return true
        }

        const val FILE = "reloj"
        const val PRIVATE_FILE = "reloj_private"
        @Volatile private var moved = false
        @Volatile private var movedFile = false
        private fun unlocked(app: android.content.Context) = app.getSystemService(android.os.UserManager::class.java)?.isUserUnlocked != false
        private fun storage(app: android.content.Context): android.content.Context {
            val device = app.createDeviceProtectedStorageContext()
            if (!movedFile && unlocked(app)) {
                synchronized(this) { if (!movedFile) { runCatching { device.moveSharedPreferencesFrom(app, FILE) }; movedFile = true } }
            }
            return device
        }
    }

    override fun get(key: String): String? = split.get(key)
    override fun put(key: String, value: String?) = split.put(key, value)
}
