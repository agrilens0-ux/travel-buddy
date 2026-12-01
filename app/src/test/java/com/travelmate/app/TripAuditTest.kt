package com.travelmate.app

import com.travelmate.app.backup.BackupSettings
import com.travelmate.app.data.MemoryKeyValue
import com.travelmate.app.data.TripReadyStore
import com.travelmate.app.logic.ExpiryLogic
import com.travelmate.app.logic.HotelBack
import com.travelmate.app.logic.PackMeta
import com.travelmate.app.logic.PackPlan
import com.travelmate.app.logic.PickupSettings
import com.travelmate.app.logic.TripCheck
import com.travelmate.app.logic.TripFile
import org.json.JSONObject
import com.travelmate.app.logic.PlanLogic
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests from the Trip-area audit. */
class TripAuditTest {
    @Test fun restartDoesNotRefireAReminderThatAlreadyWentOff() {
        val start = 10_000_000_000L
        val now = start - 5 * 60_000L   // leads 60 and 15 both past; the 15 min one already fired
        assertTrue(PlanLogic.reminderTimes(start, listOf(60, 15), now, allowImmediate = false).isEmpty())
        // a fresh save still gets its "now" reminder
        assertEquals(1, PlanLogic.reminderTimes(start, listOf(60, 15), now).size)
        // future leads are unaffected
        assertEquals(1, PlanLogic.reminderTimes(start, listOf(60, 3), now, allowImmediate = false).size)
    }

    @Test fun renewedDocumentGetsItsReminderStagesAgain() {
        // announced "expired" (-1), then the expiry date was edited to 20 days away: the 30-day stage must fire
        fun next(d: Long, last: Int?) = ExpiryLogic.thresholdToNotify(d, ExpiryLogic.announcedStage(d, last))
        assertEquals(30, next(20, -1))
        assertEquals(180, next(170, 7))
        // normal progression unchanged
        assertNull(next(-1, -1))
        assertNull(next(6, 7))
        assertEquals(7, next(5, 30))
    }

    @Test fun oneDamagedTripEntryDoesNotHideTheOthers() {
        val good = TripMath.toJson(Trip(id = "t1", name = "Vietnam")).toString()
        val list = TripMath.listFromJson("[42, $good, \"x\", {\"name\":\"no id\"}]")
        assertEquals(listOf("t1"), list.map { it.id })
        val badOwned = TripMath.listFromJson("[{\"id\":\"a\",\"owned\":[1,\"zz\",3]}]")
        assertEquals(listOf(1L, 3L), badOwned.single().ownedEvents)
    }

    @Test fun tripFileOfCenturiesIsRefused() {
        fun f(start: String, end: String) = """{"v":1,"id":"T","title":"x","startDay":"$start","endDay":"$end","days":[]}"""
        val today = java.time.LocalDate.of(2027, 2, 1)
        assertTrue(TripFile.read(f("2027-02-12", "2027-02-14"), today) is TripCheck.Valid)
        assertTrue(TripFile.read(f("2027-01-01", "2029-01-01"), today) is TripCheck.Malformed)
        assertTrue(TripFile.read(f("1900-01-01", "2200-12-31"), today) is TripCheck.Malformed)
        assertTrue(TripFile.read(f("+999999999-01-01", "+999999999-12-31"), today) is TripCheck.Malformed)
    }

    @Test fun deletingATripForgetsItsSmallFacts() {
        val kv = MemoryKeyValue(); val s = TripReadyStore(kv)
        s.setTick("a", "money.forex", true); s.setTick("b", "money.forex", true)
        s.setLimits("a", 7.0, 20.0); s.setLimits("b", 8.0, null)
        s.setPickup("a", PickupSettings()); s.setPickup("b", PickupSettings())
        s.setHotelLocal("a", com.travelmate.app.logic.HotelLocal("x")); s.setHotelLocal("b", com.travelmate.app.logic.HotelLocal("y"))
        s.putMeta(PackPlan.metaKey("a", "pack", "Hat"), PackMeta(qty = 2)); s.putMeta(PackPlan.metaKey("b", "pack", "Hat"), PackMeta(qty = 3))
        s.forgetTrip("a")
        assertEquals(setOf(PackPlan.metaKey("b", "pack", "Hat")), s.packMeta().keys)
        assertTrue(s.manual("a").isEmpty()); assertEquals(setOf("money.forex"), s.manual("b"))
        assertNull(s.limits("a").first); assertEquals(8.0, s.limits("b").first!!, 0.0)
        assertNull(s.pickup("a")); assertTrue(s.pickup("b") != null)
        assertEquals("", s.hotelLocal("a").text); assertEquals("y", s.hotelLocal("b").text)
    }

    @Test fun oneDamagedPackingEntryDoesNotWipeTheOthers() {
        val m = PackPlan.decodeMeta("""{"a|pack|x":{"q":2,"w":100,"b":"CABIN"},"bad":5,"c|pack|y":{"q":1}}""")
        assertEquals(setOf("a|pack|x", "c|pack|y"), m.keys)
        val t = PackPlan.decodeTemplates("""[{"name":"ok","items":[{"t":"hat"},{"nope":1}]},{"items":[]},7]""")
        assertEquals(1, t.size); assertEquals(1, t[0].items.size)
        assertEquals(setOf("t"), com.travelmate.app.logic.ReadyGo.parseManual("""{"t":["money.forex"],"u":3}""").keys)
        assertEquals(setOf("t"), HotelBack.decodeLocal("""{"t":{"t":"addr"},"u":3}""").keys)
    }

    @Test fun restoreClearsPlanFactsKeyedByReplacedRows() {
        assertEquals(listOf("tm_plan"), BackupSettings.filesToClear(null))
        assertEquals(listOf("tm_plan", "tm_trips", "tm_tready"), BackupSettings.filesToClear(JSONObject()))
    }

    @Test fun nextActivityIgnoresCancelledAndFollowsRepeats() {
        val zone = java.time.ZoneId.of("UTC")
        val day = 86_400_000L; val now = 1_800_000_000_000L
        val cancelled = com.travelmate.app.data.Event(id = 1, title = "Cancelled", timeMillis = now + 3_600_000L)
        val breakfast = com.travelmate.app.data.Event(id = 2, title = "Breakfast", timeMillis = now - 3 * day)   // first one is 3 days ago
        val late = com.travelmate.app.data.Event(id = 3, title = "Dinner", timeMillis = now + 5 * 3_600_000L)
        val rep = com.travelmate.app.logic.PlanExtra(repeat = com.travelmate.app.logic.Repeat(com.travelmate.app.logic.RepeatKind.DAILY, (now / day) + 30), tz = "UTC")
        val extras = mapOf(1L to com.travelmate.app.logic.PlanExtra(status = com.travelmate.app.logic.PlanStatus.CANCELLED), 2L to rep)
        val n = TripMath.nextActivity(listOf(cancelled, breakfast, late), now, zone) { extras[it] ?: com.travelmate.app.logic.PlanExtra() }!!
        // the cancelled item (in 1 h) is skipped; the repeating breakfast's next occurrence is at the same time of day, within 24 h of now
        assertTrue(n.event.id != 1L)
        assertTrue(n.event.timeMillis > now - 30 * 60_000L && n.event.timeMillis <= now + day)
        // without extras the old behaviour stays
        assertEquals(1L, TripMath.nextActivity(listOf(cancelled, breakfast, late), now, zone)!!.event.id)
    }
}
