package com.zirakusa.reloj.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.Ask
import com.zirakusa.reloj.data.AskKind
import com.zirakusa.reloj.data.AskState
import com.zirakusa.reloj.data.AskStore
import com.zirakusa.reloj.data.KeyValues
import com.zirakusa.reloj.data.Schedule
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * The questions Reloj asks before it silences something: what Arka or another app asked, opened from its notification, and
 * the person's own «Saltar la próxima» or «Descartar» from a notification (another app could press those buttons, so they
 * only ask). It does exactly what is on the screen, once, or nothing.
 */
class AskDesk(private val kv: KeyValues, private val now: () -> ZonedDateTime, private val holiday: () -> (LocalDate) -> Boolean) {
    private val store = AskStore(kv)
    var shown by mutableStateOf<Ask?>(null); private set
    /** How it ended, for a short notice. */
    var onEnd: (AskState) -> Unit = {}

    /** Opens the request [id]; one that isn't there never closes the one being read. */
    fun review(id: String) {
        val ask = store.get(id, millis())?.takeIf { it.state == AskState.WAITING }
        if (ask == null) { if (shown == null) onEnd(AskState.EXPIRED); return }
        if (shown == null) shown = ask
    }

    /** A button of Reloj's own notification: the ring at [at] ([AskKind.SKIP]), or the running snooze ([AskKind.DISMISS]). */
    fun own(kind: AskKind, id: Long, at: Long) {
        val alarm = AlarmStore(kv).get(id) ?: return
        if (shown != null) return
        shown = when (kind) {
            AskKind.SKIP -> if (Schedule.next(alarm, now(), holiday())?.toInstant()?.toEpochMilli() != at) return else own(kind, alarm, Schedule.skipNext(alarm, now(), holiday()) ?: return)
            AskKind.DISMISS -> if (alarm.snoozedUntil <= millis()) return else own(kind, alarm, null)
            else -> return
        }
    }
    private fun own(kind: AskKind, alarm: Alarm, to: Alarm?) = Ask(OWN, kind, listOf(alarm.id), millis(), from = "", was = listOf(alarm), to = to)

    /** Not now: a request stays in its notification. */
    fun close() { shown = null }

    fun decide(seen: Ask, yes: Boolean) {
        if (shown !== seen) return
        shown = null
        val end = when {
            seen.id != OWN -> store.decide(seen, yes, now(), holiday())
            !yes -> AskState.REJECTED
            AskStore.apply(seen.copy(state = AskState.CONFIRMED), AlarmStore(kv), now(), null, holiday()) != null -> AskState.CONFIRMED
            else -> AskState.CHANGED
        }
        onEnd(end)
    }

    private fun millis() = now().toInstant().toEpochMilli()

    companion object { const val OWN = "" }
}
