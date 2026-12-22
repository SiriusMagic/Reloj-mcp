package com.zirakusa.reloj

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.zirakusa.reloj.data.ButtonAction
import com.zirakusa.reloj.data.Buttons
import com.zirakusa.reloj.data.Format
import com.zirakusa.reloj.data.Prayer
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues
import com.zirakusa.reloj.data.Vibration

/**
 * Rings: sound on the alarm stream (very low during a call), vibration and a full-screen notification that opens
 * [RingActivity] over the lock screen, with «Posponer» and «Detener» (the timer: «+1 min» and «Detener»). After the
 * minutes of «Silenciar tras» it snoozes, or stays as a missed alarm. With Ajustes › Botón de encendido, turning the
 * screen off snoozes or stops it.
 */
class RingService : Service() {
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val player by lazy { Player(this) { audio?.mode == AudioManager.MODE_IN_CALL || audio?.mode == AudioManager.MODE_IN_COMMUNICATION } }
    private val handler = Handler(Looper.getMainLooper())
    private var ringing: Long? = null
    private var screenOff: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(AlarmScheduler.EXTRA_ID, -1) ?: -1
        when (intent?.action) {
            ACTION_RING -> ring(id)
            ACTION_SNOOZE -> { Ringing.snooze(this, id); finish(id) }
            ACTION_DISMISS -> { Ringing.dismiss(this, id); finish(id) }
            ACTION_PLUS_MINUTE -> { finish(id); Ringing.restartTimer(this, 60_000) }
            ACTION_REPEAT -> { val total = Ringing.current?.total ?: 0; finish(id); if (total > 0) Ringing.restartTimer(this, total) else Ringing.dismiss(this, id) }
            else -> if (ringing == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun ring(id: Long) {
        val info = Ringing.describe(this, id) { prayerName(it) }
        if (info == null) { if (ringing == null) { foreground(placeholder()); stopNow() }; return }
        ringing?.takeIf { it != id }?.let { Ringing.snooze(this, it) } // a new alarm replaces the one ringing
        ringing = id
        Ringing.current = info
        Notices.cancelUpcoming(this, id)
        foreground(notification(info))
        val settings = Settings(SharedValues(this))
        player.play(info.sound, rising = settings.rising && !info.timer)
        vibrate(info.vibration)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ if (info.timer || info.prayer) Ringing.dismiss(this, id) else Ringing.timeout(this, id); finish(id) },
            settings.ringMinutes * 60_000L)
        listenPower(settings.powerKey)
    }

    /** Ajustes › Botón de encendido: the screen going off while it rings counts as pressing it. */
    private fun listenPower(setting: ButtonAction) {
        screenOff?.let { runCatching { unregisterReceiver(it) } }; screenOff = null
        if (setting == ButtonAction.NONE) return
        screenOff = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { press(setting) }
        }.also { ContextCompat.registerReceiver(this, it, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED) }
    }

    private fun press(setting: ButtonAction) {
        val info = Ringing.current ?: return
        when (Buttons.resolve(setting, info.timer || info.prayer, info.canSnooze)) {
            ButtonAction.SNOOZE -> { Ringing.snooze(this, info.id); finish(info.id) }
            ButtonAction.STOP -> { Ringing.dismiss(this, info.id); finish(info.id) }
            ButtonAction.NONE -> Unit
        }
    }

    private fun finish(id: Long) {
        if (ringing != null && ringing != id) return
        stopNow()
    }

    private fun stopNow() {
        handler.removeCallbacksAndMessages(null)
        screenOff?.let { runCatching { unregisterReceiver(it) } }; screenOff = null
        player.stop()
        vibrator()?.cancel()
        ringing = null
        Ringing.current = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        runCatching { Notices.refresh(this) }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        screenOff?.let { runCatching { unregisterReceiver(it) } }
        player.stop(); vibrator()?.cancel(); Ringing.current = null; super.onDestroy()
    }

    private fun vibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)

    private fun vibrate(v: Vibration) {
        if (v == Vibration.NONE) return
        vibrator()?.takeIf { it.hasVibrator() }?.vibrate(VibrationEffect.createWaveform(v.pattern, 0))
    }

    private fun prayerName(p: Prayer) = getString(prayerNames.getValue(p))

    private fun foreground(n: Notification) = ServiceCompat.startForeground(this, NOTIFICATION, n,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)

    private fun channel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.channel_alarms), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); setBypassDnd(true)
        })
    }

    private fun placeholder(): Notification { channel(); return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_alarm).build() }

    private fun notification(info: RingInfo): Notification {
        channel()
        val screen = PendingIntent.getActivity(this, 1, Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = info.label.ifBlank { getString(if (info.timer) R.string.timer_done else R.string.alarm) }
        val text = if (info.timer) getString(R.string.timer_done_text) else "%d:%02d".format(Format.hour12(info.hour), info.minute)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(if (info.timer) R.drawable.ic_stat_timer else R.drawable.ic_stat_alarm)
            .setContentTitle(title).setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setOngoing(true)
            .setFullScreenIntent(screen, true).setContentIntent(screen).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .apply { if (info.canSnooze) addAction(0, getString(R.string.snooze), action(ACTION_SNOOZE, info.id)) }
            .apply { if (info.timer) addAction(0, getString(R.string.plus_minute), action(ACTION_PLUS_MINUTE, info.id)) }
            .addAction(0, getString(R.string.stop), action(ACTION_DISMISS, info.id)).build()
    }

    private fun action(name: String, id: Long) = PendingIntent.getService(this, name.hashCode(), intent(this, name, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    companion object {
        const val ACTION_RING = "com.zirakusa.reloj.action.RING"
        const val ACTION_SNOOZE = "com.zirakusa.reloj.action.SNOOZE"
        const val ACTION_DISMISS = "com.zirakusa.reloj.action.DISMISS"
        const val ACTION_PLUS_MINUTE = "com.zirakusa.reloj.action.PLUS_MINUTE"
        const val ACTION_REPEAT = "com.zirakusa.reloj.action.REPEAT"
        const val CHANNEL = "alarms"
        private const val NOTIFICATION = 7
        fun intent(context: Context, action: String, id: Long): Intent =
            Intent(context, RingService::class.java).setAction(action).putExtra(AlarmScheduler.EXTRA_ID, id)
        val prayerNames = mapOf(Prayer.FAJR to R.string.prayer_fajr, Prayer.SUNRISE to R.string.prayer_sunrise, Prayer.DHUHR to R.string.prayer_dhuhr,
            Prayer.ASR to R.string.prayer_asr, Prayer.MAGHRIB to R.string.prayer_maghrib, Prayer.ISHA to R.string.prayer_isha)
    }
}
