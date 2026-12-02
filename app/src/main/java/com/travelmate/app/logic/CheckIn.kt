package com.travelmate.app.logic

import java.util.Locale

/**
 * The safety check-in: you say "I will be fine for the next 2 hours". If the time passes and you have not tapped "I'm okay", the app
 * notifies you, and one tap prepares a text to your trusted contact with your last known position. The app cannot send the text by itself
 * (it has no permission to, on purpose), and it cannot act if the phone is lost, off or has no signal. This is the pure part: timing and wording.
 */
object CheckInLogic {
    /** Minutes you can choose from. */
    val choices = listOf(30, 60, 120, 240, 480)

    /** A second notification follows this long after the first one, if you still have not checked in. */
    const val FOLLOW_UP_MIN = 15L

    /** Shortest and longest check-in you can set. */
    const val MIN_MINUTES = 15
    const val MAX_MINUTES = 24 * 60

    fun clamp(min: Int): Int = min.coerceIn(MIN_MINUTES, MAX_MINUTES)

    /** One step of the "+" button: 15 min up to 2 h, then 30 min up to 8 h, then 1 h. */
    fun stepUp(min: Int): Int = clamp(min + if (min < 120) 15 else if (min < 480) 30 else 60)

    /** One step of the "-" button, mirroring [stepUp] so + then - returns to where you were. */
    fun stepDown(min: Int): Int = clamp(min - if (min <= 120) 15 else if (min <= 480) 30 else 60)

    fun choiceLabel(min: Int): String = duration(min.toLong())

    private fun duration(min: Long): String = if (min < 60) "$min min" else "${min / 60} h" + if (min % 60 != 0L) " ${min % 60} min" else ""

    /** "1 h 20 min left" before the deadline, "time is up 12 min ago" after it. */
    fun remainingText(deadlineMillis: Long, nowMillis: Long): String {
        val minutes = Math.ceil((deadlineMillis - nowMillis) / 60_000.0).toLong()
        return if (minutes > 0) "${duration(minutes)} left" else if (minutes < 0) "time is up ${duration(-minutes)} ago" else "time is up"
    }

    fun isDue(deadlineMillis: Long, nowMillis: Long): Boolean = nowMillis >= deadlineMillis

    /** Adds time, counting from the later of the old deadline and now, so extending an overdue check-in gives a full new period. */
    fun extended(deadlineMillis: Long, nowMillis: Long, addMinutes: Int): Long = maxOf(deadlineMillis, nowMillis) + addMinutes * 60_000L

    /** The text for the trusted contact. [lat]/[lon] may be null when no position is known. */
    fun alertText(timeText: String, name: String, lat: Double?, lon: Double?, accuracyM: Float?, ageMinutes: Long): String {
        val who = if (name.isBlank()) "" else " This is $name."
        val where = if (lat == null || lon == null) " I could not read my position." else {
            val la = String.format(Locale.US, "%.5f", lat); val lo = String.format(Locale.US, "%.5f", lon)
            val acc = accuracyM?.let { ", accurate to about ${it.toInt()} m" } ?: ""
            val old = if (ageMinutes >= 5) " (position from $ageMinutes minutes ago)" else ""
            " My last known location: https://www.openstreetmap.org/?mlat=$la&mlon=$lo#map=17/$la/$lo ($la, $lo$acc)$old."
        }
        return "I set a safety check-in for $timeText and have not confirmed that I am okay.$who$where Please try to call me. Sent from Travel Buddy."
    }

    /** What to do if the phone itself is lost or stolen, in the order that matters. Written to work from any other phone or computer. */
    val lostPhoneSteps = listOf(
        "From another phone or a computer, open Google's Find My Device (android.com/find). Ring it, lock it, and if it is gone for good, erase it.",
        "Call your mobile provider and ask them to block the SIM. Ask about a replacement SIM or eSIM.",
        "From a safe device, change the password of your email and Google account first, then banking and other important accounts.",
        "Call your bank or card company to freeze the cards that were on the phone or in its wallet app.",
        "Report it to the local police and keep the written report. Your insurance will ask for it.",
        "Tell your hotel and your trusted contact, and tell your employer if it holds work data.",
        "On a new phone, install Travel Buddy and restore your encrypted backup (Menu > Backup and security). The data on the lost phone is encrypted and your PIN protects it.",
    )

    /** Things to do BEFORE the trip, so a lost phone is an inconvenience and not a disaster. */
    val prepSteps = listOf(
        "Find My Device is switched on (phone Settings > Google > Find My Device).",
        "A screen lock is set, and Travel Buddy has its own PIN.",
        "My phone's IMEI number is written down somewhere safe (dial *#06# to see it).",
        "My bank's and cards' emergency phone numbers are saved outside the phone (on paper or with a friend).",
        "I have made a recent encrypted backup in Travel Buddy.",
    )
}
