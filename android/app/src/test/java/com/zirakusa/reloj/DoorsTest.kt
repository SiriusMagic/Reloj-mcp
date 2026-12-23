package com.zirakusa.reloj

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import android.provider.AlarmClock
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.zirakusa.familia.hub.HubAsk
import com.zirakusa.familia.hub.HubIpc
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.AskKind
import com.zirakusa.reloj.data.AskState
import com.zirakusa.reloj.data.AskStore
import com.zirakusa.reloj.data.CountDown
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.Sound
import com.zirakusa.reloj.data.Vibration
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.RelojApp
import com.zirakusa.reloj.ui.Tab
import com.zirakusa.reloj.ui.screens.shown
import com.zirakusa.reloj.ui.theme.ClockTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZonedDateTime

/** Every door other apps can knock on, and every notification button they could press: none silences, deletes or answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")
class DoorsTest {
    @get:Rule val compose = createComposeRule()
    private val app = RuntimeEnvironment.getApplication()
    private val values = SharedValues(app)
    private val store = AlarmStore(values)
    private val soon = ZonedDateTime.now().plusMinutes(30)

    @Before fun ready() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Ringing.current = null; HubIpc.load(app); HubIpc.enable(false)
        store.save(Alarm(hour = soon.hour, minute = soon.minute, label = "Medicina"))
    }

    private fun direct(action: String?) = Intent(app, MainActivity::class.java).setAction(action)
    private fun door(action: String) = Intent(action).setComponent(ComponentName(app, MainActivity.DOOR))
    private fun hostile(i: Intent) = i.putExtra(AlarmClock.EXTRA_SKIP_UI, true).putExtra(AlarmClock.EXTRA_HOUR, 3).putExtra(AlarmClock.EXTRA_MINUTES, 7)
        .putExtra(AlarmClock.EXTRA_LENGTH, 60).putExtra(AlarmClock.EXTRA_MESSAGE, "x").putExtra("yes", true).putExtra("confirmed", true).putExtra("id", 1L)
    private fun open(i: Intent, then: (MainActivity) -> Unit = {}) =
        Robolectric.buildActivity(MainActivity::class.java, i).use { c -> c.create().start().resume(); shadowOf(Looper.getMainLooper()).idle(); then(c.get()) }
    private fun notices() = app.getSystemService(NotificationManager::class.java).let { shadowOf(it).allNotifications }

    private val orders = listOf(AlarmClock.ACTION_SET_ALARM, AlarmClock.ACTION_SET_TIMER, AlarmClock.ACTION_DISMISS_ALARM, AlarmClock.ACTION_SNOOZE_ALARM,
        AlarmClock.ACTION_SHOW_ALARMS, AlarmClock.ACTION_SHOW_TIMERS, MainActivity.ACTION_NEW_ALARM, MainActivity.ACTION_NEW_TIMER, MainActivity.ACTION_STOPWATCH,
        MainActivity.ACTION_WIDGET_CITIES, MainActivity.ACTION_TAB, MainActivity.ACTION_QUIET, "com.zirakusa.reloj.control.CONFIRM", "com.zirakusa.reloj.action.DISMISS", null)

    /** Sent straight to the screen, around the alias and its permission: nothing is saved, started, silenced or left waiting. */
    @Test fun ordersSentAroundTheDoorDoNothing() {
        val before = store.list()
        orders.forEach { order ->
            open(hostile(direct(order)).putExtra(MainActivity.EXTRA_KIND, "delete").putExtra(MainActivity.EXTRA_ALARM, 1L)) { assertFalse("$order", it.isFinishing); assertNull("$order", it.state.asks.shown) }
            assertEquals("$order", before, store.list()); assertTrue("$order", Settings(values).timer.idle)
            assertTrue("$order", AskStore(values).list(System.currentTimeMillis()).isEmpty()); assertFalse(HubIpc.enabled)
        }
        open(hostile(direct(AlarmClock.ACTION_SET_ALARM))) { assertEquals(Page.EDITOR, it.state.page); assertEquals("03:07", it.state.draft!!.time) }  // only the editor
    }

    /** Android's contract through its door: a new alarm and a timer are set; stopping only asks, and only the person answers. */
    @Test fun theStandardOrdersStillWork() {
        open(hostile(door(AlarmClock.ACTION_SET_ALARM))) { assertTrue(it.isFinishing) }
        assertEquals(2, store.list().size); assertTrue(store.list().first { it.time == "03:07" }.enabled)
        open(hostile(door(AlarmClock.ACTION_SET_TIMER))); assertTrue(Settings(values).timer.running)
        // From the recent apps the old order comes again: ignored.
        Settings(values).timer = CountDown()
        open(hostile(door(AlarmClock.ACTION_SET_TIMER)).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)); assertTrue(Settings(values).timer.idle)
        val before = store.list()
        open(hostile(door(AlarmClock.ACTION_DISMISS_ALARM))) { a ->
            val ask = a.state.asks.shown!!; assertEquals("Otra app", ask.from); assertEquals(before, store.list())
            a.state.answer(ask, false); assertEquals(before, store.list())
        }
        open(hostile(door(AlarmClock.ACTION_SNOOZE_ALARM))) { assertNull(it.state.asks.shown) }
        repeat(8) { n -> store.save(store.list().first { it.label == "Medicina" }.copy(snoozedUntil = System.currentTimeMillis() + 60_000 + n)); open(door(AlarmClock.ACTION_DISMISS_ALARM)) }
        assertEquals(AskStore.PENDING, AskStore(values).waiting(System.currentTimeMillis()).size)
        Ringing.current = RingInfo(1, "Medicina", 6, 0, true, 10, Sound.DEFAULT, Vibration.STANDARD)
        listOf(AlarmClock.ACTION_DISMISS_ALARM, AlarmClock.ACTION_SNOOZE_ALARM).forEach { open(door(it)); assertNotNull(Ringing.current) }   // only its screen
        assertEquals(RingActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className)
    }

    @Test fun aRequestOpensAndNothingElse() {
        val ask = AskStore(values).add(AskKind.DELETE, listOf(1), System.currentTimeMillis())!!
        open(hostile(direct(null)).putExtra(MainActivity.ASK, ask.id)) { assertEquals(ask, it.state.asks.shown) }
        listOf("nadie", "").forEach { id -> open(hostile(direct(null)).putExtra(MainActivity.ASK, id)) { assertNull(it.state.asks.shown) } }
        open(direct(null).putExtra(HubAsk.OPEN, true).putExtra("enable", true)) { assertEquals(Page.SETTINGS, it.state.page); assertTrue(it.state.openHub) }
        assertFalse(HubIpc.enabled); assertEquals(1, store.list().size); assertEquals(AskState.WAITING, AskStore(values).get(ask.id, System.currentTimeMillis())!!.state)
    }

    /** An app with access to the notifications presses everything it finds: no alarm is silenced, nothing is confirmed or erased. */
    @Test fun pressingEveryNotificationButtonHarmsNothing() {
        store.save(Alarm(hour = soon.hour, minute = soon.minute, label = "Pospuesta 482913", snoozedUntil = System.currentTimeMillis() + 300_000, snoozed = 1))
        Settings(values).apply { timer = CountDown.start(600_000, System.currentTimeMillis()); stopwatch = stopwatch.start(1).lap(5_000).pause(9_000) }
        AskStore(values).add(AskKind.DELETE, listOf(1), System.currentTimeMillis()); AskStore(values).add(AskKind.DISABLE, listOf(2), System.currentTimeMillis())
        Notices.refresh(app)
        val before = store.list(); val all = notices(); assertTrue("${all.size}", all.size >= 6)
        all.forEach { n -> (n.actions.orEmpty().map { it.actionIntent } + n.contentIntent).forEach { p ->
            val s = shadowOf(p); assertTrue(s.isImmutable)
            if (s.isActivity) open(s.savedIntent) else ControlReceiver().onReceive(app, s.savedIntent)
        } }
        assertEquals(before, store.list()); assertFalse(Settings(values).timer.idle); assertEquals(1, Settings(values).stopwatch.laps.size)
        assertEquals(2, AskStore(values).waiting(System.currentTimeMillis()).size)
        // Arka's: no button at all, nor what was asked.
        val asks = all.filter { it.channelId == Notices.CONFIRM }; assertEquals(2, asks.size)
        asks.forEach { n -> assertTrue(n.actions.isNullOrEmpty()); assertNull(n.fullScreenIntent)
            val words = n.extras.keySet().joinToString { @Suppress("DEPRECATION") n.extras.get(it).toString() }; assertFalse(words, words.contains("Medicina") || words.contains("482913")) }
        listOf("SKIP", "DISMISS", "CONFIRM", "REJECT", "TIMER_CANCEL", "SW_RESET").forEach { ControlReceiver().onReceive(app, Intent("com.zirakusa.reloj.control.$it").putExtra("id", 1L)) }
        assertEquals(before, store.list()); assertFalse(Settings(values).timer.idle)
    }

    /** The ringing notification opens the ringing screen; it neither stops nor snoozes. */
    @Test fun theRingingNotificationOnlyOpensItsScreen() {
        val c = Robolectric.buildService(RingService::class.java, RingService.intent(app, RingService.ACTION_RING, 1)).create().startCommand(0, 1)
        val n: Notification = shadowOf(c.get()).lastForegroundNotification
        (n.actions.map { it.actionIntent } + n.contentIntent).forEach { val s = shadowOf(it); assertTrue(s.isActivity); assertEquals(RingActivity::class.java.name, s.savedIntent.component!!.className) }
        assertNotNull(Ringing.current); assertTrue(store.get(1)!!.enabled); c.destroy()
    }

    /** «Saltar la próxima» from the notification: the question, and the person's tap does it once. */
    @Test fun theOwnButtonAsksInReloj() {
        val state = ClockState(values); compose.setContent { ClockTheme(state.themeMode, state.accent) { RelojApp(state, ticking = false) } }
        val at = state.nextOf(state.alarms.single())!!.toInstant().toEpochMilli()
        state.asks.own(AskKind.SKIP, 1, at + 1); assertNull(state.asks.shown); state.asks.own(AskKind.DELETE, 1, at); assertNull(state.asks.shown)
        state.asks.own(AskKind.DISMISS, 1, 0); assertNull(state.asks.shown)
        state.asks.own(AskKind.SKIP, 1, at); compose.waitForIdle()
        compose.onNodeWithText("No se repite, así que quedará apagada.").assertExists()
        assertTrue(store.get(1)!!.enabled); compose.onNodeWithText("Confirmar").performClick(); compose.waitForIdle(); assertFalse(store.get(1)!!.enabled); assertNull(state.asks.shown)
    }

    /** Coming from 1.0.0 with the switch on: off, and said once. */
    @Test fun theUpdateTurnsItOffAndSaysItOnce() {
        app.getSharedPreferences("hub_ipc", 0).edit().clear().putBoolean("enabled", true).commit()
        HubIpc.javaClass.getDeclaredField("prefs").apply { isAccessible = true }.set(HubIpc, null)
        HubIpc.load(app); assertFalse(HubIpc.enabled); assertNotNull(HubIpc.notice)
        val state = ClockState(values); compose.setContent { ClockTheme(state.themeMode, state.accent) { RelojApp(state, ticking = false) } }
        compose.onNodeWithText("Entendido").performClick(); compose.waitForIdle(); assertNull(HubIpc.notice)
        state.openHub = true; state.page = Page.SETTINGS; compose.waitForIdle()
        compose.onNodeWithText("Solo tú puedes encenderlo", substring = true).assertExists(); assertFalse(HubIpc.enabled); assertEquals(Tab.ALARMS, state.tab)
    }

    @Test fun aNameCannotDressUpTheQuestion() = assertEquals("Gym · Desactivada", shown("Gym\n · \u202EDesac\u200Btivada\u2066"))
}
