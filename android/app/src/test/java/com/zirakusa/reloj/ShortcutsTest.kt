package com.zirakusa.reloj

import android.content.Intent
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.ui.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The icon's «Cronómetro» shortcut (an exported action) only opens the tab: no other app can start or pause it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShortcutsTest {
    @Test fun stopwatchActionOnlyOpensTheTab() {
        val app = RuntimeEnvironment.getApplication()
        val intent = Intent(MainActivity.ACTION_STOPWATCH).setClass(app, MainActivity::class.java)
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        val activity = controller.get()
        assertEquals(Tab.STOPWATCH, activity.state.tab)
        assertTrue(Settings(SharedValues(app)).stopwatch.idle)
        activity.state.tab = Tab.ALARMS
        controller.newIntent(Intent(MainActivity.ACTION_STOPWATCH))
        assertEquals(Tab.STOPWATCH, activity.state.tab)
        assertTrue(Settings(SharedValues(app)).stopwatch.idle); assertTrue(!activity.state.stopwatch.running)
    }
}
