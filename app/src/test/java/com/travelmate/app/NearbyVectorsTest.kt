package com.travelmate.app

import com.travelmate.app.logic.PrivacyScore
import com.travelmate.app.logic.Reliability
import com.travelmate.app.logic.StorageLogic
import com.travelmate.app.nearby.Nearby
import com.travelmate.app.nearby.NearbyException
import com.travelmate.app.nearby.Wiki
import com.travelmate.app.nearby.WikiPlace
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Golden examples for nearby places, Wikipedia sights, storage groups, the privacy score and reminder reliability. Saved in docs/ios/nearby-vectors.json. */
class NearbyVectorsTest {
    private val file = File("../docs/ios/nearby-vectors.json")
    private fun obj(vararg p: Pair<String, Any?>) = JSONObject().also { o -> p.forEach { o.put(it.first, it.second ?: JSONObject.NULL) } }
    private fun arr(l: Iterable<Any?>) = JSONArray().also { a -> l.forEach { a.put(it ?: JSONObject.NULL) } }

    private val overpass = """{"elements":[
      {"type":"node","id":1,"lat":21.0286,"lon":105.8543,"tags":{"amenity":"restaurant","name":"Pho 24","name:en":"Pho 24 English","diet:vegetarian":"yes"}},
      {"type":"node","id":2,"lat":21.03,"lon":105.85,"tags":{"amenity":"restaurant"}},
      {"type":"node","id":3,"lat":21.031,"lon":105.851,"tags":{"amenity":"hospital","emergency":"yes","name":"General Hospital"}},
      {"type":"node","id":4,"lat":21.032,"lon":105.852,"tags":{"amenity":"clinic","name":""}},
      {"type":"node","id":5,"lat":21.033,"lon":105.853,"tags":{"amenity":"pharmacy"}},
      {"type":"node","id":6,"lat":21.034,"lon":105.854,"tags":{"amenity":"atm"}},
      {"type":"node","id":7,"lat":21.035,"lon":105.855,"tags":{"amenity":"bank","name":"VCB"}},
      {"type":"node","id":8,"lat":21.036,"lon":105.856,"tags":{"amenity":"police"}},
      {"type":"node","id":9,"lat":21.037,"lon":105.857,"tags":{"amenity":"taxi"}},
      {"type":"node","id":10,"lat":21.038,"lon":105.858,"tags":{"highway":"bus_stop"}},
      {"type":"node","id":11,"lat":21.039,"lon":105.859,"tags":{"railway":"station","name":"Hanoi Station"}},
      {"type":"node","id":12,"lat":21.04,"lon":105.86,"tags":{"amenity":"school"}},
      {"type":"node","id":13,"lon":105.86,"tags":{"amenity":"cafe"}},
      {"type":"node","lat":21.04,"lon":105.86,"tags":{"amenity":"cafe"}},
      {"type":"node","id":15,"lat":21.04,"lon":105.86},
      {"type":"node","id":16,"lat":21.05,"lon":105.87,"tags":{"amenity":"cafe","name":"${"x".repeat(100)}","diet:vegan":"only"}},
      {"type":"node","id":17,"lat":21.051,"lon":105.871,"tags":{"amenity":"nightclub","name":"Club 22","opening_hours":"Fr,Sa 22:00-04:00","phone":"+84 24 1234 5678","website":"https://club22.example","addr:housenumber":"12","addr:street":"Hang Bac","addr:city":"Hanoi"}},
      {"type":"way","id":18,"center":{"lat":21.052,"lon":105.872},"tags":{"amenity":"bar","name":"Rooftop","wheelchair":"yes","outdoor_seating":"yes"}},
      {"type":"node","id":19,"lat":21.053,"lon":105.873,"tags":{"amenity":"pub"}},
      {"type":"node","id":20,"lat":21.054,"lon":105.874,"tags":{"amenity":"restaurant","name":"Quan Chay","cuisine":"vietnamese;vegetarian","wikipedia":"en:Hoan Kiem Lake"}},
      {"type":"node","id":21,"lat":21.055,"lon":105.875,"tags":{"amenity":"restaurant","name":"Steak","diet:vegetarian":"no"}},
      {"type":"node","id":22,"lat":21.056,"lon":105.876,"tags":{"amenity":"restaurant","name":"Curry","cuisine":"indian"}},
      "junk"]}"""
    private val overpassMore = """{"elements":[
      {"type":"node","id":101,"lat":21.01,"lon":105.85,"tags":{"tourism":"hotel","name":"Grand Hotel","phone":"+84 24 111","wheelchair":"yes"}},
      {"type":"way","id":102,"center":{"lat":21.011,"lon":105.851},"tags":{"tourism":"museum","name":"City Museum","opening_hours":"Tu-Su 09:00-17:00"}},
      {"type":"node","id":103,"lat":21.012,"lon":105.852,"tags":{"tourism":"viewpoint"}},
      {"type":"node","id":104,"lat":21.013,"lon":105.853,"tags":{"shop":"supermarket","name":"Mart"}},
      {"type":"node","id":105,"lat":21.014,"lon":105.854,"tags":{"amenity":"bureau_de_change","name":"Exchange 1"}},
      {"type":"node","id":106,"lat":21.015,"lon":105.855,"tags":{"shop":"clothes","name":"Fashion"}},
      {"type":"node","id":107,"lat":21.016,"lon":105.856,"tags":{"amenity":"fire_station"}},
      {"type":"way","id":108,"center":{"lat":21.017,"lon":105.857},"tags":{"aeroway":"aerodrome","name":"Noi Bai Airport"}},
      {"type":"node","id":109,"lat":21.018,"lon":105.858,"tags":{"shop":"clothes"}},
      {"type":"node","id":110,"lat":21.019,"lon":105.859,"tags":{"amenity":"marketplace","name":"Night Market"}}]}"""
    private val wiki = """{"query":{"pages":[
      {"pageid":10,"title":"Hoan Kiem Lake","extract":"A lake in the centre of Hanoi. It is popular.","coordinates":[{"lat":21.0285,"lon":105.8522}]},
      {"pageid":11,"title":"No text","extract":"","coordinates":[{"lat":21.0,"lon":105.0}]},
      {"pageid":12,"title":"No coords","extract":"Something"},
      {"pageid":13,"title":"Temple of Literature","extract":"${"y".repeat(500)}","coordinates":[{"lat":21.0275,"lon":105.8355}]},
      {"pageid":14,"title":"Bad coords","extract":"Text","coordinates":[{"lat":21.0}]},
      "junk"]}}"""

    private fun generate(): JSONObject {
        val o = JSONObject().put("about", "Golden examples for nearby places and the small settings logic. Generated by NearbyVectorsTest; do not edit by hand.")
        o.put("labels", JSONArray().also { a -> Nearby.labels.forEach { (k, v) -> a.put(obj("key" to k, "label" to v)) } })
        o.put("fresh", JSONArray().also { a -> val now = 1_800_000_000_000L
            listOf(Triple(21.0, 105.0, now - 3_600_000L) to (1000 to 1000), Triple(21.0, 105.0, now - 7 * 3_600_000L) to (1000 to 1000), Triple(21.0, 105.0, now) to (500 to 1000), Triple(21.0, 105.0, 0L) to (1000 to 1000), Triple(21.0, 105.0, now - 1000L) to (2000 to 1000), Triple(21.0013, 105.0, now - 1000L) to (1000 to 1000), Triple(21.0014, 105.0, now - 1000L) to (1000 to 1000)).forEach { (s, r) ->
                a.put(obj("savedLat" to s.first, "savedLon" to s.second, "savedAt" to s.third, "savedRadius" to r.first, "radius" to r.second, "lat" to 21.0, "lon" to 105.0, "now" to now, "fresh" to Nearby.isFresh(s.first, s.second, s.third, r.first, 21.0, 105.0, r.second, now))) } })
        o.put("query", arr(listOf(Nearby.query(21.0285, 105.8542), Nearby.query(-33.8688, 151.2093, 500), Nearby.query(0.0, 0.0, 2000))))
        val places = Nearby.parse(overpass, 1_800_000_000_000L)
        o.put("overpass", obj("json" to overpass, "places" to JSONArray().also { a -> places.forEach { a.put(obj("id" to it.id, "name" to it.name, "category" to it.category, "lat" to it.lat, "lon" to it.lon, "extra" to it.extra)) } }))
        val vv = Nearby.vegetarianView(places)
        o.put("vegView", obj("marked" to arr(vv.first.map { it.id }), "unknown" to arr(vv.second.map { it.id })))
        o.put("details", JSONArray().also { a -> places.forEach { p -> val i = Nearby.info(p.extra); a.put(obj("id" to p.id, "veg" to i.veg.name, "vegLabel" to i.veg.label, "describe" to Nearby.describe(p.name, p.category, i))) } })
        o.put("openNow", JSONArray().also { a ->
            fun add(h: String, t: java.time.LocalDateTime) = a.put(obj("hours" to h, "year" to t.year, "month" to t.monthValue, "day" to t.dayOfMonth, "hour" to t.hour, "minute" to t.minute, "open" to Nearby.openNow(h, t)?.toString()))
            val fri = java.time.LocalDateTime.of(2026, 11, 27, 23, 30)       // a Friday
            listOf("Mo-Fr 09:00-18:00; Sa 10:00-14:00; Su off", "Fr,Sa 22:00-04:00", "24/7", "", "Mo-Fr sunrise-sunset", "Mo-Fr 09:00-18:00; PH off", "Sa 22:00-04:00", "Fr 18:00-24:00").forEach { add(it, fri) }
            add("Fr,Sa 22:00-04:00", java.time.LocalDateTime.of(2026, 11, 28, 2, 0)) })
        o.put("radii", arr(Nearby.radii))
        o.put("bigRadius", arr(listOf(5000, 10000).map { obj("radius" to it, "timeout" to Nearby.queryTimeoutSec(it), "outLimit" to Nearby.outLimit(it), "readTimeoutMs" to Nearby.readTimeoutFor(it)) }))
        o.put("moreLabels", JSONArray().also { a -> Nearby.moreLabels.forEach { (k, v) -> a.put(obj("key" to k, "label" to v)) } })
        o.put("tiles", JSONArray().also { a -> Nearby.tiles.forEach { (k, v) -> a.put(obj("key" to k, "label" to v, "fetch" to arr(Nearby.moreNeeded(k)))) } })
        o.put("moreTiles", JSONArray().also { a -> Nearby.moreTiles.forEach { (k, v) -> a.put(obj("key" to k, "label" to v)) } })
        o.put("queryMore", JSONArray().also { a -> Nearby.moreLabels.keys.forEach { c -> a.put(obj("category" to c, "r1000" to Nearby.queryMore(c, 21.0285, 105.8542, 1000), "r10000" to Nearby.queryMore(c, 21.0285, 105.8542, 10000))) } })
        val morePlaces = Nearby.parse(overpassMore, 1_800_000_000_000L)
        o.put("overpassMore", obj("json" to overpassMore, "places" to JSONArray().also { a -> morePlaces.forEach { a.put(obj("id" to it.id, "name" to it.name, "category" to it.category, "extra" to it.extra)) } }))
        val allPlaces = places + morePlaces
        o.put("select", JSONArray().also { a -> (Nearby.tiles.keys + Nearby.moreTiles.keys).filter { it != "MORE" && it != "VEG" }.forEach { k -> a.put(obj("key" to k, "ids" to arr(Nearby.select(k, allPlaces).map { it.id }))) }
            Nearby.transportKinds.keys.forEach { t -> a.put(obj("key" to "TRANSPORT", "kind" to t, "ids" to arr(Nearby.select("TRANSPORT", allPlaces, t).map { it.id }))) } })
        o.put("shareText", Nearby.shareText("Quan Chay", 21.0286, 105.8543))
        o.put("walkMinutes", arr(listOf(0.0, 50.0, 1000.0, 2500.0).map { obj("metres" to it, "minutes" to Nearby.walkMinutes(it)) }))
        o.put("googleUrl", arr(listOf(Nearby.googleMapsUrl("Quan Chay & Co", 21.0286, 105.8543), Nearby.googleMapsUrl("Phở 24", -33.8688, 151.2093))))
        o.put("wikipediaRef", arr(listOf("en:Hoan Kiem Lake", "Hoan Kiem Lake", "fr:Tour Eiffel", "").map { obj("tag" to it, "lang" to Nearby.wikipediaRef(it)?.first, "title" to Nearby.wikipediaRef(it)?.second) }))
        o.put("overpassErrors", arr(listOf("not json", "{}", """{"elements":[]}""").map { j -> try { Nearby.parse(j).size.toString() } catch (e: NearbyException) { "error: " + e.message } }))
        o.put("wikiUrl", JSONArray().also { a -> listOf(listOf(21.0285, 105.8542, 1500, 12, "en"), listOf(-33.8688, 151.2093, 50, 0, "fr"), listOf(0.0, 0.0, 99999, 99, "en")).forEach { p ->
            a.put(obj("lat" to p[0], "lon" to p[1], "radius" to p[2], "limit" to p[3], "lang" to p[4], "url" to Wiki.url(p[0] as Double, p[1] as Double, p[2] as Int, p[3] as Int, p[4] as String))) } })
        val wp = Wiki.parse(wiki)
        o.put("wiki", obj("json" to wiki, "places" to JSONArray().also { a -> wp.forEach { a.put(obj("id" to it.pageId, "title" to it.title, "summary" to it.summary, "lat" to it.lat, "lon" to it.lon)) } },
            "sorted" to JSONArray().also { a -> Wiki.sortByDistance(wp, 21.0285, 105.8542).forEach { a.put(obj("title" to it.first.title, "meters" to it.second)) } },
            "roundTrip" to (Wiki.decode(Wiki.encode(wp)) == wp), "decodeBad" to arr(listOf(null, "", "junk", "[{}]").map { Wiki.decode(it).size }),
            "pageUrl" to Wiki.pageUrl(WikiPlace(77, "x", "y", 0.0, 0.0)), "pageUrlFr" to Wiki.pageUrl(WikiPlace(77, "x", "y", 0.0, 0.0), "fr"), "transit" to Wiki.transitUrl(21.0285, 105.8542),
            "errors" to arr(listOf("not json", "{}").map { j -> try { Wiki.parse(j).size.toString() } catch (e: NearbyException) { "error: " + e.message } })))
        o.put("storage", JSONArray().also { a -> listOf("/data/user/0/app/files/vosk/model-en/am", "C:\\x\\files\\Vosk\\a", "/cache/mbgl-offline.db", "/x/maplibre/tiles", "/x/mlkit_translate/pack", "/x/translate/vi", "/x/snapshots/week1", "/x/docs/photo_1.bin", "/x/docs_decoy/p.bin", "/data/databases/app.db", "/x/a.db-wal", "/x/b.db-shm", "/x/random.txt", "").forEach { a.put(obj("path" to it, "bucket" to StorageLogic.classify(it).name, "label" to StorageLogic.classify(it).label)) } })
        o.put("storageMb", JSONArray().also { a -> listOf(0L, 1023L, 1024L, 1_048_575L, 1_048_576L, 5_242_880L, 1_500_000_000L).forEach { a.put(obj("bytes" to it, "text" to StorageLogic.mb(it))) } })
        o.put("buckets", arr(StorageLogic.Bucket.entries.map { it.name + "|" + it.label }))
        o.put("privacy", JSONArray().also { a -> for (pin in listOf(false, true)) for (duress in listOf(false, true)) for (days in listOf(null, 5L, 31L)) for (ai in listOf(false, true)) {
            val items = PrivacyScore.items(pin, duress, days, ai)
            a.put(obj("pin" to pin, "duress" to duress, "days" to days, "ai" to ai, "score" to PrivacyScore.score(items), "items" to JSONArray().also { k -> items.forEach { x -> k.put(obj("ok" to x.ok, "title" to x.title, "detail" to x.detail, "points" to x.points)) } })) } })
        o.put("reliability", JSONArray().also { a -> for (n in listOf(false, true)) for (b in listOf(false, true)) a.put(obj("notifications" to n, "battery" to b, "checks" to JSONArray().also { k -> Reliability.evaluate(n, b).forEach { x -> k.put(obj("title" to x.title, "ok" to x.ok, "fix" to x.fix)) } })) })
        return o
    }

    @Test fun goldenExamplesStayTrue() {
        if (!file.exists()) { file.parentFile.mkdirs(); file.writeText(generate().toString(2)) }
        val saved = JSONObject(file.readText()); val fresh = generate()
        for (k in fresh.keys()) assertTrue("$k changed", fresh.get(k).let { f -> val s = saved.get(k); if (f is JSONObject) f.similar(s) else if (f is JSONArray) f.similar(s) else f.toString() == s.toString() })
    }

    @Test fun theExamplesReallyExercisethem() {
        val j = generate()
        val cats = j.getJSONObject("overpass").getJSONArray("places").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("category") }.toSet() }
        assertTrue("every category appears: $cats", cats.containsAll(listOf("FOOD", "HOSPITAL", "PHARMACY", "ATM", "TRANSPORT", "POLICE", "CLUB", "BAR")))
        assertTrue(j.getJSONObject("overpass").getJSONArray("places").length() in 15..20)
        assertTrue(j.getJSONObject("wiki").getJSONArray("places").length() == 2)
    }
}
