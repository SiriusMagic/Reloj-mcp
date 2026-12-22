package com.zirakusa.reloj

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import com.zirakusa.reloj.data.DreamLook
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reloj's screensaver (Android › Pantalla › Salvapantallas): a digital or analog clock, the date and the next alarm, on
 * black. Night mode dims it and turns it red. It moves a little every minute so nothing burns into the screen.
 */
class ClockDream : DreamService() {
    private val handler = Handler(Looper.getMainLooper())
    private var box: LinearLayout? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val settings = Settings(SharedValues(this))
        val look = DreamLook.of(settings.dreamNight)
        isScreenBright = !settings.dreamNight
        val color = look.color
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; alpha = look.alpha
            if (settings.dreamAnalog) addView(AnalogView(context, color), LinearLayout.LayoutParams(dp(220), dp(220)))
            else addView(TextClock(context).apply {
                format12Hour = "h:mm"; format24Hour = "HH:mm"; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, 96f)
                typeface = android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL)
            })
            addView(TextClock(context).apply { format12Hour = "EEEE, d MMMM"; format24Hour = "EEEE, d MMMM"; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f) })
            Widgets.nextAlarmText(context)?.let { (t, l) ->
                addView(TextView(context).apply {
                    text = listOf(t, l).filter { it.isNotBlank() }.joinToString(" · "); setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    setPadding(0, dp(12), 0, 0)
                })
            }
        }
        box = column
        setContentView(FrameLayout(this).apply { setBackgroundColor(Color.BLACK); addView(column, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) })
    }

    override fun onDreamingStarted() { super.onDreamingStarted(); move(0) }
    override fun onDreamingStopped() { handler.removeCallbacksAndMessages(null); super.onDreamingStopped() }

    /** Every minute a small step to another spot (burn-in protection). */
    private fun move(step: Int) {
        val (x, y) = DreamLook.shift(step)
        box?.translationX = dp(x).toFloat(); box?.translationY = dp(y).toFloat()
        box?.invalidate()
        handler.postDelayed({ move(step + 1) }, 60_000)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

/** A simple analog face for the screensaver: ticks and hands in one colour, redrawn every second. */
private class AnalogView(context: Context, private val color: Int) : View(context) {
    @Suppress("unused") constructor(context: Context) : this(context, android.graphics.Color.WHITE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = this@AnalogView.color; strokeCap = Paint.Cap.ROUND }
    private val tick = Runnable { invalidate() }

    override fun onDraw(canvas: Canvas) {
        val r = minOf(width, height) / 2f; val cx = width / 2f; val cy = height / 2f
        val now = ZonedDateTime.now()
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0)
            paint.strokeWidth = r * 0.03f
            canvas.drawLine(cx + (r * 0.85f * sin(a)).toFloat(), cy - (r * 0.85f * cos(a)).toFloat(), cx + (r * 0.95f * sin(a)).toFloat(), cy - (r * 0.95f * cos(a)).toFloat(), paint)
        }
        fun hand(turns: Double, length: Float, width: Float) {
            val a = turns * 2 * Math.PI
            paint.strokeWidth = width
            canvas.drawLine(cx, cy, cx + (length * sin(a)).toFloat(), cy - (length * cos(a)).toFloat(), paint)
        }
        val min = now.minute + now.second / 60.0
        hand((now.hour % 12 + min / 60) / 12, r * 0.5f, r * 0.06f)
        hand(min / 60, r * 0.78f, r * 0.04f)
        hand(now.second / 60.0, r * 0.88f, r * 0.015f)
        postDelayed(tick, 1000)
    }

    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }
}
