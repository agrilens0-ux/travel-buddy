package com.travelmate.app.logic

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The two clocks on the dashboard: where you are now, and your saved home. */
object HomeClock {
    /** "6:40 PM" or "18:40", following the phone's 12/24-hour setting. */
    fun time(now: Instant, zone: ZoneId, twentyFourHour: Boolean, locale: Locale = Locale.getDefault()): String =
        ZonedDateTime.ofInstant(now, zone).format(DateTimeFormatter.ofPattern(if (twentyFourHour) "HH:mm" else "h:mm a", locale))

    /** "Thu 26 Nov". */
    fun day(now: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        ZonedDateTime.ofInstant(now, zone).format(DateTimeFormatter.ofPattern("EEE d MMM", locale))

    /** Where the home date is compared with the date where you are: "same day", "tomorrow" or "yesterday". */
    fun dayNote(now: Instant, here: ZoneId, home: ZoneId): String {
        val a = ZonedDateTime.ofInstant(now, here).toLocalDate(); val b = ZonedDateTime.ofInstant(now, home).toLocalDate()
        return when { b.isAfter(a) -> "tomorrow"; b.isBefore(a) -> "yesterday"; else -> "same day" }
    }

    /** "same time as home", "3.5 h ahead of home" or "5 h behind home" (here compared with home). */
    fun difference(now: Instant, here: ZoneId, home: ZoneId): String {
        val minutes = (here.rules.getOffset(now).totalSeconds - home.rules.getOffset(now).totalSeconds) / 60
        if (minutes == 0) return "same time as home"
        val a = Math.abs(minutes); val hours = a / 60; val rest = a % 60
        // whole and half hours as "4.5 h"; other gaps (Nepal is 15 minutes off India) in plain minutes
        val n = when { rest == 0 -> "$hours h"; rest == 30 && hours > 0 -> "$hours.5 h"; hours == 0 -> "$rest min"; else -> "$hours h $rest min" }
        return if (minutes > 0) "$n ahead of home" else "$n behind home"
    }

    /** The city part of a zone id: "Asia/Ho_Chi_Minh" becomes "Ho Chi Minh". Old spellings show their current name ("Calcutta" shows as "Kolkata"). */
    fun city(zoneId: String): String = (modern[zoneId] ?: zoneId).substringAfter('/').replace('_', ' ')

    /**
     * The zone for the HERE clock. Normally the phone's own. But if the phone's clock is off (for example automatic time zone is turned off
     * and you flew somewhere new) and the country you are in has ONE time zone, that country's time is the true local time.
     * Countries with several zones keep the phone's zone, because the app cannot tell which one you are in.
     */
    fun hereZone(phone: ZoneId, countryZones: List<String>, now: Instant): ZoneId {
        val only = countryZones.singleOrNull()?.let { parse(it) } ?: return phone
        return if (only.rules.getOffset(now) == phone.rules.getOffset(now)) phone else only
    }

    /** A zone id that this phone understands, or null. */
    fun parse(zoneId: String?): ZoneId? = zoneId?.takeIf { it.contains('/') }?.let { runCatching { ZoneId.of(it) }.getOrNull() }

    private val modern = mapOf("Asia/Calcutta" to "Asia/Kolkata", "Asia/Saigon" to "Asia/Ho_Chi_Minh", "Asia/Katmandu" to "Asia/Kathmandu", "Asia/Rangoon" to "Asia/Yangon", "Europe/Kiev" to "Europe/Kyiv")

    /**
     * From the list of zones of a country: old names become their current names (when this phone knows them), and zones whose
     * clocks always show the same time collapse to the first one, so the traveller picks a time, not a spelling.
     */
    fun cleanZones(raw: List<String>): List<String> {
        val ok = raw.map { id -> modern[id]?.takeIf { parse(it) != null } ?: id }
            .filter { it.contains('/') && !it.startsWith("Etc/") && parse(it) != null }.distinct()
        val seen = HashSet<String>()
        val jan = Instant.parse("2026-01-01T00:00:00Z"); val jul = Instant.parse("2026-07-01T00:00:00Z")
        return ok.filter { id -> val r = ZoneId.of(id).rules; seen.add("${r.getOffset(jan).totalSeconds}/${r.getOffset(jul).totalSeconds}") }
    }
}
