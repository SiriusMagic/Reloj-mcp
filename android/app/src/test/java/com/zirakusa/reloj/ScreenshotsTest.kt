package com.zirakusa.reloj

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.Cities
import com.zirakusa.reloj.data.MapValues
import com.zirakusa.reloj.data.Sound
import com.zirakusa.reloj.data.SoundAdd
import com.zirakusa.reloj.data.SoundKind
import com.zirakusa.reloj.ui.AppActions
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.EditorPage
import com.zirakusa.reloj.ui.Issue
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.RelojApp
import com.zirakusa.reloj.ui.SoundSource
import com.zirakusa.reloj.ui.Tab
import com.zirakusa.reloj.ui.screens.RingScreen
import com.zirakusa.reloj.ui.theme.Accent
import com.zirakusa.reloj.ui.theme.ClockTheme
import com.zirakusa.reloj.ui.theme.ThemeMode
import com.zirakusa.reloj.data.Vibration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotsTest {
    @get:Rule val compose = createComposeRule()
    private val zone = ZoneId.of("America/Guayaquil")
    private var now = ZonedDateTime.of(2026, 11, 21, 6, 36, 40, 0, zone)
    private val values = MapValues()
    private val state by lazy { ClockState(values, clock = { now }) }
    private var picked = 0
    private val tones = object : SoundSource {
        override fun system() = listOf("Amanecer", "Campanas", "Cristal").map { Sound(SoundKind.SYSTEM, "content://tones/$it", it) }
        override fun custom() = listOf(Sound(SoundKind.CUSTOM, "file:///sounds/Mi canción.mp3", "Mi canción"))
        override fun defaultName() = "Amanecer"
    }
    private val actions = AppActions(sounds = tones, addSound = { picked++ })

    private fun shot(name: String) { compose.waitForIdle(); onView(isRoot()).captureRoboImage("build/screenshots/reloj-$name.png") }
    private fun show() = compose.setContent { ClockTheme(state.themeMode, state.accent) { RelojApp(state, actions, ticking = false) } }

    private fun seed() {
        val store = AlarmStore(values)
        val weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        store.save(Alarm(hour = 6, minute = 2, days = weekdays))
        store.save(Alarm(hour = 6, minute = 23, days = DayOfWeek.entries.toSet()))
        store.save(Alarm(hour = 6, minute = 30, enabled = false))
        store.save(Alarm(hour = 13, minute = 30, days = DayOfWeek.entries.toSet(), label = "Almuerzo"))
        state.reload()
    }

    /** «Estados y errores»: no alarms says what to do, with its button; a sound file it cannot use and a 0 s timer are said in place. */
    @Test fun emptyAndInlineErrors() {
        val failing = AppActions(sounds = tones, addSound = { it(SoundAdd.Failed) })
        compose.setContent { ClockTheme(state.themeMode, state.accent) { RelojApp(state, failing, ticking = false) } }
        compose.onNodeWithText("Aún no hay alarmas").assertExists()
        shot("alarms-empty")
        compose.onNodeWithText("Agregar alarma").performClick()
        assertEquals(Page.EDITOR, state.page)
        compose.onNodeWithText("Sonido de la alarma").performClick()
        compose.onNodeWithText("Añadir nuevo").performClick()
        compose.onNodeWithText("No se pudo usar ese archivo (¿es un audio de menos de 50 MB?).").assertExists()
        shot("sound-failed")
        state.closeEditor(); state.tab = Tab.TIMER; state.changeLastTimer(0)
        compose.onNodeWithText("Elige al menos 1 segundo.").assertExists()
    }

    @Test fun alarmsAndEditor() {
        seed(); show()
        compose.onNodeWithText("lun a vie. La alarma sonará en 1 día").assertExists()
        compose.onNodeWithText("Todos los días. La alarma sonará en 23 horas y 47 minutos").assertExists()
        compose.onNodeWithText("Almuerzo. Todos los días. La alarma sonará en 6 horas y 54 minutos").assertExists()
        shot("alarms")
        state.issue = Issue.NOTIFICATIONS
        shot("alarms-issue")
        state.issue = null

        compose.onNodeWithContentDescription("Agregar alarma").performClick()
        compose.onNodeWithText("Agregar alarma").assertExists()
        compose.onNodeWithText("Una vez").assertExists()
        shot("editor")
        compose.onNodeWithText("Repetir").performClick()
        compose.onNodeWithText("miércoles").performClick(); compose.onNodeWithText("sábado").performClick()
        assertEquals(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY), state.draft!!.days)
        shot("repeat")
        state.editorPage = EditorPage.MAIN
        compose.onNodeWithText("mié, sáb").assertExists()
        compose.onNodeWithText("Sonido de la alarma").performClick()
        compose.onNodeWithText("Predeterminado (Amanecer)").assertExists()
        shot("sound")
        compose.onNodeWithText("Añadir nuevo").performClick()
        assertEquals(1, picked)
        compose.onNodeWithText("Cristal").performClick()
        state.editorPage = EditorPage.VIBRATION
        compose.onNodeWithText("Vals").performClick()
        shot("vibration")
        state.editorPage = EditorPage.SNOOZE
        compose.onNodeWithText("5 min").performClick()
        shot("snooze")
        state.editorPage = EditorPage.MAIN
        compose.onNodeWithText("Sonar en fecha específica").performClick()
        assertEquals(LocalDate.of(2026, 11, 22), state.draft!!.date)
        shot("editor-date")
        compose.onNodeWithText("Guardar").performClick()
        val saved = state.alarms.first { it.vibration == Vibration.WALTZ }
        assertEquals("Cristal", saved.sound.name); assertEquals(5, saved.snoozeMinutes); assertEquals(5, state.alarms.size)
    }

    @Test fun worldClockAndCities() {
        state.tab = Tab.WORLD
        state.addCity(Cities.find("Madrid")!!); state.addCity(Cities.find("Tokio")!!)
        show()
        compose.onNodeWithText("Hoy, +6 h").assertExists()
        compose.onNodeWithText("Hoy, +14 h").assertExists()
        shot("world")
        compose.onNodeWithContentDescription("6:36").performClick()
        compose.onNodeWithText("6:36:40").assertExists()
        assertEquals(false, state.analog)
        shot("world-digital")
        state.page = Page.CITIES
        compose.onNodeWithText("Seleccionar ciudad").assertExists()
        shot("cities")
        compose.onNodeWithText("Abu Dabi").performClick()
        assertEquals(3, state.cities.size)
    }

    @Test fun timerAndStopwatch() {
        state.tab = Tab.TIMER
        show()
        compose.onNodeWithText("Reunión").assertExists()
        compose.onNodeWithText("00:20:00").assertExists()
        shot("timer")
        compose.onNodeWithText("Sueño").performClick()
        assertTrue(state.timer.running)
        now = now.plusMinutes(4); state.tick()
        compose.onNodeWithText("06:00").assertExists()
        compose.onNodeWithText("Sonará a las 6:46 a. m.").assertExists()
        shot("timer-running")
        state.page = Page.TIMER_EDITOR
        compose.onNodeWithText("Nombre del temporizador").assertExists()
        shot("timer-add")
        state.page = Page.MAIN

        state.tab = Tab.STOPWATCH
        compose.onNodeWithText("00:00.00").assertExists()
        compose.onNodeWithContentDescription("Iniciar").performClick()
        now = now.plusSeconds(12); state.tick(); state.lap()
        now = now.plusSeconds(20); state.tick(); state.lap()
        now = now.plusNanos(340_000_000); state.tick()
        compose.onNodeWithText("00:32.34").assertExists()
        compose.onNodeWithText("Vuelta 2").assertExists()
        shot("stopwatch")
    }

    @Test fun settingsMcpRingingAndThemes() {
        show()
        state.page = Page.SETTINGS
        compose.onNodeWithText("Días festivos (Ecuador)").performClick()
        assertTrue(state.skipHolidays)
        compose.onNodeWithText("Conexión IPC con Gateway Hub").assertExists()
        shot("settings")
        // The family's settings from Stone (module familia).
        listOf("Pantalla inmersiva", "Idioma", "Opiniones y sugerencias", "Sobre Reloj").forEach { compose.onNodeWithText(it).performScrollTo().assertExists() }
        shot("mcp")
        compose.onNodeWithText("Temas y personalización").performScrollTo().performClick()
        compose.onNodeWithText("Restablecer personalización").performScrollTo().assertExists()
        shot("settings-look")
        compose.onNodeWithContentDescription("Atrás").performScrollTo().performClick()
        state.page = Page.MAIN
        state.changeTheme(ThemeMode.LIGHT); state.changeAccent(Accent.AZUL)
        seed()
        shot("alarms-light")
    }

    /** Lists: «Seleccionar» several and delete after asking; a swipe deletes with «Deshacer». */
    @Test fun selectSwipeAndUndo() {
        seed(); show()
        compose.onNodeWithContentDescription("Más opciones").performClick()
        compose.onNodeWithText("Seleccionar").performClick()
        compose.onNodeWithText("Seleccionadas: 1").assertExists()
        compose.onNodeWithText("Todo").performClick()
        compose.onNodeWithText("Seleccionadas: 4").assertExists()
        shot("select")
        compose.onNodeWithContentDescription("Eliminar").performClick()
        compose.onNodeWithText("¿Eliminar 4 alarmas?").assertExists()
        compose.onNodeWithText("Cancelar").performClick()
        assertEquals(4, state.alarms.size)
        state.clearSelection()
        state.swipeDelete(state.alarms.first())
        compose.onNodeWithText("Alarma eliminada").assertExists()
        shot("undo")
        compose.onNodeWithText("Deshacer").performClick()
        assertEquals(4, state.alarms.size)
    }

    /** What Arka asks to delete waits for «Confirmar» here; «Rechazar» keeps the alarm. */
    @Test fun arkaAsksOnThePhone() {
        seed()
        val ask = com.zirakusa.reloj.data.AskStore(values).add(com.zirakusa.reloj.data.AskKind.DELETE, listOf(4), now.toInstant().toEpochMilli())!!
        state.reload(); show(); compose.onNodeWithText("Confirma en el teléfono").assertDoesNotExist()       // it never jumps under the finger
        state.asks.review(ask.id); compose.waitForIdle()
        compose.onNodeWithText("Confirma en el teléfono").assertExists()
        compose.onNodeWithText("Arka pide eliminar: 1:30 p. m. Almuerzo").assertExists()
        compose.onNodeWithText("1:30 p. m. · Todos los días · Almuerzo · Activada").assertExists()
        shot("ask")
        compose.onNodeWithText("Rechazar").performClick()
        assertEquals(4, state.alarms.size)
        assertEquals(com.zirakusa.reloj.data.AskState.REJECTED, com.zirakusa.reloj.data.AskStore(values).get(ask.id, now.toInstant().toEpochMilli())!!.state)
        state.asks.review(com.zirakusa.reloj.data.AskStore(values).add(com.zirakusa.reloj.data.AskKind.DELETE, listOf(4), now.toInstant().toEpochMilli())!!.id)
        compose.onNodeWithText("Confirmar").performClick()
        assertEquals(3, state.alarms.size)
    }

    /** Reloj mundial: reorder with the handle's accessibility action; home city line. */
    @Test fun worldReorderAndHomeCity() {
        state.tab = Tab.WORLD
        state.addCity(Cities.find("Madrid")!!); state.addCity(Cities.find("Tokio")!!)
        show()
        compose.onAllNodesWithText("Madrid")[0].assertExists()
        state.moveCity(0, 1)
        assertEquals(listOf("Tokio", "Madrid"), state.cities.map { it.name })
        state.page = Page.SETTINGS
        compose.onNodeWithText("Ciudad de residencia").performScrollTo().performClick()
        assertEquals(Page.HOME_CITY, state.page)
        compose.onNodeWithText("Abu Dabi").performClick()
        assertEquals("Abu Dabi", state.homeCity!!.name); assertEquals(Page.SETTINGS, state.page)
        assertEquals(2, state.cities.size)
        state.page = Page.MAIN
        compose.onNodeWithText("Abu Dabi: 3:36 p. m.").assertExists()
        shot("world-home")
    }

    /** Oraciones: hidden until switched on; times computed on the phone for the place typed in. */
    @Test fun prayers() {
        show()
        assertEquals(4, state.tabs.size)
        state.page = Page.SETTINGS
        compose.onNodeWithText("Mostrar Oraciones").performScrollTo().performClick()
        assertTrue(state.prayersOn)
        state.page = Page.MAIN; state.tab = Tab.PRAYERS
        compose.onNodeWithText("Elige el lugar").assertExists()
        state.changePrayers(com.zirakusa.reloj.data.PrayerConfig("Quito", -0.18, -78.47))
        compose.onNodeWithText("Dhuhr").assertExists()
        compose.onNodeWithText("Siguiente").assertExists()
        shot("prayers")
        compose.onNodeWithContentDescription("Activar alarma de Asr").performClick()
        assertTrue(state.prayers.alarm(com.zirakusa.reloj.data.Prayer.ASR).on)
        state.page = Page.PRAYER_SETTINGS
        compose.onNodeWithText("Método de cálculo").assertExists()
        shot("prayer-settings")
    }

    /** Ajustes: the new alarm options. */
    @Test fun newSettings() {
        show(); state.page = Page.SETTINGS
        compose.onNodeWithText("Aviso de próxima alarma").performScrollTo().assertExists()
        compose.onNodeWithText("Botones de volumen").performScrollTo().assertExists()
        compose.onNodeWithText("Salvapantallas").performScrollTo().assertExists()
        compose.onNodeWithText("Modo nocturno").performScrollTo().performClick()
        assertEquals(false, state.dreamNight)
        compose.onNodeWithText("Vibrar al terminar").performScrollTo().performClick()
        assertEquals(false, state.timerVibrate)
        shot("settings-new")
    }

    /** The finished timer: time since it ended, +1 min, Repetir and swipe up. */
    @Test fun timerFinished() {
        var plus = 0; var stopped = 0
        val end = now.toInstant().toEpochMilli() - 12_000
        compose.setContent {
            ClockTheme {
                RingScreen(RingInfo(AlarmScheduler.TIMER, "Té", 6, 36, false, 0, Sound.DEFAULT, Vibration.STANDARD, total = 180_000, endedAt = end),
                    now, false, {}, { stopped++ }, onPlusMinute = { plus++ })
            }
        }
        compose.onNodeWithText("−00:12").assertExists()
        compose.onNodeWithText("+1 min").performClick(); assertEquals(1, plus)
        compose.onNodeWithText("Repetir").assertExists()
        shot("timer-finished")
        compose.onNodeWithText("Detener").performClick(); assertEquals(1, stopped)
    }

    @Test fun ringing() {
        compose.setContent {
            ClockTheme {
                RingScreen(RingInfo(1, "Almuerzo", 13, 30, true, 10, Sound.DEFAULT, Vibration.STANDARD), now.withHour(13).withMinute(30), false, {}, {})
            }
        }
        compose.onNodeWithText("Posponer 10 min").assertExists()
        compose.onNodeWithText("Detener").assertExists()
        shot("ringing")
    }
}
