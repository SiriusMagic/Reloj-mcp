package com.zirakusa.reloj.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.ui.ClockState
import com.zirakusa.reloj.ui.theme.ClockColors
import kotlin.math.roundToInt

/** While selecting: close (X, like Atrás), «Seleccionadas: N» and «Todo». */
@Composable fun SelectionHeader(state: ClockState, count: Int, total: Int) =
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.Outlined.Close, stringResource(R.string.close), size = 48.dp, onClick = state::clearSelection)
        Text(stringResource(R.string.selected_n, count), Modifier.weight(1f).padding(start = 16.dp), fontSize = 22.sp)
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = state::selectAll).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.select_all), Modifier.padding(end = 10.dp), color = ClockColors.Muted, fontSize = 15.sp)
            SelectBox(count == total && total > 0)
        }
    }

/** The square check of a selected row. */
@Composable fun SelectBox(on: Boolean, modifier: Modifier = Modifier) =
    Box(modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(if (on) ClockColors.Accent else Color.Transparent)
        .border(2.dp, if (on) ClockColors.Accent else ClockColors.Muted, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
        if (on) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = ClockColors.OnAccent)
    }

/**
 * A row that slides left to show «Eliminar» behind it; slid far enough it deletes at once. [enabled] false while
 * selecting. The same action is offered to screen readers.
 */
@Composable fun SwipeRow(enabled: Boolean, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val reveal = with(LocalDensity.current) { 96.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    val shown by animateFloatAsState(drag, label = "swipe")
    val label = stringResource(R.string.delete)
    Box(Modifier.fillMaxWidth().semantics { if (enabled) customActions = listOf(CustomAccessibilityAction(label) { onDelete(); true }) }) {
        if (shown < 0f) Box(Modifier.matchParentSize().background(ClockColors.Danger), contentAlignment = Alignment.CenterEnd) {
            Text(label, Modifier.width(96.dp).fillMaxHeight().clickable { drag = 0f; onDelete() }.padding(top = 24.dp), color = Color.White,
                fontSize = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Box(Modifier.offset { IntOffset(shown.roundToInt(), 0) }.background(ClockColors.Background)
            .then(if (!enabled) Modifier else Modifier.pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = {
                    drag = when { drag < -reveal * 1.8f -> { onDelete(); 0f }; drag < -reveal / 2 -> -reveal; else -> 0f }
                }, onDragCancel = { drag = 0f }) { _, dx -> drag = (drag + dx).coerceIn(-reveal * 3, 0f) }
            })) { content() }
    }
}
