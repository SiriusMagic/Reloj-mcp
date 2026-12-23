package com.zirakusa.reloj.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime

/** What the AI (or another app) asked that silences alarms or removes cities, so the person must confirm it inside Reloj. */
enum class AskKind(val key: String) {
    DELETE("delete"), DISABLE("disable"), SKIP("skip"), DISMISS("dismiss"), REMOVE_CITY("remove_city"),
    /** Another time or other days for an alarm that is on: moved, it would not ring when the person expects it. */
    UPDATE("update");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } }
}

/** [CHANGED]: confirmed, but the alarm was no longer the one shown, so nothing was done. */
enum class AskState(val key: String) {
    WAITING("waiting"), CONFIRMED("confirmed"), REJECTED("rejected"), EXPIRED("expired"), CHANGED("changed");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: EXPIRED }
}

/**
 * One request waiting for «Confirmar» or «Rechazar» inside Reloj. It never changes once made: [was] keeps the alarms whole
 * as they were, and [to] the alarm as it would be (only UPDATE and SKIP). [from] says who asked («Arka», «otra app»).
 */
data class Ask(val id: String, val kind: AskKind, val alarmIds: List<Long>, val createdAt: Long, val state: AskState = AskState.WAITING,
    val from: String = "Arka", val cities: List<String> = emptyList(), val was: List<Alarm> = emptyList(), val to: Alarm? = null) {
    fun json(): JSONObject = JSONObject().put("id", id).put("kind", kind.key).put("alarms", JSONArray(alarmIds)).put("createdAt", createdAt)
        .put("state", state.key).put("from", from).put("cities", JSONArray(cities)).put("was", JSONArray(was.map { it.json() })).put("to", to?.json())

    companion object {
        fun parse(o: JSONObject): Ask? = runCatching {
            val a = o.getJSONArray("alarms")
            Ask(o.getString("id"), AskKind.from(o.getString("kind"))!!, (0 until a.length()).map { a.getLong(it) }, o.getLong("createdAt"),
                AskState.from(o.optString("state")), o.optString("from", "Arka"),
                o.optJSONArray("cities")?.let { c -> (0 until c.length()).map { c.getString(it) } }.orEmpty(),
                o.optJSONArray("was")?.let { w -> (0 until w.length()).map { Alarm.parse(w.getJSONObject(it))!! } }.orEmpty(),
                o.optJSONObject("to")?.let { Alarm.parse(it)!! })
        }.getOrNull()
    }
}

/**
 * The requests that wait for the person (JSON in the preferences). A request expires after [TTL_MS]; only the last
 * [KEEP] are kept so the AI can still read how they ended. Whoever asks may have [PENDING] waiting and make [RECENT] every
 * [WINDOW], so nobody floods the phone, and another app doesn't use up Arka's. Nothing here changes an alarm before [decide].
 */
class AskStore(private val kv: KeyValues) {
    fun list(now: Long): List<Ask> = synchronized(LOCK) {
        runCatching {
            val a = JSONArray(kv.get(KEY) ?: "[]")
            (0 until a.length()).mapNotNull { Ask.parse(a.getJSONObject(it)) }
        }.getOrDefault(emptyList()).map { if (it.state == AskState.WAITING && now - it.createdAt !in 0..TTL_MS) it.copy(state = AskState.EXPIRED) else it }
    }

    fun waiting(now: Long) = list(now).filter { it.state == AskState.WAITING }
    fun get(id: String, now: Long) = list(now).firstOrNull { it.id == id }

    /** Keeps the request with the alarms as they are now. The same one still waiting is not kept twice. Null: too many. */
    fun add(kind: AskKind, alarmIds: List<Long>, now: Long, from: String = "Arka", id: String = newId(), cities: List<String> = emptyList(),
        to: Alarm? = null): Ask? = synchronized(LOCK) {
        val ids = alarmIds.distinct()
        val ask = Ask(id, kind, ids, now, AskState.WAITING, from, cities.distinct(), AlarmStore(kv).list().filter { it.id in ids }, to)
        val all = list(now)
        all.firstOrNull { it.state == AskState.WAITING && it.copy(id = id, createdAt = now) == ask }?.let { return it }
        val theirs = all.filter { it.from == from }
        if (theirs.count { it.state == AskState.WAITING } >= PENDING || theirs.count { now - it.createdAt in 0 until WINDOW } >= RECENT) return null
        write((all + ask).takeLast(KEEP))
        ask
    }

    /** «Confirmar» or «Rechazar». Null when it is not waiting any more (answered or expired). */
    fun resolve(id: String, confirmed: Boolean, now: Long): Ask? = synchronized(LOCK) {
        val ask = get(id, now)?.takeIf { it.state == AskState.WAITING } ?: return null
        mark(ask.copy(state = if (confirmed) AskState.CONFIRMED else AskState.REJECTED), now)
    }

    /**
     * The person's answer to [seen], exactly what was on the screen: it is done whole, once, or not at all. Returns how it
     * ended (EXPIRED: it was not waiting any more).
     */
    fun decide(seen: Ask, yes: Boolean, now: ZonedDateTime, holiday: (LocalDate) -> Boolean): AskState = synchronized(LOCK) {
        val ms = now.toInstant().toEpochMilli()
        val ask = resolve(seen.id, yes, ms) ?: return AskState.EXPIRED
        if (!yes) return AskState.REJECTED
        if (ask.copy(state = AskState.WAITING) == seen && apply(ask, AlarmStore(kv), now, Settings(kv), holiday) != null) return AskState.CONFIRMED
        mark(ask.copy(state = AskState.CHANGED), ms).state
    }

    private fun mark(ask: Ask, now: Long): Ask { write(list(now).map { if (it.id == ask.id) ask else it }); return ask }
    private fun write(list: List<Ask>) = kv.put(KEY, JSONArray(list.map { it.json() }).toString())

    companion object {
        const val TTL_MS = 10 * 60_000L
        const val KEEP = 20
        const val PENDING = 3
        const val RECENT = 5
        const val WINDOW = 10 * 60_000L
        private const val KEY = "asks"
        private val LOCK = Any()
        fun newId(): String = "c" + java.util.UUID.randomUUID().toString().replace("-", "")

        /**
         * Does what a confirmed request asked ([settings] for removing cities). Returns the ids of the alarms it changed or
         * deleted; null, with nothing done, when some alarm is not the one the person read any more.
         */
        fun apply(ask: Ask, store: AlarmStore, now: ZonedDateTime, settings: Settings? = null, holiday: (LocalDate) -> Boolean): List<Long>? {
            if (ask.state != AskState.CONFIRMED) return emptyList()
            if (ask.kind == AskKind.REMOVE_CITY) { settings?.let { it.cities = it.cities - ask.cities.toSet() }; return emptyList() }
            val alarms = store.list().filter { it.id in ask.alarmIds }
            if (alarms.isEmpty() || alarms != ask.was || alarms.size != ask.alarmIds.size) return null
            return when (ask.kind) {
                AskKind.DELETE -> { store.deleteAll(alarms.map { it.id }); alarms.map { it.id } }
                AskKind.DISABLE -> alarms.map { store.save(it.copy(enabled = false, snoozedUntil = 0, snoozed = 0, skipAt = 0)).id }
                // The ring the person read about, not the one after it.
                AskKind.SKIP -> Schedule.skipNext(alarms.single(), now, holiday)?.takeIf { it == ask.to }?.let { listOf(store.save(it).id) }
                AskKind.DISMISS -> alarms.filter { it.isSnoozed }.map { store.save(it.dismissed()).id }
                AskKind.UPDATE -> ask.to?.takeIf { it.id == alarms.single().id && (!it.enabled || Schedule.next(it, now, holiday) != null) }?.let { listOf(store.save(it).id) }
                AskKind.REMOVE_CITY -> emptyList()
            }
        }
    }
}
