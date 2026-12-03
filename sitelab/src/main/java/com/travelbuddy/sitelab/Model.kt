package com.travelbuddy.sitelab

import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class Kind { FLIGHTS, HOTELS }

/** What a loaded page turned out to be. */
enum class PageState(val short: String) {
    QUEUED("wait"), RUNNING("RUN"), PRICES("PRICE"), FORM_ONLY("FORM"), BLOCKED("BLOCK"), ERROR("ERR"),
    BLANK("BLANK"), NO_LOAD("NOLD"), SKIPPED("SKIP")
}

/** A flight route or a hotel destination, with every placeholder a link template can use. */
data class Target(val id: String, val label: String, val vars: Map<String, String>, val intl: Boolean, val india: Boolean, val roundTrip: Boolean)

/** One website: how to open its search, what to wait for, what to click. */
data class SiteDef(
    val name: String,
    val kind: Kind,
    val url: String,
    val urlRet: String? = null,
    val prefilled: Boolean = true,          // false = the link only opens the home page / a form
    val domesticOnly: Boolean = false,
    val indiaOnly: Boolean = false,
    val waitRegex: String? = null,          // page text that shows the results are there (null = generic rule)
    val preClicks: List<String> = emptyList(),   // cookie boxes etc., clicked 3 s after load
    val clicks: List<String> = emptyList(),      // "show more" buttons, clicked after the wait
    val scrolls: Int = 0,
    val scrollPx: Int = 2500,
    val timeoutMs: Long = 40_000,
    val settleMs: Long = 1_500,
)

data class Job(val site: SiteDef, val target: Target, val pass: Int)

data class RunResult(
    val site: String, val kind: Kind, val target: String, val cycle: Int, val pass: Int,
    var state: PageState = PageState.QUEUED,
    var seconds: Double = 0.0,
    var prices: Int = 0,
    var minPrice: Long = 0,
    var currency: String = "",
    var waitMatched: Boolean = false,
    var note: String = "",
    var url: String = "",
    var finalUrl: String = "",
    var title: String = "",
    var httpStatus: Int = 0,
    var textLength: Int = 0,
    var rxBytes: Long = -1,                // app download counter delta while this run was active (shared when 2 sites run at once)
    var requests: Int = 0,
    var blockedRequests: Int = 0,
    var maxPollGapMs: Long = 0,
    var visibility: String = "",
    var startedAtMs: Long = 0,
    var firstPricesSec: Double = -1.0,
    var textHead: String = "",
    var sampleRows: List<String> = emptyList(),
    var fullText: String = "",
)

data class SurveyConfig(
    val kinds: Set<Kind> = setOf(Kind.FLIGHTS, Kind.HOTELS),
    val setName: String = "standard",        // standard (2 targets per site), all, quick (1)
    val cycles: Int = 1,
    val cycleGapMinutes: Int = 60,           // start-to-start, so that no site gets more than 3 requests an hour
    val concurrency: Int = 2,
    val keepAliveService: Boolean = false,
    val onlySites: Set<String> = emptySet(), // empty = all
)

data class SurveyState(
    val running: Boolean = false,
    val configText: String = "",
    val rows: List<RunResult> = emptyList(),
    val cycle: Int = 0,
    val cycles: Int = 0,
    val message: String = "Not started",
    val startedAtMs: Long = 0,
    val finishedAtMs: Long = 0,
    val blockedSites: Set<String> = emptySet(),
    val heartbeat: Long = 0,
    val log: List<String> = emptyList(),
)

object Dates {
    val iso: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val dmy = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val dmyDash = DateTimeFormatter.ofPattern("dd-MM-yyyy")
    private val yymmdd = DateTimeFormatter.ofPattern("yyMMdd")
    private val ddmm = DateTimeFormatter.ofPattern("ddMM")
    private val ddmmyyyy = DateTimeFormatter.ofPattern("ddMMyyyy")
    private val yyyymmdd = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val mdy = DateTimeFormatter.ofPattern("MM/dd/yyyy")
    private val long = DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.ENGLISH)

    fun dateVars(prefix: String, d: LocalDate): Map<String, String> = mapOf(
        prefix to d.format(iso), "${prefix}_DMY" to d.format(dmy), "${prefix}_DMY_DASH" to d.format(dmyDash),
        "${prefix}_YYMMDD" to d.format(yymmdd), "${prefix}_DDMM" to d.format(ddmm), "${prefix}_DDMMYYYY" to d.format(ddmmyyyy),
        "${prefix}_YYYYMMDD" to d.format(yyyymmdd), "${prefix}_MDY" to d.format(mdy), "${prefix}_LONG" to d.format(long),
    )
}
