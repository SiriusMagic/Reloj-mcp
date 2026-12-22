package com.zirakusa.reloj.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.KeyboardDoubleArrowUp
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.reloj.R
import com.zirakusa.reloj.RingInfo
import com.zirakusa.reloj.data.Format
import com.zirakusa.reloj.ui.theme.ClockColors
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/**
 * The ringing alarm over the lock screen: the time now, its name, «Posponer» (when it can), «Detener» and «Desliza hacia
 * arriba para detener». The finished timer shows how long ago it reached zero, «+1 min» and «Repetir».
 */
@Composable fun RingScreen(info: RingInfo, now: ZonedDateTime, h24: Boolean, onSnooze: () -> Unit, onStop: () -> Unit,
    onPlusMinute: () -> Unit = {}, onRepeat: () -> Unit = {}) =
    Column(Modifier.fillMaxSize().background(ClockColors.Background).systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(1f, 1.15f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "scale")
        Spacer(Modifier.weight(0.6f))
        Box(Modifier.size(96.dp).scale(pulse).clip(CircleShape).background(ClockColors.Accent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Icon(if (info.timer) Icons.Outlined.HourglassBottom else Icons.Outlined.Alarm, null, Modifier.size(48.dp), tint = ClockColors.Accent)
        }
        val (time, half) = timeParts(now.hour, now.minute, h24)
        Text(listOfNotNull(time, half).joinToString(" "), Modifier.padding(top = 32.dp), fontSize = 72.sp, fontWeight = FontWeight.Light)
        Text(info.label.ifBlank { stringResource(if (info.timer) R.string.timer_done else R.string.alarm) }, fontSize = 24.sp, textAlign = TextAlign.Center)
        if (info.timer) {
            Text(stringResource(R.string.timer_done_text), color = ClockColors.Muted, fontSize = 16.sp)
            val since = (now.toInstant().toEpochMilli() - info.endedAt).coerceAtLeast(0)
            Text("−" + Format.countdown(since - 999), Modifier.padding(top = 8.dp), color = ClockColors.AccentText, fontSize = 32.sp)
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (info.canSnooze) Pill(stringResource(R.string.snooze_for, info.snoozeMinutes), Modifier.fillMaxWidth(), onClick = onSnooze)
            if (info.timer) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill(stringResource(R.string.plus_minute), Modifier.weight(1f), onClick = onPlusMinute)
                Pill(stringResource(R.string.repeat_timer), Modifier.weight(1f), onClick = onRepeat)
            }
            Text(stringResource(R.string.stop), Modifier.fillMaxWidth().clip(CircleShape).background(ClockColors.Accent).clickable(onClick = onStop).padding(vertical = 20.dp),
                color = ClockColors.OnAccent, fontSize = 20.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
            SwipeUpToStop(onStop)
        }
    }

@Composable private fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Text(text, modifier.clip(CircleShape).background(ClockColors.Chip).clickable(onClick = onClick).padding(vertical = 20.dp),
        fontSize = 20.sp, textAlign = TextAlign.Center)

/** An arrow that follows the finger: pulled up far enough, it stops the ring. */
@Composable private fun SwipeUpToStop(onStop: () -> Unit) {
    var drag by remember { mutableFloatStateOf(0f) }
    val limit = with(LocalDensity.current) { 120.dp.toPx() }
    val label = stringResource(R.string.swipe_to_stop)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).semantics { customActions = listOf(CustomAccessibilityAction(label) { onStop(); true }) }
        .pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = { if (drag < -limit) onStop(); drag = 0f }, onDragCancel = { drag = 0f }) { _, dy ->
                drag = (drag + dy).coerceAtMost(0f)
            }
        }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.KeyboardDoubleArrowUp, null, Modifier.size(36.dp).offset { IntOffset(0, drag.roundToInt()) }, tint = ClockColors.AccentText)
        Text(label, color = ClockColors.Muted, fontSize = 15.sp)
    }
}
