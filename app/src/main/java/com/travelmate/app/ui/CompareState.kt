package com.travelmate.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareQuery
import java.time.LocalDate

/** A request to open the Flights and hotels page with a search already filled in (from a Place or the Trip planner). */
sealed interface CompareRequest {
    data class HotelsInPlace(val placeId: String, val placeName: String) : CompareRequest
    data class FlightsToPlace(val placeId: String, val placeName: String) : CompareRequest
    /** From a Trip planner result: the country (lower case), its cities, the dates and the number of adults the planner used. */
    data class FromPlanner(val kind: CompareKind, val cc: String, val cities: List<String>, val start: LocalDate?, val end: LocalDate?, val adults: Int) : CompareRequest
}

/**
 * Hand-off from other pages. A page sets [pending]; the app shell opens the Compare page; the page takes the request (sets it back to null).
 * Nothing is read from disk or the network here.
 */
object CompareBus {
    var pending: CompareRequest? by mutableStateOf(null)
}

/**
 * The form of the page, kept for the whole app process: it survives turning the phone and switching tabs. The decoy has its own copy, so
 * the real and the decoy form never mix. Layer 2 reads [query] (the query of the kind being shown) to start a live search.
 */
class CompareForm {
    var kind by mutableStateOf(CompareKind.FLIGHTS)
    var flights by mutableStateOf(CompareQuery(CompareKind.FLIGHTS))
    var hotels by mutableStateOf(CompareQuery(CompareKind.HOTELS, adults = 2))
    /** Names of the sites already opened for the current search (reset whenever the search changes). */
    var opened by mutableStateOf(setOf<String>())
    var initialised = false

    val query: CompareQuery get() = if (kind == CompareKind.FLIGHTS) flights else hotels

    fun set(q: CompareQuery) {
        if (q.kind == CompareKind.FLIGHTS) flights = q else hotels = q
        kind = q.kind; opened = emptySet()
    }
}

object CompareHolder {
    private var real: CompareForm? = null
    private var decoy: CompareForm? = null
    fun get(decoyMode: Boolean): CompareForm = if (decoyMode) decoy ?: CompareForm().also { decoy = it } else real ?: CompareForm().also { real = it }
}

/**
 * Extension point for Layer 2 (live prices read inside the app). The page shows a "Live prices" card only when
 * [com.travelmate.app.logic.compare.CompareFlags.LIVE_PRICES] is true. Set [content] (once, at app start) to the engine's card; it receives the
 * current valid query. Until then the card shows the disabled "being tested" text.
 */
object CompareLiveSlot {
    var content: (@Composable (CompareQuery) -> Unit)? = null
}
