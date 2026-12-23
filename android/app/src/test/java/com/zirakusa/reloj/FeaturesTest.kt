package com.zirakusa.reloj

import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.AskKind
import com.zirakusa.reloj.data.AskState
import com.zirakusa.reloj.data.AskStore
import com.zirakusa.reloj.data.AsrRule
import com.zirakusa.reloj.data.Boot
import com.zirakusa.reloj.data.ButtonAction
import com.zirakusa.reloj.data.Buttons
import com.zirakusa.reloj.data.DreamLook
import com.zirakusa.reloj.data.Late
import com.zirakusa.reloj.data.Lists
import com.zirakusa.reloj.data.MapValues
import com.zirakusa.reloj.data.Prayer
import com.zirakusa.reloj.data.PrayerAlarm
import com.zirakusa.reloj.data.PrayerConfig
import com.zirakusa.reloj.data.PrayerMethod
import com.zirakusa.reloj.data.PrayerTimes
import com.zirakusa.reloj.data.Preset
import com.zirakusa.reloj.data.PresetIcon
import com.zirakusa.reloj.data.RingVolume
import com.zirakusa.reloj.data.Schedule
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.Stopwatch
import com.zirakusa.reloj.data.Upcoming
import com.zirakusa.reloj.data.WorldWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** The pure rules of 1.0.0: skipping, notices, start-up, buttons, lists, confirmations, prayer times, widgets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeaturesTest {
    private val zone = ZoneId.of("America/Guayaquil")
    private val now = ZonedDateTime.of(2026, 11, 21, 6, 36, 40, 0, zone)            // Saturday
    private val weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

    @Test fun skipNextSkipsOnlyOneRing() {
        val a = Alarm(id = 1, hour = 6, minute = 0, days = weekdays)
        val skipped = Schedule.skipNext(a, now)!!
        assertEquals(ZonedDateTime.of(2026, 11, 24, 6, 0, 0, 0, zone), Schedule.next(skipped, now))  // Monday skipped → Tuesday
        assertTrue(skipped.enabled)
        val once = Schedule.skipNext(Alarm(id = 2, hour = 7, minute = 0), now)!!
        assertFalse(once.enabled)                                                          // a one-off alarm goes off
        val snoozed = Alarm(id = 3, hour = 6, minute = 30, days = weekdays, snoozedUntil = now.plusMinutes(5).toInstant().toEpochMilli(), snoozed = 1)
        assertEquals(0L, Schedule.skipNext(snoozed, now)!!.snoozedUntil)
        assertNull(Schedule.skipNext(a.copy(enabled = false), now))
        assertEquals(0L, skipped.dismissed().skipAt)
        val later = skipped.copy(hour = 7)
        assertEquals(ZonedDateTime.of(2026, 11, 23, 7, 0, 0, 0, zone).toInstant().toEpochMilli(), Schedule.moveSkip(skipped, later, zone))
        assertEquals(skipped.skipAt, Schedule.moveSkip(skipped, skipped.copy(label = "x"), zone))
        // The skip survives saving.
        val store = AlarmStore(MapValues()); store.save(skipped)
        assertEquals(skipped.skipAt, store.get(1)!!.skipAt)
    }

    /** Only what ringing needs sits in the device-protected storage; older values move to the private one. */
    @Test fun privateValuesStayOutOfDeviceStorage() {
        val device = MapValues(); val private = MapValues()
        device.put("cities", "Madrid|Europe/Madrid"); device.put("prayer_config", "{}"); device.put("asks", "[]"); device.put("widget_7", "x")
        device.put("alarms", "[]"); device.put("rising", "1")
        val split = com.zirakusa.reloj.data.SplitValues(device, private)
        split.migrate(listOf("cities", "prayer_config", "asks", "widget_7", "alarms", "rising"))
        listOf("cities", "prayer_config", "asks", "widget_7").forEach { assertNull(it, device.get(it)); assertNotNull(it, private.get(it)) }
        assertEquals("[]", device.get("alarms")); assertEquals("1", device.get("rising")); assertNull(private.get("alarms"))
        val s = Settings(split)
        s.homeCity = "Quito|America/Guayaquil"; s.timerName = "Té"; s.stopwatch = Stopwatch(false, 0, 5, emptyList())
        assertNull(device.get("home_city")); assertNull(device.get("timer_name")); assertNull(device.get("stopwatch"))
        assertEquals("Quito|America/Guayaquil", s.homeCity)
        AlarmStore(split).save(Alarm(hour = 6, minute = 0)); assertNotNull(device.get("alarms")); assertNull(private.get("alarms"))
        AskStore(split).add(AskKind.DELETE, listOf(1), 0); assertEquals("[]", device.get("asks") ?: "[]")
        assertNotNull(private.get("asks"))
        // The phone's real files: «reloj» (device-protected) keeps no private key.
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val shared = com.zirakusa.reloj.data.SharedValues(app)
        shared.put("cities", "Tokio|Asia/Tokyo"); shared.put("ring_minutes", "5")
        val deviceFile = app.createDeviceProtectedStorageContext().getSharedPreferences("reloj", android.content.Context.MODE_PRIVATE)
        assertNull(deviceFile.getString("cities", null)); assertEquals("5", deviceFile.getString("ring_minutes", null))
        assertEquals("Tokio|Asia/Tokyo", app.getSharedPreferences("reloj_private", android.content.Context.MODE_PRIVATE).getString("cities", null))
        assertEquals("Tokio|Asia/Tokyo", shared.get("cities"))
    }

    /** An older version's device-protected file: after unlock, what ringing does not need moves to the private file. */
    @Test fun migratesOldValuesAfterUnlock() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val device = app.createDeviceProtectedStorageContext().getSharedPreferences("reloj", android.content.Context.MODE_PRIVATE)
        val private = app.getSharedPreferences("reloj_private", android.content.Context.MODE_PRIVATE)
        device.edit().putString("alarms", "[]").putString("ring_minutes", "5").putString("volume_keys", "stop").putString("upcoming", "30")
            .putString("theme", "LIGHT").putString("accent", "AZUL").putString("cities", "Madrid|Europe/Madrid").putString("prayer_config", "{}")
            .putString("timer_tone", "{}").putString("week_start", "MONDAY").putString("dream_night", "0").putString("asks", "[]")
            .putString("widget_3", "x").commit()
        val users = org.robolectric.Shadows.shadowOf(app.getSystemService(android.os.UserManager::class.java))
        users.setUserUnlocked(false)
        assertFalse(com.zirakusa.reloj.data.SharedValues.migrate(app))                   // locked: nothing moves
        assertEquals("LIGHT", device.getString("theme", null))
        users.setUserUnlocked(true)
        assertTrue(com.zirakusa.reloj.data.SharedValues.migrate(app))
        listOf("theme", "accent", "cities", "prayer_config", "timer_tone", "week_start", "dream_night", "asks", "widget_3").forEach {
            assertNull(it, device.getString(it, null)); assertNotNull(it, private.getString(it, null))
        }
        listOf("alarms", "ring_minutes", "volume_keys", "upcoming").forEach { assertNotNull(it, device.getString(it, null)); assertNull(it, private.getString(it, null)) }
        val s = Settings(com.zirakusa.reloj.data.SharedValues(app))
        assertEquals(DayOfWeek.MONDAY, s.weekStart); assertEquals(5, s.ringMinutes); assertEquals(ButtonAction.STOP, s.volumeKeys); assertEquals("LIGHT", s.theme)
    }

    /** A custom sound that cannot be opened (before the first unlock) rings with the phone's default alarm tone. */
    @Test fun customSoundFallsBackToDefaultTone() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val custom = com.zirakusa.reloj.data.Sound(com.zirakusa.reloj.data.SoundKind.CUSTOM, "file:///data/user/0/x/files/sounds/mia.mp3", "mia")
        val uri = Sounds.uri(app, custom)!!
        val default = Sounds.defaultUri(app)
        val tried = mutableListOf<android.net.Uri>()
        val opened = Player.firstOpen(uri, default) { u -> tried += u; if (u == default) "default" else null }
        assertEquals("default", opened); assertEquals(listOf(uri, default), tried)
        assertEquals("own", Player.firstOpen(uri, default) { u -> if (u == uri) "own" else null })
        // Neither opens: nothing to play.
        assertNull(Player.firstOpen(uri, default) { null })
        assertEquals(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI.scheme, default.scheme)
    }

    @Test fun upcomingNoticeWindow() {
        val next = now.plusMinutes(45)
        assertTrue(Upcoming.shows(next, now, 60)); assertFalse(Upcoming.shows(next, now, 30)); assertFalse(Upcoming.shows(next, now, 0))
        assertEquals(now.plusMinutes(15), Upcoming.wakeAt(next, now, 30)); assertNull(Upcoming.wakeAt(next, now, 60))
        assertTrue(Upcoming.orderMaySkip(now.plusHours(24), now)); assertFalse(Upcoming.orderMaySkip(now.plusHours(25), now))
    }

    @Test fun startUpAfterTheGap() {
        val t = now.toInstant().toEpochMilli()
        assertEquals(Late.RING, Boot.late(t - 9 * 60_000, t)); assertEquals(Late.MISSED, Boot.late(t - 11 * 60_000, t))
        assertEquals(Late.IGNORE, Boot.late(t - 13 * 3_600_000L, t)); assertEquals(Late.IGNORE, Boot.late(t + 1000, t)); assertEquals(Late.IGNORE, Boot.late(0, t))
        assertEquals(listOf(1L to 100L, 0L to 5L), Boot.decode(Boot.encode(listOf(1L to 100L, 0L to 5L))))
        assertEquals(listOf(1L to 0L, 2L to 0L), Boot.decode("1,2"))                        // the 0.8 format
        assertEquals(emptyList<Pair<Long, Long>>(), Boot.decode(null))
    }

    @Test fun buttonsAndVolume() {
        assertEquals(ButtonAction.SNOOZE, Buttons.resolve(ButtonAction.SNOOZE, timer = false, canSnooze = true))
        assertEquals(ButtonAction.STOP, Buttons.resolve(ButtonAction.SNOOZE, timer = false, canSnooze = false))
        assertEquals(ButtonAction.STOP, Buttons.resolve(ButtonAction.SNOOZE, timer = true, canSnooze = false))
        assertEquals(ButtonAction.NONE, Buttons.resolve(ButtonAction.NONE, timer = true, canSnooze = true))
        assertEquals(1f, RingVolume.at(5, rising = false, inCall = false)); assertEquals(0.125f, RingVolume.at(5, rising = false, inCall = true))
        assertEquals(0.15f, RingVolume.at(0, rising = true, inCall = false), 0.001f); assertEquals(1f, RingVolume.at(60, rising = true, inCall = false))
        val s = Settings(MapValues())
        assertEquals(ButtonAction.SNOOZE, s.volumeKeys); assertEquals(ButtonAction.NONE, s.powerKey); assertEquals(60, s.upcomingMinutes)
        s.volumeKeys = ButtonAction.STOP; s.upcomingMinutes = 7
        assertEquals(ButtonAction.STOP, s.volumeKeys); assertEquals(60, s.upcomingMinutes)
        assertFalse(s.prayersOn); assertNull(s.weekStart); assertTrue(s.dreamNight); assertFalse(s.dreamAnalog)
        s.weekStart = DayOfWeek.SATURDAY; assertEquals(DayOfWeek.SATURDAY, s.weekStart)
    }

    @Test fun listsLapsAndPresets() {
        assertEquals(listOf("b", "c", "a"), Lists.move(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("a", "b"), Lists.move(listOf("a", "b"), 0, 5))
        var w = Stopwatch().start(0)
        repeat(120) { w = w.lap(it * 1000L + 1000) }
        assertEquals(Stopwatch.MAX_LAPS, w.laps.size); assertFalse(w.canLap)
        val two = Stopwatch(false, 0, 32_340, listOf(12_000, 32_000))
        assertEquals("Vuelta 1\t00:12.00\t00:12.00\nVuelta 2\t00:20.00\t00:32.00", two.lapsText("Vuelta"))
        val list = Preset.parse(Preset.serialize(listOf(Preset("Té", 180_000, PresetIcon.FOOD))))
        assertEquals(PresetIcon.FOOD, list[0].icon)
        assertEquals(PresetIcon.TIMER, Preset.parse("""[{"name":"x","ms":5000}]""")[0].icon)   // older saves
        assertTrue(Preset.isDuplicate(list, " té ", 180_000)); assertFalse(Preset.isDuplicate(list, "Té", 120_000))
    }

    @Test fun confirmationsOnThePhone() {
        val kv = MapValues()
        val store = AlarmStore(kv)
        store.save(Alarm(hour = 6, minute = 0, days = weekdays)); store.save(Alarm(hour = 7, minute = 0))
        val asks = AskStore(kv)
        val t = now.toInstant().toEpochMilli()
        val a = asks.add(AskKind.DELETE, listOf(1, 2, 2), t, id = "c1")!!
        assertEquals(listOf(1L, 2L), a.alarmIds); assertEquals(store.list(), a.was); assertEquals(1, asks.waiting(t).size)
        assertEquals(emptyList<Long>(), AskStore.apply(a, store, now) { false })              // still waiting: nothing happens
        val done = asks.resolve("c1", true, t)!!
        assertNull(asks.resolve("c1", true, t))                                               // answered once
        assertEquals(listOf(1L, 2L), AskStore.apply(done, store, now) { false })
        assertTrue(store.list().isEmpty())
        asks.add(AskKind.SKIP, listOf(1), t, id = "c2")
        assertEquals(AskState.EXPIRED, asks.get("c2", t + AskStore.TTL_MS + 1)!!.state)
        assertNull(asks.resolve("c2", true, t + AskStore.TTL_MS + 1))
        // Only the last ones are kept; at most three wait and five are made every ten minutes.
        repeat(30) { i -> val at = t + (i + 1) * AskStore.WINDOW; asks.add(AskKind.DISABLE, listOf(1), at, id = "d$i"); asks.resolve("d$i", false, at) }
        assertEquals(AskStore.KEEP, asks.list(t + 31 * AskStore.WINDOW).size)
        store.restore(listOf(Alarm(id = 9, hour = 5, minute = 0))); assertEquals(9L, store.list().single().id)
        assertEquals(1, store.deleteAll(listOf(9, 10)))
    }

    @Test fun prayerTimesComputedOnThePhone() {
        val mecca = PrayerTimes.times(LocalDate.of(2026, 3, 20), 21.4225, 39.8262, ZoneId.of("Asia/Riyadh"), PrayerMethod.MAKKAH, AsrRule.STANDARD)
        fun min(p: Prayer) = mecca[p]!!.let { it.hour * 60 + it.minute }
        assertTrue("dhuhr ${mecca[Prayer.DHUHR]}", min(Prayer.DHUHR) in (12 * 60 + 25)..(12 * 60 + 31))
        assertTrue("sunrise ${mecca[Prayer.SUNRISE]}", min(Prayer.SUNRISE) in (6 * 60 + 25)..(6 * 60 + 33))
        assertTrue("maghrib ${mecca[Prayer.MAGHRIB]}", min(Prayer.MAGHRIB) in (18 * 60 + 28)..(18 * 60 + 37))
        assertEquals(90, min(Prayer.ISHA) - min(Prayer.MAGHRIB))                              // Umm al-Qura: 90 min after sunset
        assertTrue(min(Prayer.SUNRISE) - min(Prayer.FAJR) in 70..90)
        assertTrue(min(Prayer.ASR) in (15 * 60 + 40)..(15 * 60 + 58))
        val hanafi = PrayerTimes.times(LocalDate.of(2026, 3, 20), 21.4225, 39.8262, ZoneId.of("Asia/Riyadh"), PrayerMethod.MAKKAH, AsrRule.HANAFI)
        assertTrue(hanafi[Prayer.ASR]!!.isAfter(mecca[Prayer.ASR]))
        // Quito: 3.47° west of its zone's meridian (+14 min) and the equation of time in November (−14 min): noon near 12:00.
        val quito = PrayerTimes.times(LocalDate.of(2026, 11, 21), -0.18, -78.47, zone, PrayerMethod.MWL, AsrRule.STANDARD)
        assertTrue("${quito[Prayer.DHUHR]}", quito[Prayer.DHUHR]!!.toLocalTime().let { it.hour * 60 + it.minute } in (11 * 60 + 58)..(12 * 60 + 3))
        // Oslo in June: the sun never goes 18° down; the night-fraction rule still gives a time.
        val oslo = PrayerTimes.times(LocalDate.of(2026, 6, 21), 59.91, 10.75, ZoneId.of("Europe/Oslo"), PrayerMethod.MWL, AsrRule.STANDARD)
        assertNotNull(oslo[Prayer.FAJR]); assertNotNull(oslo[Prayer.ISHA])
        assertTrue(oslo[Prayer.FAJR]!!.isBefore(oslo[Prayer.SUNRISE]))
        val config = PrayerConfig("Quito", -0.18, -78.47, alarms = mapOf(Prayer.ASR to PrayerAlarm(true, -10)))
        val asr = PrayerTimes.nextAlarm(config, Prayer.ASR, now)!!
        assertEquals(quito[Prayer.ASR]!!.minusMinutes(10), asr)
        assertNull(PrayerTimes.nextAlarm(config, Prayer.FAJR, now)); assertNull(PrayerTimes.nextAlarm(PrayerConfig(), Prayer.ASR, now))
        assertEquals(Prayer.DHUHR, PrayerTimes.next(config, now)!!.first)
        assertEquals(config, PrayerConfig.parse(config.json().toString()))
        assertEquals(PrayerConfig(), PrayerConfig.parse("""{"lat": 200, "lon": 0}""").copy(longitude = null))
        val (d, m, y) = PrayerTimes.hijri(LocalDate.of(2026, 11, 21), 0)
        assertEquals(1448, y); assertTrue(m in 1..12 && d in 1..30)
        assertEquals(Duration.ofDays(1), Duration.ofDays(1))
    }

    @Test fun worldWidgetAndScreensaver() {
        assertEquals(listOf("Nueva York", "Londres", "Tokio"), WorldWidget.cities(emptyList()).map { it.name })
        assertEquals(listOf("Madrid", "Nueva York", "Londres"), WorldWidget.cities(listOf("Madrid|Europe/Madrid", "nada")).map { it.name })
        assertEquals("+5.5 h", WorldWidget.difference(330, "=")); assertEquals("-3 h", WorldWidget.difference(-180, "=")); assertEquals("=", WorldWidget.difference(0, "="))
        assertEquals(0.55f, DreamLook.of(true).alpha); assertEquals(1f, DreamLook.of(false).alpha)
        assertEquals(DreamLook.shift(0), DreamLook.shift(6)); assertEquals(0 to 0, DreamLook.shift(-6))
    }
}
