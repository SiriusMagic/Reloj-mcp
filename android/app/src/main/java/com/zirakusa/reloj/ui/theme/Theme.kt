package com.zirakusa.reloj.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.zirakusa.reloj.BuildConfig
import com.zirakusa.reloj.R
import com.zirakusa.familia.Familia
import com.zirakusa.familia.FamiliaApp
import com.zirakusa.familia.FamiliaColors
import com.zirakusa.familia.FamiliaHost

/** Ajustes › Temas: follow the phone, always light, dark (navy) or pure black (for OLED screens). */
enum class ThemeMode { SYSTEM, LIGHT, DARK, BLACK }

/** Ajustes › Color de acento. [ink] is the text and icons drawn on the accent; [deep] a darker shade (light screens, glows). */
enum class Accent(val color: Color, val ink: Color, val deep: Color) {
    NARANJA(Color(0xFFFF9A1F), Color(0xFF1A0E00), Color(0xFFC46A00)),
    LIMA(Color(0xFFC6F135), Color(0xFF10180A), Color(0xFF5FA82E)),
    AMARILLO(Color(0xFFF5C518), Color(0xFF111111), Color(0xFFB98A0E)),
    ROSA(Color(0xFFF06292), Color(0xFF111111), Color(0xFFB23A66)),
    AZUL(Color(0xFF4FC3F7), Color(0xFF0A1420), Color(0xFF2479B8)),
    VERDE(Color(0xFF4CE08A), Color(0xFF07160D), Color(0xFF239457)),
}

/** The app's colours for one mode. [sheet] is the background of pages that slide over the tabs; [lines] the faint ticks. */
data class Palette(val background: Color, val card: Color, val chip: Color, val sheet: Color, val lines: Color,
    val text: Color, val muted: Color, val light: Boolean)

private val Navy = Palette(Color(0xFF0D1828), Color(0xFF16243A), Color(0xFF223450), Color(0xFF122036), Color(0x669FB8D8),
    Color(0xFFEFF3F8), Color(0xFF8C9AB0), light = false)
private val Black = Palette(Color(0xFF000000), Color(0xFF1C1C1E), Color(0xFF2C2C2E), Color(0xFF242426), Color(0x66FFFFFF),
    Color(0xFFF2F2F2), Color(0xFF8E8E92), light = false)
private val Light = Palette(Color(0xFFF2F2F5), Color(0xFFFFFFFF), Color(0xFFE3E3E8), Color(0xFFF7F7FA), Color(0x662A2A33),
    Color(0xFF121A26), Color(0xFF66748A), light = true)

/**
 * The global theme. Every screen reads its colours here; they follow Ajustes › Temas and Color de acento (state, so a
 * change repaints at once). Default: pure black with orange, easy on the eyes at night.
 */
object ClockColors {
    var palette by mutableStateOf(Black); private set
    var chosen: com.zirakusa.reloj.ui.theme.Accent by mutableStateOf(com.zirakusa.reloj.ui.theme.Accent.NARANJA); private set

    val Background get() = palette.background
    val Card get() = palette.card
    val Chip get() = palette.chip
    val Sheet get() = palette.sheet
    val Lines get() = palette.lines
    val Text get() = palette.text
    val Muted get() = palette.muted
    val Accent: Color get() = Familia.accent(chosen.color)
    val OnAccent: Color get() = Familia.onAccent(chosen.color, chosen.ink)
    val Deep: Color get() = Familia.deep(chosen.color, chosen.deep)
    /** Accent for text and thin lines: the darker shade on light screens, where the bright one is hard to read. */
    val AccentText: Color get() = if (palette.light) Familia.deep(chosen.color, chosen.deep) else Familia.accent(chosen.color)
    val Danger = Color(0xFFFF6B6B)
    val isLight get() = palette.light

    /** Changes only what differs, so painting with the same theme never asks for another frame. */
    fun use(mode: ThemeMode, systemDark: Boolean, accent: com.zirakusa.reloj.ui.theme.Accent) {
        val next = when (mode) {
            ThemeMode.SYSTEM -> if (systemDark) Black else Light
            ThemeMode.LIGHT -> Light
            ThemeMode.DARK -> Navy
            ThemeMode.BLACK -> Black
        }
        if (palette != next) palette = next
        if (chosen != accent) chosen = accent
    }
}

@Composable fun ClockTheme(mode: ThemeMode = ThemeMode.BLACK, accent: Accent = Accent.NARANJA, content: @Composable () -> Unit) {
    Familia.loadOnce(LocalContext.current)
    ClockColors.use(mode, isSystemInDarkTheme(), accent)
    val c = ClockColors
    val scheme = if (!c.isLight) darkColorScheme(primary = c.Accent, onPrimary = c.OnAccent, background = c.Background, surface = c.Card,
        surfaceContainer = c.Card, surfaceContainerHigh = c.Card, onBackground = c.Text, onSurface = c.Text, onSurfaceVariant = c.Muted, error = c.Danger)
    else lightColorScheme(primary = c.Accent, onPrimary = c.OnAccent, background = c.Background, surface = c.Card,
        surfaceContainer = c.Card, surfaceContainerHigh = c.Card, onBackground = c.Text, onSurface = c.Text, onSurfaceVariant = c.Muted, error = c.Danger)
    MaterialTheme(scheme) { CompositionLocalProvider(LocalContentColor provides c.Text) { FamiliaHost(familiaApp(), familiaColors(), content) } }
}

/** This app for the family's shared settings (module `familia`, from Stone): name, version, repository and privacy. */
@Composable private fun familiaApp() = FamiliaApp(stringResource(R.string.app_name), BuildConfig.VERSION_NAME, "SiriusMagic/reloj-mcp",
    stringResource(R.string.privacy_text), mcp = false)  // its MCP lines speak of a public relay; Reloj has only the IPC link (privacy_text)

/** The app's colours, so the shared pages look like the rest of it. */
@Composable private fun familiaColors() = ClockColors.let { c ->
    FamiliaColors(c.Background, c.Card, c.Chip, c.Text, c.Muted, c.Accent, c.OnAccent, c.AccentText, c.Danger, c.isLight)
}
