package com.travelmate.app.logic.compare

import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One website of assets/compare/sites.json. [prefilled] = the link carries the search. [urlRet] = the link to use when there is a return date. */
data class CompareSite(val name: String, val group: String, val prefilled: Boolean, val url: String, val urlRet: String?, val note: String?, val backup: Boolean)

/** A link ready to open: [note] is the small grey line under the name. Shows no price and makes no claim about prices. */
data class CompareLink(val name: String, val group: String, val prefilled: Boolean, val url: String, val note: String, val backup: Boolean) {
    /** Which list on the page it belongs to: "Travel sites", "Airlines" or "Hotel chains". */
    val section: String get() = when (group) { "airline" -> "Airlines"; "chain" -> "Hotel chains"; else -> "Travel sites" }
}

/** A problem with the search form, tied to the box it belongs to. */
data class CompareProblem(val field: String, val message: String)

/** Builds the links and checks the form. The links are opened by a tap, one at a time (never automatically). No network here. */
object CompareLinks {
    /** Every placeholder a template may use. A template with any other name is a mistake (a unit test checks all of sites.json). */
    val FLIGHT_PLACEHOLDERS = setOf(
        "FROM", "TO", "FROM_L", "TO_L", "FROM_CC", "TO_CC", "INTL", "INTL_YN", "DEP", "DEP_DDMMYYYY", "DEP_YYMMDD", "DEP_DDMM", "DEP_DMY", "DEP_DMY_DASH",
        "DEP_YYYYMMDD", "DEP_MDY", "ADULTS", "RET", "RET_YYMMDD", "RET_DDMM", "RET_DMY", "RET_DMY_DASH", "RET_YYYYMMDD", "RET_MDY", "RET_DDMMYYYY",
    )
    val HOTEL_PLACEHOLDERS = setOf("DEST", "DEST_SHORT", "DEST_KAYAK", "DEST_SLUG", "IN", "OUT", "IN_LONG", "OUT_LONG", "NIGHTS", "ADULTS")

    const val MAX_NIGHTS = 30
    const val MAX_ADULTS = 9

    private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    /** Like JavaScript's encodeURIComponent: a space becomes %20 (never a plus), letters, digits and - _ . ! ~ * ' ( ) stay. */
    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("%21", "!").replace("%7E", "~").replace("%2A", "*")
        .replace("%27", "'").replace("%28", "(").replace("%29", ")")

    private fun pad(n: Int) = n.toString().padStart(2, '0')
    private fun yyyy(d: LocalDate) = d.year.toString().padStart(4, '0')

    fun nights(q: CompareQuery): Int =
        if (q.checkIn != null && q.checkOut != null) ChronoUnit.DAYS.between(q.checkIn, q.checkOut).toInt().coerceAtLeast(1) else 1

    /** Values for every flight placeholder (the return ones only when there is a return date). Values are plain letters, digits and dates. */
    fun flightVars(q: CompareQuery): Map<String, String> {
        val d = q.depart ?: return emptyMap()
        val fromCc = q.fromCc.ifBlank { "IN" }.uppercase(); val toCc = q.toCc.ifBlank { "IN" }.uppercase()
        val intl = fromCc != toCc
        val v = linkedMapOf(
            "FROM" to q.from, "TO" to q.to, "FROM_L" to q.from.lowercase(), "TO_L" to q.to.lowercase(), "FROM_CC" to fromCc, "TO_CC" to toCc,
            "INTL" to intl.toString(), "INTL_YN" to (if (intl) "y" else "n"),
            "DEP" to d.toString(), "DEP_DDMMYYYY" to pad(d.dayOfMonth) + pad(d.monthValue) + yyyy(d), "DEP_YYMMDD" to pad(d.year % 100) + pad(d.monthValue) + pad(d.dayOfMonth),
            "DEP_DDMM" to pad(d.dayOfMonth) + pad(d.monthValue), "DEP_DMY" to "${pad(d.dayOfMonth)}/${pad(d.monthValue)}/${yyyy(d)}",
            "DEP_DMY_DASH" to "${pad(d.dayOfMonth)}-${pad(d.monthValue)}-${yyyy(d)}", "DEP_YYYYMMDD" to yyyy(d) + pad(d.monthValue) + pad(d.dayOfMonth),
            "DEP_MDY" to "${pad(d.monthValue)}/${pad(d.dayOfMonth)}/${yyyy(d)}", "ADULTS" to q.adults.toString(),
        )
        q.ret?.let { r ->
            v["RET"] = r.toString(); v["RET_YYMMDD"] = pad(r.year % 100) + pad(r.monthValue) + pad(r.dayOfMonth); v["RET_DDMM"] = pad(r.dayOfMonth) + pad(r.monthValue)
            v["RET_DMY"] = "${pad(r.dayOfMonth)}/${pad(r.monthValue)}/${yyyy(r)}"; v["RET_DMY_DASH"] = "${pad(r.dayOfMonth)}-${pad(r.monthValue)}-${yyyy(r)}"
            v["RET_YYYYMMDD"] = yyyy(r) + pad(r.monthValue) + pad(r.dayOfMonth); v["RET_MDY"] = "${pad(r.monthValue)}/${pad(r.dayOfMonth)}/${yyyy(r)}"
            v["RET_DDMMYYYY"] = pad(r.dayOfMonth) + pad(r.monthValue) + yyyy(r)
        }
        return v
    }

    private fun longDate(d: LocalDate) = "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]} ${d.year}"

    private fun slug(s: String): String = CompareSearch.fold(s).replace(Regex("[^a-z0-9]+"), "-").trim('-')

    /** Values for every hotel placeholder. Text is URL-encoded here; dates stay as written (2026-12-20). */
    fun hotelVars(q: CompareQuery): Map<String, String> {
        val inD = q.checkIn ?: return emptyMap(); val outD = q.checkOut ?: return emptyMap()
        val short = q.destination.trim()
        val full = q.destinationFull.trim().ifBlank { short }
        return mapOf(
            "DEST" to enc(full), "DEST_SHORT" to enc(short), "DEST_KAYAK" to enc(full.replace(Regex(",\\s*"), ",")).replace("%2C", ","),
            "DEST_SLUG" to slug(short), "IN" to inD.toString(), "OUT" to outD.toString(), "IN_LONG" to enc(longDate(inD)), "OUT_LONG" to enc(longDate(outD)),
            "NIGHTS" to nights(q).toString(), "ADULTS" to q.adults.toString(),
        )
    }

    private val PLACEHOLDER = Regex("\\{([A-Z_]+)\\}")
    fun fill(template: String, vars: Map<String, String>): String = PLACEHOLDER.replace(template) { m -> vars[m.groupValues[1]] ?: "" }

    /** Names of the placeholders used in a template. */
    fun placeholdersOf(template: String): Set<String> = PLACEHOLDER.findAll(template).map { it.groupValues[1] }.toSet()

    /** Parses assets/compare/sites.json into the four lists (sites, then backup sites; flights then hotels). */
    fun parseSites(json: String): Map<CompareKind, List<CompareSite>> {
        val o = JSONObject(json)
        fun list(key: String, backup: Boolean): List<CompareSite> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                CompareSite(s.getString("name"), s.optString("group", "agency"), s.optBoolean("prefilled", false), s.getString("url"),
                    s.optString("urlRet").takeIf { it.isNotBlank() }, s.optString("note").takeIf { it.isNotBlank() }, backup)
            }
        }
        return mapOf(
            CompareKind.FLIGHTS to list("flights", false) + list("flightsBackup", true),
            CompareKind.HOTELS to list("hotels", false) + list("hotelsBackup", true),
        )
    }

    /**
     * The links for a valid search, in the order of the file (sites first, then the backup sites). The caller checks [validate] first; for an
     * invalid query this returns an empty list instead of half-filled links.
     */
    fun buildLinks(kind: CompareKind, query: CompareQuery, sites: List<CompareSite>, today: LocalDate? = null): List<CompareLink> {
        if (query.kind != kind) return emptyList()
        if (validate(query, today).isNotEmpty()) return emptyList()
        val vars = if (kind == CompareKind.FLIGHTS) flightVars(query) else hotelVars(query)
        return sites.map { s ->
            val withReturn = kind == CompareKind.FLIGHTS && query.ret != null && s.urlRet != null
            val tpl = if (withReturn) s.urlRet!! else s.url
            val outboundOnly = kind == CompareKind.FLIGHTS && query.ret != null && s.prefilled && s.urlRet == null
            val note = when {
                outboundOnly -> "opens the outbound flight; add the return on the site"
                s.prefilled -> "opens the search for you"
                s.note != null -> s.note
                kind == CompareKind.FLIGHTS -> "opens the home page: type your trip"
                else -> "opens the home page: type your stay"
            }
            CompareLink(s.name, s.group, s.prefilled, fill(tpl, vars), note, s.backup)
        }
    }

    /** True when [url] is a plain https address with no leftover placeholder and no raw space. Used before opening anything. */
    fun isSafeUrl(url: String): Boolean {
        if (url.contains(' ') || url.contains('{') || url.contains('}')) return false
        val u = runCatching { URI(url) }.getOrNull() ?: return false
        return u.scheme == "https" && !u.host.isNullOrBlank()
    }

    private val IATA = Regex("^[A-Z]{3}$")

    /**
     * Checks the form: airport codes, dates not in the past, return not before departure, 1 to 9 adults, a hotel stay of 1 to 30 nights.
     * [today] null skips the "not in the past" check (tests with fixed dates pass it). An empty list means the search can be opened.
     */
    fun validate(q: CompareQuery, today: LocalDate? = null): List<CompareProblem> {
        val out = ArrayList<CompareProblem>()
        if (q.adults !in 1..MAX_ADULTS) out += CompareProblem("adults", "Choose 1 to $MAX_ADULTS ${if (q.kind == CompareKind.FLIGHTS) "adults" else "guests"}.")
        if (q.kind == CompareKind.FLIGHTS) {
            if (!IATA.matches(q.from)) out += CompareProblem("from", "Choose where you fly from.")
            if (!IATA.matches(q.to)) out += CompareProblem("to", "Choose where you fly to.")
            if (IATA.matches(q.from) && q.from == q.to) out += CompareProblem("to", "From and To are the same airport.")
            if (q.depart == null) out += CompareProblem("depart", "Choose a departure date.")
            else if (today != null && q.depart < today) out += CompareProblem("depart", "The departure date has passed.")
            if (q.ret != null) {
                if (q.depart != null && q.ret < q.depart) out += CompareProblem("ret", "The return is before the departure.")
                else if (today != null && q.ret < today) out += CompareProblem("ret", "The return date has passed.")
            }
        } else {
            if (q.destination.isBlank()) out += CompareProblem("destination", "Choose where you stay.")
            if (q.checkIn == null) out += CompareProblem("checkIn", "Choose a check-in date.")
            else if (today != null && q.checkIn < today) out += CompareProblem("checkIn", "The check-in date has passed.")
            if (q.checkOut == null) out += CompareProblem("checkOut", "Choose a check-out date.")
            if (q.checkIn != null && q.checkOut != null) {
                val n = ChronoUnit.DAYS.between(q.checkIn, q.checkOut)
                if (n < 1) out += CompareProblem("checkOut", "Check-out must be after check-in.")
                else if (n > MAX_NIGHTS) out += CompareProblem("checkOut", "Stays of up to $MAX_NIGHTS nights can be searched.")
            }
        }
        return out
    }
}
