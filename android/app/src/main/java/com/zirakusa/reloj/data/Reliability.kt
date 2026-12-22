package com.zirakusa.reloj.data

import java.time.Duration
import java.time.ZonedDateTime

/** «Aviso de próxima alarma»: when the notice with «Saltar la próxima» shows. Pure. */
object Upcoming {
    /** Choices in Ajustes (minutes before; 0 = never). */
    val LEADS = listOf(0, 15, 30, 60)

    /** The notice shows from [lead] minutes before the ring until it rings. */
    fun shows(next: ZonedDateTime, now: ZonedDateTime, lead: Int): Boolean =
        lead > 0 && !now.isBefore(next.minusMinutes(lead.toLong())) && now.isBefore(next)

    /** When to wake up to show it (null when it already shows or never will). */
    fun wakeAt(next: ZonedDateTime, now: ZonedDateTime, lead: Int): ZonedDateTime? =
        next.minusMinutes(lead.toLong()).takeIf { lead > 0 && it.isAfter(now) }

    /** An order from outside the phone (the AI) may skip only a ring due within 24 hours. */
    fun orderMaySkip(next: ZonedDateTime, now: ZonedDateTime) = Duration.between(now, next) <= Duration.ofHours(24)
}

/** What to do with an alarm that was due while the phone was off (found at start-up). */
enum class Late { RING, MISSED, IGNORE }

object Boot {
    /** Up to 10 minutes late it still rings; up to 12 hours it is a missed alarm; older ones are forgotten. */
    fun late(at: Long, now: Long): Late = when {
        at <= 0 || at >= now -> Late.IGNORE
        now - at <= 10 * 60_000L -> Late.RING
        now - at <= 12 * 3_600_000L -> Late.MISSED
        else -> Late.IGNORE
    }

    /** The plan handed to Android, saved as «id:epochMs,…» so a restart knows what was due. Old «id,id» reads as time 0. */
    fun encode(plan: List<Pair<Long, Long>>) = plan.joinToString(",") { "${it.first}:${it.second}" }
    fun decode(text: String?): List<Pair<Long, Long>> = text.orEmpty().split(',').mapNotNull { part ->
        val bits = part.split(':')
        val id = bits[0].trim().toLongOrNull() ?: return@mapNotNull null
        id to (bits.getOrNull(1)?.toLongOrNull() ?: 0L)
    }
}

/** What a hardware button does while something rings (Ajustes › Botones). */
enum class ButtonAction(val key: String) {
    SNOOZE("snooze"), STOP("stop"), NONE("none");
    companion object { fun from(key: String?, default: ButtonAction) = entries.firstOrNull { it.key == key } ?: default }
}

object Buttons {
    /**
     * The action for a ringing alarm or timer: a timer has no snooze, so «Posponer» stops it; an alarm without snoozes
     * left stops too.
     */
    fun resolve(setting: ButtonAction, timer: Boolean, canSnooze: Boolean): ButtonAction = when {
        setting == ButtonAction.NONE -> ButtonAction.NONE
        timer -> ButtonAction.STOP
        setting == ButtonAction.SNOOZE && !canSnooze -> ButtonAction.STOP
        else -> setting
    }
}

/** How loud a ring plays: rising from soft over [RISE_SECONDS], and very low (1/8) during a phone call. */
object RingVolume {
    const val RISE_SECONDS = 30
    const val IN_CALL = 0.125f
    fun at(second: Int, rising: Boolean, inCall: Boolean): Float {
        val base = if (rising) (0.15f + 0.85f * second / RISE_SECONDS).coerceIn(0f, 1f) else 1f
        return if (inCall) base * IN_CALL else base
    }
}

/** Moving one item in a list (drag to reorder the cities). Out-of-range moves change nothing. */
object Lists {
    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }
}

/** The screensaver's colour and brightness, and its small moves against burn-in. Pure. */
data class DreamLook(val color: Int, val alpha: Float) {
    companion object {
        /** Night mode: dim red; otherwise soft white. Colours as ARGB ints. */
        fun of(night: Boolean) = if (night) DreamLook(0xFFB3261E.toInt(), 0.55f) else DreamLook(0xFFE6E6E6.toInt(), 1f)
        private val STEPS = listOf(0 to 0, 24 to -16, -20 to 20, 16 to 28, -28 to -24, 8 to 12)
        /** Offset in dp for the minute [step] (a short loop of spots around the centre). */
        fun shift(step: Int): Pair<Int, Int> = STEPS[((step % STEPS.size) + STEPS.size) % STEPS.size]
    }
}
