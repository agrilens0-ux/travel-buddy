package com.travelmate.app

import com.travelmate.app.compare.parsers.FlightParsers
import com.travelmate.app.compare.parsers.FlightRow
import com.travelmate.app.compare.parsers.HotelParsers
import com.travelmate.app.compare.parsers.HotelRow
import com.travelmate.app.compare.parsers.Merge
import com.travelmate.app.compare.parsers.SiteEntry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The SHARED proof tests of the COMPARE reference project (copied unchanged from COMPARE/fixtures into src/test/resources/compare): the same page
 * lines and the same merge inputs must give the same rows. Only the parsers that are ported to Kotlin are run (skiplagged, booking, oyo, fabhotels,
 * treebo, airbnb, trip cards, trip calendar); every merge fixture is run.
 */
class CompareSharedFixturesTest {
    private fun res(name: String) = javaClass.classLoader!!.getResourceAsStream("compare/$name")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
    private val parsers = JSONArray(res("parsers.json"))
    private val merges = JSONArray(res("merge.json"))

    private fun flightJson(r: FlightRow) = JSONObject().put("site", r.site).put("airline", r.airline).put("depart", r.depart).put("arrive", r.arrive)
        .put("duration", r.duration).put("stops", r.stops).put("price", r.price).put("priceNum", r.priceNum)

    private fun hotelJson(r: HotelRow) = JSONObject().put("site", r.site).put("name", r.name).put("rating", r.rating).put("ratingScale", r.ratingScale)
        .put("price", r.price).put("priceNum", r.priceNum).put("total", r.total).put("nights", r.nights).put("type", r.type)

    /** every field listed in [expected] must be equal in [actual]; lists must have the same length */
    private fun subset(actual: Any?, expected: Any?, path: String) {
        when (expected) {
            is JSONArray -> {
                val a = actual as JSONArray
                assertEquals("$path: length", expected.length(), a.length())
                for (i in 0 until expected.length()) subset(a.get(i), expected.get(i), "$path[$i]")
            }
            is JSONObject -> {
                val a = actual as JSONObject
                for (k in expected.keys()) { assertTrue("$path.$k missing in $a", a.has(k)); subset(a.get(k), expected.get(k), "$path.$k") }
            }
            is Number -> assertEquals(path, (expected as Number).toDouble(), (actual as Number).toDouble(), 0.0)
            else -> assertEquals(path, expected, actual)
        }
    }

    private fun lines(c: JSONObject) = (0 until c.getJSONArray("lines").length()).map { c.getJSONArray("lines").getString(it) }

    @Test fun parserFixtures() {
        var ran = 0
        for (i in 0 until parsers.length()) {
            val c = parsers.getJSONObject(i)
            val id = c.getString("id")
            val l = lines(c)
            val actual: JSONArray = when (c.getString("parser")) {
                "skiplagged" -> JSONArray(FlightParsers.skiplagged(l).map { flightJson(it) })
                "booking" -> JSONArray(HotelParsers.bookingHotels(l).map { hotelJson(it) })
                "oyo" -> JSONArray(HotelParsers.oyo(l).map { hotelJson(it) })
                "fabhotels" -> JSONArray(HotelParsers.fabHotels(l).map { hotelJson(it) })
                "treebo" -> JSONArray(HotelParsers.treebo(l).map { hotelJson(it) })
                "airbnb" -> JSONArray(HotelParsers.airbnb(l).map { hotelJson(it) })
                "calendar" -> JSONArray(FlightParsers.tripCalendar(l, c.getJSONObject("args").getString("dep"))
                    .map { JSONObject().put("date", it.date).put("label", it.label).put("price", it.price).put("priceNum", it.priceNum) })
                "cards" -> if (c.getJSONObject("args").getString("kind") == "trip")
                    JSONArray(FlightParsers.tripCardsReference(l).map { JSONObject().put("airline", it.airline).put("depart", it.depart).put("arrive", it.arrive)
                        .put("duration", it.duration).put("stops", it.stops).put("priceNum", it.priceNum).put("prices", JSONArray(it.prices)) })
                else continue
                else -> continue      // parsers that are not ported (ixigo, cleartrip, expedia, momondo, edreams, google hotels, vio, agoda, hostelworld, akasa, vietjet ...)
            }
            subset(actual, c.getJSONArray("expect"), id)
            ran++
        }
        assertEquals("number of shared parser fixtures that apply", 10, ran)
    }

    private fun flightRow(o: JSONObject) = FlightRow(
        o.optString("site"), o.optString("airline"), o.optString("depart"), o.optString("arrive"), o.optString("duration"), o.optString("stops"),
        o.optString("price"), o.optInt("priceNum"), bookWith = o.optString("bookWith"),
        sites = o.optJSONArray("sites")?.let { a -> (0 until a.length()).map { SiteEntry(a.getJSONObject(it).getString("site"), a.getJSONObject(it).optString("price"), a.getJSONObject(it).optInt("priceNum")) } } ?: emptyList(),
    )

    private fun hotelRow(o: JSONObject) = HotelRow(
        o.optString("site"), o.optString("name"), o.optString("rating"), o.optInt("ratingScale", 0), o.optString("price"), o.optInt("priceNum"),
        type = o.optString("type", "hotel"), stars = o.optInt("stars", 0),
        sites = o.optJSONArray("sites")?.let { a -> (0 until a.length()).map { SiteEntry(a.getJSONObject(it).getString("site"), a.getJSONObject(it).optString("price"), a.getJSONObject(it).optInt("priceNum")) } } ?: emptyList(),
    )

    @Test fun mergeFixtures() {
        assertEquals(7, merges.length())
        for (i in 0 until merges.length()) {
            val c = merges.getJSONObject(i)
            val order = (0 until c.getJSONArray("order").length()).map { c.getJSONArray("order").getString(it) }
            val results = c.getJSONObject("results")
            val actual = JSONArray()
            if (c.getString("kind") == "flights") {
                val map = results.keys().asSequence().associateWith { k -> results.getJSONArray(k).let { a -> (0 until a.length()).map { flightRow(a.getJSONObject(it)) } } }
                Merge.mergeFlights(map, order).forEach { r ->
                    actual.put(JSONObject().put("airline", r.airline).put("bookWith", r.bookWith).put("priceNum", r.priceNum).put("depart", r.depart).put("stops", r.stops)
                        .put("selfTransfer", r.selfTransfer).put("sites", JSONArray(r.sites.map { JSONObject().put("site", it.site).put("priceNum", it.priceNum) }))
                        .put("airlineSite", JSONObject().put("name", r.airlineSite?.first ?: "")))
                }
            } else {
                val map = results.keys().asSequence().associateWith { k -> results.getJSONArray(k).let { a -> (0 until a.length()).map { hotelRow(a.getJSONObject(it)) } } }
                Merge.mergeHotels(map, order).forEach { r ->
                    actual.put(JSONObject().put("name", r.name).put("rating", r.rating).put("stars", r.stars).put("priceNum", r.priceNum).put("bookWith", r.bookWith)
                        .put("sites", JSONArray(r.sites.map { JSONObject().put("site", it.site).put("priceNum", it.priceNum) })))
                }
            }
            subset(actual, c.getJSONArray("expect"), c.getString("id"))
        }
    }
}
