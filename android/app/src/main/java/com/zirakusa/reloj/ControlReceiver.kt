package com.zirakusa.reloj

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.AskStore
import com.zirakusa.reloj.data.CountDown
import com.zirakusa.reloj.data.Holidays
import com.zirakusa.reloj.data.Schedule
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.Stopwatch
import java.time.ZonedDateTime

/**
 * The buttons of Reloj's notifications. Not exported: only the app's own notifications (immutable pending intents) reach
 * it, so no other app can skip, dismiss or confirm anything through here.
 */
class ControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val values = SharedValues(context)
        val settings = Settings(values)
        val store = AlarmStore(values)
        val now = System.currentTimeMillis()
        val id = intent.getLongExtra(EXTRA_ID, -1)
        val holiday: (java.time.LocalDate) -> Boolean = if (settings.skipHolidays) Holidays::isEcuador else { _ -> false }
        when (intent.action) {
            // «Saltar la próxima»: only the ring the notice was about (if the alarm changed since, nothing happens).
            SKIP -> store.get(id)?.let { a ->
                val at = intent.getLongExtra(EXTRA_AT, 0)
                val next = Schedule.next(a, ZonedDateTime.now(), holiday)
                if (next != null && next.toInstant().toEpochMilli() == at) Schedule.skipNext(a, ZonedDateTime.now(), holiday)?.let(store::save)
            }
            DISMISS -> store.get(id)?.takeIf { it.isSnoozed }?.let { store.save(it.dismissed()) }
            TIMER_PAUSE -> settings.timer = settings.timer.pause(now)
            TIMER_RESUME -> settings.timer = settings.timer.resume(now)
            TIMER_PLUS -> settings.timer = settings.timer.plus(60_000)
            TIMER_CANCEL -> { settings.timer = CountDown(); settings.timerName = "" }
            SW_START -> settings.stopwatch = settings.stopwatch.start(now)
            SW_PAUSE -> settings.stopwatch = settings.stopwatch.pause(now)
            SW_LAP -> settings.stopwatch = settings.stopwatch.lap(now)
            SW_RESET -> settings.stopwatch = Stopwatch()
            CONFIRM, REJECT -> AskStore(values).resolve(intent.getStringExtra(EXTRA_ASK).orEmpty(), intent.action == CONFIRM, now)?.let { ask ->
                AskStore.apply(ask, store, ZonedDateTime.now(), settings, holiday)
            }
            else -> return
        }
        Ringing.changed(context)
    }

    companion object {
        const val SKIP = "com.zirakusa.reloj.control.SKIP"
        const val DISMISS = "com.zirakusa.reloj.control.DISMISS"
        const val TIMER_PAUSE = "com.zirakusa.reloj.control.TIMER_PAUSE"
        const val TIMER_RESUME = "com.zirakusa.reloj.control.TIMER_RESUME"
        const val TIMER_PLUS = "com.zirakusa.reloj.control.TIMER_PLUS"
        const val TIMER_CANCEL = "com.zirakusa.reloj.control.TIMER_CANCEL"
        const val SW_START = "com.zirakusa.reloj.control.SW_START"
        const val SW_PAUSE = "com.zirakusa.reloj.control.SW_PAUSE"
        const val SW_LAP = "com.zirakusa.reloj.control.SW_LAP"
        const val SW_RESET = "com.zirakusa.reloj.control.SW_RESET"
        const val CONFIRM = "com.zirakusa.reloj.control.CONFIRM"
        const val REJECT = "com.zirakusa.reloj.control.REJECT"
        const val EXTRA_ID = "id"
        const val EXTRA_AT = "at"
        const val EXTRA_ASK = "ask"
    }
}
