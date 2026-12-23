package com.zirakusa.reloj.ui.screens

import androidx.compose.foundation.background
import com.zirakusa.familia.hub.HubIpc
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.ui.AppActions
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
 * «Ajustes»: alarm, world clock, timer, stopwatch, screensaver and prayer options ([SettingsSections]), then the
 * family's settings from Stone (module `familia`): Temas y personalización, Pantalla inmersiva, Idioma, Conexión IPC con
 * Gateway Hub, Opiniones y sugerencias and Sobre Reloj.
 */
@Composable fun SettingsScreen(state: ClockState, actions: AppActions = AppActions()) {
    var page by rememberSaveable { mutableStateOf<FamiliaPage?>(null) }
    LaunchedEffect(state.openHub) { if (state.openHub) { page = FamiliaPage.HUB; state.openHub = false } }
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
        AlarmSettings(state, actions)
        OtherSettings(state)
        val status = stringResource(if (HubIpc.enabled) com.zirakusa.familia.R.string.familia_hub_status_on else R.string.mcp_status_off)
        FamiliaSettingsRows({ page = it }, FamiliaMcp(HubIpc.enabled, status, ipc = true) { page = FamiliaPage.HUB })
    }
}
