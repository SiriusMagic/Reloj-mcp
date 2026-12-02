package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.mcp.McpMode
import com.zirakusa.reloj.mcp.RelayLink
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.Page
import com.zirakusa.reloj.ui.theme.ClockColors
import androidx.compose.runtime.saveable.rememberSaveable
import com.zirakusa.familia.ui.FamiliaPage
import com.zirakusa.familia.ui.FamiliaPageScreen
import com.zirakusa.familia.ui.FamiliaSettingsRows
import com.zirakusa.familia.ui.FamiliaMcp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * «Ajustes»: alarm, timer and stopwatch options, then the family's settings from Stone (module `familia`): Temas y
 * personalización, Pantalla inmersiva, Idioma, Modo MCP (opens Arka), Opiniones y sugerencias and Sobre Reloj.
 */
@Composable fun SettingsScreen(state: ClockState, openArka: () -> Unit = {}) {
    var page by rememberSaveable { mutableStateOf<FamiliaPage?>(null) }
    page?.let { shown ->
        FamiliaPageScreen(shown, { page = it }) { AppLook(state.themeMode, state.accent, state::changeTheme, state::changeAccent) }
        return
    }
    Column(Modifier.fillMaxSize().background(ClockColors.Background).systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), size = 52.dp) { state.page = Page.MAIN }
            Text(stringResource(R.string.settings), Modifier.padding(start = 16.dp), fontSize = 22.sp)
        }
        Caption(stringResource(R.string.tab_alarms))
        Group {
            SwitchItem(stringResource(R.string.holidays), stringResource(R.string.holidays_hint), state.skipHolidays, onChange = state::changeSkipHolidays)
            Divider()
            SwitchItem(stringResource(R.string.rising), stringResource(R.string.rising_hint), state.rising, onChange = state::changeRising)
            Divider()
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.ring_minutes), fontSize = 18.sp)
                Segmented(Settings.RING_MINUTES.map { "$it min" }, Settings.RING_MINUTES.indexOf(state.ringMinutes), Modifier.fillMaxWidth()) {
                    state.changeRingMinutes(Settings.RING_MINUTES[it])
                }
            }
        }
        Caption(stringResource(R.string.tab_timer))
        Group { SwitchItem(stringResource(R.string.timer_sound), null, state.timerSound, onChange = state::changeTimerSound) }
        Caption(stringResource(R.string.tab_stopwatch))
        Group { SwitchItem(stringResource(R.string.stopwatch_sound), null, state.stopwatchSound, onChange = state::changeStopwatchSound) }
        val status = when {
            !McpMode.remote -> stringResource(R.string.mcp_status_off)
            McpMode.state == RelayLink.State.ONLINE -> stringResource(R.string.mcp_online)
            McpMode.state == RelayLink.State.CONNECTING -> stringResource(R.string.mcp_connecting)
            else -> stringResource(R.string.mcp_offline)
        }
        FamiliaSettingsRows({ page = it }, FamiliaMcp(McpMode.remote, status, openArka))
    }
}
