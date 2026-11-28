package com.travelmate.app.logic

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** A short list of extra cities to keep an eye on, for calls and meetings across time zones. */
object WorldClock {
    const val MAX = 6

    /** Saved as zone ids separated by commas; unknown or repeated ids are dropped. */
    fun parse(raw: String?): List<String> =
        raw.orEmpty().split(',').map { it.trim() }.filter { id -> id.contains('/') && runCatching { ZoneId.of(id) }.isSuccess }.distinct().take(MAX)

    fun encode(list: List<String>): String = list.joinToString(",")

    fun add(list: List<String>, id: String): List<String> =
        if (runCatching { ZoneId.of(id) }.isFailure || !id.contains('/')) list else (list.filter { it != id } + id).takeLast(MAX)

    fun city(id: String): String = id.substringAfter('/').replace('_', ' ')

    /** "same day", "tomorrow" or "yesterday" compared with the date where you are. */
    fun dayNote(here: ZoneId, zone: ZoneId, at: Instant): String {
        val a = ZonedDateTime.ofInstant(at, here).toLocalDate(); val b = ZonedDateTime.ofInstant(at, zone).toLocalDate()
        return when { b.isAfter(a) -> "tomorrow"; b.isBefore(a) -> "yesterday"; else -> "same day" }
    }

    /** Working hours (9 to 18) there right now. */
    fun isWorking(zone: ZoneId, at: Instant): Boolean = ZonedDateTime.ofInstant(at, zone).hour in 9 until 18
}
