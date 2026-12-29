package com.travelmate.app.logic

import java.util.Locale

// ============================== travel modes ==============================

data class Tile(val key: String, val label: String, val group: String, val sub: String)

/** The kind of trip. It changes which shortcuts Home shows first, a few tips, and (for Senior) text size. Nothing is sent anywhere. */
enum class TravelMode(val label: String, val blurb: String, val tiles: List<Tile>, val tips: List<String>, val textScale: Float = 1f) {
    BUSINESS(
        "Business", "Meetings, clients, expenses and time at home.",
        listOf(
            Tile("chat", "Talk", "Translate", "Talk"), Tile("meet", "Meetings", "Trip", "Meetings"), Tile("clients", "Clients", "Trip", "Clients"),
            Tile("expenses", "Expenses", "More", "Expenses"), Tile("docs", "Documents", "Trip", "Docs"), Tile("currency", "Currency", "More", "Currency"),
        ),
        listOf("Scan a business card in Clients: it saves the name, phone and email.", "Mark expenses as business to export them for your company.", "Check Time for the hours when a call home suits both of you."),
    ),
    HOLIDAY(
        "Holiday", "Sights, food, maps and a relaxed plan.",
        listOf(
            Tile("camera", "Camera", "Translate", "Camera"), Tile("nearby", "Nearby", "Trip", "Nearby"), Tile("maps", "Maps", "Trip", "Maps"),
            Tile("plan", "My plan", "Trip", "Plan"), Tile("phrases", "Phrases", "Translate", "Phrases"), Tile("expenses", "Expenses", "More", "Expenses"),
        ),
        listOf("Point the camera at a menu or sign to read it.", "Ask the AI guide to plan a day around your hotel.", "Save your hotel on the map once, then Take me back works with no signal."),
    ),
    FAMILY(
        "Family", "Keeping everyone together, safe and fed.",
        listOf(
            Tile("back", "Take me back", "Trip", "Back"), Tile("nearby", "Nearby", "Trip", "Nearby"), Tile("phrases", "Phrases", "Translate", "Phrases"),
            Tile("sos", "SOS", "More", "SOS"), Tile("expenses", "Split costs", "More", "Expenses"), Tile("docs", "Documents", "Trip", "Docs"),
        ),
        listOf("Add every family member's passport in Documents so the expiry reminders cover everyone.", "Fill in the medical card for allergies and conditions.", "Save a meeting point as a Safe place, so anyone who is separated can find it."),
    ),
    SOLO(
        "Solo", "Independent, careful and easy to reach.",
        listOf(
            Tile("back", "Take me back", "Trip", "Back"), Tile("sos", "SOS", "More", "SOS"), Tile("nearby", "Nearby", "Trip", "Nearby"),
            Tile("maps", "Maps", "Trip", "Maps"), Tile("chat", "Translate", "Translate", "Speak"), Tile("expenses", "Expenses", "More", "Expenses"),
        ),
        listOf("Add a trusted contact in Menu > Backup and security, then SOS can text your location in one tap.", "Share your location from Take me back when you meet someone new.", "Back up your data before you travel."),
    ),
    SENIOR(
        "Senior and accessible", "Larger text and the simplest shortcuts.",
        listOf(
            Tile("back", "Take me back", "Trip", "Back"), Tile("sos", "SOS", "More", "SOS"), Tile("chat", "Translate", "Translate", "Speak"),
            Tile("ask", "Ask for help", "AI", "Assistant"), Tile("docs", "Documents", "Trip", "Docs"), Tile("nearby", "Nearby", "Trip", "Nearby"),
        ),
        listOf("Text is larger in this mode.", "Fill in the medical card so a doctor can read it for you.", "Ask Travel Buddy in plain words, for example \"take me to my hotel\"."),
        textScale = 1.3f,
    );

    companion object {
        fun from(name: String?): TravelMode = entries.firstOrNull { it.name == name } ?: HOLIDAY
    }
}

// ============================== business card ==============================

object CardParser {
    data class Parsed(val name: String, val company: String, val role: String, val phone: String, val email: String)

    private val email = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val phone = Regex("""(?:\+|00)?\d[\d\s().\-]{6,}\d""")
    private val roleWords = Regex("""(?i)\b(manager|director|ceo|cto|cfo|coo|engineer|sales|founder|co-?founder|president|vice|head|officer|executive|consultant|partner|owner|chairman|representative|buyer|supervisor)\b""")
    private val companyWords = Regex("""(?i)\b(ltd|limited|inc|corp|corporation|co\.|company|llc|gmbh|pvt|plc|jsc|group|trading|industries|international|enterprises|holdings|solutions|technologies|bv|ag|sa|sdn bhd)\b""")

    /** Picks the likely fields out of the lines of text read from a card. It is a best guess; the user can correct every field. */
    fun parse(lines: List<String>): Parsed {
        val all = lines.flatMap { it.lines() }.map { it.trim() }.filter { it.isNotEmpty() }
        val mail = all.firstNotNullOfOrNull { email.find(it)?.value }.orEmpty()
        val tel = all.filter { !email.containsMatchIn(it) }.firstNotNullOfOrNull { l ->
            phone.find(l)?.value?.takeIf { v -> v.count { it.isDigit() } in 8..15 }?.trim()
        }.orEmpty()
        val role = all.firstOrNull { roleWords.containsMatchIn(it) && it.none { c -> c.isDigit() } && !email.containsMatchIn(it) }.orEmpty()
        val company = all.firstOrNull { companyWords.containsMatchIn(it) && !email.containsMatchIn(it) && it != role }.orEmpty()
        val name = all.firstOrNull { l ->
            l != role && l != company && !email.containsMatchIn(l) && l.none { it.isDigit() } && !l.contains("www.", true) &&
                l.split(" ").size in 2..4 && l.all { it.isLetter() || it == ' ' || it == '.' || it == '-' || it == '\'' }
        }.orEmpty()
        return Parsed(name, company, role, tel, mail)
    }
}

// ============================== SOS ==============================

object SosLogic {
    /** The text sent to a trusted contact. Uses an OpenStreetMap link so it opens in any browser. */
    fun smsBody(lat: Double, lon: Double, accuracyM: Float?, ageMinutes: Long, name: String = ""): String {
        val l = String.format(Locale.US, "%.5f", lat); val o = String.format(Locale.US, "%.5f", lon)
        val who = if (name.isBlank()) "" else " This is $name."
        val acc = accuracyM?.let { ", accurate to about ${it.toInt()} m" } ?: ""
        val old = if (ageMinutes >= 5) " (position from $ageMinutes minutes ago)" else ""
        return "I need help.$who My location: https://www.openstreetmap.org/?mlat=$l&mlon=$o#map=17/$l/$o ($l, $o$acc)$old. Sent from Travel Buddy."
    }

    /** The same call for help when the phone has no GPS position (indoors, airplane mode, location off): better a message without a position than none. */
    fun smsBodyNoPosition(name: String = ""): String =
        "I need help." + (if (name.isBlank()) "" else " This is $name.") + " My phone could not find my GPS position, so I cannot send where I am. Please call me. Sent from Travel Buddy."

    fun smsTarget(phone: String): String = "smsto:" + phone.filter { it.isDigit() || it == '+' }

    /** The medical card as plain lines, skipping empty fields. Used for the screen and for sharing with a doctor. */
    fun cardLines(c: com.travelmate.app.data.MedicalCard): List<Pair<String, String>> = listOf(
        "Name" to c.fullName, "Blood group" to c.bloodGroup, "Allergies" to c.allergies, "Conditions" to c.conditions,
        "Medication" to c.medications, "Insurance" to c.insurance, "Embassy" to c.embassy,
    ).filter { it.second.isNotBlank() }

    val lostPassportSteps = listOf(
        "Report it to the local police and ask for a written report.",
        "Contact your embassy or consulate for an emergency travel document.",
        "Bring your passport copy or photo (check Documents) and passport photos.",
        "Tell your hotel, and your airline if you fly soon.",
        "If a visa was inside it, ask the embassy how to replace that too.",
    )
}

// ============================== reminders and battery ==============================

object Reliability {
    data class Check(val title: String, val ok: Boolean, val fix: String)

    /** What can stop a reminder from appearing on time. [fix] says what to change when [ok] is false. */
    fun evaluate(notificationsOn: Boolean, ignoringBatteryOptimisation: Boolean): List<Check> = listOf(
        Check("Notifications allowed", notificationsOn, "Allow notifications for Travel Buddy in the phone settings, or no reminder can show."),
        Check("Not limited by battery saver", ignoringBatteryOptimisation, "Some phones delay or stop reminders to save battery. Set Travel Buddy to \"Unrestricted\" or \"Don't optimise\"."),
    )
}
