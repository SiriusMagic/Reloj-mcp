package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.RingService
import com.zirakusa.reloj.data.Prayer
import com.zirakusa.reloj.data.PrayerAlarm
import com.zirakusa.reloj.data.PrayerTimes
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.theme.ClockColors
import com.zirakusa.familia.ui.FamiliaEmptyState

/** The name of a prayer in the phone's language. */
@Composable fun prayerName(p: Prayer) = stringResource(RingService.prayerNames.getValue(p))

/**
 * «Oraciones» (hidden until switched on in Ajustes): today's times for the place typed in its settings, computed on the
 * phone; the next one marked; a bell per prayer for its alarm.
 */
@Composable fun PrayerScreen(state: ClockState) = Column(Modifier.fillMaxSize()) {
    val config = state.prayers
    TabHeader(stringResource(R.string.tab_prayers), null, listOf(stringResource(R.string.prayer_settings) to { state.page = Page.PRAYER_SETTINGS })) {
        state.page = Page.SETTINGS
    }
    if (!config.located) {
        FamiliaEmptyState(Icons.Outlined.WbTwilight, stringResource(R.string.prayer_no_place_title), stringResource(R.string.prayer_no_place),
            Modifier.weight(1f), stringResource(R.string.prayer_settings)) { state.page = Page.PRAYER_SETTINGS }
        return@Column
    }
    val today = state.now.toLocalDate()
    val times = remember(config, today, state.now.zone) { PrayerTimes.of(config, today, state.now.zone) }
    val next = remember(config, state.now.withSecond(0).withNano(0)) { PrayerTimes.next(config, state.now) }
    val (d, m, y) = PrayerTimes.hijri(today, config.hijriAdjust)
    val months = stringArrayResource(R.array.hijri_months)
    Text(listOf(config.place.ifBlank { stringResource(R.string.prayer_place) }, "$d ${months.getOrElse(m - 1) { m.toString() }} $y").joinToString(" · "),
        Modifier.padding(horizontal = 28.dp, vertical = 4.dp), color = ClockColors.Muted, fontSize = 16.sp)
    LazyColumn(Modifier.fillMaxSize()) {
        items(Prayer.entries) { p ->
            val at = times[p]
            val isNext = next?.first == p && next.second.toLocalDate() == today
            val color = if (isNext) ClockColors.AccentText else ClockColors.Text
            Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(prayerName(p), fontSize = 20.sp, color = color, fontWeight = if (isNext) FontWeight.Medium else FontWeight.Normal)
                    if (isNext) Text(stringResource(R.string.prayer_next), fontSize = 14.sp, color = ClockColors.Muted)
                }
                val text = at?.let { timeParts(it.hour, it.minute, state.h24).let { (t, h) -> listOfNotNull(t, h).joinToString(" ") } } ?: "—"
                Text(text, fontSize = 28.sp, fontWeight = FontWeight.Light, color = color)
                if (p.alarm) {
                    val a = config.alarm(p)
                    IconButton({ state.changePrayers(config.copy(alarms = config.alarms + (p to PrayerAlarm(!a.on, a.offset)))) }) {
                        Icon(if (a.on) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                            stringResource(if (a.on) R.string.prayer_alarm_on else R.string.prayer_alarm_off, prayerName(p)),
                            tint = if (a.on) ClockColors.Accent else ClockColors.Muted)
                    }
                } else Column(Modifier.padding(24.dp)) {}
            }
            HorizontalDivider(Modifier.padding(horizontal = 28.dp), color = ClockColors.Chip)
        }
        item { Text(stringResource(R.string.prayer_note), Modifier.padding(28.dp), color = ClockColors.Muted, fontSize = 13.sp) }
    }
}
