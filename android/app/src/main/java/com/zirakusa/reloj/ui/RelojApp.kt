package com.zirakusa.reloj.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.Notices
import com.zirakusa.reloj.R
import com.zirakusa.reloj.data.Sound
import com.zirakusa.reloj.data.SoundAdd
import com.zirakusa.reloj.data.Vibration
import com.zirakusa.reloj.ui.screens.AlarmEditor
import com.zirakusa.reloj.ui.screens.AlarmsScreen
import com.zirakusa.reloj.ui.screens.CityPicker
import com.zirakusa.reloj.ui.screens.LocalWeekStart
import com.zirakusa.reloj.ui.screens.MainControls
import com.zirakusa.reloj.ui.screens.PrayerScreen
import com.zirakusa.reloj.ui.screens.PrayerSettings
import com.zirakusa.reloj.ui.screens.SettingsScreen
import com.zirakusa.reloj.ui.screens.SoundPage
import com.zirakusa.reloj.ui.screens.StopwatchScreen
import com.zirakusa.reloj.ui.screens.TimerEditor
import com.zirakusa.reloj.ui.screens.TimerScreen
import com.zirakusa.reloj.ui.screens.WorldScreen
import com.zirakusa.reloj.ui.screens.timeParts
import com.zirakusa.reloj.ui.theme.ClockColors
import kotlinx.coroutines.delay

/** The tones the sound page lists and plays (the activity gives the phone's; tests a fixed list). */
interface SoundSource {
    fun system(): List<Sound> = emptyList()
    fun custom(): List<Sound> = emptyList()
    fun defaultName(): String? = null
    fun preview(sound: Sound) {}
    fun stop() {}
    fun remove(sound: Sound) {}
}

/** Ajustes › Volumen de alarma: Android's alarm volume (the activity gives the real one; tests a number). */
interface AlarmVolume {
    fun max(): Int = 7
    fun level(): Int = 5
    fun set(level: Int) {}
}

/** What keeps alarms from ringing well, and how the card on «Alarma» explains it. */
enum class Issue(val title: Int, val text: Int) {
    NOTIFICATIONS(R.string.issue_notifications, R.string.issue_notifications_text),
    FULL_SCREEN(R.string.issue_full_screen, R.string.issue_full_screen_text),
    EXACT(R.string.issue_exact, R.string.issue_exact_text),
}

/** What the screens ask of the phone (the activity gives the real ones; tests leave the defaults). */
class AppActions(
    val sounds: SoundSource = object : SoundSource {},
    /** «Añadir nuevo»: Filem when installed, otherwise the phone's file apps; how it ended goes to the callback. */
    val addSound: ((SoundAdd) -> Unit) -> Unit = {},
    val feel: (Vibration) -> Unit = {},
    val tick: () -> Unit = {},
    val alarmSaved: () -> Unit = {},
    val fix: (Issue) -> Unit = {},
    /** «Copiar» (the laps of «Cronómetro»): puts the text on the clipboard. */
    val copy: (String) -> Unit = {},
    val openArka: () -> Unit = {},
    val volume: AlarmVolume = object : AlarmVolume {},
)

/**
 * The whole app: one tab with the round controls and the bottom bar, or a page over it. [ticking] moves the clocks and
 * lets «Deshacer» go away by itself (both off in tests).
 */
@Composable fun RelojApp(state: ClockState, actions: AppActions = AppActions(), ticking: Boolean = true) =
    CompositionLocalProvider(LocalWeekStart provides state.weekStart) { App(state, actions, ticking) }

@Composable private fun App(state: ClockState, actions: AppActions, ticking: Boolean) {
    if (ticking) LaunchedEffect(state.tab, state.stopwatch.running, state.timer.running) {
        while (true) {
            state.tick()
            delay(if (state.tab == Tab.STOPWATCH && state.stopwatch.running) 31 else if (state.tab == Tab.WORLD || state.timer.running) 200 else 1000)
        }
    }
    state.asks.firstOrNull()?.let { AskDialog(state, it) }
    when (state.page) {
        Page.EDITOR -> return AlarmEditor(state, actions)
        Page.CITIES, Page.HOME_CITY, Page.WIDGET_CITIES -> return CityPicker(state)
        Page.TIMER_EDITOR -> return TimerEditor(state)
        Page.TIMER_SOUND -> return SoundPage(state.timerTone, actions, state::changeTimerTone) { state.page = Page.MAIN }
        Page.SETTINGS -> return SettingsScreen(state, actions)
        Page.PRAYER_SETTINGS -> return PrayerSettings(state)
        Page.MAIN -> Unit
    }
    Box(Modifier.fillMaxSize().background(ClockColors.Background)) {
        Column(Modifier.fillMaxSize().padding(bottom = 196.dp).navigationBarsPadding()) {
            when (state.tab) {
                Tab.ALARMS -> AlarmsScreen(state, actions)
                Tab.PRAYERS -> PrayerScreen(state)
                Tab.WORLD -> WorldScreen(state)
                Tab.TIMER -> TimerScreen(state)
                Tab.STOPWATCH -> StopwatchScreen(state, actions)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
            state.undo?.let { UndoBar(state, ticking) }
            MainControls(state, actions)
            BottomBar(state.tabs, state.tab) { state.clearSelection(); state.forgetUndo(); state.tab = it }
        }
    }
}

private val tabIcons = mapOf(
    Tab.ALARMS to (Icons.Outlined.Alarm to R.string.tab_alarms),
    Tab.PRAYERS to (Icons.Outlined.WbTwilight to R.string.tab_prayers),
    Tab.WORLD to (Icons.Outlined.Public to R.string.tab_world),
    Tab.TIMER to (Icons.Outlined.HourglassEmpty to R.string.tab_timer),
    Tab.STOPWATCH to (Icons.Outlined.Timer to R.string.tab_stopwatch),
)

@Composable private fun BottomBar(tabs: List<Tab>, selected: Tab, onSelect: (Tab) -> Unit) =
    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().clip(CircleShape).background(ClockColors.Card)
        .border(1.dp, ClockColors.Chip, CircleShape).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        tabs.forEach { tab -> val (icon, label) = tabIcons.getValue(tab); TabButton(icon, stringResource(label), tab == selected, Modifier.weight(1f)) { onSelect(tab) } }
    }

@Composable private fun TabButton(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.clip(CircleShape).background(if (on) ClockColors.Chip else ClockColors.Card).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(26.dp), tint = if (on) ClockColors.Accent else ClockColors.Text)
        Text(label, Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (on) ClockColors.AccentText else ClockColors.Text)
    }

/** «Alarma eliminada · Deshacer» after a swipe or a delete; it goes away after a few seconds. */
@Composable private fun UndoBar(state: ClockState, ticking: Boolean) {
    val undo = state.undo ?: return
    if (ticking) LaunchedEffect(undo) { delay(6_000); if (state.undo == undo) state.forgetUndo() }
    val text = when (undo) {
        is Undo.Alarms -> if (undo.alarms.size == 1) stringResource(R.string.alarm_deleted) else pluralStringResource(R.plurals.alarms_deleted, undo.alarms.size, undo.alarms.size)
        is Undo.Cities -> stringResource(R.string.city_removed)
    }
    Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ClockColors.Chip).padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontSize = 15.sp)
        TextButton(state::undoDelete) { Text(stringResource(R.string.undo), color = ClockColors.AccentText, fontWeight = FontWeight.Medium) }
    }
}

/** A request from the AI (or another app) that silences alarms: nothing happens until «Confirmar» here. */
@Composable private fun AskDialog(state: ClockState, ask: com.zirakusa.reloj.data.Ask) {
    val which = if (ask.kind == com.zirakusa.reloj.data.AskKind.REMOVE_CITY) ask.cities.mapNotNull(com.zirakusa.reloj.data.Cities::byId).map { it.name }
    else state.alarms.filter { it.id in ask.alarmIds }.map { a -> timeParts(a.hour, a.minute, state.h24).let { (t, h) -> listOfNotNull(t, h, a.label.ifBlank { null }).joinToString(" ") } }
    AlertDialog({}, title = { Text(stringResource(R.string.confirm_title)) },
        text = { Text(stringResource(Notices.askText(ask.kind), ask.from, which.joinToString(", "))) },
        confirmButton = { TextButton({ state.answer(ask, true) }) { Text(stringResource(R.string.confirm), color = ClockColors.Danger) } },
        dismissButton = { TextButton({ state.answer(ask, false) }) { Text(stringResource(R.string.reject), color = ClockColors.Text) } })
}
