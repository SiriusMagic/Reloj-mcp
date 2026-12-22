package com.zirakusa.reloj

import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.MapValues
import com.zirakusa.reloj.data.Orders
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.ui.AlarmOrder
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.TimerOrder
import com.zirakusa.reloj.ui.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

/** Android's «poner alarma / temporizador» from assistants and other apps (FAMILIA.md §10). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OrdersTest {
    @Test fun pureRules() {
        assertEquals(DayOfWeek.SUNDAY, Orders.day(1)); assertEquals(DayOfWeek.MONDAY, Orders.day(2)); assertEquals(DayOfWeek.SATURDAY, Orders.day(7)); assertNull(Orders.day(8))
        val a = Orders.alarm(7, 30, " Gimnasio ", listOf(2, 4), emptyList())!!
        assertFalse(a.existing)
        assertEquals("07:30", a.alarm.time); assertEquals("Gimnasio", a.alarm.label); assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), a.alarm.days)
        // The same alarm already there comes back untouched: still off, its snooze and skip kept.
        val old = Alarm(id = 4, hour = 7, minute = 30, enabled = false, label = "Gimnasio", days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            snoozedUntil = 99, snoozed = 1, skipAt = 77)
        assertEquals(Orders.Found(old, true), Orders.alarm(7, 30, "Gimnasio", listOf(2, 4), listOf(old)))
        assertNull(Orders.alarm(24, 0, null, null, emptyList())); assertNull(Orders.alarm(7, 60, null, null, emptyList()))
        assertEquals(600_000L, Orders.timer(600)); assertNull(Orders.timer(0)); assertNull(Orders.timer(25 * 3600))
    }

    private val now = ZonedDateTime.of(2026, 11, 21, 9, 0, 0, 0, ZoneId.of("America/Guayaquil"))

    /** Without «sin mostrar» the editor opens filled in; nothing is saved until «Guardar». */
    @Test fun withoutSkipUiOnlyOpensTheEditor() {
        val s = ClockState(MapValues(), clock = { now })
        assertEquals(AlarmOrder.OPENED, s.alarmFromOrder(7, 30, "Gimnasio", listOf(2), skipUi = false))
        assertEquals(Page.EDITOR, s.page); assertTrue(s.alarms.isEmpty())
        assertEquals("07:30", s.draft!!.time); assertEquals("Gimnasio", s.draft!!.label); assertEquals(setOf(DayOfWeek.MONDAY), s.draft!!.days)
        s.saveDraft()
        assertEquals(1, s.alarms.size)
        // The same order again opens that alarm, unchanged.
        assertEquals(AlarmOrder.OPENED, s.alarmFromOrder(7, 30, "Gimnasio", listOf(2), skipUi = false))
        assertEquals(s.alarms.single().id, s.draft!!.id); s.closeEditor(); assertEquals(1, s.alarms.size)
    }

    /** With «sin mostrar» a new alarm is saved; one already there is never switched on or changed. */
    @Test fun withSkipUiSavesNewButLeavesExisting() {
        val values = MapValues()
        val s = ClockState(values, clock = { now })
        assertEquals(AlarmOrder.SAVED, s.alarmFromOrder(7, 30, null, null, skipUi = true))
        val a = s.alarms.single(); assertTrue(a.enabled); assertEquals(Tab.ALARMS, s.tab); assertEquals(Page.MAIN, s.page)
        val snoozed = a.copy(enabled = false, snoozedUntil = 12345, snoozed = 1, skipAt = 777)
        AlarmStore(values).save(snoozed); s.reload()
        assertEquals(AlarmOrder.ALREADY, s.alarmFromOrder(7, 30, null, null, skipUi = true))
        assertEquals(snoozed, s.alarms.single())                                               // untouched, still off
        assertNull(s.alarmFromOrder(99, 0, null, null, skipUi = true))
    }

    /** «Poner temporizador» never replaces a running or paused timer. */
    @Test fun timerOrderNeverReplacesARunningOne() {
        val s = ClockState(MapValues(), clock = { now })
        assertEquals(TimerOrder.STARTED, s.timerFromOrder(600, "Huevos")); assertEquals(Tab.TIMER, s.tab); assertEquals("Huevos", s.timerName)
        val running = s.timer
        s.tab = Tab.ALARMS
        assertEquals(TimerOrder.BUSY, s.timerFromOrder(60, "Otro"))
        assertEquals(running, s.timer); assertEquals("Huevos", s.timerName); assertEquals(Tab.TIMER, s.tab)
        s.pauseTimer()
        assertEquals(TimerOrder.BUSY, s.timerFromOrder(60, null))
        s.resetTimer()
        assertEquals(TimerOrder.STARTED, s.timerFromOrder(60, null))
        assertEquals(TimerOrder.BAD, s.timerFromOrder(-5, null))
    }
}
