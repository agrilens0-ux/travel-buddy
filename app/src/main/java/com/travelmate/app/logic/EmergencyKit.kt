package com.travelmate.app.logic

import java.util.Locale

/**
 * Emergency kit: pure rules (no Android). Four jobs: what the lock-screen card may show, the "where I am" text, the big-text phrases,
 * and the "if something is lost" steps. Screens in ui/EmergencyKitScreen.kt, storage in data/KitStore.kt.
 * Facts about embassies are in [IndiaMissions] and only contain what was read on an official page (docs/factcheck/emergency.md).
 */
enum class KitField(val label: String) {
    NAME("Name"), BLOOD("Blood group"), ALLERGIES("Allergies"), CONDITIONS("Medical conditions"), MEDICINES("Medicines"),
    CONTACTS("Emergency contacts"), LANGUAGE("Language I speak"), HOTEL("Hotel name and address"),
}

/** The real values, taken from the medical card, contacts, the active trip and the traveller's own text. */
data class KitSource(
    val name: String = "", val blood: String = "", val allergies: String = "", val conditions: String = "", val medicines: String = "",
    val contacts: List<Pair<String, String>> = emptyList(),      // name to phone
    val language: String = "", val hotel: String = "",
)

object EmergencyKit {
    /** What a paramedic needs first. Conditions, language and hotel stay off until the traveller ticks them. */
    val DEFAULT_VISIBLE: Set<KitField> = setOf(KitField.NAME, KitField.BLOOD, KitField.ALLERGIES, KitField.MEDICINES, KitField.CONTACTS)

    const val GENERIC_TITLE = "Emergency information"
    const val GENERIC_TEXT = "No personal details are shown on this screen. If you found this phone and someone needs help, call the local emergency number."
    const val NOTIF_TEXT = "Tap for emergency information"

    /** Only the ticked fields, only the ones that have a value, in a fixed order. This is exactly what is copied to the lock-screen card. */
    fun visibleLines(src: KitSource, visible: Set<KitField>): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (f in KitField.values()) {
            if (f !in visible) continue
            val v = when (f) {
                KitField.NAME -> src.name; KitField.BLOOD -> src.blood; KitField.ALLERGIES -> src.allergies
                KitField.CONDITIONS -> src.conditions; KitField.MEDICINES -> src.medicines
                KitField.CONTACTS -> src.contacts.filter { it.second.isNotBlank() }.joinToString("\n") { "${it.first}: ${it.second}" }
                KitField.LANGUAGE -> src.language; KitField.HOTEL -> src.hotel
            }.trim()
            if (v.isNotEmpty()) out += f.label to v
        }
        return out
    }

    fun encodeFields(s: Set<KitField>): String = KitField.values().filter { it in s }.joinToString(",") { it.name }
    fun decodeFields(t: String?): Set<KitField> =
        if (t == null) DEFAULT_VISIBLE else t.split(",").mapNotNull { n -> KitField.values().firstOrNull { it.name == n } }.toSet()

    // ---- last known place ----

    /** A position and when the phone saw it (milliseconds since 1970). */
    data class Place(val lat: Double, val lon: Double, val accuracyM: Float?, val timeMillis: Long)

    /** "just now", "12 min ago", "2 h ago", "3 days ago". */
    fun ageText(ageMs: Long): String {
        val m = (ageMs / 60_000L).coerceAtLeast(0)
        return when {
            m < 2 -> "just now"
            m < 60 -> "$m min ago"
            m < 48 * 60 -> "${m / 60} h ago"
            else -> "${m / (24 * 60)} days ago"
        }
    }

    fun coords(lat: Double, lon: Double): String = String.format(Locale.US, "%.5f, %.5f", lat, lon)

    /** A link that opens in any maps app or browser and still carries the right numbers as text when there is no internet. */
    fun mapsLink(lat: Double, lon: Double): String = String.format(Locale.US, "https://maps.google.com/?q=%.5f,%.5f", lat, lon)

    /** The text sent to a trusted contact. [timeText] is the clock time already formatted for the phone's zone. */
    fun locationMessage(p: Place, nowMillis: Long, timeText: String, name: String = "", hotel: String = "", live: Boolean = false): String {
        val who = if (name.isBlank()) "" else " This is ${name.trim()}."
        val acc = p.accuracyM?.let { ", accurate to about ${it.toInt()} m" } ?: ""
        val age = (nowMillis - p.timeMillis).coerceAtLeast(0)
        val when_ = if (live || age < 2 * 60_000L) "at $timeText" else "last known place, seen at $timeText (${ageText(age)})"
        val stay = if (hotel.isBlank()) "" else " I am staying at: ${hotel.trim()}."
        return "I need help.$who My position $when_: ${mapsLink(p.lat, p.lon)} (${coords(p.lat, p.lon)}$acc).$stay Sent from Travel Buddy."
    }

    /** Message with no position at all, so the contact at least knows to call back. */
    fun noPositionMessage(name: String = "", hotel: String = ""): String {
        val who = if (name.isBlank()) "" else " This is ${name.trim()}."
        val stay = if (hotel.isBlank()) "" else " I am staying at: ${hotel.trim()}."
        return "I need help.$who My phone could not find my position.$stay Please call me. Sent from Travel Buddy."
    }

    // ---- big-text phrases ----

    class Phrase(val english: String, val extra: String = "")

    /** The phrases, in English. Translated on the phone with the downloaded language pack. [allergies] and [phone] are the traveller's own words. */
    fun phrases(allergies: String, phone: String): List<Phrase> {
        val out = ArrayList<Phrase>()
        out += Phrase("I need a doctor.")
        out += Phrase("Please call the police.")
        if (allergies.isNotBlank()) out += Phrase("I am allergic to ${allergies.trim().trimEnd('.')}.")
        out += Phrase("I am lost.")
        out += Phrase("Please call this number.", phone.trim())
        out += Phrase("Where is the hospital?")
        out += Phrase("Where is the pharmacy?")
        out += Phrase("Where is the embassy?")
        return out
    }

    // ---- if something is lost ----

    class Situation(val key: String, val title: String)

    val situations = listOf(
        Situation("passport", "Lost passport"), Situation("phone", "Lost phone"), Situation("wallet", "Lost wallet or cards"),
        Situation("bag", "Stolen bag"), Situation("medical", "Medical emergency abroad"), Situation("detained", "Arrested or detained"),
        Situation("disaster", "Natural disaster"),
    )

    /** What the app already knows for the active trip. Every field may be empty; steps never invent a value. */
    data class Context(
        val countryName: String = "",
        val numbers: List<EmergencyNumber> = emptyList(),
        val insurer: String = "", val insurancePhone: String = "", val hasPolicy: Boolean = false,
        val cardNotes: List<String> = emptyList(),
        val hotel: String = "",
        val mission: IndiaMissions.Mission? = null,
    )

    private fun numberText(c: Context) = if (c.numbers.isEmpty()) "the local emergency number" else c.numbers.joinToString(", ") { "${it.label} ${it.number}" }

    private fun embassyStep(c: Context, forWhat: String): String {
        val m = c.mission
        return if (m != null) "Contact the ${m.name}, ${m.city}, $forWhat. Address and phone are below."
        else "Contact your own country's embassy or consulate $forWhat. Use your government's official travel advice site to find it (a template for other nationalities is below)."
    }

    /** Short, numbered, at most 6 steps each. */
    fun steps(key: String, c: Context): List<String> {
        val where = if (c.countryName.isBlank()) "here" else "in ${c.countryName}"
        val ins = when {
            c.insurancePhone.isNotBlank() -> "Call your insurer${if (c.insurer.isBlank()) "" else " (${c.insurer})"} on ${c.insurancePhone}."
            c.hasPolicy -> "Call your insurer: the policy is in Documents."
            else -> "If you have travel insurance, call its 24 hour helpline."
        }
        return when (key) {
            "passport" -> listOf(
                "Report it to the local police $where and ask for a written report. Police: ${numberText(c)}.",
                embassyStep(c, "for an emergency travel document"),
                "Bring the police report, any copy or photo of the passport (see My documents below) and passport photos.",
                "Tell your hotel${if (c.hotel.isBlank()) "" else " (${c.hotel})"}, and your airline if you fly soon.",
                "If a visa was inside it, ask the embassy how to replace that too.",
            )
            "phone" -> listOf(
                "From another phone, call your own number and ask whoever answers to keep it safe.",
                "Use the phone's find-my-device website on another device to lock or erase it.",
                "Call your mobile company to block the SIM.",
                "Change the password of your email and of your payment apps.",
                "Report it to the police $where if it was stolen. You need the report for insurance.",
                "Your Travel Buddy data is protected by its PIN. Restore it from your backup on a new phone.",
            )
            "wallet" -> listOf(
                "Call your bank or card company at once to block every card." + if (c.cardNotes.isEmpty()) " Use the number on their website or app." else " Your saved numbers are below.",
                "Write down which cards were in it and when you last used them.",
                "Report it to the local police $where and get a written report.",
                "Check your bank app for payments you did not make.",
                "Ask your hotel or a nearby bank how to get cash sent to you.",
            )
            "bag" -> listOf(
                "Go somewhere safe and public. Do not follow the thief.",
                "Report it to the police $where. Police: ${numberText(c)}. Get a written report.",
                "Block cards and lock the phone if they were inside (see Lost phone and Lost wallet).",
                "If the passport was inside, ${embassyStep(c, "for an emergency travel document").replaceFirstChar { it.lowercase() }}",
                "Tell your hotel and your insurer. Keep the report for the claim.",
            )
            "medical" -> listOf(
                "Call the local emergency number: ${numberText(c)}.",
                "Show your emergency card (button on the Emergency kit page) to the doctor or ambulance crew.",
                ins,
                "Keep every bill and report for the insurance claim.",
                "Tell your emergency contact. Use Send my location if you need help to find you.",
            )
            "detained" -> listOf(
                "Stay calm. Do not resist or argue.",
                "Say clearly that you want to contact your embassy or consulate. " + if (c.mission != null) "The ${c.mission.name} is below." else "Use your government's official travel advice site to find it.",
                "Ask for a lawyer and an interpreter. Do not sign anything you do not understand.",
                "Give your passport name and your hotel${if (c.hotel.isBlank()) "" else " (${c.hotel})"}. Ask that someone you trust is told.",
                "Write down names, times and places as soon as you can.",
            )
            "disaster" -> listOf(
                "Get to a safe place first. Follow local police and official instructions. Emergency: ${numberText(c)}.",
                "Send a short text to your contact (Send my location). Texts often work when calls do not.",
                "Save phone battery: lower the brightness and close other apps.",
                "Keep your passport and phone with you. Fill a bottle with water if you can.",
                embassyStep(c, "to say you are safe"),
            )
            else -> emptyList()
        }
    }

    /** Documents that may be shown in the checklist: titles only. Numbers appear only after the traveller taps. */
    fun isCardBlockDoc(type: String, title: String): Boolean {
        val t = title.lowercase()
        return type != "Loyalty card" && (t.contains("card") || t.contains("bank") || t.contains("block"))
    }

    /** "Emergency kit set up" for the Ready check: medical card, a contact and insurance. Pure, so the check and its tests agree. */
    fun kitMissing(medicalFilled: Boolean, contacts: Int, hasInsurance: Boolean): List<String> =
        listOfNotNull(if (!medicalFilled) "medical card" else null, if (contacts <= 0) "an emergency contact" else null, if (!hasInsurance) "insurance" else null)
}

/**
 * Indian missions for the destinations in the app. ONLY items read on the mission's own official page on 2026-12-06 are here
 * (see docs/factcheck/emergency.md). A country not listed shows the "check official travel advice" link instead. Never add an entry from memory.
 * [phone] is the number the mission itself labels for emergencies or its main line; [phoneNote] says which.
 */
object IndiaMissions {
    class Mission(val iso: String, val name: String, val city: String, val address: String, val phone: String, val phoneNote: String, val url: String)

    const val CHECKED_ON = "2026-12-06"
    const val MEA_URL = "https://www.mea.gov.in"

    private fun m(iso: String, name: String, city: String, address: String, phone: String, note: String, url: String) = Mission(iso, name, city, address, phone, note, url)

    val all: List<Mission> = listOf(
        m("th", "Embassy of India", "Bangkok", "46, Prasarnmitr, Sukhumvit Soi 23, Bangkok 10110", "+66 61 881 9218", "emergency, Indian nationals in distress, after hours", "https://embassyofindiabangkok.gov.in/eoibk_pages/OTM"),
        m("vn", "Embassy of India", "Hanoi", "58-60 Tran Hung Dao Street, Cua Nam Ward, Hanoi", "+84 913 089 165", "emergency: passport theft, death, medical", "https://www.indembassyhanoi.gov.in/page/contact-us/"),
        m("jp", "Embassy of India", "Tokyo", "2-2-11 Kudan-Minami, Chiyoda-ku, Tokyo 102-0074", "+81 80 3301 5242", "24x7 emergency, Indian nationals in distress", "https://www.indembassy-tokyo.gov.in/"),
        m("my", "High Commission of India", "Kuala Lumpur", "Level 1, Wisma HRIH Lotus, No. 442 Jalan Pahang, Setapak, 53000 Kuala Lumpur", "+60 12 602 0360", "WhatsApp only, off-hours emergencies", "https://www.hcikl.gov.in/"),
        m("ph", "Embassy of India", "Manila", "Chancery: 2190 Paraiso St., Dasmarinas Village, Makati, Metro Manila", "(02) 8843-0101", "chancery main line", "https://www.eoimanila.gov.in/contact-us"),
        m("hk", "Consulate General of India", "Hong Kong", "Unit A, 16th Floor, United Centre, 95 Queensway, Admiralty, Hong Kong", "+852 9077 1083", "24/7 emergency, Indian nationals", "https://cgihk.gov.in/"),
        m("kr", "Embassy of India", "Seoul", "101, Hannam Dong, Dokseodang-ro, Yongsan-gu, Seoul 04419", "010-9356-4188", "the only number on the page", "https://www.indembassyseoul.gov.in/"),
        m("np", "Embassy of India", "Kathmandu", "Kapurdhara Marg 336, Kathmandu 44600", "+977 9851316807", "24x7 emergency", "https://www.indembkathmandu.gov.in/contacts"),
        m("kh", "Embassy of India", "Phnom Penh", "No. 50, Street No. 214, Samdech Pan Avenue, Sangkat Boeung Raing, Khan Daun Penh, Phnom Penh", "+855 92 881 676", "24-hour helpline, Indian nationals in distress", "https://www.embindpp.gov.in/"),
        m("ae", "Embassy of India", "Abu Dhabi", "Plot No. 10, Sector W-59/02, Diplomatic Area, off Sheikh Rashid bin Saeed Street, Abu Dhabi", "800 46342", "24x7 hotline, toll free inside the UAE", "https://www.indembassyuae.gov.in/page/hotlines-24x7/"),
        m("om", "Embassy of India", "Muscat", "Jami'at Al-Dowal Al-Arabiya Street, Diplomatic Area, Al Khuwair, P.O. Box 1727, PC 112", "+968 80071234", "emergency contact", "https://www.indemb-oman.gov.in/page/emergency-contacts/"),
        m("jo", "Embassy of India", "Amman", "No. 24, Al-Hidhab Street, Abdoun, Amman", "+962 770 422 276", "emergency consular mobile", "https://indembassy-amman.gov.in/Contactus.html"),
        m("eg", "Embassy of India", "Cairo", "5, Aziz Abaza Street, Zamalek, Cairo", "+20 2 2736 0052", "main line", "https://www.eoicairo.gov.in/page/contact-us/"),
        m("tr", "Embassy of India", "Ankara", "77, Cinnah Caddesi, Cankaya 06680, Ankara", "+90 535 490 4071", "emergency, Indian nationals in distress, after hours", "https://www.indembassyankara.gov.in/"),
        m("ke", "High Commission of India", "Nairobi", "UN Crescent, Gigiri, Nairobi", "+254 734 916 532", "emergency helpline, Indian nationals in distress", "https://www.hcinairobi.gov.in/eoinrb_pages/MjY4"),
        m("za", "High Commission of India", "Pretoria", "852, Francis Baard Street, Arcadia 0083, Pretoria", "+27 82 867 6851", "24/7 emergency line, call or WhatsApp", "https://www.hcipretoria.gov.in/page/emergency-cases-and-contacts/"),
        m("na", "High Commission of India", "Windhoek", "97, Nelson Mandela Avenue, Klein Windhoek", "+264 61 226037", "main line", "https://www.hciwindhoek.gov.in/contact.php"),
        m("sc", "High Commission of India", "Victoria, Mahe", "3rd floor, Maison Esplanade, Francis Rachel Street, Victoria, Mahe", "+248 2815777", "emergency contact", "https://www.hciseychelles.gov.in/page/contact-us/"),
        m("au", "High Commission of India", "Canberra", "15 Tench Street, Kingston ACT 2604", "+61 2 6225 4900", "general enquiries", "https://www.hcicanberra.gov.in/page/contact-us/"),
        m("nz", "High Commission of India", "Wellington", "72 Pipitea Street, Thorndon, Wellington 6011", "+64 21 539817", "after-hours emergency mobile, death and medical emergencies only", "https://www.hciwellington.gov.in/page/contact/"),
        m("fj", "High Commission of India", "Suva", "LICI Building, Level 5 and 7, Butt Street, Suva", "+679 9921474", "consular emergency mobile", "https://www.indiainfiji.gov.in/page/contact-us/"),
        m("gb", "High Commission of India", "London", "India House, Aldwych, London WC2B 4NA", "+44 7768 765 035", "emergency, outside working hours", "https://www.hcilondon.gov.in/page/contact-us-sub/"),
        m("ie", "Embassy of India", "Dublin", "69 Merrion Road, Ballsbridge, Dublin 4", "+353 1 260 4806", "main line (emails preferred)", "https://www.indianembassydublin.gov.in/page/contact-us/"),
        m("fr", "Embassy of India (France and Monaco)", "Paris", "Chancery: 13-15 rue Alfred Dehodencq, 75016 Paris", "+33 6 48 34 00 63", "emergency outside office hours, Indian nationals", "https://www.eoiparis.gov.in/page/contact-details"),
        m("it", "Embassy of India", "Rome", "Via Sicilia 136, 00187 Rome", "+39 331 614 2085", "emergency", "https://www.indianembassyrome.gov.in/page/contact-number-for-emergencies/"),
        m("es", "Embassy of India", "Madrid", "Avenida Pio XII, 30-32, 28016 Madrid", "+34 650 339 008", "emergency: lost passport, death, serious illness", "https://www.eoimadrid.gov.in/contact-us.php"),
        m("pt", "Embassy of India", "Lisbon", "Rua Pero da Covilha 16, Restelo, 1400-297 Lisbon", "+351 911 991 939", "emergency: medical, lost passport, death", "https://eoilisbon.gov.in/pages/ODI"),
        m("at", "Embassy of India", "Vienna", "Karntnerring 2 (2nd Floor), 1010 Vienna", "+43 1 505 8666", "main reception", "https://www.eoivienna.gov.in/pages/MjY"),
        m("ch", "Embassy of India", "Berne", "Kirchenfeldstrasse 28, CH-3005 Berne", "+41 76 699 6224", "after office hours, emergencies only", "https://www.indembassybern.gov.in/page/contact-us/"),
        m("nl", "Embassy of India", "The Hague", "Oranjestraat 12, 2514 JB The Hague", "+31 6 4374 3800", "emergency, after hours, distress cases only", "https://www.indianembassynetherlands.gov.in/page/contact-us/"),
        m("be", "Embassy of India (Belgium, Luxembourg, EU)", "Brussels", "217, Chaussee de Vleurgat, 1050 Brussels", "+32 476 748 575", "emergency outside office hours, passports and consular", "https://www.indianembassybrussels.gov.in/contacts.php"),
        m("se", "Embassy of India", "Stockholm", "Kornhamnstorg 4, 111 27 Stockholm (visiting address)", "+46 73 484 4992", "emergency only: lost passport or death", "https://www.indembassysweden.gov.in/page/contact-us/"),
        m("no", "Embassy of India", "Oslo", "Niels Juels Gate 30, 0272 Oslo", "+47 973 46 211", "emergency, Indian nationals in distress", "https://www.indianembassyoslo.gov.in/page/contact-us/"),
        m("dk", "Embassy of India", "Copenhagen", "Vangehusvej 15, 2100 Copenhagen", "+45 61 59 88 16", "emergency helpline", "https://www.indianembassycopenhagen.gov.in/"),
        m("is", "Embassy of India", "Reykjavik", "Tungata 7, Reykjavik", "+354 768 9955", "emergency: lost passport, Indians in distress", "https://indianembassyreykjavik.gov.in/"),
        m("pl", "Embassy of India", "Warsaw", "2 Mysliwiecka Street, 00-459 Warsaw", "+48 606 700 105", "emergency helpline, Indian nationals", "https://www.indianembassywarsaw.gov.in/page/contact-us/"),
        m("cz", "Embassy of India", "Prague", "Milady Horakove 60/93, 170 00 Praha 7 (postal address)", "+420 257 533 490", "main line", "https://www.eoiprague.gov.in/page/contact/"),
        m("hu", "Embassy of India", "Budapest", "1025 Budapest, Buzavirag utca 14", "+36 30 515 4192", "emergency, after hours and holidays", "https://www.eoibudapest.gov.in/page/contact-us/"),
        m("hr", "Embassy of India", "Zagreb", "Bijenik 152B, 10000 Zagreb", "+385 1 487 3240", "emergency contact", "https://www.indianembassyzagreb.gov.in/page/contact-us/"),
        m("gr", "Embassy of India", "Athens", "3, Kleanthous Str., Athens 10674", "+30 694 355 6770", "24x7 emergency call service for Indians", "https://www.indiaingreece.gov.in/page/emergency-cases-and-contacts/"),
        m("us", "Embassy of India", "Washington DC", "Chancery: 2107 Massachusetts Avenue NW, Washington DC 20008", "+1 202 939 7000", "main line for all enquiries", "https://www.indianembassyusa.gov.in/"),
        m("ca", "High Commission of India", "Ottawa", "10 Springfield Road, Ottawa, Ontario K1M 1C9", "+1 613 899 4622", "emergencies and death cases only", "https://www.hciottawa.gov.in/"),
        m("mx", "Embassy of India", "Mexico City", "Musset 325, Col. Polanco, Mexico City 11550", "+52 55 4847 7539", "24/7 emergency, Indian nationals", "https://www.indiainmexico.gov.in/eoimx_pages/MTE1"),
        m("br", "Embassy of India", "Brasilia", "SES 805, Lote 24, Asa Sul, Brasilia DF, CEP 70452-901", "+55 61 98139 1127", "24x7 emergency, Indian nationals living in Brazil", "https://www.eoibrasilia.gov.in/"),
        m("ar", "Embassy of India", "Buenos Aires", "Torre Madero, 19th Floor, Avenida Eduardo Madero 942, Buenos Aires C1106ACW", "+54 9 11 6330 5703", "emergency mobile", "https://www.indembarg.gov.in/"),
        m("cl", "Embassy of India", "Santiago", "971 Alcantara, Las Condes, Santiago 7550427", "+56 9 3215 4035", "24x7 helpline, Indians only", "https://www.indianembassysantiago.gov.in/"),
        m("pe", "Embassy of India", "Lima", "Av. Salaverry 3006, San Isidro, Lima 15076", "+51 943 510 962", "emergency, Indian nationals", "https://eoilima.gov.in/page/contact-us/"),
        m("co", "Embassy of India", "Bogota", "Calle 116 No. 7-15 Int. 2 of 301, Torre Cusezar, Centro Empresarial Santa Barbara, Bogota", "+57 315 665 9184", "emergency, Indian nationals (also serves Ecuador)", "https://www.eoibogota.gov.in/page/contact-details/"),
    )

    private val byIso = all.associateBy { it.iso }
    fun forCountry(iso: String?): Mission? = byIso[iso?.trim()?.lowercase().orEmpty()]

    /** For a destination with no entry (or a traveller of another nationality): the words and the link to show instead. */
    const val OTHER_NATIONALITY_TEMPLATE = "Not from India? Search your own government's official travel advice for the country you are in. It lists your nearest embassy or consulate with its address and an emergency phone. Write the details in Notes before you travel."
}
