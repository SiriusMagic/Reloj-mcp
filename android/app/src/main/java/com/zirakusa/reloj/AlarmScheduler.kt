package com.zirakusa.reloj

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.Boot
import com.zirakusa.reloj.data.CountDown
import com.zirakusa.reloj.data.Holidays
import com.zirakusa.reloj.data.Late
import com.zirakusa.reloj.data.Prayer
import com.zirakusa.reloj.data.PrayerTimes
import com.zirakusa.reloj.data.Schedule
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.Upcoming
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Hands Android the next ring of every alarm (as an alarm clock, so it shows in the status bar and wakes the phone in
 * Doze), the end of the running timer, the prayer alarms and the moment the upcoming-alarm notice must show. Called after
 * every change, at boot (also before the first unlock) and when the clock or zone changes. Then it redraws the
 * notifications and the widgets.
 */
object AlarmScheduler {
    const val ACTION_FIRE = "com.zirakusa.reloj.action.FIRE"
    const val ACTION_UPCOMING = "com.zirakusa.reloj.action.UPCOMING"
    const val EXTRA_ID = "id"
    /** The timer's id (alarms start at 1). */
    const val TIMER = 0L
    /** Prayer alarms: this base plus the prayer's position. */
    private const val PRAYER_BASE = 900_000_000L

    fun prayerId(p: Prayer) = PRAYER_BASE + p.ordinal
    fun prayerOf(id: Long): Prayer? = if (id >= PRAYER_BASE) Prayer.entries.getOrNull((id - PRAYER_BASE).toInt()) else null

    @Synchronized fun sync(context: Context) {
        val app = context.applicationContext
        val values = SharedValues(app)
        val settings = Settings(values)
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        val now = ZonedDateTime.now()
        val holiday: (LocalDate) -> Boolean = if (settings.skipHolidays) Holidays::isEcuador else { _ -> false }
        val before = Boot.decode(values.get(SCHEDULED)).map { it.first }
        val alarms = AlarmStore(values).list()
        val planned = alarms.mapNotNull { a -> Schedule.next(a, now, holiday)?.let { a.id to it.toInstant().toEpochMilli() } }
        val prayers = if (!settings.prayersOn) emptyList() else Prayer.entries.mapNotNull { p ->
            PrayerTimes.nextAlarm(settings.prayers, p, now)?.let { prayerId(p) to it.toInstant().toEpochMilli() }
        }
        val all = planned + prayers
        (before - all.map { it.first }.toSet()).forEach { manager.cancel(fire(app, it)) }
        all.forEach { (id, at) -> set(app, manager, id, at) }
        values.put(SCHEDULED, Boot.encode(all))
        val timer = settings.timer
        if (timer.running) set(app, manager, TIMER, timer.endsAt) else manager.cancel(fire(app, TIMER))
        // Wake up when the next «Aviso de próxima alarma» must show (a few minutes late is fine: inexact).
        val wake = alarms.mapNotNull { a -> Schedule.next(a, now, holiday)?.let { Upcoming.wakeAt(it, now, settings.upcomingMinutes) } }.minOrNull()
        val upcoming = PendingIntent.getBroadcast(app, UPCOMING_CODE, Intent(app, AlarmReceiver::class.java).setAction(ACTION_UPCOMING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (wake == null) manager.cancel(upcoming) else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wake.toInstant().toEpochMilli(), upcoming)
        runCatching { Notices.refresh(app, now) }
        runCatching { Widgets.refresh(app) }
    }

    /**
     * After a restart (or before the first unlock): an alarm due up to 10 minutes ago still rings now; one due up to 12
     * hours ago is a missed alarm, with its notice. A timer that ended meanwhile is said as missed.
     */
    fun boot(context: Context) {
        val values = SharedValues(context)
        val store = AlarmStore(values)
        val now = System.currentTimeMillis()
        Boot.decode(values.get(SCHEDULED)).forEach { (id, at) ->
            if (id == TIMER || prayerOf(id) != null) return@forEach
            if (Ringing.current?.id == id) return@forEach // already ringing (the second start-up broadcast, after unlocking)
            val a = store.get(id)?.takeIf { it.enabled } ?: return@forEach
            when (Boot.late(at, now)) {
                Late.RING -> store.save(a.copy(snoozedUntil = now + 3_000))
                Late.MISSED -> { store.save(if (a.repeats) a.copy(missedAt = at, snoozedUntil = 0, snoozed = 0) else a.dismissed().copy(missedAt = at)); Notices.missed(context, a, at) }
                Late.IGNORE -> Unit
            }
        }
        val settings = Settings(values)
        val timer = settings.timer
        if (timer.running && timer.endsAt < now - 60_000) {
            Notices.timerMissed(context, settings.timerName)
            settings.timer = CountDown(); settings.timerName = ""
        }
        sync(context)
    }

    private fun set(context: Context, manager: AlarmManager, id: Long, at: Long) {
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        val pending = fire(context, id)
        if (!exact) { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending); return }
        val show = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        if (id == TIMER || prayerOf(id) != null) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        else manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pending)
    }

    private fun fire(context: Context, id: Long) = PendingIntent.getBroadcast(context, id.toInt(),
        Intent(context, AlarmReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private const val SCHEDULED = "scheduled"
    private const val UPCOMING_CODE = 1_999_999_999
}

/**
 * An alarm or the timer is due: ring. Time for the upcoming notice: show it. The phone started (also before the first
 * unlock: this receiver is direct-boot aware) or the clock changed: plan again. Not exported: only Android's own system
 * broadcasts and this app's alarms reach it.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmScheduler.ACTION_FIRE -> {
                val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1)
                if (id >= 0) ContextCompat.startForegroundService(context, RingService.intent(context, RingService.ACTION_RING, id))
            }
            AlarmScheduler.ACTION_UPCOMING -> Notices.refresh(context)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED -> AlarmScheduler.boot(context)
            else -> AlarmScheduler.sync(context)
        }
    }
}
