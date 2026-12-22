package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.Schedule
import com.zirakusa.reloj.ui.AppActions
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Issue
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.theme.ClockColors
import com.zirakusa.familia.ui.FamiliaEmptyState

/**
 * «Alarma»: every alarm with its switch and when it rings. Tap to edit; hold to select several (then delete them);
 * slide a row left to delete it, with «Deshacer».
 */
@Composable fun AlarmsScreen(state: ClockState, actions: AppActions) {
    val selected = state.selected
    Column(Modifier.fillMaxSize()) {
        if (selected != null) SelectionHeader(state, selected.size, state.alarms.size)
        else TabHeader(stringResource(R.string.tab_alarms), null,
            if (state.alarms.isEmpty()) emptyList() else listOf(stringResource(R.string.select) to { state.startSelect(state.alarms.first().id.toString()) })) {
            state.page = Page.SETTINGS
        }
        state.issue?.let { IssueCard(it) { actions.fix(it) } }
        if (state.alarms.isEmpty()) FamiliaEmptyState(Icons.Outlined.Alarm, stringResource(R.string.no_alarms_title), stringResource(R.string.no_alarms),
            Modifier.weight(1f), stringResource(R.string.add_alarm), state::newAlarm)
        else LazyColumn(Modifier.fillMaxSize()) {
            items(state.alarms, key = { it.id }) { alarm ->
                SwipeRow(selected == null, { state.swipeDelete(alarm) }) {
                    AlarmRow(state, alarm, selected?.contains(alarm.id.toString()))
                }
                HorizontalDivider(Modifier.padding(horizontal = 28.dp), color = ClockColors.Chip)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun AlarmRow(state: ClockState, alarm: Alarm, chosen: Boolean?) {
    val on = alarm.enabled
    val color = if (on) ClockColors.Text else ClockColors.Muted
    val key = alarm.id.toString()
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = { if (chosen != null) state.toggleSelect(key) else state.edit(alarm) },
        onLongClick = { if (chosen == null) state.startSelect(key) else state.toggleSelect(key) }).padding(horizontal = 28.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val (time, half) = timeParts(alarm.hour, alarm.minute, state.h24)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(time, fontSize = 46.sp, fontWeight = FontWeight.Light, color = color)
                if (half != null) Text(half, Modifier.padding(start = 10.dp, bottom = 8.dp), fontSize = 20.sp, color = color)
            }
            val next = state.nextOf(alarm)
            val parts = listOfNotNull(alarm.label.ifBlank { null }, repeatText(alarm),
                next?.let { if (alarm.snoozedUntil > state.millis) stringResource(R.string.snoozed) else untilText(Schedule.until(state.now, it)) })
            Text(parts.joinToString(". "), fontSize = 15.sp, color = color)
            if (on && alarm.skipAt > state.millis) Text(stringResource(R.string.skipped_next), Modifier.clickable(onClickLabel = stringResource(R.string.undo)) { state.unskip(alarm) },
                fontSize = 14.sp, color = ClockColors.AccentText)
        }
        if (chosen != null) SelectBox(chosen)
        else Switch(on, { state.toggle(alarm, it) }, colors = SwitchDefaults.colors(checkedTrackColor = ClockColors.Accent, checkedThumbColor = ClockColors.OnAccent))
    }
}

/** What stops alarms from ringing well (notifications, full screen, exact time), with the button that fixes it. */
@Composable private fun IssueCard(issue: Issue, onFix: () -> Unit) =
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ClockColors.Card)
        .clickable(onClick = onFix).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(issue.title), fontSize = 16.sp, color = ClockColors.AccentText, fontWeight = FontWeight.Medium)
        Text(stringResource(issue.text), fontSize = 14.sp, color = ClockColors.Muted)
    }
