package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.ButtonAction
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.Upcoming
import com.zirakusa.reloj.ui.AppActions
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.theme.ClockColors
import java.time.DayOfWeek

/** A title over a choice of a few (a pill), inside a card. */
@Composable private fun Choice(title: String, options: List<String>, selected: Int, hint: String? = null, onSelect: (Int) -> Unit) =
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 18.sp)
        if (hint != null) Text(hint, color = ClockColors.Muted, fontSize = 14.sp)
        Segmented(options, selected, Modifier.fillMaxWidth(), onSelect)
    }

private val BUTTONS = listOf(ButtonAction.SNOOZE, ButtonAction.STOP, ButtonAction.NONE)

/** Ajustes › Alarma: holidays, volume, ringing, notices, snooze of new alarms, buttons and the first day of the week. */
@Composable fun ColumnScope.AlarmSettings(state: ClockState, actions: AppActions) {
    Caption(stringResource(R.string.tab_alarms))
    Group {
        SwitchItem(stringResource(R.string.holidays), stringResource(R.string.holidays_hint), state.skipHolidays, onChange = state::changeSkipHolidays)
        Divider()
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(stringResource(R.string.alarm_volume), fontSize = 18.sp)
            var level by remember { mutableFloatStateOf(actions.volume.level().toFloat()) }
            val max = actions.volume.max().coerceAtLeast(1)
            Slider(level, { level = it; actions.volume.set(it.toInt()) }, valueRange = 0f..max.toFloat(), steps = (max - 1).coerceAtLeast(0),
                colors = SliderDefaults.colors(thumbColor = ClockColors.Accent, activeTrackColor = ClockColors.Accent))
            if (level < 1f) Text(stringResource(R.string.alarm_volume_zero), color = ClockColors.Danger, fontSize = 14.sp)
        }
        Divider()
        SwitchItem(stringResource(R.string.rising), stringResource(R.string.rising_hint), state.rising, onChange = state::changeRising)
        Divider()
        Choice(stringResource(R.string.ring_minutes), Settings.RING_MINUTES.map { "$it min" }, Settings.RING_MINUTES.indexOf(state.ringMinutes),
            stringResource(R.string.ring_minutes_hint)) { state.changeRingMinutes(Settings.RING_MINUTES[it]) }
        Divider()
        Choice(stringResource(R.string.upcoming), Upcoming.LEADS.map { if (it == 0) stringResource(R.string.never) else "$it min" },
            Upcoming.LEADS.indexOf(state.upcomingMinutes), stringResource(R.string.upcoming_hint)) { state.changeUpcoming(Upcoming.LEADS[it]) }
        Divider()
        Choice(stringResource(R.string.default_snooze), Alarm.SNOOZE_MINUTES.map { "$it min" }, Alarm.SNOOZE_MINUTES.indexOf(state.defaultSnoozeMinutes)) {
            state.changeDefaultSnooze(Alarm.SNOOZE_MINUTES[it], state.defaultSnoozeTimes)
        }
        val times = listOf(0) + Alarm.SNOOZE_TIMES
        Segmented(times.map { if (it == 0) stringResource(R.string.snooze_off) else "×$it" }, times.indexOf(state.defaultSnoozeTimes),
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) { state.changeDefaultSnooze(state.defaultSnoozeMinutes, times[it]) }
        Divider()
        val labels = listOf(stringResource(R.string.snooze), stringResource(R.string.stop), stringResource(R.string.nothing))
        Choice(stringResource(R.string.volume_keys), labels, BUTTONS.indexOf(state.volumeKeys), stringResource(R.string.volume_keys_hint)) {
            state.changeVolumeKeys(BUTTONS[it])
        }
        Divider()
        Choice(stringResource(R.string.power_key), labels, BUTTONS.indexOf(state.powerKey), stringResource(R.string.power_key_hint)) { state.changePowerKey(BUTTONS[it]) }
        Divider()
        val starts = listOf(null, DayOfWeek.MONDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        val l = locale()
        Choice(stringResource(R.string.week_start), starts.map { it?.let { d -> dayShort(d, l) } ?: stringResource(R.string.as_phone) }, starts.indexOf(state.weekStart)) {
            state.changeWeekStart(starts[it])
        }
    }
}

/** Ajustes › Reloj mundial, Temporizador, Cronómetro, Salvapantallas and Oraciones. */
@Composable fun ColumnScope.OtherSettings(state: ClockState) {
    Caption(stringResource(R.string.tab_world))
    Group {
        Item(stringResource(R.string.home_city), stringResource(R.string.home_city_hint), state.homeCity?.name ?: stringResource(R.string.none)) {
            state.page = Page.HOME_CITY
        }
        if (state.homeCity != null) { Divider(); Item(stringResource(R.string.home_city_clear), null) { state.clearHomeCity() } }
    }
    Caption(stringResource(R.string.tab_timer))
    Group {
        SwitchItem(stringResource(R.string.timer_sound), null, state.timerSound, onChange = state::changeTimerSound)
        Divider()
        SwitchItem(stringResource(R.string.timer_vibrate), null, state.timerVibrate, onChange = state::changeTimerVibrate)
        Divider()
        SwitchItem(stringResource(R.string.timer_on_lock), stringResource(R.string.timer_on_lock_hint), state.timerOnLock, onChange = state::changeTimerOnLock)
    }
    Caption(stringResource(R.string.tab_stopwatch))
    Group { SwitchItem(stringResource(R.string.stopwatch_sound), null, state.stopwatchSound, onChange = state::changeStopwatchSound) }
    Caption(stringResource(R.string.dream))
    Group {
        Choice(stringResource(R.string.dream_style), listOf(stringResource(R.string.dream_digital), stringResource(R.string.dream_analog)),
            if (state.dreamAnalog) 1 else 0, stringResource(R.string.dream_hint)) { state.changeDream(it == 1, state.dreamNight) }
        Divider()
        SwitchItem(stringResource(R.string.dream_night), stringResource(R.string.dream_night_hint), state.dreamNight) { state.changeDream(state.dreamAnalog, it) }
    }
    Caption(stringResource(R.string.tab_prayers))
    Group {
        SwitchItem(stringResource(R.string.prayers_show), stringResource(R.string.prayers_show_hint), state.prayersOn, onChange = state::changePrayersOn)
        if (state.prayersOn) { Divider(); Item(stringResource(R.string.prayer_settings), null) { state.page = Page.PRAYER_SETTINGS } }
    }
}
