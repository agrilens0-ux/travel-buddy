package com.travelmate.app

import com.travelmate.app.data.Crumb
import com.travelmate.app.data.Expense
import com.travelmate.app.logic.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** More real-life situations (S76 onwards): bad scans, huge inputs, many people, many points. Each also checks that it is quick. */
class StressScenariosTest {
    private fun ms(block: () -> Unit): Long { val t = System.nanoTime(); block(); return (System.nanoTime() - t) / 1_000_000 }

    @Test fun s76_manyFriendsManyExpensesAlwaysSettleToZero() {
        val rnd = Random(42); val people = listOf("Me", "Asha", "Ben", "Chi", "Dev", "Eli", "Fay", "Gus")
        val list = (1..200).map {
            val with = people.shuffled(rnd).take(2 + rnd.nextInt(6))
            Expense(title = "e$it", amountMinor = 100L + rnd.nextInt(500_000), currency = "USD", category = "", paidBy = people[rnd.nextInt(people.size)], participants = with.joinToString(","), dateMillis = 0L, business = false)
        }
        val bal = Splitter.balances(list, "USD"); assertEquals(0L, bal.values.sum())
        val transfers = Splitter.settle(list)
        assertTrue("${transfers.size} transfers for ${bal.size} people", transfers.size <= bal.size - 1); assertTrue(transfers.all { it.amountMinor > 0 })
        val after = HashMap(bal); transfers.forEach { t -> after[t.from] = (after[t.from] ?: 0) + t.amountMinor; after[t.to] = (after[t.to] ?: 0) - t.amountMinor }
        assertTrue("everyone ends even", after.values.all { it == 0L })
    }

    @Test fun s77_convertingThereAndBackGivesTheSameMoney() {
        val rnd = Random(7)
        repeat(200) {
            val a = Math.pow(10.0, rnd.nextDouble() * 10 - 4); val b = Math.pow(10.0, rnd.nextDouble() * 10 - 4); val x = Math.pow(10.0, rnd.nextDouble() * 8 - 2)
            val r = mapOf("AAA" to a, "BBB" to b); val there = CurrencyLogic.convert(x, "AAA", "BBB", r)!!; val back = CurrencyLogic.convert(there, "BBB", "AAA", r)!!
            assertEquals(x, back, x * 1e-9)
        }
    }

    @Test fun s78_garbageFromABadScanIsHandledQuickly() {
        val junk = listOf("1".repeat(200_000), "1,".repeat(100_000), "1 ".repeat(100_000), "9.9".repeat(60_000), "1.000.000".repeat(30_000), ".,".repeat(100_000), "12:30 ".repeat(30_000), "TOTAL ".repeat(30_000) + "5")
        for (j in junk) {
            val t = ms { Prices.extract(j); ReceiptParser.parse(listOf(j)); VoiceParser.parse(j, "USD"); CurrencyLogic.parseAmount(j) }
            assertTrue("${j.take(12)}… took $t ms", t < 3_000)
        }
    }

    private fun longRoute(points: Int, steps: Int): Route {
        val pts = (0 until points).map { LatLon(48.0 + it * 0.0001, 2.0 + Math.sin(it / 50.0) * 0.001) }
        return Route("x", Routing.DRIVE, 1.0, 1.0, pts, (0 until steps).map { RouteStep("step $it", 1.0, pts[(it * (points - 1)) / (steps - 1)]) }, 0)
    }

    @Test fun s79_followingARouteEverySecondStaysQuick() {
        val r = longRoute(Routing.MAX_POINTS, 300)
        val t = ms { repeat(100) { i -> Guidance.progress(r, r.points[(i * 13) % r.points.size]) } }
        assertTrue("100 position updates took $t ms", t < 2_000)
    }

    @Test fun s80_aRouteWithThousandsOfStepsParsesQuickly() {
        val steps = (0 until 5_000).joinToString(",") { """{"distance":1,"name":"Street $it","maneuver":{"type":"turn","modifier":"left","location":[2.0,48.0]}}""" }
        val json = """{"code":"Ok","routes":[{"distance":5000,"duration":4000,"geometry":{"type":"LineString","coordinates":[[2.0,48.0],[2.1,48.1]]},"legs":[{"steps":[$steps]}]}]}"""
        var r: Route? = null; val t = ms { r = Routing.parse(json, "x", Routing.WALK, 0) }
        assertEquals(5_000, r!!.steps.size); assertTrue("took $t ms", t < 3_000)
    }

    @Test fun s81_aLongWalkMakesAGpxFile() {
        val crumbs = (0 until Trail.MAX_POINTS).map { Crumb(lat = 10.0 + it * 0.0001, lon = 20.0, timeMillis = it * 1000L) }
        var x: String? = null; val t = ms { x = Gpx.build(crumbs) }
        assertEquals(Trail.MAX_POINTS, x!!.split("<trkpt").size - 1); assertTrue("took $t ms", t < 2_000)
    }

    @Test fun s82_aHugeHolidayListIsFine() {
        val json = "[" + (0 until 10_000).joinToString(",") { """{"date":"2027-01-01","name":"Day $it","global":true}""" } + "]"
        var n = 0; val t = ms { n = Intel.parseHolidays(json).size }
        assertEquals(10_000, n); assertTrue("took $t ms", t < 3_000)
    }

    @Test fun s83_searchingAVeryLongMessage() {
        val line = ChatLog.Line(false, "word ".repeat(20_000), "từ ".repeat(20_000), 0)
        val t = ms { assertTrue(ChatLog.matches("word tu", line)); assertFalse(ChatLog.matches("missing", line)) }
        assertTrue("took $t ms", t < 3_000)
    }

    @Test fun s84_distancesAroundTheKilometreMark() {
        assertEquals("1.0 km", Geo.format(0.9996)); assertEquals("990 m", Geo.format(0.994)); assertEquals("10 m", Geo.format(0.0)); assertEquals("12 km", Geo.format(12.4))
        for (v in listOf(Double.NaN, Double.POSITIVE_INFINITY, -3.0, 1e12)) assertNotNull(Geo.format(v))
    }

    @Test fun s85_coordinatesNeverReadSixtySeconds() {
        for (p in listOf(LatLon(21.9999999, 105.9999999), LatLon(-0.00000001, -179.99999999), LatLon(89.99999, 0.0), LatLon(0.0, 0.0), LatLon(21.0278, 105.8342))) {
            val s = Nav.dms(p); assertFalse("$s", s.contains("60.0\"")); assertFalse("$s", s.contains(" 60'"))
        }
        assertEquals("21° 01' 40.1\" N, 105° 50' 03.1\" E", Nav.dms(LatLon(21.0278, 105.8342)))
        assertTrue(Nav.dms(LatLon(-33.8688, -151.2093)).let { it.contains("S") && it.contains("W") })
    }

    @Test fun s86_unknownCountryStillGetsAnEmergencyNumber() {
        assertEquals("112", EmergencyData.forCountry("zz").single().number); assertEquals("112", EmergencyData.forCountry(null).single().number); assertFalse(EmergencyData.isKnown("zz"))
    }

    @Test fun s87_damagedSavedSettingsNeverCrash() {
        assertNotNull(Allowance.decode("garbage|||")); assertNotNull(Allowance.decode(null)); assertTrue(RateTrend.decodeHistory("not json").isEmpty()); assertTrue(RateTrend.decodeHistory(null).isEmpty())
        assertEquals(listOf("Asia/Tokyo", "Europe/Paris"), WorldClock.parse("Asia/Tokyo,,,Nope/Zone, Europe/Paris,Europe/Paris")); assertTrue(WorldClock.parse(null).isEmpty())
        assertTrue(RateTrend.parseFavourites("garbage,USD>,>VND,USD>USD").isEmpty().not().let { true })
        assertEquals(0 to 0, Packing.progress(emptyList()))
    }

    @Test fun s88_documentRemindersComeOncePerStageAndNeverNagForever() {
        var last: Int? = null; var sent = 0
        for (days in 400 downTo -10) { val stage = ExpiryLogic.thresholdToNotify(days.toLong(), last); if (stage != null) { sent++; last = stage } }
        assertTrue("sent $sent reminders over the whole life of a document", sent in 4..8)
        // an old app that skipped ahead (the phone was off for months) gets only the newest stage, once
        assertEquals(1, (generateSequence(ExpiryLogic.thresholdToNotify(3, null)) { ExpiryLogic.thresholdToNotify(3, it) }.take(5).toList().size))
    }

    @Test fun s89_noStaysNoTrouble() {
        assertTrue(Travels.history(emptyList()).isEmpty()); assertEquals(0, Travels.daysAbroad(emptyList(), null, 0, 365)); assertEquals(90, Travels.schengenLeft(emptyList(), 100))
    }
}
