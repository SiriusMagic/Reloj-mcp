package com.zirakusa.reloj.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** The day's times of «Oraciones». [SUNRISE] is shown but has no alarm. */
enum class Prayer(val key: String, val alarm: Boolean = true) {
    FAJR("fajr"), SUNRISE("sunrise", alarm = false), DHUHR("dhuhr"), ASR("asr"), MAGHRIB("maghrib"), ISHA("isha");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } }
}

/**
 * The nine calculation conventions: the sun's angle below the horizon for dawn and night, or minutes after sunset for
 * night ([ishaMinutes]); some also set sunset prayer by an angle ([maghribAngle]).
 */
enum class PrayerMethod(val key: String, val fajr: Double, val isha: Double, val ishaMinutes: Int = 0, val maghribAngle: Double = 0.0) {
    MWL("mwl", 18.0, 17.0),
    ISNA("isna", 15.0, 15.0),
    EGYPT("egypt", 19.5, 17.5),
    MAKKAH("makkah", 18.5, 0.0, ishaMinutes = 90),
    KARACHI("karachi", 18.0, 18.0),
    TEHRAN("tehran", 17.7, 14.0, maghribAngle = 4.5),
    JAFARI("jafari", 16.0, 14.0, maghribAngle = 4.0),
    GULF("gulf", 19.5, 0.0, ishaMinutes = 90),
    KUWAIT("kuwait", 18.0, 17.5);
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: MWL }
}

/** The afternoon prayer: when a shadow is its object's length plus one (standard) or plus two (Hanafi). */
enum class AsrRule(val key: String, val factor: Int) {
    STANDARD("standard", 1), HANAFI("hanafi", 2);
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: STANDARD }
}

/** An alarm for one prayer: on or off, and minutes before (negative) or after. */
data class PrayerAlarm(val on: Boolean = false, val offset: Int = 0)

/**
 * Ajustes de oraciones. The place is typed by hand (name, latitude, longitude): the phone's location is never read.
 * [hijriAdjust] moves the Hijri date ±2 days (the fasting month starts by sighting where you live).
 */
data class PrayerConfig(val place: String = "", val latitude: Double? = null, val longitude: Double? = null,
    val method: PrayerMethod = PrayerMethod.MWL, val asr: AsrRule = AsrRule.STANDARD, val hijriAdjust: Int = 0,
    val alarms: Map<Prayer, PrayerAlarm> = emptyMap()) {
    val located get() = latitude != null && longitude != null
    fun alarm(p: Prayer) = alarms[p] ?: PrayerAlarm()

    fun json(): JSONObject = JSONObject().put("place", place).put("lat", latitude ?: JSONObject.NULL).put("lon", longitude ?: JSONObject.NULL)
        .put("method", method.key).put("asr", asr.key).put("hijri", hijriAdjust)
        .put("alarms", JSONArray(alarms.map { (p, a) -> JSONObject().put("prayer", p.key).put("on", a.on).put("offset", a.offset) }))

    companion object {
        val OFFSETS = listOf(-15, -10, -5, 0, 5, 10, 15)
        fun validLatitude(v: Double) = v in -90.0..90.0
        fun validLongitude(v: Double) = v in -180.0..180.0
        fun parse(text: String?): PrayerConfig = runCatching {
            val o = JSONObject(text!!)
            val alarms = o.optJSONArray("alarms")?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    val x = a.getJSONObject(i)
                    Prayer.from(x.optString("prayer"))?.takeIf { it.alarm }?.let { it to PrayerAlarm(x.optBoolean("on"), x.optInt("offset").coerceIn(-60, 60)) }
                }.toMap()
            }.orEmpty()
            PrayerConfig(o.optString("place").take(40), o.optDouble("lat").takeIf { !it.isNaN() && validLatitude(it) },
                o.optDouble("lon").takeIf { !it.isNaN() && validLongitude(it) }, PrayerMethod.from(o.optString("method")),
                AsrRule.from(o.optString("asr")), o.optInt("hijri").coerceIn(-2, 2), alarms)
        }.getOrDefault(PrayerConfig())
    }
}

/**
 * Prayer times from the date and the coordinates only (astronomy on the phone, no network): the sun's declination and
 * the equation of time, then the hour angle of each sun altitude. High latitudes where the sun never gets low enough
 * use the «angle-based» night fraction. Times are in [zone].
 */
object PrayerTimes {
    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun fix(a: Double, b: Double) = (a - b * floor(a / b)).let { if (it < 0) it + b else it }

    private fun julian(date: LocalDate): Double {
        var y = date.year; var m = date.monthValue
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0); val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + date.dayOfMonth + b - 1524.5
    }

    /** The sun's declination (degrees) and the equation of time (hours) at a Julian date. */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = fix(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15, 24.0)
        val decl = deg(asin(sin(rad(e)) * sin(rad(l))))
        var eqt = q / 15 - ra
        eqt -= 24 * Math.round(eqt / 24.0)
        return decl to eqt
    }

    /** Hours of the day (local solar, before the zone shift) for each prayer, NaN when the sun never reaches that angle. */
    private class Day(val jd: Double, val lat: Double) {
        fun noon(t: Double) = fix(12 - sun(jd + t).second, 24.0)
        fun angleTime(angle: Double, t: Double, before: Boolean): Double {
            val decl = sun(jd + t).first
            val n = noon(t)
            val cosH = (-sin(rad(angle)) - sin(rad(decl)) * sin(rad(lat))) / (cos(rad(decl)) * cos(rad(lat)))
            if (cosH < -1 || cosH > 1) return Double.NaN
            val h = deg(acos(cosH)) / 15
            return if (before) n - h else n + h
        }
        fun asr(factor: Int, t: Double): Double {
            val decl = sun(jd + t).first
            val angle = -deg(atan(1 / (factor + tan(rad(abs(lat - decl))))))
            return angleTime(angle, t, false)
        }
    }

    fun times(date: LocalDate, lat: Double, lon: Double, zone: ZoneId, method: PrayerMethod, asr: AsrRule): Map<Prayer, ZonedDateTime?> {
        val jd = julian(date) - lon / (15 * 24.0)
        val day = Day(jd, lat)
        // Two passes: the first guesses with fixed day fractions, the second refines with the first results.
        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0, 18.0)
        repeat(2) {
            val p = t.map { it / 24 }
            t = doubleArrayOf(
                day.angleTime(method.fajr, p[0], true),
                day.angleTime(0.833, p[1], true),
                day.noon(p[2]),
                day.asr(asr.factor, p[3]),
                day.angleTime(0.833, p[4], false),
                if (method.maghribAngle > 0) day.angleTime(method.maghribAngle, p[5], false) else day.angleTime(0.833, p[5], false),
                if (method.ishaMinutes > 0) Double.NaN else day.angleTime(method.isha, p[6], false),
            ).mapIndexed { i, v -> if (v.isNaN()) t[i] else v }.toDoubleArray()
        }
        val sunrise = t[1]; val sunset = t[4]
        val night = 24 - (sunset - sunrise)
        var fajr = day.angleTime(method.fajr, t[0] / 24, true)
        var isha = if (method.ishaMinutes > 0) sunset + method.ishaMinutes / 60.0 else day.angleTime(method.isha, t[6] / 24, false)
        // Angle-based rule for high latitudes: never further from sunrise/sunset than angle/60 of the night.
        val fajrMax = method.fajr / 60 * night
        if (fajr.isNaN() || sunrise - fajr > fajrMax) fajr = sunrise - fajrMax
        if (method.ishaMinutes == 0) {
            val ishaMax = method.isha / 60 * night
            if (isha.isNaN() || isha - sunset > ishaMax) isha = sunset + ishaMax
        }
        val maghrib = if (method.maghribAngle > 0) t[5] else sunset
        val shift = -lon / 15
        val hours = mapOf(Prayer.FAJR to fajr, Prayer.SUNRISE to sunrise, Prayer.DHUHR to t[2], Prayer.ASR to t[3],
            Prayer.MAGHRIB to maghrib, Prayer.ISHA to isha)
        return hours.mapValues { (_, h) -> if (h.isNaN()) null else atUtcHours(date, h + shift, zone) }
    }

    private fun atUtcHours(date: LocalDate, utcHours: Double, zone: ZoneId): ZonedDateTime {
        val minutes = Math.round(utcHours * 60)
        return date.atStartOfDay(ZoneId.of("UTC")).plusMinutes(minutes).withZoneSameInstant(zone)
    }

    /** The times of [date] for a set-up place, or empty when no place is set. */
    fun of(config: PrayerConfig, date: LocalDate, zone: ZoneId): Map<Prayer, ZonedDateTime?> =
        if (!config.located) emptyMap() else times(date, config.latitude!!, config.longitude!!, zone, config.method, config.asr)

    /** The next prayer after [now] (today or tomorrow). */
    fun next(config: PrayerConfig, now: ZonedDateTime): Pair<Prayer, ZonedDateTime>? {
        if (!config.located) return null
        for (d in 0L..1L) of(config, now.toLocalDate().plusDays(d), now.zone).entries
            .mapNotNull { (p, at) -> at?.let { p to it } }.filter { it.second.isAfter(now) }.minByOrNull { it.second }?.let { return it }
        return null
    }

    /** When the alarm of [prayer] rings next (its time plus the offset), or null when off or not set up. */
    fun nextAlarm(config: PrayerConfig, prayer: Prayer, now: ZonedDateTime): ZonedDateTime? {
        val a = config.alarm(prayer)
        if (!a.on || !prayer.alarm || !config.located) return null
        for (d in 0L..2L) {
            val at = of(config, now.toLocalDate().plusDays(d), now.zone)[prayer]?.plusMinutes(a.offset.toLong()) ?: continue
            if (at.isAfter(now)) return at
        }
        return null
    }

    /** The Hijri date (Umm al-Qura calendar of java.time), moved by [adjust] days: (day, month 1–12, year). */
    fun hijri(date: LocalDate, adjust: Int): Triple<Int, Int, Int> {
        val h = HijrahDate.from(date.plusDays(adjust.toLong()))
        return Triple(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
    }

    /** Local time only (for the list). */
    fun clock(at: ZonedDateTime): LocalTime = at.toLocalTime().withSecond(0).withNano(0)
}
