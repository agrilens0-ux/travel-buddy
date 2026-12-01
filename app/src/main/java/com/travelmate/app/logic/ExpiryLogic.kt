package com.travelmate.app.logic

import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Pure date rules for document expiry. Dates are whole days (epoch day), so time zones never shift them. */
object ExpiryLogic {
    /** Reminders fire when a document first gets within this many days (and once more when expired). */
    val THRESHOLDS = listOf(180, 90, 30, 7, 0, -1)

    enum class Status { NONE, OK, SOON, URGENT, EXPIRED }

    val TYPES: List<String> get() = DocFields.TYPES

    fun daysLeft(expiryDay: Long, today: LocalDate): Long = expiryDay - today.toEpochDay()

    fun status(expiryDay: Long?, today: LocalDate): Status {
        if (expiryDay == null) return Status.NONE
        val d = daysLeft(expiryDay, today)
        return when {
            d < 0 -> Status.EXPIRED
            d <= 30 -> Status.URGENT
            d <= 90 -> Status.SOON
            else -> Status.OK
        }
    }

    fun describe(expiryDay: Long?, today: LocalDate): String {
        if (expiryDay == null) return "No expiry date"
        val d = daysLeft(expiryDay, today)
        return when {
            d < 0 -> "Expired ${-d} day${if (-d == 1L) "" else "s"} ago"
            d == 0L -> "Expires today"
            d == 1L -> "Expires tomorrow"
            d < 60 -> "Expires in $d days"
            else -> "Expires in ${d / 30} months"
        }
    }

    /**
     * The stage to treat as already announced. Time only moves forward, so days left can never be above the stage announced; if it is, the
     * expiry date was edited (a renewed passport) and the new date starts again from the beginning. Kept apart from [thresholdToNotify],
     * whose output the shared golden vectors pin.
     */
    fun announcedStage(daysLeft: Long, lastNotified: Int?): Int? = lastNotified?.takeIf { daysLeft <= it }

    /**
     * Which reminder (if any) should be sent now. Returns the smallest threshold already reached that
     * has not been announced yet, so each stage is announced once and a long gap never floods the user.
     */
    fun thresholdToNotify(daysLeft: Long, lastNotified: Int?): Int? {
        val reached = THRESHOLDS.filter { daysLeft <= it }
        val smallest = reached.minOrNull() ?: return null
        return if (lastNotified == null || smallest < lastNotified) smallest else null
    }

    /**
     * Kept only because the shared golden vectors (docs/ios) pin its output. The wallet no longer shows it: there is no universal
     * six-month rule, so the wallet uses [DocFields.passportVsTrip] (dates against the trip, "check the destination's rule").
     */
    fun passportWarning(type: String, expiryDay: Long?, today: LocalDate): String? {
        if (type != "Passport" || expiryDay == null) return null
        val d = daysLeft(expiryDay, today)
        return if (d in 0..183) "Under 6 months left. Many countries will not let you enter." else null
    }

    /** Accepts 2027-03-15 or 15/03/2027 or 15-03-2027. Returns the epoch day, or null if not a real date. */
    fun parseDate(text: String): Long? {
        val t = text.trim()
        return try {
            when {
                Regex("""\d{4}-\d{1,2}-\d{1,2}""").matches(t) -> {
                    val (y, m, d) = t.split('-').map { it.toInt() }; LocalDate.of(y, m, d)
                }
                Regex("""\d{1,2}[/-]\d{1,2}[/-]\d{4}""").matches(t) -> {
                    val (d, m, y) = t.split('/', '-').map { it.toInt() }; LocalDate.of(y, m, d)
                }
                else -> null
            }?.toEpochDay()
        } catch (e: java.time.DateTimeException) { null } catch (e: DateTimeParseException) { null }
    }

    fun format(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()
}
