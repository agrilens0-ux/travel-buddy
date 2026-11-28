package com.travelmate.app.logic

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.ceil

// ============================== trip readiness ==============================

/** What the phone currently has ready for a destination. Gathered by the screen, judged here. */
data class ReadinessInput(
    val needsLanguage: Boolean, val languageReady: Boolean,
    val speechApplicable: Boolean, val speechReady: Boolean,
    val mapSaved: Boolean,
    val currencyNeeded: Boolean, val ratesAgeDays: Long?,
    val passportDaysLeft: Long?, val contacts: Int,
    val backupDaysAgo: Long?, val notificationsOn: Boolean,
)

object Readiness {
    data class Item(val ok: Boolean, val title: String, val detail: String, val fixGroup: String? = null, val fixSub: String? = null)

    fun evaluate(i: ReadinessInput): List<Item> = listOf(
        Item(!i.needsLanguage || i.languageReady, "Language pack",
            if (!i.needsLanguage) "English is widely used here, no pack needed." else if (i.languageReady) "Downloaded. Translation works offline." else "Download the language so translation works with no signal.", "Translate", "Languages"),
        Item(!i.speechApplicable || i.speechReady, "Offline speech",
            if (!i.speechApplicable) "Not needed, or no offline model exists for this language (the phone's speech service is used)." else if (i.speechReady) "Installed. Speak and Talk can listen with no internet." else "Download it so Speak and Talk work with no internet.", "Translate", "Languages"),
        Item(i.mapSaved, "Offline map", if (i.mapSaved) "An area is saved for this country." else "Save the city or the area around your hotel so you can navigate with no signal.", "Trip", "Maps"),
        Item(!i.currencyNeeded || (i.ratesAgeDays != null && i.ratesAgeDays <= 3), "Exchange rates",
            if (!i.currencyNeeded) "Same currency as home." else if (i.ratesAgeDays == null) "No rates saved yet. Update once while online." else if (i.ratesAgeDays <= 3) "Fresh (${i.ratesAgeDays} day${if (i.ratesAgeDays == 1L) "" else "s"} old)." else "Saved ${i.ratesAgeDays} days ago. Update while online.", "Money", "Currency"),
        Item(i.passportDaysLeft != null && i.passportDaysLeft > 183, "Passport valid for 6+ months",
            when { i.passportDaysLeft == null -> "No passport saved. Add it in More > Documents, with its expiry date."; i.passportDaysLeft <= 0 -> "Your passport has expired."; i.passportDaysLeft <= 183 -> "Only ${i.passportDaysLeft} days left. Many countries refuse entry under 6 months."; else -> "Valid for ${i.passportDaysLeft / 30} more months." }, "Trip", "Docs"),
        Item(i.contacts > 0, "Emergency contact and medical note", if (i.contacts > 0) "${i.contacts} saved." else "Add a contact, blood group and allergies in More > Backup and security.", "More", "Safety"),
        Item(i.backupDaysAgo != null && i.backupDaysAgo <= 30, "Encrypted backup",
            if (i.backupDaysAgo == null) "No backup yet. If the phone is lost, you would lose everything." else if (i.backupDaysAgo <= 30) "Last backup ${i.backupDaysAgo} days ago." else "Last backup was ${i.backupDaysAgo} days ago.", "More", "Safety"),
        Item(i.notificationsOn, "Notifications allowed", if (i.notificationsOn) "Plan and document reminders will reach you." else "Turn notifications on in phone Settings so reminders can reach you.", "System", "Notifications"),
    )

    fun percent(items: List<Item>): Int = if (items.isEmpty()) 0 else items.count { it.ok } * 100 / items.size
}

// ============================== country essentials ==============================

data class Essential(
    val plugs: String, val volts: Int, val hz: Int, val drive: String, val tipping: String, val dial: String,
)

object Essentials {
    private fun e(p: String, v: Int, hz: Int, d: String, t: String, dial: String) = Essential(p, v, hz, d, t, dial)
    private const val L = "Left"; private const val R = "Right"

    val byCountry: Map<String, Essential> = mapOf(
        "in" to e("C, D, M", 230, 50, L, "Not usual in hotels and restaurants, but appreciated. Round up the bill or add 5-10%", "+91"),
        "vn" to e("A, C, F", 220, 50, R, "Not expected. Rounding up is appreciated", "+84"),
        "th" to e("A, B, C, F, O", 230, 50, L, "Small tips (20-50 baht) appreciated, not required", "+66"),
        "id" to e("C, F", 230, 50, L, "5-10% if no service charge is added", "+62"),
        "my" to e("G", 230, 50, L, "Not expected", "+60"),
        "sg" to e("G", 230, 50, L, "Not expected, service charge is usually included", "+65"),
        "ph" to e("A, B, C", 220, 60, R, "About 10% if no service charge is added", "+63"),
        "jp" to e("A, B", 100, 50, L, "Do not tip. It can cause confusion", "+81"),
        "kr" to e("C, F", 220, 60, R, "Not expected", "+82"),
        "cn" to e("A, C, I", 220, 50, R, "Not expected", "+86"),
        "tw" to e("A, B", 110, 60, R, "Not expected", "+886"),
        "hk" to e("G", 220, 50, L, "Often a 10% service charge is already added", "+852"),
        "gb" to e("G", 230, 50, L, "10-12.5% if service is not included", "+44"),
        "ie" to e("G", 230, 50, L, "10-15% for good service", "+353"),
        "fr" to e("C, E", 230, 50, R, "Service is included. A little extra is optional", "+33"),
        "de" to e("C, F", 230, 50, R, "Round up or add about 5-10%", "+49"),
        "es" to e("C, F", 230, 50, R, "Small change is enough", "+34"),
        "it" to e("C, F, L", 230, 50, R, "A cover charge is common. Extra tip is optional", "+39"),
        "nl" to e("C, F", 230, 50, R, "Round up or about 5-10%", "+31"),
        "ch" to e("C, J", 230, 50, R, "Service is included. Rounding up is common", "+41"),
        "pt" to e("C, F", 230, 50, R, "About 5-10%", "+351"),
        "gr" to e("C, F", 230, 50, R, "About 5-10%", "+30"),
        "tr" to e("C, F", 230, 50, R, "5-10% is appreciated in restaurants", "+90"),
        "ae" to e("C, D, G", 230, 50, R, "10-15% if no service charge is added", "+971"),
        "sa" to e("G", 230, 60, R, "About 10%", "+966"),
        "eg" to e("C, F", 220, 50, R, "10-15%, and small tips for many services", "+20"),
        "za" to e("C, M, N", 230, 50, L, "10-15%", "+27"),
        "ke" to e("G", 240, 50, L, "About 10% if no service charge is added", "+254"),
        "us" to e("A, B", 120, 60, R, "15-20% in restaurants. Tipping is expected", "+1"),
        "ca" to e("A, B", 120, 60, R, "15-20% in restaurants", "+1"),
        "mx" to e("A, B", 127, 60, R, "10-15%", "+52"),
        "br" to e("C, N", 127, 60, R, "10% is often added to the bill", "+55"),
        "au" to e("I", 230, 50, L, "Not expected. Round up for good service", "+61"),
        "nz" to e("I", 230, 50, L, "Not expected", "+64"),
        "ru" to e("C, F", 230, 50, R, "About 10%", "+7"),
        "pk" to e("C, D, G, M", 230, 50, L, "Round up the bill. A 10% service charge is common in formal restaurants", "+92"),
        "bd" to e("A, C, D, G, K", 220, 50, L, "5-10%", "+880"),
        "lk" to e("D, G, M", 230, 50, L, "10% service charge is usually added", "+94"),
    )

    fun forCountry(iso: String?): Essential? = byCountry[iso?.trim()?.lowercase().orEmpty()]

    /**
     * Countries whose tipping advice was read against Wikipedia's "List of tipping customs by country" on [TIPPING_CHECKED_ON] and agrees with it
     * (India, Turkey and Pakistan were corrected to match). Wikipedia is a secondary source. Countries not listed were NOT checked (the page does
     * not cover them, or it differs, or it could not be read in full), so they keep showing "Not verified".
     */
    const val TIPPING_CHECKED_ON = "2026-11-27"
    val tippingChecked = setOf("my", "jp", "kr", "cn", "fr", "es", "it", "us", "mx", "ru", "in", "tr", "pk")

    private fun plugSet(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Plain advice for taking a device from [home] to [dest]. Standards vary, so it always says to check the device label. */
    fun powerAdvice(home: Essential, dest: Essential): String {
        val fit = plugSet(home.plugs).intersect(plugSet(dest.plugs)).isNotEmpty()
        val volt = if ((home.volts <= 127) == (dest.volts <= 127)) "The voltage is similar (${home.volts}V and ${dest.volts}V)."
        else "The voltage is very different (${home.volts}V at home, ${dest.volts}V here). Check each device's label for 100-240V. Phone and laptop chargers usually accept both. Hair dryers and shavers may not."
        return (if (fit) "Your plugs should fit here. " else "You will probably need a plug adapter (here: type ${dest.plugs}). ") + volt
    }
}

// ============================== receipts ==============================

object ReceiptParser {
    data class Result(val total: String?, val merchant: String?, val currency: String?)

    private val number = Regex("""\d{1,3}(?:[.,\s]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?""")
    // (?iu): ignore case for ALL letters, including accented ones like the capitals in "TỔNG CỘNG"
    private val strong = Regex("""(?iu)grand\s*total|total\s*due|amount\s*due|balance\s*due|thanh\s*to[áa]n|t[ổo]ng\s*c[ộo]ng|t[ổo]ng\s*ti[ềe]n""")
    private val weak = Regex("""(?iu)\btotal\b|\bsum\b|t[ổo]ng|gesamt|summe|importe|montant|\btotale\b|合計|合计|합계|รวม""")
    private val skip = Regex("""(?iu)sub\s*total|tax|vat|change|cash|tip""")

    /** Reads "1,234.56", "1.234,56", "135.000", "12,50" and "45000" into a plain number string. */
    fun normalize(raw: String): String? {
        var s = raw.trim().replace(" ", "")
        if (s.isEmpty() || !s.any { it.isDigit() }) return null
        val lastDot = s.lastIndexOf('.'); val lastComma = s.lastIndexOf(',')
        val dec: Int = when {
            lastDot >= 0 && lastComma >= 0 -> maxOf(lastDot, lastComma)
            lastDot >= 0 -> if (s.length - lastDot - 1 == 3 && s.count { it == '.' } >= 1 && s.length - lastDot - 1 == 3) -1 else lastDot
            lastComma >= 0 -> if (s.length - lastComma - 1 == 3) -1 else lastComma
            else -> -1
        }
        s = if (dec >= 0) s.substring(0, dec).replace(".", "").replace(",", "") + "." + s.substring(dec + 1) else s.replace(".", "").replace(",", "")
        return s.toDoubleOrNull()?.takeIf { it > 0 }?.let { if (it % 1.0 == 0.0) it.toLong().toString() else "%.2f".format(java.util.Locale.US, it) }
    }

    private fun numbersIn(line: String): List<String> = number.findAll(line).map { it.value }.filter { it.count(Char::isDigit) <= 12 }.toList()

    fun parse(rawLines: List<String>): Result {
        val lines = rawLines.flatMap { it.lines() }.map { it.trim() }.filter { it.isNotEmpty() }
        fun pick(rx: Regex): String? {
            for ((i, l) in lines.withIndex().reversed()) {
                if (!rx.containsMatchIn(l) || skip.containsMatchIn(l) && !strong.containsMatchIn(l)) continue
                val n = numbersIn(l).lastOrNull() ?: lines.getOrNull(i + 1)?.let { numbersIn(it).firstOrNull() }
                normalize(n ?: continue)?.let { return it }
            }
            return null
        }
        var total = pick(strong) ?: pick(weak)
        if (total == null) {   // no label found: the largest amount is the best guess, and the user checks it
            total = lines.flatMap { numbersIn(it) }.mapNotNull { normalize(it) }.maxByOrNull { it.toDouble() }
        }
        val all = lines.joinToString(" ")
        val currency = when {
            "₫" in all || all.lowercase().let { "đ" in it || "vnd" in it || "dong" in it } -> "VND"
            "€" in all || Regex("""(?i)\beur\b""").containsMatchIn(all) -> "EUR"
            "£" in all || Regex("""(?i)\bgbp\b""").containsMatchIn(all) -> "GBP"
            "฿" in all || Regex("""(?i)\bthb\b|\bbaht\b""").containsMatchIn(all) -> "THB"
            "₹" in all || Regex("""(?i)\binr\b|\brs\.?\b""").containsMatchIn(all) -> "INR"
            "₩" in all -> "KRW"
            "$" in all || Regex("""(?i)\busd\b""").containsMatchIn(all) -> "USD"
            else -> null
        }
        val merchant = lines.firstOrNull { l -> l.length in 3..40 && l.any { it.isLetter() } && l.none { it.isDigit() } && !strong.containsMatchIn(l) && !weak.containsMatchIn(l) }
        return Result(total, merchant, currency)
    }
}

// ============================== time zones ==============================

object TimeLogic {
    /** Offset of [away] ahead of [home] in hours (positive = away is later in the day). */
    fun diffHours(home: ZoneId, away: ZoneId, at: Instant = Instant.now()): Double =
        (away.rules.getOffset(at).totalSeconds - home.rules.getOffset(at).totalSeconds) / 3600.0

    /**
     * For each hour 0-23 of the day on the AWAY clock: is it working time ([from]-[to]) in both places?
     * Those are the hours when a call suits both sides.
     */
    fun overlap(home: ZoneId, away: ZoneId, date: LocalDate, from: Int = 9, to: Int = 18): BooleanArray =
        BooleanArray(24) { k ->
            val local = date.atTime(k, 30).atZone(away)
            val homeHour = local.withZoneSameInstant(home).hour
            k in from until to && homeHour in from until to
        }

    /** A rough guide: about a day per hour of difference going east, and a little less going west. */
    fun jetLagDays(diffHours: Double): Int = if (abs(diffHours) < 2.0) 0 else ceil(abs(diffHours) * (if (diffHours > 0) 1.0 else 0.7)).toInt()
}
