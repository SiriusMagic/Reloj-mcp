package com.zirakusa.reloj.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.Ask
import com.zirakusa.reloj.data.AskStore
import com.zirakusa.reloj.data.ButtonAction
import com.zirakusa.reloj.data.Cities
import com.zirakusa.reloj.data.City
import com.zirakusa.reloj.data.CountDown
import com.zirakusa.reloj.data.Holidays
import com.zirakusa.reloj.data.KeyValues
import com.zirakusa.reloj.data.Lists
import com.zirakusa.reloj.data.Preset
import com.zirakusa.reloj.data.PresetIcon
import com.zirakusa.reloj.data.PrayerConfig
import com.zirakusa.reloj.data.Schedule
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.Sound
import com.zirakusa.reloj.data.Stopwatch
import com.zirakusa.reloj.data.WorldWidget
import com.zirakusa.reloj.ui.theme.Accent
import com.zirakusa.reloj.ui.theme.ThemeMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

/** The bottom bar, in its order. «Oraciones» shows only when switched on in Ajustes. */
enum class Tab { ALARMS, PRAYERS, WORLD, TIMER, STOPWATCH }

/** Pages over the tabs. */
enum class Page { MAIN, EDITOR, CITIES, TIMER_EDITOR, TIMER_SOUND, SETTINGS, PRAYER_SETTINGS, HOME_CITY, WIDGET_CITIES }

/** Pages inside «Agregar alarma». */
enum class EditorPage { MAIN, REPEAT, SOUND, VIBRATION, SNOOZE }

/** What «Deshacer» puts back after a swipe: alarms or cities (with their places). */
sealed interface Undo {
    data class Alarms(val alarms: List<Alarm>) : Undo
    data class Cities(val before: List<String>) : Undo
}

/**
 * The only owner of what the screens show: the alarms and the alarm being edited, the cities, the timer, the
 * stopwatch, the prayer times and the settings. [clock] gives «now» (fixed in tests); [onChanged] reschedules and redraws
 * notices and widgets after a change. The screens only read and call.
 */
/** What a «poner alarma» order did. */
enum class AlarmOrder { OPENED, SAVED, ALREADY }

/** What a «poner temporizador» order did. */
enum class TimerOrder { STARTED, BUSY, BAD }

class ClockState(values: KeyValues, private val clock: () -> ZonedDateTime = ZonedDateTime::now, private val onChanged: () -> Unit = {}) {
    private val settings = Settings(values)
    private val store = AlarmStore(values)
    private val askStore = AskStore(values)

    var tab by mutableStateOf(Tab.ALARMS)
    var page by mutableStateOf(Page.MAIN)
    /** The phone shows 24 h times. */
    var h24 by mutableStateOf(false)
    /** Something that keeps alarms from ringing well (shown on «Alarma»); the activity checks it. */
    var issue by mutableStateOf<Issue?>(null)
    var now by mutableStateOf(clock()); private set
    val millis get() = now.toInstant().toEpochMilli()
    fun tick() { now = clock() }

    var alarms by mutableStateOf(store.list()); private set
    var draft by mutableStateOf<Alarm?>(null); private set
    var editorPage by mutableStateOf(EditorPage.MAIN)

    /** Multi-select on «Alarma» or «Reloj mundial»: the keys chosen (alarm ids or city ids). Null = not selecting. */
    var selected by mutableStateOf<Set<String>?>(null); private set
    var undo by mutableStateOf<Undo?>(null); private set
    /** Requests from the AI or another app waiting for «Confirmar» here. */
    var asks by mutableStateOf<List<Ask>>(emptyList()); private set

    var skipHolidays by mutableStateOf(settings.skipHolidays); private set
    var rising by mutableStateOf(settings.rising); private set
    var ringMinutes by mutableIntStateOf(settings.ringMinutes); private set
    var timerSound by mutableStateOf(settings.timerSound); private set
    var stopwatchSound by mutableStateOf(settings.stopwatchSound); private set
    var analog by mutableStateOf(settings.analog); private set
    var cities by mutableStateOf(settings.cities.mapNotNull(Cities::byId)); private set
    var timer by mutableStateOf(settings.timer); private set
    var timerName by mutableStateOf(settings.timerName); private set
    var lastTimer by mutableLongStateOf(settings.lastTimer); private set
    var presets by mutableStateOf(settings.presets); private set
    var timerTone by mutableStateOf(settings.timerTone); private set
    var stopwatch by mutableStateOf(settings.stopwatch); private set
    var upcomingMinutes by mutableIntStateOf(settings.upcomingMinutes); private set
    var volumeKeys by mutableStateOf(settings.volumeKeys); private set
    var powerKey by mutableStateOf(settings.powerKey); private set
    var timerVibrate by mutableStateOf(settings.timerVibrate); private set
    var timerOnLock by mutableStateOf(settings.timerOnLock); private set
    var weekStart by mutableStateOf(settings.weekStart); private set
    var defaultSnoozeMinutes by mutableIntStateOf(settings.defaultSnoozeMinutes); private set
    var defaultSnoozeTimes by mutableIntStateOf(settings.defaultSnoozeTimes); private set
    var homeCity by mutableStateOf(settings.homeCity?.let(Cities::byId)); private set
    var dreamAnalog by mutableStateOf(settings.dreamAnalog); private set
    var dreamNight by mutableStateOf(settings.dreamNight); private set
    var prayersOn by mutableStateOf(settings.prayersOn); private set
    var prayers by mutableStateOf(settings.prayers); private set
    /** The world-clock widget being set up, and its cities. */
    var widget by mutableStateOf<Int?>(null); private set
    var widgetCities by mutableStateOf<List<City>>(emptyList()); private set
    var themeMode by mutableStateOf(settings.theme?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.BLACK); private set
    var accent by mutableStateOf(settings.accent?.let { runCatching { Accent.valueOf(it) }.getOrNull() } ?: Accent.NARANJA); private set

    /** The tabs of the bottom bar: «Oraciones» only when switched on. */
    val tabs get() = Tab.entries.filter { it != Tab.PRAYERS || prayersOn }

    val holiday: (LocalDate) -> Boolean get() = if (skipHolidays) Holidays::isEcuador else { _ -> false }
    fun nextOf(alarm: Alarm) = Schedule.next(alarm, now, holiday)

    /** After a ring, a tool, a notification button or the receiver changed what is saved. */
    fun reload() {
        alarms = store.list(); timer = settings.timer; timerName = settings.timerName; stopwatch = settings.stopwatch
        cities = settings.cities.mapNotNull(Cities::byId); asks = askStore.waiting(millis)
    }

    // «Alarma»
    fun newAlarm() {
        draft = Alarm(hour = now.hour, minute = now.minute, snoozeMinutes = defaultSnoozeMinutes, snoozeTimes = defaultSnoozeTimes)
        editorPage = EditorPage.MAIN; page = Page.EDITOR; tab = Tab.ALARMS
    }
    fun edit(alarm: Alarm) { draft = alarm; editorPage = EditorPage.MAIN; page = Page.EDITOR }
    fun change(f: (Alarm) -> Alarm) { draft = draft?.let(f) }
    fun closeEditor() { draft = null; page = Page.MAIN }
    fun saveDraft(): Alarm? {
        val d = draft ?: return null
        val date = d.date?.takeIf { day -> day.atTime(d.hour, d.minute).atZone(now.zone).isAfter(now) }
        val saved = store.save(d.copy(enabled = true, date = date, days = if (date != null) emptySet() else d.days, snoozedUntil = 0, snoozed = 0,
            skipAt = 0, missedAt = 0))
        closeEditor(); changed()
        return saved
    }
    fun toggle(alarm: Alarm, on: Boolean) { store.save(alarm.copy(enabled = on, snoozedUntil = 0, snoozed = 0, skipAt = 0)); changed() }
    fun delete(id: Long) { store.delete(id); if (draft?.id == id) closeEditor(); changed() }
    /** Swipe: deleted at once, with «Deshacer». */
    fun swipeDelete(alarm: Alarm) { store.delete(alarm.id); undo = Undo.Alarms(listOf(alarm)); changed() }
    /** «Saltar la próxima» from the list (the person is here, so no confirmation). */
    fun skipNext(alarm: Alarm) { Schedule.skipNext(alarm, now, holiday)?.let { store.save(it); changed() } }
    fun unskip(alarm: Alarm) { store.save(alarm.copy(skipAt = 0)); changed() }
    private fun changed() { alarms = store.list(); onChanged() }

    // Selection (alarms and cities)
    fun startSelect(key: String) { selected = setOf(key) }
    fun toggleSelect(key: String) { selected = selected?.let { if (key in it) it - key else it + key } }
    fun keys(): List<String> = if (tab == Tab.WORLD) cities.map { it.id } else alarms.map { it.id.toString() }
    fun selectAll() { val all = keys().toSet(); selected = if (selected == all) emptySet() else all }
    fun clearSelection() { selected = null }
    /** «Eliminar» on the selection (after the dialog). */
    fun deleteSelected() {
        val keys = selected ?: return
        if (tab == Tab.WORLD) { undo = Undo.Cities(settings.cities); putCities(cities.filterNot { it.id in keys }) }
        else { val gone = alarms.filter { it.id.toString() in keys }; store.deleteAll(gone.map { it.id }); undo = Undo.Alarms(gone); changed() }
        selected = null
    }
    fun undoDelete() {
        when (val u = undo) {
            is Undo.Alarms -> { store.restore(u.alarms); changed() }
            is Undo.Cities -> putCities(u.before.mapNotNull(Cities::byId))
            null -> Unit
        }
        undo = null
    }
    fun forgetUndo() { undo = null }

    // Confirmations asked by the AI
    fun answer(ask: Ask, confirmed: Boolean) {
        askStore.resolve(ask.id, confirmed, millis)?.let { AskStore.apply(it, store, now, holiday) }
        asks = askStore.waiting(millis); changed()
    }

    // «Reloj mundial»
    fun addCity(city: City) {
        when (page) {
            Page.HOME_CITY -> { homeCity = city; settings.homeCity = city.id; onChanged() }
            Page.WIDGET_CITIES -> if (widgetCities.none { it.id == city.id }) {
                widgetCities = (widgetCities + city).takeLast(WorldWidget.SIZE); settings.setWidgetCities(widget ?: return, widgetCities.map { it.id }); onChanged()
            }
            else -> if (cities.none { it.id == city.id }) putCities(cities + city)
        }
        page = if (page == Page.HOME_CITY) Page.SETTINGS else Page.MAIN
    }
    fun removeCity(city: City) = putCities(cities.filterNot { it.id == city.id })
    fun swipeRemoveCity(city: City) { undo = Undo.Cities(settings.cities); removeCity(city) }
    fun moveCity(from: Int, to: Int) = putCities(Lists.move(cities, from, to))
    private fun putCities(list: List<City>) { cities = list; settings.cities = list.map { it.id }; onChanged() }
    fun toggleAnalog() { analog = !analog; settings.analog = analog }
    fun clearHomeCity() { homeCity = null; settings.homeCity = null; onChanged() }
    /** The world-clock widget: tapping it opens its three cities here. */
    fun editWidget(id: Int) { widget = id; widgetCities = WorldWidget.cities(settings.widgetCities(id)); page = Page.WIDGET_CITIES }

    /**
     * «Poner alarma» from another app or an assistant (Android's contract). Without «sin mostrar» ([skipUi] false) the
     * editor opens filled in and only «Guardar» saves. With it, a new alarm is saved; one already there with the same
     * time, label and days is left exactly as it is (never switched on or changed). Null when the time is not valid.
     */
    fun alarmFromOrder(hour: Int, minute: Int, label: String?, days: List<Int>?, skipUi: Boolean): AlarmOrder? {
        val found = com.zirakusa.reloj.data.Orders.alarm(hour, minute, label, days, store.list()) ?: return null
        tab = Tab.ALARMS
        if (!skipUi) {
            draft = if (found.existing) found.alarm else found.alarm.copy(snoozeMinutes = settings.defaultSnoozeMinutes, snoozeTimes = settings.defaultSnoozeTimes)
            editorPage = EditorPage.MAIN; page = Page.EDITOR
            return AlarmOrder.OPENED
        }
        page = Page.MAIN
        if (found.existing) return AlarmOrder.ALREADY
        store.save(found.alarm.copy(enabled = true, snoozeMinutes = settings.defaultSnoozeMinutes, snoozeTimes = settings.defaultSnoozeTimes)); changed()
        return AlarmOrder.SAVED
    }

    /**
     * «Poner temporizador» from another app or an assistant: it starts when no timer is running or paused; otherwise
     * nothing changes ([TimerOrder.BUSY]). Either way «Temporizador» shows.
     */
    fun timerFromOrder(seconds: Int, label: String?): TimerOrder {
        val ms = com.zirakusa.reloj.data.Orders.timer(seconds) ?: return TimerOrder.BAD
        tab = Tab.TIMER; page = Page.MAIN
        if (!timer.idle) return TimerOrder.BUSY
        startTimer(ms, label.orEmpty().take(40))
        return TimerOrder.STARTED
    }

    // «Temporizador»
    fun startTimer(ms: Long, name: String = "") {
        if (ms <= 0) return
        timer = CountDown.start(ms, millis); timerName = name; lastTimer = ms
        settings.timer = timer; settings.timerName = name; settings.lastTimer = ms; onChanged()
    }
    fun pauseTimer() = putTimer(timer.pause(millis))
    fun resumeTimer() = putTimer(timer.resume(millis))
    fun plusMinute() = putTimer(timer.plus(60_000))
    fun resetTimer() { timerName = ""; settings.timerName = ""; putTimer(CountDown()) }
    private fun putTimer(next: CountDown) { timer = next; settings.timer = next; onChanged() }
    fun changeLastTimer(ms: Long) { lastTimer = ms; settings.lastTimer = ms }
    /** Saves a timer with a name and icon; false when the same one is already there. */
    fun addPreset(name: String, ms: Long, icon: PresetIcon = PresetIcon.TIMER): Boolean {
        if (ms <= 0 || Preset.isDuplicate(presets, name, ms)) return false
        presets = presets + Preset(name.trim().take(Preset.NAME_MAX), ms, icon); settings.presets = presets; page = Page.MAIN
        return true
    }
    fun removePreset(preset: Preset) { presets = presets - preset; settings.presets = presets }
    fun changeTimerTone(sound: Sound) { timerTone = sound; settings.timerTone = sound }

    // «Cronómetro»
    fun startStopwatch() = putStopwatch(stopwatch.start(millis))
    fun pauseStopwatch() = putStopwatch(stopwatch.pause(millis))
    fun lap() = putStopwatch(stopwatch.lap(millis))
    fun resetStopwatch() = putStopwatch(Stopwatch())
    /** The app-icon shortcut: starts it, or pauses it while it runs. */
    fun toggleStopwatch() = if (stopwatch.running) pauseStopwatch() else startStopwatch()
    private fun putStopwatch(next: Stopwatch) { stopwatch = next; settings.stopwatch = next; onChanged() }

    // «Oraciones»
    fun changePrayersOn(on: Boolean) { prayersOn = on; settings.prayersOn = on; if (!on && tab == Tab.PRAYERS) tab = Tab.ALARMS; onChanged() }
    fun changePrayers(next: PrayerConfig) { prayers = next; settings.prayers = next; onChanged() }

    // «Ajustes»
    fun changeSkipHolidays(on: Boolean) { skipHolidays = on; settings.skipHolidays = on; onChanged() }
    fun changeRising(on: Boolean) { rising = on; settings.rising = on }
    fun changeRingMinutes(m: Int) { ringMinutes = m; settings.ringMinutes = m }
    fun changeTimerSound(on: Boolean) { timerSound = on; settings.timerSound = on }
    fun changeStopwatchSound(on: Boolean) { stopwatchSound = on; settings.stopwatchSound = on }
    fun changeUpcoming(m: Int) { upcomingMinutes = m; settings.upcomingMinutes = m; onChanged() }
    fun changeVolumeKeys(a: ButtonAction) { volumeKeys = a; settings.volumeKeys = a }
    fun changePowerKey(a: ButtonAction) { powerKey = a; settings.powerKey = a }
    fun changeTimerVibrate(on: Boolean) { timerVibrate = on; settings.timerVibrate = on }
    fun changeTimerOnLock(on: Boolean) { timerOnLock = on; settings.timerOnLock = on; onChanged() }
    fun changeWeekStart(d: DayOfWeek?) { weekStart = d; settings.weekStart = d }
    fun changeDefaultSnooze(minutes: Int, times: Int) {
        defaultSnoozeMinutes = minutes; defaultSnoozeTimes = times; settings.defaultSnoozeMinutes = minutes; settings.defaultSnoozeTimes = times
    }
    fun changeDream(analog: Boolean, night: Boolean) { dreamAnalog = analog; dreamNight = night; settings.dreamAnalog = analog; settings.dreamNight = night }
    fun changeTheme(mode: ThemeMode) { themeMode = mode; settings.theme = mode.name }
    fun changeAccent(next: Accent) { accent = next; settings.accent = next.name }
}
