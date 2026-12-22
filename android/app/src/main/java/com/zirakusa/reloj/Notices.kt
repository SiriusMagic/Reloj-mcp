package com.zirakusa.reloj

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.Ask
import com.zirakusa.reloj.data.AskKind
import com.zirakusa.reloj.data.AskStore
import com.zirakusa.reloj.data.Format
import com.zirakusa.reloj.data.Holidays
import com.zirakusa.reloj.data.Schedule
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.Upcoming
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Every notification except the ringing one: the upcoming alarm with «Saltar la próxima», snoozed alarms with
 * «Descartar», missed alarms, the timer and stopwatch with their buttons, and the requests to confirm on the phone.
 * [refresh] draws them from what is saved; it runs after every change ([AlarmScheduler.sync]).
 */
object Notices {
    const val UPCOMING = "upcoming"
    const val SNOOZED = "snoozed"
    const val MISSED = "missed"
    const val TIMER = "timer"
    const val STOPWATCH = "stopwatch"
    const val CONFIRM = "confirm"
    private const val TIMER_ID = 11
    private const val STOPWATCH_ID = 12

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun channels(context: Context) {
        val m = manager(context) ?: return
        fun ch(id: String, name: Int, importance: Int) = NotificationChannel(id, context.getString(name), importance).apply { setSound(null, null) }
        m.createNotificationChannels(listOf(
            ch(UPCOMING, R.string.channel_upcoming, NotificationManager.IMPORTANCE_LOW),
            ch(SNOOZED, R.string.channel_snoozed, NotificationManager.IMPORTANCE_LOW),
            ch(MISSED, R.string.channel_missed, NotificationManager.IMPORTANCE_DEFAULT),
            ch(TIMER, R.string.channel_timer, NotificationManager.IMPORTANCE_LOW),
            ch(STOPWATCH, R.string.channel_stopwatch, NotificationManager.IMPORTANCE_LOW),
            ch(CONFIRM, R.string.channel_confirm, NotificationManager.IMPORTANCE_HIGH),
        ))
    }

    @Synchronized fun refresh(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val app = context.applicationContext
        val m = manager(app) ?: return
        channels(app)
        val values = SharedValues(app)
        val settings = Settings(values)
        val holiday: (java.time.LocalDate) -> Boolean = if (settings.skipHolidays) Holidays::isEcuador else { _ -> false }
        val alarms = AlarmStore(values).list()
        val ringing = Ringing.current?.id
        val ms = now.toInstant().toEpochMilli()
        val upcoming = alarms.filter { it.enabled && !it.isSnoozed && it.id != ringing }
            .mapNotNull { a -> Schedule.next(a, now, holiday)?.takeIf { Upcoming.shows(it, now, settings.upcomingMinutes) }?.let { a to it } }
        val snoozed = alarms.filter { it.enabled && it.snoozedUntil > ms && it.id != ringing }
        keep(m, UPCOMING, upcoming.map { it.first.id.toInt() }); keep(m, SNOOZED, snoozed.map { it.id.toInt() })
        upcoming.forEach { (a, at) -> m.notify(UPCOMING, a.id.toInt(), upcomingNotice(app, a, at)) }
        snoozed.forEach { a -> m.notify(SNOOZED, a.id.toInt(), snoozedNotice(app, a)) }

        val timer = settings.timer
        if (timer.idle || ringing == AlarmScheduler.TIMER) m.cancel(TIMER_ID) else m.notify(TIMER_ID, timerNotice(app, settings, ms))
        val watch = settings.stopwatch
        if (watch.idle) m.cancel(STOPWATCH_ID) else m.notify(STOPWATCH_ID, stopwatchNotice(app, settings, ms))

        val asks = AskStore(values).waiting(ms)
        keep(m, CONFIRM, asks.map { it.id.hashCode() })
        asks.forEach { m.notify(CONFIRM, it.id.hashCode(), askNotice(app, it, alarms)) }
    }

    /** Cancels this app's notifications with [tag] whose id is not in [ids]. */
    private fun keep(m: NotificationManager, tag: String, ids: List<Int>) =
        m.activeNotifications.filter { it.tag == tag && it.id !in ids }.forEach { m.cancel(tag, it.id) }

    fun cancelUpcoming(context: Context, id: Long) { manager(context)?.cancel(UPCOMING, id.toInt()); manager(context)?.cancel(SNOOZED, id.toInt()) }

    /** «Alarma perdida»: it rang with nobody stopping it, or it was due while the phone was off. */
    fun missed(context: Context, alarm: Alarm, at: Long) {
        channels(context)
        val time = time(context, Instant.ofEpochMilli(at).atZone(ZonedDateTime.now().zone))
        val n = builder(context, MISSED).setContentTitle(context.getString(R.string.missed_title, time))
            .setContentText(alarm.label.ifBlank { context.getString(R.string.alarm) }).setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).build()
        manager(context)?.notify(MISSED, alarm.id.toInt(), n)
    }

    /** The timer ended while it could not ring (the phone was off). */
    fun timerMissed(context: Context, name: String) {
        channels(context)
        val n = builder(context, MISSED).setContentTitle(context.getString(R.string.timer_missed))
            .setContentText(name.ifBlank { context.getString(R.string.timer_done) }).setAutoCancel(true).build()
        manager(context)?.notify(MISSED, 0, n)
    }

    private fun builder(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_alarm).setContentIntent(open(context, MainActivity.TAB_ALARMS))

    private fun upcomingNotice(context: Context, a: Alarm, at: ZonedDateTime): Notification =
        builder(context, UPCOMING).setContentTitle(context.getString(R.string.upcoming_title, time(context, at)))
            .setContentText(a.label.ifBlank { context.getString(R.string.alarm) }).setOnlyAlertOnce(true)
            .setWhen(at.toInstant().toEpochMilli()).setShowWhen(false).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(action(context, R.string.skip_next, ControlReceiver.SKIP, a.id, at.toInstant().toEpochMilli())).build()

    private fun snoozedNotice(context: Context, a: Alarm): Notification {
        val at = Instant.ofEpochMilli(a.snoozedUntil).atZone(ZonedDateTime.now().zone)
        return builder(context, SNOOZED).setContentTitle(context.getString(R.string.snoozed_until, time(context, at)))
            .setContentText(a.label.ifBlank { context.getString(R.string.alarm) }).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(action(context, R.string.dismiss, ControlReceiver.DISMISS, a.id)).build()
    }

    private fun timerNotice(context: Context, settings: Settings, now: Long): Notification {
        val t = settings.timer
        val left = t.left(now)
        val b = NotificationCompat.Builder(context, TIMER).setSmallIcon(R.drawable.ic_stat_timer)
            .setContentIntent(open(context, MainActivity.TAB_TIMER)).setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(if (settings.timerOnLock) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
            .setContentTitle(settings.timerName.ifBlank { context.getString(R.string.tab_timer) })
        if (t.running) b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(System.currentTimeMillis() + left).setShowWhen(true)
            .setContentText(context.getString(R.string.timer_running))
            .addAction(action(context, R.string.pause, ControlReceiver.TIMER_PAUSE))
        else b.setContentText(context.getString(R.string.paused, Format.countdown(left))).setShowWhen(false)
            .addAction(action(context, R.string.resume, ControlReceiver.TIMER_RESUME))
        return b.addAction(action(context, R.string.plus_minute, ControlReceiver.TIMER_PLUS))
            .addAction(action(context, R.string.cancel, ControlReceiver.TIMER_CANCEL)).build()
    }

    private fun stopwatchNotice(context: Context, settings: Settings, now: Long): Notification {
        val w = settings.stopwatch
        val elapsed = w.elapsed(now)
        val b = NotificationCompat.Builder(context, STOPWATCH).setSmallIcon(R.drawable.ic_stat_timer)
            .setContentIntent(open(context, MainActivity.TAB_STOPWATCH)).setOngoing(w.running).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH).setContentTitle(context.getString(R.string.tab_stopwatch))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (w.laps.isNotEmpty()) b.setSubText(context.getString(R.string.lap_n, w.laps.size))
        if (w.running) {
            b.setUsesChronometer(true).setWhen(System.currentTimeMillis() - elapsed).setShowWhen(true)
            if (w.canLap) b.addAction(action(context, R.string.lap, ControlReceiver.SW_LAP))
            b.addAction(action(context, R.string.pause, ControlReceiver.SW_PAUSE))
        } else {
            b.setContentText(Format.stopwatch(elapsed)).setShowWhen(false)
            b.addAction(action(context, R.string.resume, ControlReceiver.SW_START)).addAction(action(context, R.string.reset, ControlReceiver.SW_RESET))
        }
        return b.build()
    }

    private fun askNotice(context: Context, ask: Ask, alarms: List<Alarm>): Notification {
        val which = if (ask.kind == AskKind.REMOVE_CITY) ask.cities.mapNotNull(com.zirakusa.reloj.data.Cities::byId).joinToString(", ") { it.name }
            else alarms.filter { it.id in ask.alarmIds }.joinToString(", ") { a -> "%02d:%02d".format(a.hour, a.minute) + a.label.let { if (it.isBlank()) "" else " $it" } }
        val text = context.getString(askText(ask.kind), ask.from, which)
        val confirm = action(context, R.string.confirm, ControlReceiver.CONFIRM, text = ask.id)
        val reject = action(context, R.string.reject, ControlReceiver.REJECT, text = ask.id)
        return builder(context, CONFIRM).setContentTitle(context.getString(R.string.confirm_title)).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open(context, MainActivity.TAB_ALARMS)).setTimeoutAfter(AskStore.TTL_MS)
            .addAction(confirm).addAction(reject).build()
    }

    fun askText(kind: AskKind) = when (kind) {
        AskKind.DELETE -> R.string.ask_delete
        AskKind.DISABLE -> R.string.ask_disable
        AskKind.SKIP -> R.string.ask_skip
        AskKind.DISMISS -> R.string.ask_dismiss
        AskKind.REMOVE_CITY -> R.string.ask_remove_city
    }

    private fun time(context: Context, at: ZonedDateTime): String = if (DateFormat.is24HourFormat(context)) "%02d:%02d".format(at.hour, at.minute)
        else "%d:%02d %s".format(Format.hour12(at.hour), at.minute, context.getString(if (at.hour < 12) R.string.am else R.string.pm))

    fun open(context: Context, tab: String): PendingIntent = PendingIntent.getActivity(context, tab.hashCode(),
        Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_TAB).putExtra(MainActivity.EXTRA_TAB, tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** A button handled by [ControlReceiver] (not exported: only these notifications reach it). Confirming needs an unlocked phone. */
    private fun action(context: Context, label: Int, what: String, id: Long = 0, at: Long = 0, text: String = ""): NotificationCompat.Action {
        val intent = Intent(context, ControlReceiver::class.java).setAction(what).putExtra(ControlReceiver.EXTRA_ID, id)
            .putExtra(ControlReceiver.EXTRA_AT, at).putExtra(ControlReceiver.EXTRA_ASK, text)
        val pending = PendingIntent.getBroadcast(context, (what + id + text).hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Action.Builder(0, context.getString(label), pending)
            .apply { if (what == ControlReceiver.CONFIRM && Build.VERSION.SDK_INT >= 31) setAuthenticationRequired(true) }.build()
    }
}
