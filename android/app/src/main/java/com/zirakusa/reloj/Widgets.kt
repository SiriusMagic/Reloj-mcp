package com.zirakusa.reloj

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.Cities
import com.zirakusa.reloj.data.City
import com.zirakusa.reloj.data.Format
import com.zirakusa.reloj.data.Holidays
import com.zirakusa.reloj.data.Schedule
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.WorldWidget
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Reloj's home-screen widgets. The clocks are Android's TextClock and Chronometer, so they move by themselves; what they
 * cannot know (the next alarm, the cities, the timer's state) is drawn again by [refresh] after every change.
 */
object Widgets {
    fun refresh(context: Context) {
        val m = AppWidgetManager.getInstance(context) ?: return
        fun ids(c: Class<*>) = m.getAppWidgetIds(ComponentName(context, c))
        ids(ClockWidget::class.java).forEach { m.updateAppWidget(it, clock(context)) }
        ids(DualWidget::class.java).forEach { m.updateAppWidget(it, dual(context)) }
        ids(WorldClockWidget::class.java).forEach { m.updateAppWidget(it, world(context, it)) }
        ids(AlarmWidget::class.java).forEach { m.updateAppWidget(it, alarm(context)) }
        ids(TimerWidget::class.java).forEach { m.updateAppWidget(it, timer(context)) }
    }

    private fun open(context: Context, tab: String) = Notices.open(context, tab)

    /** «Lun 6:00 · Etiqueta», or «Ninguna alarma activa». */
    fun nextAlarmText(context: Context): Pair<String, String>? {
        val values = SharedValues(context)
        val settings = Settings(values)
        val now = ZonedDateTime.now()
        val (a, at) = Schedule.soonest(AlarmStore(values).list(), now, if (settings.skipHolidays) Holidays::isEcuador else { _ -> false }) ?: return null
        val locale = context.resources.configuration.locales[0]
        val day = DateTimeFormatter.ofPattern("EEE", locale).format(at).replace(".", "").replaceFirstChar { it.titlecase(locale) }
        val time = if (DateFormat.is24HourFormat(context)) "%02d:%02d".format(at.hour, at.minute)
            else "%d:%02d %s".format(Format.hour12(at.hour), at.minute, context.getString(if (at.hour < 12) R.string.am else R.string.pm))
        return "$day $time" to a.label
    }

    private fun clock(context: Context) = RemoteViews(context.packageName, R.layout.widget_clock).apply {
        val next = nextAlarmText(context)
        setTextViewText(R.id.clock_alarm, next?.let { (t, l) -> listOf(t, l).filter { it.isNotBlank() }.joinToString(" · ") } ?: context.getString(R.string.summary_empty))
        setOnClickPendingIntent(R.id.clock_time, open(context, MainActivity.TAB_WORLD))
        setOnClickPendingIntent(R.id.widget_root, open(context, MainActivity.TAB_ALARMS))
    }

    private fun dual(context: Context) = RemoteViews(context.packageName, R.layout.widget_dual).apply {
        val settings = Settings(SharedValues(context))
        val home = settings.homeCity?.let(Cities::byId) ?: settings.cities.firstOrNull()?.let(Cities::byId)
        if (home == null) {
            setViewVisibility(R.id.dual_other, View.GONE); setViewVisibility(R.id.dual_hint, View.VISIBLE)
        } else {
            setViewVisibility(R.id.dual_other, View.VISIBLE); setViewVisibility(R.id.dual_hint, View.GONE)
            setTextViewText(R.id.dual_city, home.name)
            setString(R.id.dual_time_city, "setTimeZone", home.zone); setString(R.id.dual_date_city, "setTimeZone", home.zone)
        }
        setOnClickPendingIntent(R.id.widget_root, open(context, MainActivity.TAB_WORLD))
    }

    private fun world(context: Context, widget: Int) = RemoteViews(context.packageName, R.layout.widget_world).apply {
        val cities = WorldWidget.cities(Settings(SharedValues(context)).widgetCities(widget))
        val rows = listOf(Triple(R.id.world_city0, R.id.world_time0, R.id.world_diff0), Triple(R.id.world_city1, R.id.world_time1, R.id.world_diff1),
            Triple(R.id.world_city2, R.id.world_time2, R.id.world_diff2))
        val now = ZonedDateTime.now()
        rows.forEachIndexed { i, (name, time, diff) ->
            val city: City = cities.getOrNull(i) ?: return@forEachIndexed
            setTextViewText(name, city.name)
            setString(time, "setTimeZone", city.zone)
            val minutes = (now.withZoneSameInstant(ZoneId.of(city.zone)).offset.totalSeconds - now.offset.totalSeconds) / 60
            setTextViewText(diff, WorldWidget.difference(minutes, context.getString(R.string.same_time)))
        }
        val edit = PendingIntent.getActivity(context, 5000 + widget, Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_WIDGET_CITIES)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        setOnClickPendingIntent(R.id.widget_root, edit)
    }

    private fun alarm(context: Context) = RemoteViews(context.packageName, R.layout.widget_alarm).apply {
        val next = nextAlarmText(context)
        setTextViewText(R.id.alarm_time, next?.first ?: context.getString(R.string.widget_no_alarm))
        setTextViewText(R.id.alarm_label, next?.second?.ifBlank { context.getString(R.string.alarm) } ?: "")
        setOnClickPendingIntent(R.id.widget_root, open(context, MainActivity.TAB_ALARMS))
    }

    private fun timer(context: Context) = RemoteViews(context.packageName, R.layout.widget_timer).apply {
        val settings = Settings(SharedValues(context))
        val now = System.currentTimeMillis()
        val t = settings.timer
        setTextViewText(R.id.timer_title, settings.timerName.ifBlank { context.getString(R.string.tab_timer) })
        setViewVisibility(R.id.timer_count, if (t.idle) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.timer_idle, if (t.idle) View.VISIBLE else View.GONE)
        if (!t.idle) {
            setChronometer(R.id.timer_count, SystemClock.elapsedRealtime() + t.left(now), null, t.running)
            setChronometerCountDown(R.id.timer_count, true)
        }
        val w = settings.stopwatch
        setViewVisibility(R.id.watch_count, if (w.idle) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.watch_idle, if (w.idle) View.VISIBLE else View.GONE)
        if (!w.idle) setChronometer(R.id.watch_count, SystemClock.elapsedRealtime() - w.elapsed(now), null, w.running)
        setOnClickPendingIntent(R.id.timer_box, open(context, MainActivity.TAB_TIMER))
        setOnClickPendingIntent(R.id.watch_box, open(context, MainActivity.TAB_STOPWATCH))
    }
}

/** Every widget draws itself the same way: [Widgets.refresh]. Only Android's widget host calls these. */
abstract class RelojWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)
}

class ClockWidget : RelojWidget()
class DualWidget : RelojWidget()
class AlarmWidget : RelojWidget()
class TimerWidget : RelojWidget()
class WorldClockWidget : RelojWidget() {
    override fun onDeleted(context: Context, ids: IntArray) {
        val settings = Settings(SharedValues(context))
        ids.forEach { settings.setWidgetCities(it, null) }
    }
}
