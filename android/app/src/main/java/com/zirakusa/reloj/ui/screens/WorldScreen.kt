package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.zirakusa.reloj.R
import com.zirakusa.reloj.data.City
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.theme.ClockColors
import com.zirakusa.familia.ui.FamiliaEmptyState
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.TimeZone

/**
 * «Reloj mundial»: the phone's time (tap the clock: analog ↔ digital with seconds), the home city's when it differs,
 * then the cities. Hold a city to select several; slide it left to remove it (with «Deshacer»); drag the handle to move it.
 */
@Composable fun WorldScreen(state: ClockState) {
    val now = state.now
    val l = locale()
    val selected = state.selected
    Column(Modifier.fillMaxSize()) {
        if (selected != null) SelectionHeader(state, selected.size, state.cities.size)
        else TabHeader(stringResource(R.string.tab_world), null,
            if (state.cities.isEmpty()) emptyList() else listOf(stringResource(R.string.select) to { state.startSelect(state.cities.first().id) })) {
            state.page = Page.SETTINGS
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                val tap = Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = stringResource(R.string.switch_clock)) { state.toggleAnalog() }
                if (state.analog) AnalogClock(now, tap.fillMaxWidth().padding(horizontal = 56.dp, vertical = 16.dp).aspectRatio(1f))
                else DigitalClock(now, state.h24, tap.fillMaxWidth().padding(vertical = 56.dp))
                val zone = TimeZone.getTimeZone(now.zone).getDisplayName(TimeZone.getTimeZone(now.zone).inDaylightTime(java.util.Date.from(now.toInstant())), TimeZone.LONG, l)
                Text("${DateTimeFormatter.ofPattern("EEE, d MMM", l).format(now).replace(".", "")}    $zone", Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    color = ClockColors.Muted, fontSize = 16.sp, textAlign = TextAlign.Center)
                state.homeCity?.let { home ->
                    val there = now.withZoneSameInstant(ZoneId.of(home.zone))
                    // Only when travelling: the home city's offset differs from the phone's.
                    if (there.offset != now.offset) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Home, null, Modifier.size(18.dp), tint = ClockColors.AccentText)
                        val (t, half) = timeParts(there.hour, there.minute, state.h24)
                        Text(stringResource(R.string.home_time, home.name, listOfNotNull(t, half).joinToString(" ")), Modifier.padding(start = 6.dp),
                            color = ClockColors.AccentText, fontSize = 16.sp)
                    }
                }
            }
            // No other city yet: what this list is for, with the same «Agregar» as the round button.
            if (state.cities.isEmpty()) item {
                FamiliaEmptyState(Icons.Outlined.Public, stringResource(R.string.no_cities_title), stringResource(R.string.no_cities),
                    actionLabel = stringResource(R.string.add_city)) { state.page = Page.CITIES }
            }
            itemsIndexed(state.cities, key = { _, c -> c.id }) { index, city -> CityLine(state, city, index, selected?.contains(city.id)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun CityLine(state: ClockState, city: City, index: Int, chosen: Boolean?) {
    val now = state.now
    var dragging by remember { mutableStateOf(false) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 78.dp.toPx() }
    val up = stringResource(R.string.move_up); val down = stringResource(R.string.move_down)
    Column(Modifier.zIndex(if (dragging) 1f else 0f).graphicsLayer { translationY = offset }) {
        SwipeRow(chosen == null, { state.swipeRemoveCity(city) }) {
            val there = now.withZoneSameInstant(ZoneId.of(city.zone))
            val diff = (there.offset.totalSeconds - now.offset.totalSeconds) / 60
            val day = there.toLocalDate().compareTo(now.toLocalDate())
            Row(Modifier.fillMaxWidth().combinedClickable(onClick = { if (chosen != null) state.toggleSelect(city.id) },
                onLongClick = { if (chosen == null) state.startSelect(city.id) else state.toggleSelect(city.id) })
                .padding(start = 28.dp, end = 12.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(city.name, fontSize = 20.sp)
                    Text("${stringResource(when { day < 0 -> R.string.yesterday; day > 0 -> R.string.tomorrow; else -> R.string.today })}, ${differenceText(diff)}",
                        color = ClockColors.Muted, fontSize = 14.sp)
                }
                val (t, half) = timeParts(there.hour, there.minute, state.h24)
                Text(t, fontSize = 36.sp, fontWeight = FontWeight.Light)
                if (half != null) Text(half, Modifier.padding(start = 6.dp), fontSize = 16.sp)
                if (chosen != null) SelectBox(chosen, Modifier.padding(start = 12.dp))
                else Icon(Icons.Outlined.DragHandle, stringResource(R.string.reorder), Modifier.padding(start = 8.dp).size(40.dp).padding(8.dp)
                    .semantics {
                        customActions = listOf(CustomAccessibilityAction(up) { state.moveCity(index, index - 1); true },
                            CustomAccessibilityAction(down) { state.moveCity(index, index + 1); true })
                    }
                    .pointerInput(city.id) {
                        var at = index
                        detectVerticalDragGestures(onDragStart = { dragging = true; at = state.cities.indexOfFirst { it.id == city.id } },
                            onDragEnd = { dragging = false; offset = 0f }, onDragCancel = { dragging = false; offset = 0f }) { change, dy ->
                            change.consume()
                            offset += dy
                            if (offset > rowPx / 2 && at < state.cities.lastIndex) { state.moveCity(at, at + 1); at++; offset -= rowPx }
                            if (offset < -rowPx / 2 && at > 0) { state.moveCity(at, at - 1); at--; offset += rowPx }
                        }
                    }, tint = ClockColors.Muted)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 28.dp), color = ClockColors.Chip)
    }
}
