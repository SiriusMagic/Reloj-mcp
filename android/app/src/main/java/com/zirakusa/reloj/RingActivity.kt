package com.zirakusa.reloj

import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.zirakusa.reloj.data.ButtonAction
import com.zirakusa.reloj.data.Buttons
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.ui.screens.RingScreen
import com.zirakusa.reloj.ui.theme.Accent
import com.zirakusa.reloj.ui.theme.ClockTheme
import com.zirakusa.reloj.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import com.zirakusa.familia.FamiliaQuiet

/**
 * The ringing alarm or finished timer, over the lock screen and with the screen on (also before the first unlock after a
 * restart: direct-boot aware). Closes when it stops (here or elsewhere). The volume, camera and headset buttons snooze or
 * stop it as Ajustes › Botones de volumen says. [FamiliaQuiet]: never «Agitar para reportar» here, a sleepy shake must
 * not hide «Detener».
 */
class RingActivity : ComponentActivity(), FamiliaQuiet {
    private val settings by lazy { com.zirakusa.reloj.data.Settings(SharedValues(this)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val mode = settings.theme?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.BLACK
        val accent = settings.accent?.let { runCatching { Accent.valueOf(it) }.getOrNull() } ?: Accent.NARANJA
        val h24 = DateFormat.is24HourFormat(this)
        setContent {
            ClockTheme(mode, accent) {
                val info = Ringing.current
                var now by remember { mutableStateOf(ZonedDateTime.now()) }
                LaunchedEffect(Unit) { while (true) { now = ZonedDateTime.now(); delay(250) } }
                LaunchedEffect(info) { if (info == null) { delay(300); if (Ringing.current == null) finish() } }
                BackHandler {} // the alarm is stopped with its buttons, not by going back
                if (info != null) RingScreen(info, now, h24,
                    onSnooze = { send(RingService.ACTION_SNOOZE, info.id) },
                    onStop = { send(RingService.ACTION_DISMISS, info.id) },
                    onPlusMinute = { send(RingService.ACTION_PLUS_MINUTE, info.id) },
                    onRepeat = { send(RingService.ACTION_REPEAT, info.id) })
            }
        }
    }

    private fun send(action: String, id: Long) { startService(RingService.intent(this, action, id)) }

    /** Volume, camera and headset buttons: snooze, stop or nothing (Ajustes); the timer stops. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = buttonAction(keyCode) != null || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val action = buttonAction(keyCode) ?: return super.onKeyUp(keyCode, event)
        val info = Ringing.current ?: return true
        send(if (action == ButtonAction.SNOOZE) RingService.ACTION_SNOOZE else RingService.ACTION_DISMISS, info.id)
        return true
    }

    /** What a button does now, or null when it keeps its usual job (Ajustes › Botones de volumen: «Nada»). */
    private fun buttonAction(keyCode: Int): ButtonAction? {
        if (keyCode !in KEYS) return null
        val info = Ringing.current ?: return null
        return Buttons.resolve(settings.volumeKeys, info.timer || info.prayer, info.canSnooze).takeIf { it != ButtonAction.NONE }
    }

    private companion object {
        val KEYS = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_FOCUS, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }
}
