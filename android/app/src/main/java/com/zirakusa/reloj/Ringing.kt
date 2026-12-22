package com.zirakusa.reloj

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.CountDown
import com.zirakusa.reloj.data.Prayer
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.Sound
import com.zirakusa.reloj.data.Vibration

/**
 * What is ringing now: an alarm, the timer ([id] = [AlarmScheduler.TIMER]) or a prayer alarm. [label] blank = no name.
 * For the timer, [total] is its length and [endedAt] when it reached zero (the ring screen counts from there).
 */
data class RingInfo(val id: Long, val label: String, val hour: Int, val minute: Int, val canSnooze: Boolean,
    val snoozeMinutes: Int, val sound: Sound, val vibration: Vibration, val total: Long = 0, val endedAt: Long = 0) {
    val timer get() = id == AlarmScheduler.TIMER
    val prayer get() = AlarmScheduler.prayerOf(id) != null
}

/** The ringing alarm (shown by the ring screen) and what «Posponer» and «Detener» do to the saved alarms. */
object Ringing {
    var current by mutableStateOf<RingInfo?>(null)
    /** Grows when a ring, a notification button or a tool changed what is saved, so the open app reloads it. */
    var revision by mutableIntStateOf(0); private set

    fun describe(context: Context, id: Long, names: (Prayer) -> String = { it.key }): RingInfo? {
        val values = SharedValues(context)
        val settings = Settings(values)
        if (id == AlarmScheduler.TIMER) {
            val t = settings.timer
            if (t.idle) return null
            return RingInfo(id, settings.timerName, 0, 0, false, 0, if (settings.timerSound) settings.timerTone else Sound.SILENT,
                if (settings.timerVibrate) Vibration.STANDARD else Vibration.NONE, t.total, if (t.running) t.endsAt else System.currentTimeMillis())
        }
        AlarmScheduler.prayerOf(id)?.let { p ->
            if (!settings.prayersOn || !settings.prayers.alarm(p).on) return null
            val now = java.time.ZonedDateTime.now()
            return RingInfo(id, names(p), now.hour, now.minute, false, 0, Sound.DEFAULT, Vibration.STANDARD)
        }
        val a = AlarmStore(values).get(id)?.takeIf { it.enabled } ?: return null
        return RingInfo(a.id, a.label, a.hour, a.minute, a.canSnooze, a.snoozeMinutes, a.sound, a.vibration)
    }

    /** «Detener»: a one-off alarm (or one set to switch off after ringing) goes off; the timer is cleared. */
    fun dismiss(context: Context, id: Long) {
        val values = SharedValues(context)
        if (id == AlarmScheduler.TIMER) Settings(values).apply { timer = CountDown(); timerName = "" }
        else if (AlarmScheduler.prayerOf(id) == null) AlarmStore(values).let { store -> store.get(id)?.let { a -> store.save(a.dismissed().copy(missedAt = 0)) } }
        changed(context)
    }

    /** «Posponer»: rings again after its minutes while it has snoozes left; otherwise it stops. */
    fun snooze(context: Context, id: Long, now: Long = System.currentTimeMillis()) {
        val store = AlarmStore(SharedValues(context))
        val a = store.get(id)
        if (id == AlarmScheduler.TIMER || a == null || !a.canSnooze) return dismiss(context, id)
        store.save(a.copy(snoozedUntil = now + a.snoozeMinutes * 60_000L, snoozed = a.snoozed + 1, skipAt = 0))
        changed(context)
    }

    /**
     * Nobody answered within «Silenciar tras»: it snoozes while it has snoozes left; otherwise it stops and stays as a
     * missed alarm, with its notice.
     */
    fun timeout(context: Context, id: Long, now: Long = System.currentTimeMillis()) {
        val store = AlarmStore(SharedValues(context))
        val a = store.get(id)
        if (a != null && !a.canSnooze) {
            store.save(a.dismissed().copy(missedAt = now))
            Notices.missed(context, a, now)
            return changed(context)
        }
        snooze(context, id, now)
    }

    /** Timer screen: «+1 min» starts a minute more; «Repetir» starts the same length again. */
    fun restartTimer(context: Context, ms: Long, now: Long = System.currentTimeMillis()) {
        Settings(SharedValues(context)).timer = CountDown.start(ms, now)
        changed(context)
    }

    /** Something saved changed outside the screens: plan Android's alarms again, redraw notices and widgets, reload the app. */
    fun changed(context: Context) { AlarmScheduler.sync(context); revision++ }
}
