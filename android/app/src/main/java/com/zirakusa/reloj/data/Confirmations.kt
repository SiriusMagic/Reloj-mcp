package com.zirakusa.reloj.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime

/** What the AI (or another app) asked that silences alarms or removes cities, so the person must confirm it on the phone. */
enum class AskKind(val key: String) {
    DELETE("delete"), DISABLE("disable"), SKIP("skip"), DISMISS("dismiss"), REMOVE_CITY("remove_city");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } }
}

enum class AskState(val key: String) {
    WAITING("waiting"), CONFIRMED("confirmed"), REJECTED("rejected"), EXPIRED("expired");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: EXPIRED }
}

/** One request waiting for «Confirmar» or «Rechazar» on the phone. [from] says who asked («Arka», «otra app»). */
data class Ask(val id: String, val kind: AskKind, val alarmIds: List<Long>, val createdAt: Long, val state: AskState = AskState.WAITING,
    val from: String = "Arka", val cities: List<String> = emptyList()) {
    fun json(): JSONObject = JSONObject().put("id", id).put("kind", kind.key).put("alarms", JSONArray(alarmIds)).put("createdAt", createdAt)
        .put("state", state.key).put("from", from).put("cities", JSONArray(cities))

    companion object {
        fun parse(o: JSONObject): Ask? = runCatching {
            val a = o.getJSONArray("alarms")
            Ask(o.getString("id"), AskKind.from(o.getString("kind"))!!, (0 until a.length()).map { a.getLong(it) }, o.getLong("createdAt"),
                AskState.from(o.optString("state")), o.optString("from", "Arka"),
                o.optJSONArray("cities")?.let { c -> (0 until c.length()).map { c.getString(it) } }.orEmpty())
        }.getOrNull()
    }
}

/**
 * The requests that wait for the person (JSON in the preferences). A request expires after [TTL_MS]; only the last
 * [KEEP] are kept so the AI can still read how they ended. Nothing here changes an alarm: [apply] does, after «Confirmar».
 */
class AskStore(private val kv: KeyValues) {
    fun list(now: Long): List<Ask> = runCatching {
        val a = JSONArray(kv.get(KEY) ?: "[]")
        (0 until a.length()).mapNotNull { Ask.parse(a.getJSONObject(it)) }
    }.getOrDefault(emptyList()).map { if (it.state == AskState.WAITING && now - it.createdAt > TTL_MS) it.copy(state = AskState.EXPIRED) else it }

    fun waiting(now: Long) = list(now).filter { it.state == AskState.WAITING }
    fun get(id: String, now: Long) = list(now).firstOrNull { it.id == id }

    fun add(kind: AskKind, alarmIds: List<Long>, now: Long, from: String = "Arka", id: String = newId(), cities: List<String> = emptyList()): Ask {
        val ask = Ask(id, kind, alarmIds.distinct(), now, AskState.WAITING, from, cities.distinct())
        write((list(now) + ask).takeLast(KEEP))
        return ask
    }

    /** «Confirmar» or «Rechazar». Null when it is not waiting any more (answered or expired). */
    fun resolve(id: String, confirmed: Boolean, now: Long): Ask? {
        val all = list(now)
        val ask = all.firstOrNull { it.id == id && it.state == AskState.WAITING } ?: return null
        val done = ask.copy(state = if (confirmed) AskState.CONFIRMED else AskState.REJECTED)
        write(all.map { if (it.id == id) done else it })
        return done
    }

    private fun write(list: List<Ask>) = kv.put(KEY, JSONArray(list.map { it.json() }).toString())

    companion object {
        const val TTL_MS = 10 * 60_000L
        const val KEEP = 20
        private const val KEY = "asks"
        fun newId(): String = "c" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)

        /**
         * Does what a confirmed request asked ([settings] for removing cities). Returns the ids of the alarms it changed
         * or deleted.
         */
        fun apply(ask: Ask, store: AlarmStore, now: ZonedDateTime, settings: Settings? = null, holiday: (LocalDate) -> Boolean): List<Long> {
            if (ask.state != AskState.CONFIRMED) return emptyList()
            if (ask.kind == AskKind.REMOVE_CITY) { settings?.let { it.cities = it.cities - ask.cities.toSet() }; return emptyList() }
            val alarms = store.list().filter { it.id in ask.alarmIds }
            return when (ask.kind) {
                AskKind.DELETE -> { store.deleteAll(alarms.map { it.id }); alarms.map { it.id } }
                AskKind.DISABLE -> alarms.map { store.save(it.copy(enabled = false, snoozedUntil = 0, snoozed = 0, skipAt = 0)).id }
                AskKind.SKIP -> alarms.mapNotNull { a -> Schedule.skipNext(a, now, holiday)?.let { store.save(it).id } }
                AskKind.DISMISS -> alarms.filter { it.isSnoozed }.map { store.save(it.dismissed()).id }
                AskKind.REMOVE_CITY -> emptyList()
            }
        }
    }
}
