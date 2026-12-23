package com.zirakusa.reloj.mcp

import com.zirakusa.reloj.data.Alarm
import com.zirakusa.reloj.data.AlarmStore
import com.zirakusa.reloj.data.Ask
import com.zirakusa.reloj.data.AskKind
import com.zirakusa.reloj.data.AskState
import com.zirakusa.reloj.data.AskStore
import com.zirakusa.reloj.data.Cities
import com.zirakusa.reloj.data.CountDown
import com.zirakusa.reloj.data.Format
import com.zirakusa.reloj.data.Holidays
import com.zirakusa.reloj.data.KeyValues
import com.zirakusa.reloj.data.Lists
import com.zirakusa.reloj.data.Prayer
import com.zirakusa.reloj.data.PrayerTimes
import com.zirakusa.reloj.data.Schedule
import com.zirakusa.reloj.data.Secrets
import com.zirakusa.reloj.data.Settings
import com.zirakusa.reloj.data.Upcoming
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * What the tools read and change: the same saved values as the screens. The app reschedules and redraws in [changed]
 * and shows the confirmation in [asked]; tests use a map and a fixed clock.
 */
open class ClockData(val values: KeyValues, private val clock: () -> ZonedDateTime = ZonedDateTime::now) {
    val store = AlarmStore(values)
    val settings = Settings(values)
    val asks = AskStore(values)
    open fun now(): ZonedDateTime = clock()
    fun alarms() = store.list()
    /** Adds ([Alarm.id] 0) or replaces an alarm and reschedules; returns it with its id. */
    fun save(alarm: Alarm): Alarm = store.save(alarm).also { changed() }
    fun holiday(): (LocalDate) -> Boolean = if (settings.skipHolidays) Holidays::isEcuador else { _ -> false }
    /** Something saved changed: reschedule, redraw notices and widgets, reload the screen. */
    open fun changed() {}
    /** Whether a request can reach the person (Reloj may show notifications). */
    open fun canAsk() = true
    /** A request waits for «Confirmar» inside Reloj (its notification opens it). */
    open fun asked(ask: Ask) = changed()
}

/** An expected failure the AI can read (structuredContent.error.code), never a crash. */
class ToolFailure(val code: String, message: String) : Exception(message)

/**
 * Reloj's MCP tools. Reading needs any token; changing needs a read-and-write one. The AI never deletes, switches off,
 * skips or dismisses an alarm by itself, nor moves one that is on: those calls only ask, and the person confirms or rejects
 * inside Reloj (`clock_confirmation_status` says how it ended). Names the person wrote leave through [Secrets]. Arguments are checked one by one; nothing is ever run as code.
 */
object ClockTools {
    class Tool(val name: String, val description: String, val write: Boolean, val schema: JSONObject, val destructive: Boolean = false)

    private val DAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

    private fun schema(required: List<String>, vararg props: Pair<String, JSONObject>) = JSONObject()
        .put("type", "object").put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
        .put("required", JSONArray(required)).put("additionalProperties", false)
    private fun prop(type: String, description: String) = JSONObject().put("type", type).put("description", description)
    private val id = "id" to prop("integer", "The alarm's id (from clock_alarms).")
    private val days = "days" to JSONObject().put("type", "array").put("items", JSONObject().put("type", "string").put("enum", JSONArray(DAYS)))
        .put("description", "Days it repeats on.")
    private val city = "city" to prop("string", "City name (e.g. «Madrid», «Tokio») or IANA zone id (e.g. «Europe/Madrid»).")
    private const val ASKS = " It only asks: nothing changes until the person confirms inside Reloj, so say it is waiting, never that it is done; check with clock_confirmation_status."

    val tools = listOf(
        Tool("clock_alarms", "The phone's alarms: id, time (24 h, phone's local time), enabled, repeat days, date, label, snooze, " +
            "when each rings next, whether its next ring is skipped, a running snooze and when it was last missed.", false, schema(emptyList())),
        Tool("clock_next_alarm", "The alarm that rings next and how long until then (alarm null when none is on).", false, schema(emptyList())),
        Tool("clock_world_time", "The current time and date in a city or IANA time zone, and the difference with the phone.", false,
            schema(listOf("city"), city)),
        Tool("clock_timer_status", "The timer: idle, running or paused, its name, length, time left and when it ends.", false, schema(emptyList())),
        Tool("clock_stopwatch_laps", "The stopwatch: running or not, the time and every lap (number, lap time, total), oldest first.", false, schema(emptyList())),
        Tool("clock_cities", "The cities of «Reloj mundial» in their order, with the time there and the difference with the phone.", false, schema(emptyList())),
        Tool("clock_prayer_times", "Prayer times (Oraciones) for the place set on the phone, computed on the phone, and the next prayer. " +
            "NOT_FOUND when Oraciones is off or has no place.", false, schema(emptyList(), "date" to prop("string", "YYYY-MM-DD (default today)."))),
        Tool("clock_confirmation_status", "How a request that waits for the person ended: waiting, confirmed, rejected, changed (the alarm was no longer the same, nothing was done) or expired (10 minutes).", false,
            schema(listOf("request_id"), "request_id" to prop("string", "The request_id a tool returned."))),
        Tool("clock_alarm_create", "Creates an alarm that is on. Without days and date it rings once at the next «time».", true,
            schema(listOf("time"), "time" to prop("string", "HH:MM, 24 h, the phone's local time."), days,
                "date" to prop("string", "YYYY-MM-DD: rings once on that day (not with days)."),
                "label" to prop("string", "A name, up to ${Alarm.LABEL_MAX} characters."))),
        Tool("clock_alarm_update", "Changes an alarm's time, days, date, label or snooze (only the arguments given). It cannot switch it off. " +
            "For an alarm that is on, another time, days or date only asks: nothing changes until the person confirms inside Reloj (needs_confirmation).", true,
            schema(listOf("id"), id, "time" to prop("string", "HH:MM, 24 h."), days, "date" to prop("string", "YYYY-MM-DD, or \"\" to remove the date."),
                "label" to prop("string", "A name, up to ${Alarm.LABEL_MAX} characters."),
                "snooze_minutes" to prop("integer", "One of ${Alarm.SNOOZE_MINUTES.joinToString()}."),
                "snooze_times" to prop("integer", "0 (no snooze) or one of ${Alarm.SNOOZE_TIMES.joinToString()}."))),
        Tool("clock_alarm_enable", "Switches an alarm on. Switching it off (enabled false) only asks: the person confirms inside Reloj.", true,
            schema(listOf("id", "enabled"), id, "enabled" to prop("boolean", "true = on."))),
        Tool("clock_alarm_delete", "Asks to delete one alarm (id) or several (ids).$ASKS", true,
            schema(emptyList(), id, "ids" to JSONObject().put("type", "array").put("items", JSONObject().put("type", "integer")).put("description", "Several alarm ids.")),
            destructive = true),
        Tool("clock_alarm_skip_next", "Asks to skip only the next ring of an alarm (due within 24 hours); a repeating alarm goes on afterwards.$ASKS", true,
            schema(listOf("id"), id)),
        Tool("clock_alarm_dismiss", "Asks to end the running snooze of an alarm.$ASKS", true, schema(listOf("id"), id)),
        Tool("clock_timer_start", "Starts the timer, from seconds or from a saved timer (preset). There is only one: if one is running or " +
            "paused it answers BUSY, unless replace is true.", true,
            schema(emptyList(), "seconds" to prop("integer", "Length, 1 s to 99 h 59 min 59 s."), "label" to prop("string", "A name, up to 40 characters."),
                "preset" to prop("string", "The name of a saved timer (instead of seconds)."), "replace" to prop("boolean", "true = replace a running timer."))),
        Tool("clock_timer_pause", "Pauses (true) or resumes (false) the timer.", true, schema(listOf("paused"), "paused" to prop("boolean", "true = pause."))),
        Tool("clock_timer_cancel", "Cancels the timer.", true, schema(emptyList())),
        Tool("clock_city_add", "Adds a city of the catalog to «Reloj mundial» (at the end).", true, schema(listOf("city"), city)),
        Tool("clock_city_remove", "Asks to remove a city from «Reloj mundial».$ASKS", true, schema(listOf("city"), city), destructive = true),
        Tool("clock_city_move", "Moves a city of «Reloj mundial» to a position (1 = first).", true,
            schema(listOf("city", "position"), city, "position" to prop("integer", "1 = first."))),
    )

    fun available(access: Access) = tools.filter { !it.write || access == Access.WRITE }

    fun call(name: String, args: JSONObject, access: Access, data: ClockData): JSONObject {
        val tool = tools.firstOrNull { it.name == name } ?: throw ToolFailure("UNKNOWN_TOOL", "No tool called «$name».")
        if (tool.write && access != Access.WRITE) throw ToolFailure("READ_ONLY", "This token can only read. Create a read-and-write token in Reloj.")
        val props = tool.schema.getJSONObject("properties")
        args.keys().forEach { if (!props.has(it)) throw ToolFailure("BAD_ARGUMENT", "Unknown argument «$it».") }
        val required = tool.schema.getJSONArray("required")
        (0 until required.length()).map { required.getString(it) }.forEach { if (!args.has(it)) throw ToolFailure("BAD_ARGUMENT", "Missing «$it».") }
        val now = data.now()
        val ms = now.toInstant().toEpochMilli()
        return when (name) {
            "clock_alarms" -> JSONObject().put("alarms", JSONArray(data.alarms().map { describe(it, now, data) }))
            "clock_next_alarm" -> next(now, data)
            "clock_world_time" -> world(text(args, "city"), now)
            "clock_timer_status" -> timer(data, ms)
            "clock_stopwatch_laps" -> laps(data, ms)
            "clock_cities" -> JSONObject().put("cities", JSONArray(data.settings.cities.mapNotNull(Cities::byId).map { world(it.name, now, it) }))
            "clock_prayer_times" -> prayers(args, data, now)
            "clock_confirmation_status" -> data.asks.get(text(args, "request_id"), ms)?.let(::askJson)
                ?: throw ToolFailure("NOT_FOUND", "No request «${args.opt("request_id")}».")
            "clock_alarm_create" -> JSONObject().put("alarm", describe(data.save(create(args, now)), now, data))
            "clock_alarm_update" -> {
                val old = find(args, data)
                val new = update(old, args, now)
                // An alarm that is on and moves wouldn't ring when the person expects it: the same as switching it off.
                if (old.enabled && (old.hour != new.hour || old.minute != new.minute || old.days != new.days || old.date != new.date)) ask(data, AskKind.UPDATE, listOf(old.id), ms, to = new)
                else JSONObject().put("alarm", describe(data.save(new), now, data))
            }
            "clock_alarm_enable" -> {
                val enabled = args.opt("enabled") as? Boolean ?: throw ToolFailure("BAD_ARGUMENT", "enabled must be true or false.")
                val alarm = find(args, data)
                // Switching on only touches an alarm that is off; a running snooze or a confirmed skip stays as it is.
                if (enabled) JSONObject().put("alarm", describe(if (alarm.enabled) alarm else data.save(alarm.copy(enabled = true)), now, data))
                else ask(data, AskKind.DISABLE, listOf(alarm.id), ms)
            }
            "clock_alarm_delete" -> ask(data, AskKind.DELETE, ids(args, data), ms)
            "clock_alarm_skip_next" -> {
                val alarm = find(args, data)
                val at = Schedule.next(alarm, now, data.holiday()) ?: throw ToolFailure("NOT_RINGING", "That alarm is off: there is no ring to skip.")
                if (!Upcoming.orderMaySkip(at, now)) throw ToolFailure("TOO_FAR", "Only a ring within the next 24 hours can be skipped.")
                ask(data, AskKind.SKIP, listOf(alarm.id), ms, to = Schedule.skipNext(alarm, now, data.holiday()))
            }
            "clock_alarm_dismiss" -> {
                val alarm = find(args, data)
                if (alarm.snoozedUntil <= ms) throw ToolFailure("NOT_SNOOZED", "That alarm is not snoozed.")
                ask(data, AskKind.DISMISS, listOf(alarm.id), ms)
            }
            "clock_timer_start" -> {
                val replace = if (!args.has("replace")) false else args.opt("replace") as? Boolean ?: throw ToolFailure("BAD_ARGUMENT", "replace must be true or false.")
                val preset = if (!args.has("preset")) null else (args.opt("preset") as? String)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: throw ToolFailure("BAD_ARGUMENT", "preset must be the name of a saved timer.")
                if (preset != null && args.has("seconds")) throw ToolFailure("BAD_ARGUMENT", "Use seconds or preset, not both.")
                val saved = preset?.let { name -> data.settings.presets.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    ?: throw ToolFailure("NOT_FOUND", "No saved timer «$name».") }
                val seconds = saved?.let { (it.ms / 1000).toInt() } ?: int(args, "seconds")?.takeIf { it in 1..CountDown.MAX / 1000 }
                    ?: throw ToolFailure("BAD_ARGUMENT", "seconds must be an integer from 1 to ${CountDown.MAX / 1000}, or give a preset.")
                val label = saved?.name ?: if (!args.has("label")) "" else (args.opt("label") as? String)?.trim()?.takeIf { it.length <= 40 }
                    ?: throw ToolFailure("BAD_ARGUMENT", "label must be text of up to 40 characters.")
                if (!data.settings.timer.idle && !replace) throw ToolFailure("BUSY", "A timer is already running or paused; pass replace true to replace it.")
                data.settings.timer = CountDown.start(seconds * 1000L, ms); data.settings.timerName = label; data.settings.lastTimer = seconds * 1000L
                data.changed(); timer(data, ms)
            }
            "clock_timer_pause" -> {
                val paused = args.opt("paused") as? Boolean ?: throw ToolFailure("BAD_ARGUMENT", "paused must be true or false.")
                val t = data.settings.timer.takeIf { !it.idle } ?: throw ToolFailure("NOT_FOUND", "No timer is set.")
                data.settings.timer = if (paused) t.pause(ms) else t.resume(ms); data.changed(); timer(data, ms)
            }
            "clock_timer_cancel" -> {
                if (data.settings.timer.idle) throw ToolFailure("NOT_FOUND", "No timer is set.")
                data.settings.timer = CountDown(); data.settings.timerName = ""; data.changed(); timer(data, ms)
            }
            "clock_city_add" -> {
                val c = catalog(text(args, "city"))
                val list = data.settings.cities
                if (c.id !in list) { data.settings.cities = list + c.id; data.changed() }
                JSONObject().put("cities", JSONArray(data.settings.cities.mapNotNull(Cities::byId).map { it.name })).put("already", c.id in list)
            }
            "clock_city_remove" -> {
                val c = listed(text(args, "city"), data)
                ask(data, AskKind.REMOVE_CITY, emptyList(), ms, cities = listOf(c.id)).put("cities", JSONArray(listOf(c.name)))
            }
            else -> { // clock_city_move
                val c = listed(text(args, "city"), data)
                val list = data.settings.cities
                val position = int(args, "position")?.takeIf { it in 1..list.size } ?: throw ToolFailure("BAD_ARGUMENT", "position must be from 1 to ${list.size}.")
                data.settings.cities = Lists.move(list, list.indexOf(c.id), position - 1); data.changed()
                JSONObject().put("cities", JSONArray(data.settings.cities.mapNotNull(Cities::byId).map { it.name }))
            }
        }
    }

    private fun text(args: JSONObject, key: String) = args.opt(key) as? String ?: throw ToolFailure("BAD_ARGUMENT", "$key must be text.")
    private fun int(args: JSONObject, key: String): Int? = (args.opt(key) as? Number)?.takeIf { it is Int || it is Long }?.toLong()
        ?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

    private fun find(args: JSONObject, data: ClockData): Alarm {
        val id = (args.opt("id") as? Number)?.takeIf { it is Int || it is Long }?.toLong()
            ?: throw ToolFailure("BAD_ARGUMENT", "id must be an integer.")
        return data.alarms().firstOrNull { it.id == id } ?: throw ToolFailure("NOT_FOUND", "No alarm with id $id.")
    }

    private fun ids(args: JSONObject, data: ClockData): List<Long> {
        if (args.has("id") == args.has("ids")) throw ToolFailure("BAD_ARGUMENT", "Give id or ids (one of them).")
        if (args.has("id")) return listOf(find(args, data).id)
        val a = args.opt("ids") as? JSONArray ?: throw ToolFailure("BAD_ARGUMENT", "ids must be a list of integers.")
        if (a.length() == 0) throw ToolFailure("BAD_ARGUMENT", "ids is empty.")
        val list = (0 until a.length()).map { i -> (a.opt(i) as? Number)?.takeIf { it is Int || it is Long }?.toLong() ?: throw ToolFailure("BAD_ARGUMENT", "ids must be integers.") }
        val known = data.alarms().map { it.id }.toSet()
        list.firstOrNull { it !in known }?.let { throw ToolFailure("NOT_FOUND", "No alarm with id $it.") }
        return list.distinct()
    }

    /** The request is saved whole and told on the phone; nothing changes until the person confirms inside Reloj. */
    private fun ask(data: ClockData, kind: AskKind, ids: List<Long>, ms: Long, cities: List<String> = emptyList(), to: Alarm? = null): JSONObject {
        if (!data.canAsk()) throw ToolFailure("NOTIFICATIONS_OFF", "Reloj cannot show notifications, so it cannot ask the person: they can do it in Reloj, or allow its notifications.")
        val ask = data.asks.add(kind, ids, ms, cities = cities, to = to) ?: throw ToolFailure("TOO_MANY",
            "Too many requests: ${AskStore.PENDING} may wait at once and ${AskStore.RECENT} be made every ten minutes. Ask the person to answer the ones on the phone.")
        data.asked(ask)
        return askJson(ask).put("message", "Not done yet: it waits for the person to open the notification and confirm inside Reloj (expires in ${AskStore.TTL_MS / 60_000} minutes).")
    }

    private fun askJson(a: Ask) = JSONObject().put("request_id", a.id).put("action", a.kind.key).put("alarms", JSONArray(a.alarmIds))
        .put("status", if (a.state == AskState.WAITING) "pending_confirmation" else a.state.key)
        .apply { if (a.state == AskState.WAITING) put("needs_confirmation", true).put("done", false) }

    private fun time(args: JSONObject) = (args.opt("time") as? String)?.let { Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$").matchEntire(it.trim()) }
        ?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() } ?: throw ToolFailure("BAD_ARGUMENT", "time must be HH:MM (24 h).")

    private fun days(args: JSONObject): Set<DayOfWeek> = (args.opt("days") as? JSONArray)?.let { a ->
        (0 until a.length()).map { i -> DAYS.indexOf(a.opt(i) as? String).takeIf { it >= 0 } ?: throw ToolFailure("BAD_ARGUMENT", "days must be ${DAYS.joinToString()}.") }
            .map { DayOfWeek.of(it + 1) }.toSet()
    } ?: throw ToolFailure("BAD_ARGUMENT", "days must be a list.")

    private fun date(args: JSONObject): LocalDate? = (args.opt("date") as? String)?.let { if (it.isBlank()) null else runCatching { LocalDate.parse(it) }.getOrNull()
        ?: throw ToolFailure("BAD_ARGUMENT", "date must be YYYY-MM-DD.") } ?: throw ToolFailure("BAD_ARGUMENT", "date must be YYYY-MM-DD.")

    private fun label(args: JSONObject) = (args.opt("label") as? String)?.trim()?.takeIf { it.length <= Alarm.LABEL_MAX }
        ?: throw ToolFailure("BAD_ARGUMENT", "label must be text of up to ${Alarm.LABEL_MAX} characters.")

    private fun create(args: JSONObject, now: ZonedDateTime): Alarm {
        val (h, m) = time(args)
        val days = if (!args.has("days")) emptySet() else days(args)
        val date = if (!args.has("date")) null else date(args)
        if (date != null && days.isNotEmpty()) throw ToolFailure("BAD_ARGUMENT", "Use days or date, not both.")
        val label = if (!args.has("label")) "" else label(args)
        val alarm = Alarm(hour = h, minute = m, days = days, date = date, label = label)
        if (date != null && Schedule.next(alarm, now) == null) throw ToolFailure("BAD_ARGUMENT", "That date and time have already passed.")
        return alarm
    }

    private fun update(old: Alarm, args: JSONObject, now: ZonedDateTime): Alarm {
        var a = old
        if (args.has("time")) time(args).let { (h, m) -> a = a.copy(hour = h, minute = m) }
        if (args.has("days")) a = a.copy(days = days(args))
        if (args.has("date")) a = a.copy(date = date(args))
        if (a.date != null && a.days.isNotEmpty()) {
            if (args.has("days") && args.has("date")) throw ToolFailure("BAD_ARGUMENT", "Use days or date, not both.")
            a = if (args.has("date")) a.copy(days = emptySet()) else a.copy(date = null)
        }
        if (args.has("label")) a = a.copy(label = label(args))
        if (args.has("snooze_minutes")) a = a.copy(snoozeMinutes = int(args, "snooze_minutes")?.takeIf { it in Alarm.SNOOZE_MINUTES }
            ?: throw ToolFailure("BAD_ARGUMENT", "snooze_minutes must be one of ${Alarm.SNOOZE_MINUTES.joinToString()}."))
        if (args.has("snooze_times")) a = a.copy(snoozeTimes = int(args, "snooze_times")?.takeIf { it == 0 || it in Alarm.SNOOZE_TIMES }
            ?: throw ToolFailure("BAD_ARGUMENT", "snooze_times must be 0 or one of ${Alarm.SNOOZE_TIMES.joinToString()}."))
        if (a.enabled && a.date != null && Schedule.next(a.copy(snoozedUntil = 0), now) == null) throw ToolFailure("BAD_ARGUMENT", "That date and time have already passed.")
        // A running snooze and a confirmed «Saltar la próxima» stay: only the person ends them on the phone.
        return a.copy(skipAt = Schedule.moveSkip(old, a, now.zone))
    }

    private fun describe(a: Alarm, now: ZonedDateTime, data: ClockData): JSONObject {
        val next = Schedule.next(a, now, data.holiday())
        val ms = now.toInstant().toEpochMilli()
        return JSONObject().put("id", a.id).put("time", a.time).put("enabled", a.enabled).put("label", Secrets.mask(a.label))
            .put("days", JSONArray(a.days.sorted().map { DAYS[it.value - 1] })).put("date", a.date?.toString() ?: JSONObject.NULL)
            .put("snooze", if (a.snoozeTimes == 0) JSONObject.NULL else JSONObject().put("minutes", a.snoozeMinutes).put("times", a.snoozeTimes))
            .put("next_ring", next?.toOffsetDateTime()?.toString() ?: JSONObject.NULL)
            .put("skipped_ring", if (a.skipAt > ms) java.time.Instant.ofEpochMilli(a.skipAt).atZone(now.zone).toOffsetDateTime().toString() else JSONObject.NULL)
            .put("snoozed_until", if (a.snoozedUntil > ms) java.time.Instant.ofEpochMilli(a.snoozedUntil).atZone(now.zone).toOffsetDateTime().toString() else JSONObject.NULL)
            .put("missed_at", if (a.missedAt > 0) java.time.Instant.ofEpochMilli(a.missedAt).atZone(now.zone).toOffsetDateTime().toString() else JSONObject.NULL)
    }

    private fun next(now: ZonedDateTime, data: ClockData): JSONObject {
        val (alarm, at) = Schedule.soonest(data.alarms(), now, data.holiday()) ?: return JSONObject().put("alarm", JSONObject.NULL)
        val u = Schedule.until(now, at)
        val minutes = java.time.Duration.between(now, at).toMinutes()
        return JSONObject().put("alarm", describe(alarm, now, data)).put("in_minutes", minutes)
            .put("in_text", if (u.days > 0) "${u.days} d" else "${u.hours} h ${u.minutes} min")
    }

    private fun timer(data: ClockData, ms: Long): JSONObject {
        val t = data.settings.timer
        val state = when { t.idle -> "idle"; t.running -> "running"; else -> "paused" }
        return JSONObject().put("state", state).put("label", Secrets.mask(data.settings.timerName)).put("total_seconds", t.total / 1000)
            .put("left_seconds", (t.left(ms) + 999) / 1000).put("left_text", Format.countdown(t.left(ms)))
            .put("ends_at", if (t.running) java.time.Instant.ofEpochMilli(t.endsAt).atZone(data.now().zone).toOffsetDateTime().toString() else JSONObject.NULL)
    }

    private fun laps(data: ClockData, ms: Long): JSONObject {
        val w = data.settings.stopwatch
        return JSONObject().put("running", w.running).put("elapsed_ms", w.elapsed(ms)).put("elapsed_text", Format.stopwatch(w.elapsed(ms)))
            .put("laps", JSONArray(w.splits().reversed().map { (n, lap, total) ->
                JSONObject().put("n", n).put("lap_ms", lap).put("total_ms", total).put("lap_text", Format.stopwatch(lap)).put("total_text", Format.stopwatch(total))
            }))
    }

    private fun prayers(args: JSONObject, data: ClockData, now: ZonedDateTime): JSONObject {
        val config = data.settings.prayers
        val date = if (args.has("date")) (args.opt("date") as? String)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: throw ToolFailure("BAD_ARGUMENT", "date must be YYYY-MM-DD.") else now.toLocalDate()
        if (!data.settings.prayersOn || !config.located) throw ToolFailure("NOT_FOUND", "Oraciones is off or has no place set on the phone.")
        val times = PrayerTimes.of(config, date, now.zone)
        val out = JSONObject()
        Prayer.entries.forEach { p -> out.put(p.key, times[p]?.let { "%02d:%02d".format(it.hour, it.minute) } ?: JSONObject.NULL) }
        val next = PrayerTimes.next(config, now)
        val (d, m, y) = PrayerTimes.hijri(date, config.hijriAdjust)
        return JSONObject().put("place", Secrets.mask(config.place)).put("date", date.toString()).put("method", config.method.key).put("asr", config.asr.key)
            .put("times", out).put("next", next?.let { JSONObject().put("prayer", it.first.key).put("at", it.second.toOffsetDateTime().toString()) } ?: JSONObject.NULL)
            .put("hijri", "%d-%02d-%02d".format(y, m, d))
    }

    private fun catalog(text: String) = Cities.find(text)?.takeIf { c -> Cities.byId(c.id) != null } ?: throw ToolFailure("NOT_FOUND", "No city «$text» in the catalog.")

    private fun listed(text: String, data: ClockData) = Cities.find(text)?.takeIf { it.id in data.settings.cities }
        ?: throw ToolFailure("NOT_FOUND", "«$text» is not in Reloj mundial.")

    private fun world(text: String, now: ZonedDateTime, known: com.zirakusa.reloj.data.City? = null): JSONObject {
        val city = known ?: Cities.find(text) ?: throw ToolFailure("NOT_FOUND", "No city or time zone «$text».")
        val there = now.withZoneSameInstant(java.time.ZoneId.of(city.zone))
        val diff = there.offset.totalSeconds - now.offset.totalSeconds
        return JSONObject().put("city", city.name).put("zone", city.zone).put("time", "%02d:%02d".format(there.hour, there.minute))
            .put("date", there.toLocalDate().toString()).put("utc_offset", Format.gmt(there.offset.totalSeconds))
            .put("difference_minutes", diff / 60)
    }
}
