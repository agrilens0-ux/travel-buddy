package com.travelmate.app

import com.travelmate.app.logic.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class GetReadyTest {
    private val hanoi = LatLon(21.0285, 105.8542)

    @Test fun planListsMissingThingsOnly() {
        val all = GetReady.plan("Vietnam", "vn", emptySet(), emptySet(), hanoi, null, 5)
        assertEquals(listOf("lang-vi", "map-core", "map-wide", "map-world"), all.map { it.key })
        val some = GetReady.plan("Vietnam", "vn", setOf("vi"), setOf(GetReady.coreName("Vietnam")), hanoi, null, 5, haveWorld = true)
        assertEquals(listOf("map-wide"), some.map { it.key })
    }

    @Test fun noHotelMeansNoHotelMaps() {
        val l = GetReady.plan("Vietnam", "vn", emptySet(), emptySet(), null, null, 5, haveWorld = true)
        assertEquals(listOf("lang-vi"), l.map { it.key })
    }

    @Test fun airportFarFromHotelGetsItsOwnMap() {
        val air = LatLon(21.2212, 105.8072)
        assertTrue(GetReady.plan("V", "vn", setOf("vi"), emptySet(), hanoi, air, 5, haveWorld = true).any { it.key == "map-airport" })
        assertFalse(GetReady.plan("V", "vn", setOf("vi"), emptySet(), hanoi, LatLon(21.03, 105.855), 5, haveWorld = true).any { it.key == "map-airport" })
    }

    @Test fun everyMapDownloadStaysInsideTheProviderRules() {
        for (km in WayBack.CHOICES) {
            GetReady.plan("V", "vn", emptySet(), emptySet(), hanoi, LatLon(21.2, 105.8), km).mapNotNull { it.map }.forEach { m ->
                assertTrue("${m.name} ${m.tiles}", m.tiles <= MapMath.SAFE_TILE_LIMIT)
                assertTrue(m.estBytes <= MapMath.MAX_BYTES)
            }
        }
    }

    @Test fun wideAreaReachesTenKmBeyondTheAlertButNeverUnder40() {
        assertEquals(40.0, GetReady.wideRadiusKm(5), 0.0)
        assertEquals(40.0, GetReady.wideRadiusKm(30), 0.0)
        assertEquals(40.0, GetReady.wideRadiusKm(0), 0.0)
        val w = GetReady.wideArea("w", 21.0, 105.0, 40.0)
        assertTrue(w.maxZoom in 8..GetReady.WIDE_MAX_ZOOM)
        val box = w.box     // west, south, east, north
        assertTrue(OfflineCoverage.inside(doubleArrayOf(box[1], box[0], box[3], box[2]), 21.0 + 30 / 111.32, 105.0))
    }

    @Test fun sizeLineIsHonest() {
        assertEquals("Nothing to download.", GetReady.sizeLine(emptyList()))
        assertTrue(GetReady.sizeLine(GetReady.plan("V", "vn", emptySet(), emptySet(), hanoi, null, 5)).contains("map downloads"))
    }

    @Test fun overallProgressIsWeightedAndFailuresDoNotCount() {
        val items = GetReady.plan("V", "vn", emptySet(), emptySet(), hanoi, null, 5, haveWorld = true)
        val s0 = items.map { GetReady.ItemState(it) }
        assertEquals(0, GetReady.percent(s0))
        val lang = s0.first().copy(status = GetReady.Status.DONE)
        val p = GetReady.percent(listOf(lang) + s0.drop(1))
        assertTrue(p in 1..99)
        val failed = listOf(lang.copy(status = GetReady.Status.FAILED)) + s0.drop(1)
        assertEquals(0, GetReady.percent(failed))
        val done = s0.map { it.copy(status = GetReady.Status.DONE) }
        assertEquals(100, GetReady.percent(done)); assertTrue(GetReady.allGood(done)); assertTrue(GetReady.finished(done))
        assertFalse(GetReady.finished(s0))
        val running = s0.first().copy(status = GetReady.Status.RUNNING, doneBytes = GetReady.LANG_PACK_BYTES * 10)
        assertTrue(running.fraction < 1f)
    }

    @Test fun blockedRules() {
        assertNotNull(GetReady.blocked(true, true, false, 10L shl 30, 1L shl 20))
        assertNull(GetReady.blocked(false, true, false, 10L shl 30, 1L shl 20))
        assertNotNull(GetReady.blocked(false, false, false, 10L shl 30, 1L shl 20))
        assertNotNull(GetReady.blocked(false, true, true, 50L shl 20, 100L shl 20))
    }
}

class WayBackTest {
    private val hotel = LatLon(21.0285, 105.8542)
    private val far = LatLon(21.0285 + 30 / 111.32, 105.8542)
    private val near = LatLon(21.03, 105.855)

    @Test fun alertsOnlyWhenOfflineAndFar() {
        assertTrue(WayBack.check(false, 5, hotel, far, 20f, 1000).alert)
        assertFalse("online", WayBack.check(true, 5, hotel, far, 20f, 1000).alert)
        assertFalse("near", WayBack.check(false, 5, hotel, near, 20f, 1000).alert)
        assertFalse("off", WayBack.check(false, 0, hotel, far, 20f, 1000).alert)
        assertFalse("no hotel", WayBack.check(false, 5, null, far, 20f, 1000).alert)
        assertFalse("no fix", WayBack.check(false, 5, hotel, null, null, 0).alert)
        assertFalse("old fix", WayBack.check(false, 5, hotel, far, 20f, WayBack.MAX_FIX_AGE_MS + 1).alert)
    }

    @Test fun roughPositionCannotCauseAFalseAlarm() {
        val justOver = LatLon(21.0285 + 5.2 / 111.32, 105.8542)
        assertTrue(WayBack.check(false, 5, hotel, justOver, 10f, 0).alert)
        assertFalse(WayBack.check(false, 5, hotel, justOver, 400f, 0).alert)
    }

    @Test fun thresholdChoicesAndLater() {
        assertEquals(listOf(0, 2, 5, 10, 30), WayBack.CHOICES)
        assertEquals(5, WayBack.DEFAULT_KM)
        val twenty = LatLon(21.0285 + 20 / 111.32, 105.8542)
        assertFalse(WayBack.check(false, 30, hotel, twenty, 5f, 0).alert)
        assertTrue(WayBack.check(false, 10, hotel, twenty, 5f, 0).alert)
        assertFalse(WayBack.check(false, 5, hotel, far, 5f, 0, quietUntilMs = 100, nowMs = 50).alert)
        assertTrue(WayBack.check(false, 5, hotel, far, 5f, 0, quietUntilMs = 100, nowMs = 150).alert)
    }

    @Test fun arrivedStopsWatching() {
        assertTrue(WayBack.check(false, 5, hotel, LatLon(21.0286, 105.8543), 5f, 0).arrived)
        assertFalse(WayBack.check(false, 5, hotel, far, 5f, 0).arrived)
    }

    @Test fun textsAreCalmAndPlain() {
        assertEquals("You are 30 km from your hotel. Open the way back", WayBack.bannerText(30_000.0))
        assertEquals("You are 5.2 km from your hotel. Open the way back", WayBack.bannerText(5200.0))
        assertEquals("450 m", WayBack.distanceText(448.0))
        assertTrue(WayBack.coverageText(false, true, false).contains("blank"))
        assertTrue(WayBack.coverageText(true, true, false).startsWith("Map saved"))
    }

    @Test fun fitBoxShowsBothPointsWithMargin() {
        val b = WayBack.fitBox(hotel, far)
        assertTrue(b[0] < hotel.lat && b[2] > far.lat)
        assertTrue(b[3] > b[1])
        val same = WayBack.fitBox(hotel, hotel)
        assertTrue(same[2] - same[0] > 0.003)
        val only = WayBack.fitBox(hotel, null)
        assertTrue(only[0] < hotel.lat && only[2] > hotel.lat)
    }

    @Test fun plainDrawingKeepsEverythingInside() {
        val pts = listOf(hotel, far, LatLon(21.1, 105.9))
        val scale = WayBack.scaleFor(pts, hotel, 100.0)
        WayBack.project(pts, hotel, scale, 100.0).forEach { (x, y) -> assertTrue("$x,$y", x in 0.0..100.0 && y in 0.0..100.0) }
        val (hx, hy) = WayBack.project(listOf(hotel), hotel, scale, 100.0).first()
        assertEquals(50.0, hx, 0.001); assertEquals(50.0, hy, 0.001)
        val (_, fy) = WayBack.project(listOf(far), hotel, scale, 100.0).first()
        assertTrue("north is up", fy < 50.0)
    }

    @Test fun thinKeepsEnds() {
        val t = (0..999).map { LatLon(it.toDouble() / 1000, 0.0) }
        val th = WayBack.thin(t, 100)
        assertEquals(100, th.size); assertEquals(t.first(), th.first()); assertEquals(t.last(), th.last())
        assertEquals(5, WayBack.thin(t.take(5), 100).size)
    }

    @Test fun watcherNeedsEverything() {
        assertTrue(WayBack.shouldWatch(5, true, true, true))
        assertFalse(WayBack.shouldWatch(0, true, true, true))
        assertFalse(WayBack.shouldWatch(5, false, true, true))
        assertFalse(WayBack.shouldWatch(5, true, false, true))
        assertFalse(WayBack.shouldWatch(5, true, true, false))
    }
}

class FreeUpTest {
    private val today = LocalDate.of(2026, 12, 20)
    private fun trip(id: String, country: String, start: String?, end: String?, archived: Boolean = false) = Trip(
        id = id, name = id, country = country, startDay = start?.let(LocalDate::parse), endDay = end?.let(LocalDate::parse), archived = archived,
    )
    private fun pack(id: String, country: String, langs: List<String> = emptyList(), areas: List<PackArea> = emptyList(), lat: Double? = null, lon: Double? = null, speech: List<String> = emptyList()) =
        TripPackage(id, country, langs, speech, areas, 0L, lat, lon)

    private val vn = trip("vn", "vn", "2026-12-01", "2026-12-10")
    private val vnPack = pack("vn", "vn", listOf("vi"), listOf(PackArea("vn core", 20_000_000, listOf(21.0, 105.8, 21.05, 105.9)), PackArea("vn wide", 15_000_000, listOf(20.6, 105.4, 21.4, 106.3))))

    @Test fun finishedWhenEndPassedOrBackHome() {
        assertTrue(FreeUp.tripFinished(vn, today, "in", false))
        assertFalse(FreeUp.tripFinished(trip("x", "vn", "2026-12-18", "2026-12-25"), today, "in", false))
        assertTrue("back home on the network, trip started", FreeUp.tripFinished(trip("x", "vn", "2026-12-18", "2026-12-25"), today, "in", true))
        assertFalse("not started yet", FreeUp.tripFinished(trip("x", "vn", "2026-12-28", "2026-12-30"), today, "in", true))
        assertFalse("no home set", FreeUp.tripFinished(trip("x", "vn", "2026-12-18", "2026-12-25"), today, "", true))
        assertFalse("trip at home", FreeUp.tripFinished(trip("x", "in", "2026-12-01", "2026-12-10"), today, "in", false))
        assertTrue(FreeUp.tripFinished(trip("x", "vn", null, null, archived = true), today, "in", false))
        assertFalse("no country", FreeUp.tripFinished(trip("x", "", "2026-12-01", "2026-12-10"), today, "in", false))
    }

    @Test fun planListsOnlyWhatGetReadyDownloaded() {
        val p = FreeUp.plan(vn, listOf(vnPack), listOf(vn), today, "in", false, sizeOfLang = { 45_000_000 })
        assertEquals(3, p.items.size)
        assertEquals(80_000_000L, p.bytes)
        assertTrue(FreeUp.question(p).contains("Vietnam"))
        assertTrue(FreeUp.title(p).startsWith("Welcome home. Free up"))
    }

    @Test fun anotherUpcomingTripKeepsItsLanguageAndMaps() {
        val vn2 = trip("vn2", "vn", "2027-02-01", "2027-02-10")
        val pk2 = pack("vn2", "vn", emptyList(), listOf(PackArea("vn wide", 15_000_000, listOf(20.6, 105.4, 21.4, 106.3))), 21.0285, 105.8542)
        val p = FreeUp.plan(vn, listOf(vnPack, pk2), listOf(vn, vn2), today, "in", false)
        assertTrue("language kept: next trip is in the same country", p.items.none { it.kind == FreeUp.Kind.LANGUAGE })
        assertTrue("shared map kept", p.items.none { it.title.contains("vn wide") })
        assertTrue("the next hotel is inside the core box too, so it stays as well", p.items.none { it.title.contains("vn core") })
        assertTrue(p.isEmpty)
        assertTrue(p.kept.isNotEmpty())
    }

    @Test fun mapCoveringAnotherTripsHotelIsKept() {
        val th = trip("th", "th", "2027-01-01", "2027-01-10")
        val pk = pack("th", "th", listOf("th"), emptyList(), 21.02, 105.85)       // its hotel sits inside the Vietnam core box
        val p = FreeUp.plan(vn, listOf(vnPack, pk), listOf(vn, th), today, "in", false)
        assertTrue(p.items.none { it.title.contains("vn core") })
        assertTrue(p.items.none { it.title.contains("vn wide") })
        assertTrue(p.items.any { it.kind == FreeUp.Kind.LANGUAGE })
    }

    @Test fun homeLanguageAndHomeCountryPacksAreNeverOffered() {
        val p = FreeUp.plan(vn, listOf(pack("vn", "vn", listOf("vi", "hi", "en"))), listOf(vn), today, "in", false, homeLanguages = setOf("en"))
        assertEquals(listOf("vi"), p.items.filter { it.kind == FreeUp.Kind.LANGUAGE }.map { it.key })
        assertTrue(p.kept.any { it.contains("Hindi") })
        val own = FreeUp.plan(vn, listOf(pack("vn", "vn", listOf("vi"))), listOf(vn), today, "in", false, homeLanguages = setOf("vi"))
        assertTrue(own.isEmpty)
    }

    @Test fun finishedOtherTripDoesNotProtect() {
        val old = trip("old", "vn", "2026-06-01", "2026-06-10")
        val oldPack = pack("old", "vn", listOf("vi"))
        val p = FreeUp.plan(vn, listOf(vnPack, oldPack), listOf(vn, old), today, "in", false)
        assertTrue(p.items.any { it.kind == FreeUp.Kind.LANGUAGE })
    }

    @Test fun nothingDownloadedMeansNothingOffered() {
        assertTrue(FreeUp.plan(vn, emptyList(), listOf(vn), today, "in", false).isEmpty)
        assertTrue(FreeUp.plans(emptyList(), listOf(vn), today, "in", false).isEmpty())
    }

    @Test fun goneItemsAreNotListed() {
        val p = FreeUp.plan(vn, listOf(vnPack), listOf(vn), today, "in", false, langOnPhone = { false }, areaOnPhone = { it == "vn wide" })
        assertEquals(1, p.items.size)
    }

    @Test fun aTripAtHomeOrUpcomingIsNeverListed() {
        val up = trip("up", "vn", "2027-01-01", "2027-01-05")
        assertTrue(FreeUp.plans(listOf(pack("up", "vn", listOf("vi"))), listOf(up), today, "in", false).isEmpty())
    }

    @Test fun laterRemembersSevenDaysAndDismissIsForGood() {
        val d = today.toEpochDay()
        assertTrue(FreeUp.due(FreeUp.State(), d))
        val later = FreeUp.State(laterUntilDay = FreeUp.laterUntil(d))
        assertFalse(FreeUp.due(later, d + 6)); assertTrue(FreeUp.due(later, d + 7))
        assertFalse(FreeUp.due(FreeUp.State(dismissed = true), d + 100))
        assertTrue(FreeUp.shouldNotify(FreeUp.State(), d)); assertFalse(FreeUp.shouldNotify(FreeUp.State(notified = true), d))
        assertFalse(FreeUp.shouldNotify(later, d))
    }

    @Test fun packageJsonRoundTrips() {
        val p = vnPack.copy(anchorLat = 21.0, anchorLon = 105.0, routeBytes = 5, at = 9)
        assertEquals(listOf(p), TripPackage.listFromJson(TripPackage.listToJson(listOf(p))))
        assertTrue(TripPackage.listFromJson("garbage").isEmpty())
        val m = vnPack.merge(pack("vn", "vn", listOf("vi", "th"), listOf(PackArea("vn core", 1, emptyList()))))
        assertEquals(listOf("vi", "th"), m.langs); assertEquals(2, m.areas.size); assertEquals(1L, m.areas.first { it.name == "vn core" }.bytes)
    }
}
