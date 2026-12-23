package com.zirakusa.reloj

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues

/**
 * The harmless buttons of Reloj's notifications: pause, go on, one minute more, a lap. An app with access to the
 * notifications can press them, so nothing that silences an alarm, deletes or confirms is here (those open Reloj, which asks).
 * Not exported: only the app's own notifications (immutable pending intents) reach it.
 */
class ControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val values = SharedValues(context)
        val settings = Settings(values)
        val now = System.currentTimeMillis()
        when (intent.action) {
            TIMER_PAUSE -> settings.timer = settings.timer.pause(now)
            TIMER_RESUME -> settings.timer = settings.timer.resume(now)
            TIMER_PLUS -> settings.timer = settings.timer.plus(60_000)
            SW_START -> settings.stopwatch = settings.stopwatch.start(now)
            SW_PAUSE -> settings.stopwatch = settings.stopwatch.pause(now)
            SW_LAP -> settings.stopwatch = settings.stopwatch.lap(now)
            else -> return
        }
        Ringing.changed(context)
    }

    companion object {
        const val TIMER_PAUSE = "com.zirakusa.reloj.control.TIMER_PAUSE"
        const val TIMER_RESUME = "com.zirakusa.reloj.control.TIMER_RESUME"
        const val TIMER_PLUS = "com.zirakusa.reloj.control.TIMER_PLUS"
        const val SW_START = "com.zirakusa.reloj.control.SW_START"
        const val SW_PAUSE = "com.zirakusa.reloj.control.SW_PAUSE"
        const val SW_LAP = "com.zirakusa.reloj.control.SW_LAP"
    }
}
