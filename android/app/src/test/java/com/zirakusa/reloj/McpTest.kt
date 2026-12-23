package com.zirakusa.reloj

import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.Ask
import com.zirakusa.reloj.data.AskStore
import com.zirakusa.reloj.data.CountDown
import com.zirakusa.reloj.data.MapValues
import com.zirakusa.reloj.data.PrayerConfig
import com.zirakusa.reloj.data.Stopwatch
import com.zirakusa.reloj.mcp.Access
import com.zirakusa.reloj.mcp.ClockData
import com.zirakusa.reloj.mcp.McpHandler
import com.zirakusa.reloj.mcp.Token
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Reloj's MCP: tools list, good calls, bad arguments, not found, read-only tokens, wrong tokens, hub link. Deleting,
 * switching off, skipping and dismissing only ask: nothing changes until «Confirmar» on the phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class McpTest {
    private val values = MapValues()
    private val now = ZonedDateTime.of(2026, 11, 21, 6, 36, 40, 0, ZoneId.of("America/Guayaquil"))
    private var changes = 0
    private val asked = mutableListOf<Ask>()
    private val data = object : ClockData(values, { now }) {
        override fun changed() { changes++ }
        override fun asked(ask: Ask) { asked += ask }
    }
    private val store = data.store
    private val ms = now.toInstant().toEpochMilli()
    private val writer = Token("rel_" + "w".repeat(40), Access.WRITE)
    private val reader = Token("rel_" + "r".repeat(40), Access.READ)
    private val handler = McpHandler({ listOf(writer, reader) }, data, "0.1.0")

    init {
        store.save(Alarm(hour = 6, minute = 2, days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)))
        store.save(Alarm(hour = 13, minute = 30, label = "Almuerzo"))
    }

    private fun rpc(token: Token, method: String, params: JSONObject = JSONObject()) = runBlocking {
        JSONObject(handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer ${token.secret}"), emptyMap(),
            JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params).toString()).body).getJSONObject("result")
    }
    private fun tool(name: String, args: JSONObject, token: Token = writer) = rpc(token, "tools/call", JSONObject().put("name", name).put("arguments", args))
    private fun ok(name: String, args: JSONObject = JSONObject()) =
        tool(name, args).also { assertFalse(it.toString(), it.optBoolean("isError")) }.getJSONObject("structuredContent")
    private fun code(name: String, args: JSONObject = JSONObject(), token: Token = writer) = tool(name, args, token).also { assertTrue(it.toString(), it.optBoolean("isError")) }
        .getJSONObject("structuredContent").getJSONObject("error").getString("code")
    private fun names(token: Token) = rpc(token, "tools/list").getJSONArray("tools").let { t -> (0 until t.length()).map { t.getJSONObject(it).getString("name") } }
    private fun confirm(id: String, yes: Boolean = true) =
        AskStore(values).resolve(id, yes, ms)?.let { AskStore.apply(it, store, now, data.settings) { false } }

    private val readTools = listOf("clock_alarms", "clock_next_alarm", "clock_world_time", "clock_timer_status", "clock_stopwatch_laps", "clock_cities",
        "clock_prayer_times", "clock_confirmation_status")
    private val writeTools = listOf("clock_alarm_create", "clock_alarm_update", "clock_alarm_enable", "clock_alarm_delete", "clock_alarm_skip_next",
        "clock_alarm_dismiss", "clock_timer_start", "clock_timer_pause", "clock_timer_cancel", "clock_city_add", "clock_city_remove", "clock_city_move")

    @Test fun listsTheTools() {
        assertEquals(readTools + writeTools, names(writer))
        assertEquals(readTools, names(reader))
        val init = rpc(writer, "initialize")
        assertEquals("reloj", init.getJSONObject("serverInfo").getString("name"))
        assertEquals("redirect", init.getJSONObject("_meta").getJSONObject(McpHandler.TOKEN_META).getString("kind"))
        val delete = rpc(writer, "tools/list").getJSONArray("tools").let { t -> (0 until t.length()).map { t.getJSONObject(it) } }.first { it.getString("name") == "clock_alarm_delete" }
        assertTrue(delete.getJSONObject("annotations").getBoolean("destructiveHint"))
    }

    @Test fun readsAlarmsAndTime() {
        val alarms = ok("clock_alarms").getJSONArray("alarms")
        assertEquals(2, alarms.length())
        val first = alarms.getJSONObject(0)
        assertEquals("06:02", first.getString("time")); assertEquals("2026-11-23T06:02-05:00", first.getString("next_ring"))
        assertEquals(JSONArray(listOf("mon", "tue", "wed", "thu", "fri")).toString(), first.getJSONArray("days").toString())
        assertEquals(JSONObject.NULL, first.get("skipped_ring")); assertEquals(JSONObject.NULL, first.get("missed_at"))
        val next = ok("clock_next_alarm")
        assertEquals("Almuerzo", next.getJSONObject("alarm").getString("label")); assertEquals("6 h 54 min", next.getString("in_text"))
        val madrid = ok("clock_world_time", JSONObject().put("city", "madrid"))
        assertEquals("12:36", madrid.getString("time")); assertEquals(360, madrid.getInt("difference_minutes")); assertEquals("GMT +1:00", madrid.getString("utc_offset"))
        assertEquals("Asia/Tokyo", ok("clock_world_time", JSONObject().put("city", "Asia/Tokyo")).getString("zone"))
    }

    @Test fun createsUpdatesAndSwitchesOn() {
        val made = ok("clock_alarm_create", JSONObject().put("time", "7:15").put("days", JSONArray(listOf("sat", "sun"))).put("label", "Correr")).getJSONObject("alarm")
        assertEquals("07:15", made.getString("time")); assertEquals("2026-11-21T07:15-05:00", made.getString("next_ring"))
        val id = made.getLong("id")
        // Its name and its snooze change at once; another time or day for an alarm that is on waits for the person.
        val edited = ok("clock_alarm_update", JSONObject().put("id", id).put("label", "Caminar").put("snooze_minutes", 5).put("snooze_times", 0)).getJSONObject("alarm")
        assertEquals("Caminar", edited.getString("label")); assertEquals(JSONObject.NULL, edited.get("snooze"))
        val move = ok("clock_alarm_update", JSONObject().put("id", id).put("time", "08:00").put("date", "2026-12-24"))
        assertEquals("update", move.getString("action")); assertTrue(move.getBoolean("needs_confirmation")); assertEquals("07:15", store.get(id)!!.time)
        confirm(move.getString("request_id")); assertEquals("08:00", store.get(id)!!.time); assertEquals("2026-12-24", store.get(id)!!.date.toString())
        assertTrue(store.get(id)!!.days.isEmpty())                                   // a date replaces the days
        store.save(store.get(id)!!.copy(enabled = false))
        assertTrue(ok("clock_alarm_enable", JSONObject().put("id", id).put("enabled", true)).getJSONObject("alarm").getBoolean("enabled"))
        assertEquals(3, store.list().size); assertEquals(3, changes)
    }

    /** The AI never deletes, switches off, skips or dismisses by itself: it asks, and only «Confirmar» on the phone does it. */
    @Test fun silencingAlarmsWaitsForThePhone() {
        val off = ok("clock_alarm_enable", JSONObject().put("id", 1).put("enabled", false))
        assertEquals("pending_confirmation", off.getString("status")); assertTrue(store.get(1)!!.enabled)
        val delete = ok("clock_alarm_delete", JSONObject().put("ids", JSONArray(listOf(1, 2))))
        assertEquals("delete", delete.getString("action")); assertEquals(2, store.list().size)
        val skip = ok("clock_alarm_skip_next", JSONObject().put("id", 2))      // 13:30 today: within 24 h
        assertEquals(3, asked.size); assertEquals(0, changes)
        val status = ok("clock_confirmation_status", JSONObject().put("request_id", delete.getString("request_id")))
        assertEquals("pending_confirmation", status.getString("status"))
        confirm(delete.getString("request_id"), yes = false)
        assertEquals("rejected", ok("clock_confirmation_status", JSONObject().put("request_id", delete.getString("request_id"))).getString("status"))
        assertEquals(2, store.list().size)
        confirm(skip.getString("request_id"))
        assertFalse(store.get(2)!!.enabled)                                      // a one-off alarm: skipping its ring switches it off
        confirm(off.getString("request_id"))
        assertFalse(store.get(1)!!.enabled)
        val ids = ok("clock_alarm_delete", JSONObject().put("id", 1)).getString("request_id")
        confirm(ids); assertEquals(1, store.list().size)
        // A request expires after 10 minutes.
        val late = AskStore(values).add(com.zirakusa.reloj.data.AskKind.DELETE, listOf(2), ms - AskStore.TTL_MS - 1)!!
        assertEquals("expired", ok("clock_confirmation_status", JSONObject().put("request_id", late.id)).getString("status"))
    }

    /** What the person confirms is what was asked: an alarm that changed meanwhile, or a ring already past, is left alone. */
    @Test fun aStaleRequestDoesNothing() {
        val off = ok("clock_alarm_enable", JSONObject().put("id", 1).put("enabled", false)).also { assertTrue(it.getBoolean("needs_confirmation")); assertFalse(it.getBoolean("done")) }.getString("request_id")
        val seen = AskStore(values).get(off, ms)!!
        store.save(store.get(1)!!.copy(hour = 5))
        assertEquals("changed", AskStore(values).decide(seen, true, now) { false }.key)
        assertTrue(store.get(1)!!.enabled); assertEquals("changed", ok("clock_confirmation_status", JSONObject().put("request_id", off)).getString("status"))
        val skip = AskStore(values).get(ok("clock_alarm_skip_next", JSONObject().put("id", 2)).getString("request_id"), ms)!!
        store.save(store.get(2)!!.copy(days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)))
        assertEquals("changed", AskStore(values).decide(skip, true, now) { false }.key); assertEquals(0L, store.get(2)!!.skipAt)
        // Something else in the store than on the screen: nothing.
        val del = AskStore(values).get(ok("clock_alarm_delete", JSONObject().put("id", 2)).getString("request_id"), ms)!!
        values.put("asks", values.get("asks")!!.replace("\"delete\"", "\"disable\""))
        assertEquals("changed", AskStore(values).decide(del, true, now) { false }.key); assertTrue(store.get(2)!!.enabled)
        // The ring of a repeating alarm went by before the answer: the next one is not skipped.
        store.save(store.get(2)!!.copy(hour = 6, minute = 40, days = DayOfWeek.entries.toSet()))
        val late = AskStore(values).get(ok("clock_alarm_skip_next", JSONObject().put("id", 2)).getString("request_id"), ms)!!
        assertEquals("changed", AskStore(values).decide(late, true, now.plusMinutes(5)) { false }.key); assertEquals(0L, store.get(2)!!.skipAt)
    }

    /** Arka can't flood the phone, nor ask what the person can't be told; another app doesn't use up its turns. */
    @Test fun fewRequestsAtATime() {
        listOf(1, 2).forEach { ok("clock_alarm_enable", JSONObject().put("id", it).put("enabled", false)) }
        assertEquals(ok("clock_alarm_enable", JSONObject().put("id", 1).put("enabled", false)).getString("request_id"), asked.first().id)   // the same, once
        val third = ok("clock_alarm_delete", JSONObject().put("id", 1)).getString("request_id")
        assertEquals("TOO_MANY", code("clock_alarm_delete", JSONObject().put("id", 2)))
        org.junit.Assert.assertNotNull(AskStore(values).add(com.zirakusa.reloj.data.AskKind.DISMISS, listOf(1), ms, "Otra app"))
        confirm(third, yes = false); val fourth = ok("clock_alarm_delete", JSONObject().put("id", 2)).getString("request_id")
        confirm(fourth, yes = false); val fifth = ok("clock_alarm_delete", JSONObject().put("ids", JSONArray(listOf(1, 2)))).getString("request_id")
        confirm(fifth, yes = false); assertEquals("TOO_MANY", code("clock_alarm_delete", JSONObject().put("id", 2)))             // answering doesn't let it insist
        val deaf = McpHandler({ listOf(writer) }, object : ClockData(MapValues(), { now }) { override fun canAsk() = false }.also { it.save(Alarm(hour = 6)) }, "1")
        val body = """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"clock_alarm_delete","arguments":{"id":1}}}"""
        assertTrue(runBlocking { deaf.handle("POST", "/mcp", mapOf("Authorization" to "Bearer ${writer.secret}"), emptyMap(), body).body }.contains("NOTIFICATIONS_OFF"))
    }

    /** A code written as an alarm's or timer's name leaves hidden. */
    @Test fun namesLeaveWithoutCodes() {
        store.save(Alarm(hour = 9, label = "Clave del banco 482913")); data.settings.timerName = "PIN 5521"; data.settings.timer = CountDown.start(60_000, ms)
        val said = ok("clock_alarms").toString() + ok("clock_next_alarm") + ok("clock_timer_status")
        assertFalse(said, said.contains("482913") || said.contains("5521")); assertTrue(said, said.contains("Almuerzo"))
        val lines = SummaryLines.lines(listOf(Alarm(id = 1, hour = 9, label = "Clave del banco 482913")), CountDown(), Stopwatch(), now, { false },
            SummaryLines.Texts("%s", "%s", "%s", "%s")) { "9:00" }
        assertFalse(lines.toString(), lines.toString().contains("482913"))
    }

    /** Neither switching on nor editing undoes a running snooze or a confirmed «Saltar la próxima»; a missed alarm shows. */
    @Test fun enableAndUpdateKeepSnoozeAndSkip() {
        val skipped = com.zirakusa.reloj.data.Schedule.skipNext(store.get(1)!!, now)!!
        store.save(skipped.copy(snoozedUntil = ms + 300_000, snoozed = 1, missedAt = ms - 60_000))
        ok("clock_alarm_enable", JSONObject().put("id", 1).put("enabled", true))
        assertEquals(skipped.skipAt, store.get(1)!!.skipAt); assertEquals(ms + 300_000, store.get(1)!!.snoozedUntil); assertEquals(1, store.get(1)!!.snoozed)
        assertEquals("2026-11-23T06:02-05:00", ok("clock_alarms").getJSONArray("alarms").getJSONObject(0).getString("skipped_ring"))
        assertTrue(ok("clock_alarms").getJSONArray("alarms").getJSONObject(0).getString("missed_at").startsWith("2026-11-21T06:35"))
        ok("clock_alarm_update", JSONObject().put("id", 1).put("label", "Trabajo"))
        assertEquals(skipped.skipAt, store.get(1)!!.skipAt); assertEquals(ms + 300_000, store.get(1)!!.snoozedUntil)
        // A new time moves the skip to the same day: Monday is still skipped, at 6:30 now.
        confirm(ok("clock_alarm_update", JSONObject().put("id", 1).put("time", "06:30")).getString("request_id"))
        val moved = ok("clock_alarms").getJSONArray("alarms").getJSONObject(0)
        assertEquals("2026-11-23T06:30-05:00", moved.getString("skipped_ring")); assertEquals("2026-11-21T06:41:40-05:00", moved.getString("next_ring"))
        // Switching on an alarm that is off keeps its pending snooze.
        store.save(store.get(1)!!.copy(enabled = false, snoozedUntil = ms + 120_000, snoozed = 2))
        assertTrue(ok("clock_alarm_enable", JSONObject().put("id", 1).put("enabled", true)).getJSONObject("alarm").getBoolean("enabled"))
        assertEquals(ms + 120_000, store.get(1)!!.snoozedUntil); assertEquals(2, store.get(1)!!.snoozed)
        store.save(store.get(1)!!.copy(enabled = false, snoozedUntil = 0, snoozed = 0))
        assertTrue(ok("clock_alarm_enable", JSONObject().put("id", 1).put("enabled", true)).getJSONObject("alarm").getBoolean("enabled"))
        assertEquals("2026-11-23T06:30-05:00", ok("clock_alarms").getJSONArray("alarms").getJSONObject(0).getString("skipped_ring"))
        assertEquals(listOf(com.zirakusa.reloj.data.AskKind.UPDATE), asked.map { it.kind })
    }

    @Test fun skipNextAndDismissRules() {
        store.save(Alarm(id = 5, hour = 6, minute = 0, days = setOf(DayOfWeek.WEDNESDAY)))          // next on Wednesday: 4 days away
        assertEquals("TOO_FAR", code("clock_alarm_skip_next", JSONObject().put("id", 5)))
        store.save(store.get(2)!!.copy(enabled = false))
        assertEquals("NOT_RINGING", code("clock_alarm_skip_next", JSONObject().put("id", 2)))
        assertEquals("NOT_SNOOZED", code("clock_alarm_dismiss", JSONObject().put("id", 1)))
        store.save(store.get(1)!!.copy(snoozedUntil = ms + 300_000, snoozed = 1))
        val d = ok("clock_alarm_dismiss", JSONObject().put("id", 1))
        confirm(d.getString("request_id"))
        assertEquals(0L, store.get(1)!!.snoozedUntil); assertTrue(store.get(1)!!.enabled)          // repeating: still on
    }

    @Test fun timerStopwatchCitiesAndPrayers() {
        assertEquals("idle", ok("clock_timer_status").getString("state"))
        val t = ok("clock_timer_start", JSONObject().put("seconds", 300).put("label", "Té"))
        assertEquals("running", t.getString("state")); assertEquals("05:00", t.getString("left_text")); assertEquals("Té", t.getString("label"))
        assertEquals("paused", ok("clock_timer_pause", JSONObject().put("paused", true)).getString("state"))
        assertEquals("running", ok("clock_timer_pause", JSONObject().put("paused", false)).getString("state"))
        assertEquals("BUSY", code("clock_timer_start", JSONObject().put("seconds", 60)))           // never replaces silently
        assertEquals("05:00", ok("clock_timer_status").getString("left_text"))
        assertEquals("01:00", ok("clock_timer_start", JSONObject().put("seconds", 60).put("replace", true)).getString("left_text"))
        assertEquals("idle", ok("clock_timer_cancel").getString("state"))
        val sleep = ok("clock_timer_start", JSONObject().put("preset", "sueño"))
        assertEquals("Sueño", sleep.getString("label")); assertEquals("10:00", sleep.getString("left_text"))
        ok("clock_timer_cancel")
        data.settings.stopwatch = Stopwatch(false, 0, 32_340, listOf(12_000, 32_000))
        val laps = ok("clock_stopwatch_laps")
        assertEquals("00:32.34", laps.getString("elapsed_text")); assertEquals(2, laps.getJSONArray("laps").length())
        assertEquals(20_000, laps.getJSONArray("laps").getJSONObject(1).getLong("lap_ms"))
        ok("clock_city_add", JSONObject().put("city", "Madrid")); ok("clock_city_add", JSONObject().put("city", "Tokio"))
        assertTrue(ok("clock_city_add", JSONObject().put("city", "madrid")).getBoolean("already"))
        assertEquals(JSONArray(listOf("Tokio", "Madrid")).toString(), ok("clock_city_move", JSONObject().put("city", "Tokio").put("position", 1)).getJSONArray("cities").toString())
        assertEquals("Tokio", ok("clock_cities").getJSONArray("cities").getJSONObject(0).getString("city"))
        // Removing a city asks on the phone, like deleting an alarm.
        val remove = ok("clock_city_remove", JSONObject().put("city", "Madrid"))
        assertEquals("pending_confirmation", remove.getString("status")); assertEquals("remove_city", remove.getString("action"))
        assertEquals(2, data.settings.cities.size)
        confirm(remove.getString("request_id"), yes = false); assertEquals(2, data.settings.cities.size)
        confirm(ok("clock_city_remove", JSONObject().put("city", "Madrid")).getString("request_id"))
        assertEquals(listOf("Tokio"), ok("clock_cities").getJSONArray("cities").let { c -> (0 until c.length()).map { c.getJSONObject(it).getString("city") } })
        data.settings.prayersOn = true; data.settings.prayers = PrayerConfig("Quito", -0.18, -78.47)
        val p = ok("clock_prayer_times", JSONObject().put("date", "2026-11-21"))
        assertEquals("Quito", p.getString("place")); assertTrue(p.toString(), p.getJSONObject("times").getString("dhuhr") in listOf("11:58", "11:59", "12:00", "12:01", "12:02"))
        assertTrue(p.toString(), p.getString("hijri").contains("1448"))
    }

    @Test fun badArgumentsAreRefused() {
        assertEquals("BAD_ARGUMENT", code("clock_alarms", JSONObject().put("sql", "DROP TABLE")))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_create", JSONObject()))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_create", JSONObject().put("time", "25:00")))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_create", JSONObject().put("time", "07:00").put("days", JSONArray(listOf("funday")))))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_create", JSONObject().put("time", "07:00").put("date", "mañana")))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_create", JSONObject().put("time", "06:00").put("date", "2026-11-21")))   // passed
        assertEquals("BAD_ARGUMENT", code("clock_alarm_create", JSONObject().put("time", "07:00").put("label", "x".repeat(61))))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_enable", JSONObject().put("id", "1").put("enabled", true)))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_enable", JSONObject().put("id", 1).put("enabled", "yes")))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_update", JSONObject().put("id", 1).put("snooze_minutes", 7)))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_update", JSONObject().put("id", 1).put("enabled", false)))       // cannot switch off
        assertEquals("BAD_ARGUMENT", code("clock_alarm_delete", JSONObject()))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_delete", JSONObject().put("id", 1).put("ids", JSONArray(listOf(2)))))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_delete", JSONObject().put("ids", JSONArray(listOf("uno")))))
        assertEquals("BAD_ARGUMENT", code("clock_alarm_skip_next", JSONObject().put("id", 1.5)))
        assertEquals("BAD_ARGUMENT", code("clock_world_time", JSONObject().put("city", 5)))
        assertEquals("BAD_ARGUMENT", code("clock_timer_start", JSONObject().put("seconds", 0)))
        assertEquals("BAD_ARGUMENT", code("clock_timer_start", JSONObject().put("seconds", 60).put("label", "x".repeat(41))))
        assertEquals("BAD_ARGUMENT", code("clock_timer_pause", JSONObject().put("paused", "sí")))
        assertEquals("BAD_ARGUMENT", code("clock_timer_start", JSONObject().put("preset", "Sueño").put("seconds", 60)))
        assertEquals("BAD_ARGUMENT", code("clock_timer_start", JSONObject().put("seconds", 60).put("replace", "sí")))
        assertEquals("BAD_ARGUMENT", code("clock_timer_start", JSONObject().put("preset", 3)))
        assertEquals("BAD_ARGUMENT", code("clock_city_move", JSONObject().put("city", "Madrid")))
        assertEquals("BAD_ARGUMENT", code("clock_prayer_times", JSONObject().put("date", "ayer")))
        assertEquals("BAD_ARGUMENT", code("clock_confirmation_status", JSONObject().put("request_id", 3)))
        ok("clock_city_add", JSONObject().put("city", "Madrid"))
        assertEquals("BAD_ARGUMENT", code("clock_city_move", JSONObject().put("city", "Madrid").put("position", 2)))
        assertEquals(2, store.list().size); assertTrue(asked.isEmpty())
    }

    @Test fun notFoundUnknownAndReadOnly() {
        assertEquals("NOT_FOUND", code("clock_alarm_delete", JSONObject().put("id", 99)))
        assertEquals("NOT_FOUND", code("clock_alarm_delete", JSONObject().put("ids", JSONArray(listOf(1, 99)))))
        assertEquals("NOT_FOUND", code("clock_alarm_enable", JSONObject().put("id", 99).put("enabled", true)))
        assertEquals("NOT_FOUND", code("clock_alarm_update", JSONObject().put("id", 99).put("time", "07:00")))
        assertEquals("NOT_FOUND", code("clock_alarm_skip_next", JSONObject().put("id", 99)))
        assertEquals("NOT_FOUND", code("clock_alarm_dismiss", JSONObject().put("id", 99)))
        assertEquals("NOT_FOUND", code("clock_world_time", JSONObject().put("city", "Atlántida")))
        assertEquals("NOT_FOUND", code("clock_timer_pause", JSONObject().put("paused", true)))
        assertEquals("NOT_FOUND", code("clock_timer_cancel"))
        assertEquals("NOT_FOUND", code("clock_timer_start", JSONObject().put("preset", "Siesta")))
        assertEquals("NOT_FOUND", code("clock_city_add", JSONObject().put("city", "Atlántida")))
        assertEquals("NOT_FOUND", code("clock_city_remove", JSONObject().put("city", "Madrid")))
        assertEquals("NOT_FOUND", code("clock_city_move", JSONObject().put("city", "Madrid").put("position", 1)))
        assertEquals("NOT_FOUND", code("clock_prayer_times"))                       // Oraciones off
        assertEquals("NOT_FOUND", code("clock_confirmation_status", JSONObject().put("request_id", "c000")))
        assertEquals("UNKNOWN_TOOL", code("clock_shell", JSONObject()))
        writeTools.forEach { assertEquals(it, "READ_ONLY", code(it, JSONObject(), reader)) }
        assertEquals("idle", tool("clock_timer_status", JSONObject(), reader).getJSONObject("structuredContent").getString("state"))
        store.list().forEach { store.save(it.copy(enabled = false)) }
        assertEquals(JSONObject.NULL, ok("clock_next_alarm").get("alarm"))
        assertEquals(CountDown(), data.settings.timer)
    }

    @Test fun wrongAndPausedTokensAreRefused() = runBlocking {
        val body = """{"jsonrpc":"2.0","id":1,"method":"tools/list"}"""
        assertEquals(401, handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer wrong_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"), emptyMap(), body).status)
        assertEquals(401, handler.handle("POST", "/mcp", mapOf("Authorization" to "Bearer rel_wrong"), emptyMap(), body).status)
        assertEquals(401, handler.handle("POST", "/mcp", emptyMap(), emptyMap(), body).status)
        assertEquals(200, handler.handle("POST", "/mcp", emptyMap(), mapOf("token" to reader.secret), body).status)
        assertEquals(404, handler.handle("POST", "/other", emptyMap(), emptyMap(), body).status)
        assertTrue(Token.secret().startsWith("rel_"))
    }

    /** Arka runs the tools through the signed IPC door (`familia` › hub): only Arka, only with the switch on, no public link. */
    @Test fun arkaRunsToolsOverIpc() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        com.zirakusa.reloj.mcp.McpMode.load(app)
        val list = JSONObject(com.zirakusa.reloj.mcp.McpMode.local("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")!!)
        assertTrue(list.getJSONObject("result").getJSONArray("tools").length() > 0)
        com.zirakusa.familia.hub.HubIpc.load(app)
        fun ask(method: String, arka: Boolean = true) = com.zirakusa.familia.hub.HubIpc.answer(method,
            android.os.Bundle().apply { putString("request", """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""") }, arka, "com.zirakusa.gatewayhub", run = { com.zirakusa.reloj.mcp.McpMode.local(it) })
        com.zirakusa.familia.hub.HubIpc.enable(false)
        assertEquals("NOT_SAME_DEVELOPER", ask("tool", arka = false).getString("error"))
        assertEquals("IPC_OFF", ask("tool").getString("error"))
        com.zirakusa.familia.hub.HubIpc.enable(true)
        // Without a signed session nothing runs, not even with the switch on (1.0.0 let the first ones through).
        assertEquals("NO_SESSION", ask("tool").getString("error"))
        val key = ByteArray(32) { 9 }
        val hub = com.zirakusa.familia.hub.HubIpc
        fun send(method: String, extras: android.os.Bundle) = hub.answer(method, extras, true, "com.zirakusa.gatewayhub", run = { com.zirakusa.reloj.mcp.McpMode.local(it) })
        send("handshake", android.os.Bundle().apply { putString("key", com.zirakusa.familia.hub.HubSession.encode(key)) })
        assertEquals("BAD_NONCE", ask("tool").getString("error"))
        val request = """{"jsonrpc":"2.0","id":2,"method":"tools/list"}"""
        fun signed(n: Int, at: Long, body: String = request, sent: String = body) = android.os.Bundle().apply {
            val nonce = com.zirakusa.familia.hub.HubSession.encode(ByteArray(16) { n.toByte() })
            putString("request", sent); putString("nonce", nonce); putLong("at", at)
            putString("mac", com.zirakusa.familia.hub.HubSession.run { encode(hmac(key, request(nonce, at, body))) })
        }
        val now = System.currentTimeMillis()
        assertEquals(2, JSONObject(send("tool", signed(1, now)).getString("response")!!).getInt("id"))
        assertEquals("REPLAY", send("tool", signed(1, now)).getString("error"))
        assertEquals("STALE", send("tool", signed(2, now - 120_000)).getString("error"))
        assertEquals("BAD_MAC", send("tool", signed(3, now, sent = request.replace("list", "call"))).getString("error"))
        // Off, Arka can only ask: a notification, never the switch.
        hub.enable(false)
        assertEquals("NEEDS_PERSON", send("connect", android.os.Bundle()).getString("error")); assertFalse(hub.enabled)
    }
}
