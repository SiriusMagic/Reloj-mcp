package com.zirakusa.reloj.mcp

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import com.zirakusa.reloj.AlarmScheduler
import com.zirakusa.reloj.BuildConfig
import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.SharedValues

/**
 * This app's tools for Arka (Gateway Hub), answered on the phone over Android IPC only (FAMILIA.md §3): no server, port,
 * relay or stored token. [HubLinkProvider] (module `familia` › hub) checks it is Arka, the switch and the signature.
 */
object McpMode {
    /** Called on the main thread after a tool changed the alarms, so the screen reloads them. */
    var onChanged: () -> Unit = {}

    private var prefs: android.content.SharedPreferences? = null
    /** The handler's key, made fresh in memory each start: it never leaves the app (Arka is checked by `familia` › hub). */
    private val token = Token(Token.secret())

    fun load(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        val p = app.getSharedPreferences("mcp", Context.MODE_PRIVATE)
        prefs = p
        // The old Modo MCP kept a hub token, the relay key and the device id here: gone with it.
        p.edit { listOf("arka", "relay", "device", "redirect", "tokens", "enabled").forEach(::remove) }
        data = LiveData(app)
    }

    private var data: ClockData? = null

    /** One JSON-RPC request from Arka (through [HubLinkProvider]). Null before [load]. */
    fun local(body: String): String? {
        val d = data ?: return null
        return kotlinx.coroutines.runBlocking {
            McpHandler({ listOf(token) }, d, BuildConfig.VERSION_NAME).handle("POST", "/mcp", mapOf("Authorization" to "Bearer ${token.secret}"), emptyMap(), body).body
        }
    }

}

/** The real alarms for the tools: the same preferences as the screens; every change is rescheduled and shown. */
class LiveData(private val context: Context) : ClockData {
    private val values = SharedValues(context)
    private val store = AlarmStore(values)
    private val main = Handler(Looper.getMainLooper())
    override fun alarms() = store.list()
    override fun save(alarm: Alarm) = store.save(alarm).also { changed() }
    override fun delete(id: Long) = store.delete(id).also { if (it) changed() }
    override fun skipHolidays() = Settings(values).skipHolidays
    private fun changed() { AlarmScheduler.sync(context); main.post { McpMode.onChanged() } }
}
