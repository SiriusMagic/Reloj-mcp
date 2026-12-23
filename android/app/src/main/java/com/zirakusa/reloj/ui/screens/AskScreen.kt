package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.familia.ui.GuardTouches
import com.zirakusa.reloj.Notices
import com.zirakusa.reloj.R
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AskKind
import com.zirakusa.reloj.data.Cities
import com.zirakusa.reloj.ui.AskDesk
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.theme.ClockColors

/**
 * What Arka or another app asked (or a button of our own notification), whole: every alarm with its time, name, days and
 * whether it is on. Nothing happens until «Confirmar» here.
 */
@Composable fun AskDialog(state: ClockState) {
    val ask = state.asks.shown ?: return
    val own = ask.id == AskDesk.OWN
    val which = if (ask.kind == AskKind.REMOVE_CITY) ask.cities.mapNotNull(Cities::byId).map { it.name }
        else ask.was.map { a -> listOfNotNull(clock(a, state.h24), shown(a.label).ifBlank { null }).joinToString(" ") }
    val text = when {
        !own -> stringResource(Notices.askText(ask.kind), ask.from, which.joinToString(", "))
        ask.kind == AskKind.SKIP -> stringResource(R.string.own_skip, which.joinToString(", "))
        else -> stringResource(R.string.own_dismiss, which.joinToString(", "))
    }
    AlertDialog(state.asks::close, title = { GuardTouches(); Text(stringResource(if (own) R.string.own_title else R.string.confirm_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text)
                ask.was.forEach { a -> Text(line(a, state.h24), fontSize = 14.sp, color = ClockColors.Muted) }
                ask.to?.takeIf { ask.kind == AskKind.UPDATE }?.let { Text(stringResource(R.string.ask_would_be, line(it, state.h24))) }
                // A one-off alarm has no other ring: skipping it, or ending its snooze, switches it off.
                if (ask.kind in setOf(AskKind.SKIP, AskKind.DISMISS) && ask.was.any { !it.repeats || it.offAfterRing && it.isSnoozed })
                    Text(stringResource(R.string.ask_goes_off), color = ClockColors.Danger, fontSize = 14.sp)
            }
        },
        confirmButton = { TextButton({ state.answer(ask, true) }) { Text(stringResource(R.string.confirm), color = ClockColors.Danger) } },
        dismissButton = { TextButton({ state.answer(ask, false) }) { Text(stringResource(if (own) R.string.cancel else R.string.reject), color = ClockColors.Text) } })
}

@Composable private fun clock(a: Alarm, h24: Boolean) = timeParts(a.hour, a.minute, h24).let { (t, h) -> listOfNotNull(t, h).joinToString(" ") }

/** «6:02 a. m. · Lun a vie · Trabajo · Activada». */
@Composable private fun line(a: Alarm, h24: Boolean) = listOfNotNull(clock(a, h24), repeatText(a), shown(a.label).ifBlank { null },
    stringResource(if (a.enabled) R.string.alarm_is_on else R.string.alarm_is_off)).joinToString(" · ")

/** A name may come from another app: without line breaks, or the invisible characters that turn a text around. */
internal fun shown(label: String) = label.map { if (it.isWhitespace()) ' ' else it }
    .filter { !it.isISOControl() && it.code !in 0x202A..0x202E && it.code !in 0x2066..0x2069 && it.code !in 0x200B..0x200F }.joinToString("").replace(Regex(" +"), " ").trim()
