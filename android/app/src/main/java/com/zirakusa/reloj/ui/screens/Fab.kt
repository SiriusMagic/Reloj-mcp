package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.ui.AppActions
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.Tab
import com.zirakusa.reloj.ui.theme.ClockColors

/**
 * The big round button in the middle with one at each side, as the tab needs: Alarma and Reloj mundial add; Temporizador
 * starts (left cancel, right sound or +1:00); Cronómetro starts or pauses (left reset, right lap). While selecting, the
 * middle one deletes what is chosen (after asking).
 */
@Composable fun MainControls(state: ClockState, actions: AppActions) {
    val selected = state.selected
    if (selected != null) return DeleteSelected(state, selected.size)
    Controls {
        when (state.tab) {
            Tab.ALARMS -> { Side(); PlayButton(Icons.Outlined.Add, stringResource(R.string.add_alarm), onClick = state::newAlarm); Side() }
            Tab.WORLD -> { Side(); PlayButton(Icons.Outlined.Add, stringResource(R.string.add_city)) { state.page = Page.CITIES }; Side() }
            Tab.PRAYERS -> { Side(); Box(Modifier.size(88.dp)); Side() }
            Tab.TIMER -> {
                val t = state.timer
                if (t.idle) Side() else RoundButton(Icons.Outlined.Close, stringResource(R.string.cancel), size = 72.dp, onClick = state::resetTimer)
                when {
                    t.idle -> PlayButton(Icons.Outlined.PlayArrow, stringResource(R.string.start)) { state.startTimer(state.lastTimer) }
                    t.running -> PlayButton(Icons.Outlined.Pause, stringResource(R.string.pause), onClick = state::pauseTimer)
                    else -> PlayButton(Icons.Outlined.PlayArrow, stringResource(R.string.resume), onClick = state::resumeTimer)
                }
                if (t.idle) RoundButton(Icons.Outlined.NotificationsNone, stringResource(R.string.timer_sound), size = 72.dp) { state.page = Page.TIMER_SOUND }
                else Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
                    TextButton(state::plusMinute) { Text("+1:00", color = ClockColors.Text, fontSize = 18.sp) }
                }
            }
            Tab.STOPWATCH -> {
                val w = state.stopwatch
                val click = { if (state.stopwatchSound) actions.tick() }
                RoundButton(Icons.Outlined.Replay, stringResource(R.string.reset), size = 72.dp, enabled = !w.running && !w.idle) { click(); state.resetStopwatch() }
                if (w.running) PlayButton(Icons.Outlined.Pause, stringResource(R.string.pause)) { click(); state.pauseStopwatch() }
                else PlayButton(Icons.Outlined.PlayArrow, stringResource(R.string.start)) { click(); state.startStopwatch() }
                if (w.running && !w.canLap) Side() // 99 laps: the button hides
                else RoundButton(Icons.Outlined.Flag, stringResource(R.string.lap), size = 72.dp, enabled = w.running) { click(); state.lap() }
            }
        }
    }
}

@Composable private fun Side() = Box(Modifier.size(72.dp))

@Composable private fun DeleteSelected(state: ClockState, count: Int) {
    var asking by remember { mutableStateOf(false) }
    Controls {
        Side()
        PlayButton(Icons.Outlined.Delete, stringResource(R.string.delete)) { if (count > 0) asking = true }
        Side()
    }
    if (asking) {
        val cities = state.tab == Tab.WORLD
        AlertDialog({ asking = false },
            title = { Text(if (cities) pluralStringResource(R.plurals.delete_cities, count, count) else pluralStringResource(R.plurals.delete_alarms, count, count)) },
            confirmButton = { TextButton({ state.deleteSelected(); asking = false }) { Text(stringResource(R.string.delete), color = ClockColors.Danger) } },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.cancel), color = ClockColors.Text) } })
    }
}
