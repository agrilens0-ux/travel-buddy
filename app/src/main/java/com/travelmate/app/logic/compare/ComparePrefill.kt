package com.travelmate.app.logic.compare

import com.travelmate.app.logic.Trip
import java.time.LocalDate

/** A Flight-type Plan item, reduced to what the prefill needs. */
data class FlightHint(val title: String, val place: String?, val date: LocalDate)

/** Where the form's starting values come from. The traveller can change every box afterwards. */
object ComparePrefill {
    /** The last searches kept on the phone (most recent first). */
    const val HISTORY_MAX = 5

    private fun future(d: LocalDate?, today: LocalDate): LocalDate? = d?.takeIf { !it.isBefore(today) }

    /**
     * A flight search from the active trip: To = the airport of the trip's first city (in the trip's country), the dates = the trip's days
     * (past dates are left empty), adults = the trip's adults. A Flight item of the Plan with places wins for the airports and the date
     * ("BOM-DEL", "Mumbai to Delhi" in its title or place). From = the last search's From, else empty. Returns the query and nothing is
     * invented: an unknown field stays empty.
     */
    fun flights(trip: Trip?, flights: List<FlightHint>, last: CompareQuery?, data: CompareData, today: LocalDate): CompareQuery {
        var q = CompareQuery(CompareKind.FLIGHTS, adults = (trip?.adults ?: 1).coerceIn(1, CompareLinks.MAX_ADULTS))
        last?.takeIf { it.kind == CompareKind.FLIGHTS && it.from.isNotBlank() }?.let { q = q.copy(from = it.from, fromCc = it.fromCc) }
        if (trip != null) {
            val cc = trip.country.uppercase()
            val dest = trip.cities.firstNotNullOfOrNull { CompareSearch.airportForCity(it, data.airports, cc) }
            if (dest != null) q = q.copy(to = dest.iata, toCc = dest.cc)
            // the trip's own days: out on the first day, back on the last (never in the past)
            val start = future(trip.startDay, today); val end = future(trip.endDay, today)
            if (start != null) q = q.copy(depart = start, ret = end?.takeIf { it.isAfter(start) })
            else if (trip.startDay != null && end != null) q = q.copy(depart = today)
        }
        val next = flights.filter { !it.date.isBefore(today) }.minByOrNull { it.date }
        if (next != null) {
            val found = CompareSearch.airportsInText(next.title + " | " + (next.place ?: ""), data.airports)
            q = q.copy(depart = next.date)
            if (found.size >= 2) q = q.copy(from = found[0].iata, fromCc = found[0].cc, to = found[1].iata, toCc = found[1].cc)
            else if (found.size == 1) {
                val a = found[0]
                // one airport named: it is the destination when we already know where we start, else the start
                if (q.from.isNotBlank() && q.from != a.iata) q = q.copy(to = a.iata, toCc = a.cc)
                else if (q.to.isNotBlank() && q.to != a.iata) q = q.copy(from = a.iata, fromCc = a.cc)
                else if (q.to.isBlank()) q = q.copy(to = a.iata, toCc = a.cc)
            }
            if (q.ret != null && !q.ret!!.isAfter(next.date)) q = q.copy(ret = null)
        }
        return q
    }

    /** A hotel search from the active trip: the first city (with the country), check-in on the first day, check-out on the last. */
    fun hotels(trip: Trip?, last: CompareQuery?, data: CompareData, today: LocalDate): CompareQuery {
        var q = CompareQuery(CompareKind.HOTELS, adults = (trip?.adults ?: last?.adults ?: 2).coerceIn(1, CompareLinks.MAX_ADULTS))
        if (trip != null) {
            val cc = trip.country.uppercase()
            val name = trip.cities.firstOrNull { it.isNotBlank() }
            if (name != null) {
                val city = CompareSearch.cities(name, data.cities, 5).let { l -> l.firstOrNull { it.cc == cc && CompareSearch.fold(it.name) == CompareSearch.fold(name) } ?: l.firstOrNull { it.cc == cc } }
                q = if (city != null) q.copy(destination = city.name, destinationFull = city.full) else q.copy(destination = name.trim(), destinationFull = name.trim())
            }
            val start = future(trip.startDay, today); val end = future(trip.endDay, today)
            if (start != null) q = q.copy(checkIn = start, checkOut = end?.takeIf { it.isAfter(start) && java.time.temporal.ChronoUnit.DAYS.between(start, it) <= CompareLinks.MAX_NIGHTS })
            else if (trip.startDay != null && end != null && end.isAfter(today)) q = q.copy(checkIn = today, checkOut = end.takeIf { java.time.temporal.ChronoUnit.DAYS.between(today, it) <= CompareLinks.MAX_NIGHTS })
        }
        return q
    }

    /** "Flights to <place>" from a Place: the place's airport as To. */
    fun flightsToPlace(placeId: String, data: CompareData, last: CompareQuery?): CompareQuery {
        val a = data.place(placeId)?.iata?.takeIf { it.isNotBlank() }?.let { data.airport(it) }
        var q = CompareQuery(CompareKind.FLIGHTS)
        last?.takeIf { it.kind == CompareKind.FLIGHTS && it.from.isNotBlank() }?.let { q = q.copy(from = it.from, fromCc = it.fromCc, adults = it.adults) }
        if (a != null) q = q.copy(to = a.iata, toCc = a.cc)
        return q
    }

    /** "Hotels in <place>" from a Place. */
    fun hotelsInPlace(placeId: String, fallbackName: String, data: CompareData, last: CompareQuery?): CompareQuery {
        val p = data.place(placeId)
        val text = p?.hotelText ?: fallbackName
        val city = CompareSearch.cities(text, data.cities, 3).firstOrNull { CompareSearch.fold(it.name) == CompareSearch.fold(text) }
        return CompareQuery(CompareKind.HOTELS, destination = text, destinationFull = city?.full ?: text, adults = last?.takeIf { it.kind == CompareKind.HOTELS }?.adults ?: 2)
    }

    /** Opened from a Planner result (a country, with the Planner's days): flights to the country's main city when known. */
    fun flightsToCity(cityName: String, cc: String, data: CompareData, last: CompareQuery?): CompareQuery {
        val a = CompareSearch.airportForCity(cityName, data.airports, cc)
        var q = CompareQuery(CompareKind.FLIGHTS)
        last?.takeIf { it.kind == CompareKind.FLIGHTS && it.from.isNotBlank() }?.let { q = q.copy(from = it.from, fromCc = it.fromCc, adults = it.adults) }
        if (a != null) q = q.copy(to = a.iata, toCc = a.cc)
        return q
    }

    /** Pushes [q] to the front of [history], drops an older copy of the same search, and keeps the newest [HISTORY_MAX]. */
    fun addHistory(history: List<CompareQuery>, q: CompareQuery): List<CompareQuery> =
        (listOf(q) + history.filter { it != q }).take(HISTORY_MAX)
}
