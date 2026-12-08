package com.travelmate.app.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * "Ready to go?": the checklist of a trip, in four groups. Everything the app can see for itself is checked automatically
 * (language pack, saved map, rates, documents, contacts, backup, notifications...). Only what the phone cannot know
 * (a visa you checked, insurance you bought, forex or cash, a roaming plan or eSIM) is a tick the traveller sets, stored per trip.
 * Pure: the screen gathers [ReadyFacts], this file judges them. See docs/TRIP-MODEL.md (Readiness).
 */
data class ReadyFacts(
    val country: String = "",
    val countryName: String = "",
    val languageNeeded: Boolean = false, val languageReady: Boolean = false, val languageName: String = "",
    val speechApplicable: Boolean = false, val speechReady: Boolean = false,
    val mapSaved: Boolean = false, val mapPlacesOnly: Boolean = false,
    val planCount: Int = 0,
    val currencyNeeded: Boolean = false, val ratesAgeDays: Long? = null,
    /** Latest expiry day of a saved passport, or null. */
    val passportExpiry: LocalDate? = null,
    /** A passport is saved (with or without an expiry date). */
    val hasPassportDoc: Boolean = false,
    val hasVisaDoc: Boolean = false, val hasInsuranceDoc: Boolean = false, val hasFlightBooking: Boolean = false,
    val hasHotelDoc: Boolean = false, val hasHotelPin: Boolean = false,
    val contacts: Int = 0, val medicalFilled: Boolean = false,
    val backupDaysAgo: Long? = null, val notificationsOn: Boolean = false,
    /** Keys of the checks the traveller ticked by hand for this trip. */
    val manual: Set<String> = emptySet(),
)

object ReadyGo {
    const val G_DOCS = "Documents"
    const val G_OFFLINE = "Offline preparation"
    const val G_MONEY = "Money and connectivity"
    const val G_SAFETY = "Safety"
    val GROUPS = listOf(G_DOCS, G_OFFLINE, G_MONEY, G_SAFETY)

    const val PASSPORT = "docs.passport"; const val VISA = "docs.visa"; const val INSURANCE = "docs.insurance"
    const val FLIGHT = "docs.flight"; const val HOTEL = "docs.hotel"
    const val LANGUAGE = "offline.language"; const val SPEECH = "offline.speech"; const val MAPS = "offline.maps"; const val ITINERARY = "offline.itinerary"
    const val RATES = "money.rates"; const val FOREX = "money.forex"; const val CONNECT = "money.connect"
    const val CONTACTS = "safety.contacts"; const val MEDICAL = "safety.medical"; const val BACKUP = "safety.backup"; const val NOTIFY = "safety.notifications"; const val KIT = "safety.kit"

    /** Checks the traveller may tick by hand. For visa and insurance a saved document counts too. */
    val MANUAL = setOf(VISA, INSURANCE, FOREX, CONNECT)
    fun isManual(key: String) = key in MANUAL

    /**
     * Passport rules the app has VERIFIED, as country code to months of validity needed after leaving. Deliberately empty:
     * rules differ by country and change, so the app never applies a universal "6 months" rule. Add a country only with an official source.
     */
    val verifiedPassportMonths: Map<String, Int> = emptyMap()

    /** Where "Fix this" goes: (group, sub page) for the app's navigation, or null. */
    fun fixFor(key: String): Pair<String, String>? = when (key) {
        PASSPORT, VISA, INSURANCE, FLIGHT, HOTEL -> "Trip" to "Docs"
        LANGUAGE, SPEECH -> "Translate" to "Languages"
        MAPS -> "Trip" to "Maps"
        ITINERARY -> "Trip" to "Plan"
        RATES -> "Money" to "Currency"
        CONTACTS, MEDICAL, BACKUP -> "More" to "Safety"
        KIT -> "More" to "Kit"
        NOTIFY -> "System" to "Notifications"
        else -> null
    }

    /** The trip's last day: its end date, else today plus the planned days, else null. */
    fun tripEnd(trip: Trip, today: LocalDate): LocalDate? =
        if (trip.hasDates) trip.endDay else if (trip.plannedDays > 0) today.plusDays(trip.plannedDays.toLong() - 1) else null

    /** Compares the passport expiry with the END of the trip. Never a universal rule: says "check this country's rule" unless one is verified. */
    fun passport(expiry: LocalDate?, trip: Trip, today: LocalDate, rules: Map<String, Int> = verifiedPassportMonths, hasDoc: Boolean = false): ReadyCheck {
        val title = "Passport valid for this trip"
        if (expiry == null) return ReadyCheck(PASSPORT, title, false, G_DOCS,
            if (hasDoc) "Your passport is saved, but it has no expiry date. Open it in Documents and add the date." else "No passport saved. Add it in Documents with its expiry date.")
        val fmt = expiry.toString()
        if (!expiry.isAfter(today)) return ReadyCheck(PASSPORT, title, false, G_DOCS, "Your passport expired on $fmt.")
        val end = tripEnd(trip, today)
            ?: return ReadyCheck(PASSPORT, title, false, G_DOCS, "Expires $fmt. Add the trip dates so I can compare it with your last day, and check this country's rule.")
        val months = rules[trip.country.lowercase()]
        if (months != null) {
            val need = end.plusMonths(months.toLong())
            return if (!expiry.isBefore(need)) ReadyCheck(PASSPORT, title, true, G_DOCS, "Expires $fmt. ${countryLabel(trip)} asks for $months months after you leave (until $need): you have that.")
            else ReadyCheck(PASSPORT, title, false, G_DOCS, "Expires $fmt, but ${countryLabel(trip)} asks for $months months after you leave (until $need).")
        }
        val left = ChronoUnit.DAYS.between(end, expiry)
        return if (left > 0) ReadyCheck(PASSPORT, title, true, G_DOCS, "Expires $fmt, $left ${if (left == 1L) "day" else "days"} after your trip ends on $end. Check this country's rule: many want extra validity after you leave, and this app does not know it.")
        else ReadyCheck(PASSPORT, title, false, G_DOCS, "Expires $fmt, which is before your trip ends on $end. You could not travel on it for the whole trip.")
    }

    private fun countryLabel(trip: Trip) = if (trip.country.isBlank()) "This country" else trip.country.uppercase()

    fun evaluate(f: ReadyFacts, trip: Trip, today: LocalDate): List<ReadyCheck> {
        val place = f.countryName.ifBlank { "this trip" }
        val out = ArrayList<ReadyCheck>()
        out += passport(f.passportExpiry, trip, today, hasDoc = f.hasPassportDoc)
        val visaOk = f.hasVisaDoc || VISA in f.manual
        out += ReadyCheck(VISA, "Visa and entry requirements checked", visaOk, G_DOCS,
            if (f.hasVisaDoc) "A visa is saved in Documents." else if (VISA in f.manual) "You ticked this as checked." else "Check the entry rules for $place on the official government site, then tick this or save the visa.")
        val insOk = f.hasInsuranceDoc || INSURANCE in f.manual
        out += ReadyCheck(INSURANCE, "Travel insurance", insOk, G_DOCS,
            if (f.hasInsuranceDoc) "Insurance is saved in Documents." else if (INSURANCE in f.manual) "You ticked this as bought." else "Save the policy in Documents, or tick this once you have bought it.")
        out += ReadyCheck(FLIGHT, "Flight booking saved", f.hasFlightBooking, G_DOCS,
            if (f.hasFlightBooking) "A ticket or flight is saved." else "Save your ticket in Documents, or add the flight to My plan.")
        val hotelOk = f.hasHotelDoc || f.hasHotelPin
        out += ReadyCheck(HOTEL, "Hotel booking saved", hotelOk, G_DOCS,
            if (f.hasHotelDoc) "A hotel booking is saved in Documents." else if (f.hasHotelPin) "Your hotel place is saved on the map." else "Save the hotel place (and its booking) so Take me back can find it.")

        out += ReadyCheck(LANGUAGE, "Language pack", !f.languageNeeded || f.languageReady, G_OFFLINE,
            if (!f.languageNeeded) "English is widely used here, no pack needed." else if (f.languageReady) "${f.languageName} is downloaded. Translation works offline." else "Download ${f.languageName.ifBlank { "the language" }} so translation works with no signal.")
        out += ReadyCheck(SPEECH, "Offline speech", !f.speechApplicable || f.speechReady, G_OFFLINE,
            if (!f.speechApplicable) "Not needed, or no offline model exists for this language (the phone's speech service is used)." else if (f.speechReady) "Installed. Speak and Talk can listen with no internet." else "Download it so Speak and Talk work with no internet.")
        out += ReadyCheck(MAPS, "Offline maps", f.mapSaved, G_OFFLINE,
            if (f.mapSaved) "A map area is saved on this phone." else if (f.mapPlacesOnly) "Only the list of places is saved, not the map pictures. Save the area again on the map." else "Save the city or the area around your hotel so the map shows with no signal.")
        out += ReadyCheck(ITINERARY, "Offline itinerary", f.planCount > 0, G_OFFLINE,
            if (f.planCount > 0) "${f.planCount} ${if (f.planCount == 1) "item" else "items"} in My plan, kept on this phone." else "Nothing in My plan yet. Add your flights, hotel and meetings.")

        val ratesOk = !f.currencyNeeded || (f.ratesAgeDays != null && f.ratesAgeDays <= 3)
        out += ReadyCheck(RATES, "Exchange rates saved", ratesOk, G_MONEY,
            if (!f.currencyNeeded) "Same currency as home." else if (f.ratesAgeDays == null) "No rates saved yet. Update once while online." else if (f.ratesAgeDays <= 3) "Fresh (${f.ratesAgeDays} ${if (f.ratesAgeDays == 1L) "day" else "days"} old)." else "Saved ${f.ratesAgeDays} days ago. Update while online.")
        out += ReadyCheck(FOREX, "Forex card or cash", FOREX in f.manual, G_MONEY,
            if (FOREX in f.manual) "You ticked this as sorted." else "The app cannot see this. Tick it once you have a card that works abroad or some cash.")
        out += ReadyCheck(CONNECT, "Roaming or eSIM", CONNECT in f.manual, G_MONEY,
            if (CONNECT in f.manual) "You ticked this as sorted." else "The app cannot see this. Tick it once your roaming plan or eSIM is ready.")

        out += ReadyCheck(CONTACTS, "Emergency contacts", f.contacts > 0, G_SAFETY,
            if (f.contacts > 0) "${f.contacts} saved." else "Add at least one person to call, in Menu > Backup and security.")
        out += ReadyCheck(MEDICAL, "Medical information", f.medicalFilled, G_SAFETY,
            if (f.medicalFilled) "Your medical card is filled in." else "Fill in blood group, allergies and medicines on your medical card.")
        val kitMissing = EmergencyKit.kitMissing(f.medicalFilled, f.contacts, f.hasInsuranceDoc || INSURANCE in f.manual)
        out += ReadyCheck(KIT, "Emergency kit set up", kitMissing.isEmpty(), G_SAFETY,
            if (kitMissing.isEmpty()) "Medical card, emergency contact and insurance are all saved." else "Still missing: ${kitMissing.joinToString(", ")}. Open Menu > Emergency kit.")
        out += ReadyCheck(BACKUP, "Encrypted backup", f.backupDaysAgo != null && f.backupDaysAgo <= 30, G_SAFETY,
            if (f.backupDaysAgo == null) "No backup yet. If the phone is lost, you would lose everything." else if (f.backupDaysAgo <= 30) "Last backup ${f.backupDaysAgo} ${if (f.backupDaysAgo == 1L) "day" else "days"} ago." else "Last backup was ${f.backupDaysAgo} days ago.")
        out += ReadyCheck(NOTIFY, "Notifications enabled", f.notificationsOn, G_SAFETY,
            if (f.notificationsOn) "Plan and task reminders will reach you." else "Turn notifications on in phone Settings so reminders can reach you.")
        return out
    }

    /** "3 of 4 checks" for one group. */
    fun groupSummary(checks: List<ReadyCheck>, group: String): ReadySummary =
        checks.filter { it.group == group }.let { g -> ReadySummary(g.count { it.ok }, g.size) }

    fun checksText(s: ReadySummary) = "${s.done} of ${s.total} ${if (s.total == 1) "check" else "checks"}"

    /** Manual ticks as one text per trip: a set of keys. Only keys of [MANUAL] are ever kept. */
    fun parseManual(json: String?): Map<String, Set<String>> = runCatching {
        val o = org.json.JSONObject(json ?: return emptyMap())
        o.keys().asSequence().mapNotNull { k -> o.optJSONArray(k)?.let { a -> k to (0 until a.length()).map { a.optString(it) }.filter { it in MANUAL }.toSet() } }.toMap()
    }.getOrDefault(emptyMap())

    fun encodeManual(m: Map<String, Set<String>>): String =
        org.json.JSONObject().also { o -> m.filterValues { it.isNotEmpty() }.forEach { (k, v) -> o.put(k, org.json.JSONArray(v.toList().sorted())) } }.toString()

    fun withTick(m: Map<String, Set<String>>, tripId: String, key: String, on: Boolean): Map<String, Set<String>> {
        if (key !in MANUAL) return m
        val cur = m[tripId].orEmpty()
        return m + (tripId to if (on) cur + key else cur - key)
    }
}
