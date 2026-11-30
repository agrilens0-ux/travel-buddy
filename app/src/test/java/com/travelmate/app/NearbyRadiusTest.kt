package com.travelmate.app

import com.travelmate.app.data.Place
import com.travelmate.app.logic.BackState
import com.travelmate.app.nearby.Nearby
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 5 km Nearby search (query size, timeouts, caps, merging, busy replies) and the Take me back on/off switch. Pure logic. */
class NearbyRadiusTest {
    private fun place(id: Long, cat: String, dLat: Double) = Place(id, "p$id", cat, 10.0 + dLat, 106.0, "", 0L)

    @Test fun smallRadiiKeepTheOriginalQuery() {
        for (r in listOf(500, 1000, 2000)) {
            val q = Nearby.query(10.0, 106.0, r)
            assertTrue(q.startsWith("[out:json][timeout:25];("))
            assertTrue(q.endsWith(";out center body 300;"))
        }
    }

    @Test fun fiveKmGetsMoreTimeRoomAndRows() {
        val q = Nearby.query(10.0, 106.0, 5000)
        assertTrue(q, q.startsWith("[out:json][timeout:60][maxsize:268435456];("))
        assertTrue(q.contains("(around:5000,10.00000,106.00000)"))
        assertTrue(q.endsWith(";out center body 1500;"))
        assertTrue(Nearby.readTimeoutFor(5000) > Nearby.readTimeoutFor(1000))
    }

    @Test fun capKeepsTheNearestOfEachKindAndSortsByDistance() {
        val food = (1..300L).map { place(it, Nearby.FOOD, it * 0.0001) }
        val police = listOf(place(1000, Nearby.POLICE, 0.05), place(1001, Nearby.POLICE, 0.001))
        val out = Nearby.capNearest(food.reversed() + police, 10.0, 106.0)
        assertEquals(250 + 2, out.size)
        assertEquals(250, out.count { it.category == Nearby.FOOD })
        assertTrue("the 50 farthest food places are dropped", out.none { it.id in 251L..300L })
        assertEquals(out.map { it.id }, out.sortedBy { Math.abs(it.lat - 10.0) }.map { it.id })
        assertTrue("the near police station sits among the first food places", out.indexOfFirst { it.id == 1001L } in 9..11)
    }

    @Test fun mergeCountsAPlaceOnceAndNewerWins() {
        val old = listOf(place(1, Nearby.FOOD, 0.0), place(2, Nearby.FOOD, 0.001)).map { it.copy(name = "old") }
        val new = listOf(place(2, Nearby.FOOD, 0.001), place(3, Nearby.BAR, 0.002)).map { it.copy(name = "new") }
        val m = Nearby.merge(old, new)
        assertEquals(setOf(1L, 2L, 3L), m.map { it.id }.toSet())
        assertEquals(3, m.size)
        assertEquals("new", m.first { it.id == 2L }.name)
    }

    @Test fun radiusAndCountText() {
        assertEquals("500 m", Nearby.radiusText(500)); assertEquals("1 km", Nearby.radiusText(1000)); assertEquals("5 km", Nearby.radiusText(5000)); assertEquals("2.5 km", Nearby.radiusText(2500))
        assertEquals("Food 2, Bars and pubs 1", Nearby.countsText(listOf(place(1, Nearby.FOOD, 0.0), place(2, Nearby.FOOD, 0.0), place(3, Nearby.BAR, 0.0))))
        assertEquals("", Nearby.countsText(emptyList()))
    }

    @Test fun busyRemarkIsRecognisedOnlyWhenNothingCameBack() {
        assertTrue(Nearby.isBusyReply("""{"elements":[],"remark":"runtime error: Query timed out in \"query\" at line 3 after 26 seconds."}"""))
        assertTrue(Nearby.isBusyReply("""{"elements":[],"remark":"runtime error: Query ran out of memory"}"""))
        assertFalse("some data came back, use it", Nearby.isBusyReply("""{"elements":[{"type":"node","id":1}],"remark":"runtime error: Query timed out"}"""))
        assertFalse(Nearby.isBusyReply("""{"elements":[]}"""))
        assertFalse(Nearby.isBusyReply("not json"))
    }

    @Test fun tenKmGetsTheBiggestAllowance() {
        val q = Nearby.query(10.0, 106.0, 10000)
        assertTrue(q, q.startsWith("[out:json][timeout:90][maxsize:268435456];("))
        assertTrue(q.endsWith(";out center body 3000;"))
        assertTrue(Nearby.readTimeoutFor(10000) > Nearby.readTimeoutFor(5000))
        assertEquals(listOf(500, 1000, 2000, 5000, 10000), Nearby.radii)
        assertEquals("10 km", Nearby.radiusText(10000))
    }

    @Test fun tilesPickTheRightSavedPlaces() {
        fun p(id: Long, cat: String, extra: String) = Place(id, "p$id", cat, 10.0, 106.0, extra, 0L)
        val all = listOf(p(1, Nearby.FOOD, """{"cu":"indian, curry"}"""), p(2, Nearby.FOOD, ""), p(3, Nearby.ATM, """{"k":"bank"}"""), p(4, Nearby.ATM, """{"k":"atm"}"""),
            p(5, Nearby.HOSPITAL, """{"k":"emergency"}"""), p(6, Nearby.HOSPITAL, ""), p(7, Nearby.POLICE, ""), p(8, Nearby.FIRE, ""),
            p(9, Nearby.TRANSPORT, """{"k":"bus"}"""), p(10, Nearby.AIRPORT, """{"k":"airport"}"""), p(11, Nearby.CLUB, ""), p(12, Nearby.BAR, ""))
        fun ids(k: String, t: String = "") = Nearby.select(k, all, t).map { it.id }.sorted()
        assertEquals(listOf(1L), ids(Nearby.INDIAN)); assertEquals(listOf(3L), ids(Nearby.BANK)); assertEquals(listOf(4L), ids(Nearby.ATM))
        assertEquals(listOf(5L, 7L, 8L), ids(Nearby.EMERGENCY)); assertEquals(listOf(11L, 12L), ids(Nearby.NIGHTLIFE))
        assertEquals(listOf(9L, 10L), ids(Nearby.TRANSPORT)); assertEquals(listOf(10L), ids(Nearby.TRANSPORT, "airport")); assertEquals(listOf(9L), ids(Nearby.TRANSPORT, "bus"))
        assertEquals(listOf(Nearby.FIRE), Nearby.moreNeeded(Nearby.EMERGENCY)); assertTrue(Nearby.moreNeeded(Nearby.FOOD).isEmpty())
        // the keys Home and the Assistant send still open a tile
        for (k in listOf("FOOD", "ATM", "PHARMACY", "HOSPITAL", "TRANSPORT", "CLUB", "BAR", "POLICE", "VEG")) assertTrue(k, k in Nearby.allKeys)
    }

    @Test fun takeMeBackOffStopsEverything() {
        val on = BackState(enabled = true, recording = true, retrace = true)
        assertTrue(on.liveGps); assertTrue(on.mayRecord)
        val off = on.turnedOff()
        assertFalse(off.liveGps); assertFalse(off.mayRecord); assertFalse(off.retrace); assertFalse(off.recording)
        val back = off.turnedOn()
        assertTrue(back.liveGps); assertFalse("breadcrumbs stay off until the user asks", back.mayRecord)
        assertFalse("a breadcrumb switch left on cannot record while the feature is off", BackState(enabled = false, recording = true).mayRecord)
    }
}
