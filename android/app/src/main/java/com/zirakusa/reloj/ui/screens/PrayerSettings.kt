package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.data.AsrRule
import com.zirakusa.reloj.data.Prayer
import com.zirakusa.reloj.data.PrayerAlarm
import com.zirakusa.reloj.data.PrayerConfig
import com.zirakusa.reloj.data.PrayerMethod
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.theme.ClockColors
import com.zirakusa.familia.ui.FamiliaFieldError

/**
 * «Ajustes de oraciones»: the place typed by hand (name, latitude, longitude; Reloj never reads the location), the
 * calculation method, the afternoon rule, the Hijri day adjustment and each alarm's minutes before or after.
 */
@Composable fun PrayerSettings(state: ClockState) = Sheet(stringResource(R.string.prayer_settings), onClose = { state.page = Page.MAIN }) {
    val c = state.prayers
    var editing by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caption(stringResource(R.string.prayer_place))
        Group {
            Item(stringResource(R.string.prayer_place_name), c.place.ifBlank { "—" }) { editing = "place" }
            Divider()
            Item(stringResource(R.string.prayer_latitude), c.latitude?.toString() ?: "—") { editing = "lat" }
            Divider()
            Item(stringResource(R.string.prayer_longitude), c.longitude?.toString() ?: "—") { editing = "lon" }
        }
        FamiliaFieldError(if (error) stringResource(R.string.prayer_bad_number) else null, Modifier.padding(horizontal = 8.dp))
        Text(stringResource(R.string.prayer_place_hint), Modifier.padding(horizontal = 8.dp), color = ClockColors.Muted, fontSize = 13.sp)
        Caption(stringResource(R.string.prayer_method))
        Group {
            PrayerMethod.entries.forEach { m ->
                ChoiceRow(stringResource(methodNames.getValue(m)), m == c.method) { state.changePrayers(c.copy(method = m)) }
            }
        }
        Caption(stringResource(R.string.prayer_asr_rule))
        Segmented(listOf(stringResource(R.string.prayer_asr_standard), stringResource(R.string.prayer_asr_hanafi)), c.asr.ordinal, Modifier.fillMaxWidth()) {
            state.changePrayers(c.copy(asr = AsrRule.entries[it]))
        }
        Caption(stringResource(R.string.prayer_hijri))
        Segmented((-2..2).map { if (it > 0) "+$it" else "$it" }, c.hijriAdjust + 2, Modifier.fillMaxWidth()) { state.changePrayers(c.copy(hijriAdjust = it - 2)) }
        Caption(stringResource(R.string.prayer_offsets))
        Prayer.entries.filter { it.alarm }.forEach { p ->
            Text(prayerName(p), Modifier.padding(start = 8.dp, top = 4.dp), fontSize = 16.sp)
            val a = c.alarm(p)
            Segmented(PrayerConfig.OFFSETS.map { if (it > 0) "+$it" else "$it" }, PrayerConfig.OFFSETS.indexOf(a.offset).coerceAtLeast(0), Modifier.fillMaxWidth()) {
                state.changePrayers(c.copy(alarms = c.alarms + (p to PrayerAlarm(a.on, PrayerConfig.OFFSETS[it]))))
            }
        }
    }
    when (val field = editing) {
        "place" -> TextDialog(stringResource(R.string.prayer_place_name), c.place, 40, { editing = null }) { state.changePrayers(c.copy(place = it.trim())); editing = null }
        "lat", "lon" -> TextDialog(stringResource(if (field == "lat") R.string.prayer_latitude else R.string.prayer_longitude),
            (if (field == "lat") c.latitude else c.longitude)?.toString().orEmpty(), 12, { editing = null }) { text ->
            val v = text.trim().replace(',', '.').toDoubleOrNull()
            val ok = v != null && if (field == "lat") PrayerConfig.validLatitude(v) else PrayerConfig.validLongitude(v)
            error = !ok
            if (ok) state.changePrayers(if (field == "lat") c.copy(latitude = v) else c.copy(longitude = v))
            editing = null
        }
        else -> Unit
    }
}

private val methodNames = mapOf(
    PrayerMethod.MWL to R.string.method_mwl, PrayerMethod.ISNA to R.string.method_isna, PrayerMethod.EGYPT to R.string.method_egypt,
    PrayerMethod.MAKKAH to R.string.method_makkah, PrayerMethod.KARACHI to R.string.method_karachi, PrayerMethod.TEHRAN to R.string.method_tehran,
    PrayerMethod.JAFARI to R.string.method_jafari, PrayerMethod.GULF to R.string.method_gulf, PrayerMethod.KUWAIT to R.string.method_kuwait,
)
