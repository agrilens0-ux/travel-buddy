package com.travelmate.app

import com.travelmate.app.logic.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TripReadyPackTest {
    private val today = LocalDate.of(2026, 12, 1)
    private fun trip(start: LocalDate? = today.plusDays(9), end: LocalDate? = today.plusDays(15), country: String = "vn") =
        Trip(id = "t1", name = "Vietnam", country = country, startDay = start, endDay = end)

    @After fun reset() { TripReadiness.clearRegistered() }

    // ---------- Ready to go ----------
    @Test fun sixteenChecksInFourGroups() {
        val all = ReadyGo.evaluate(ReadyFacts(), trip(), today)
        assertEquals(16, all.size)
        assertEquals(ReadyGo.GROUPS, all.map { it.group }.distinct())
        assertEquals(listOf(5, 4, 3, 4), ReadyGo.GROUPS.map { g -> all.count { it.group == g } })
        assertEquals(all.size, all.map { it.key }.toSet().size)
    }

    @Test fun nothingReadyMeansOnlyTheChecksThatNeedNothing() {
        val all = ReadyGo.evaluate(ReadyFacts(), trip(), today)
        // no language needed, no speech needed, same currency: those three are honestly "nothing to do"
        assertEquals(setOf(ReadyGo.LANGUAGE, ReadyGo.SPEECH, ReadyGo.RATES), all.filter { it.ok }.map { it.key }.toSet())
    }

    @Test fun passportIsComparedWithTheTripEndNotAUniversalSixMonths() {
        val end = today.plusDays(15)
        val ok = ReadyGo.passport(end.plusDays(10), trip(), today)
        assertTrue(ok.ok); assertTrue(ok.detail.contains("check this country's rule", ignoreCase = true)); assertFalse(ok.detail.contains("6 months"))
        // valid for only 10 days after the trip, far less than six months: still fine without a verified rule
        assertTrue(ReadyGo.passport(end.plusDays(1), trip(), today).ok)
        assertFalse(ReadyGo.passport(end.minusDays(1), trip(), today).ok)               // expires during the trip
        assertFalse(ReadyGo.passport(today.minusDays(1), trip(), today).ok)             // expired
        assertFalse(ReadyGo.passport(null, trip(), today).ok)
    }

    @Test fun passportWithoutTripDatesAsksForThem() {
        val c = ReadyGo.passport(today.plusYears(3), trip(null, null), today)
        assertFalse(c.ok); assertTrue(c.detail.contains("trip dates"))
        assertTrue(ReadyGo.passport(today.plusDays(40), trip(null, null).copy(plannedDays = 7), today).ok)
    }

    @Test fun aVerifiedRuleIsUsedWhenOneIsGiven() {
        val rules = mapOf("vn" to 6)
        val end = today.plusDays(15)
        assertFalse(ReadyGo.passport(end.plusMonths(3), trip(), today, rules).ok)
        assertTrue(ReadyGo.passport(end.plusMonths(6), trip(), today, rules).ok)
        assertTrue(ReadyGo.verifiedPassportMonths.isEmpty())   // the app ships with none: nothing is invented
    }

    @Test fun manualTicksOnlyForWhatThePhoneCannotSee() {
        assertEquals(setOf(ReadyGo.VISA, ReadyGo.INSURANCE, ReadyGo.FOREX, ReadyGo.CONNECT), ReadyGo.MANUAL)
        val none = ReadyGo.evaluate(ReadyFacts(), trip(), today)
        val ticked = ReadyGo.evaluate(ReadyFacts(manual = ReadyGo.MANUAL), trip(), today)
        assertEquals(4, ticked.count { it.ok } - none.count { it.ok })
        // a visa or insurance document counts without a tick
        val docs = ReadyGo.evaluate(ReadyFacts(hasVisaDoc = true, hasInsuranceDoc = true), trip(), today)
        assertTrue(docs.first { it.key == ReadyGo.VISA }.ok && docs.first { it.key == ReadyGo.INSURANCE }.ok)
        // ticks of other keys are refused
        assertEquals(emptyMap<String, Set<String>>(), ReadyGo.withTick(emptyMap(), "t1", ReadyGo.PASSPORT, true).filterValues { it.isNotEmpty() })
    }

    @Test fun manualTicksAreStoredPerTrip() {
        var m = ReadyGo.withTick(emptyMap(), "a", ReadyGo.FOREX, true)
        m = ReadyGo.withTick(m, "b", ReadyGo.CONNECT, true)
        val back = ReadyGo.parseManual(ReadyGo.encodeManual(m))
        assertEquals(setOf(ReadyGo.FOREX), back["a"]); assertEquals(setOf(ReadyGo.CONNECT), back["b"])
        assertEquals(emptySet<String>(), ReadyGo.parseManual(ReadyGo.encodeManual(ReadyGo.withTick(m, "a", ReadyGo.FOREX, false)))["a"].orEmpty())
        assertTrue(ReadyGo.parseManual("not json").isEmpty())
    }

    @Test fun registeredChecksGiveOneNumberAndReplaceTheLegacyEight() {
        val facts = ReadyFacts(languageNeeded = true, languageReady = true, mapSaved = true, contacts = 1, notificationsOn = true)
        TripReadiness.register(ReadinessCheck { c -> ReadyGo.evaluate(facts, c.trip, c.today) })
        TripReadiness.useLegacy = false
        val run = TripReadiness.run(ReadinessContext(trip(), today, null))
        assertEquals(16, run.size)
        val s = TripReadiness.summary(run)
        assertEquals(run.count { it.ok }, s.done); assertEquals(16, s.total)
        assertEquals(s.percent, TripReadiness.summary(TripReadiness.run(ReadinessContext(trip(), today, null))).percent)
        val docs = ReadyGo.groupSummary(run, ReadyGo.G_DOCS)
        assertEquals(5, docs.total); assertEquals("0 of 5 checks", ReadyGo.checksText(docs))
        assertEquals("1 of 1 check", ReadyGo.checksText(ReadySummary(1, 1)))
    }

    @Test fun mapCheckSaysWhetherOnlyPlacesAreSaved() {
        assertTrue(ReadyGo.evaluate(ReadyFacts(mapPlacesOnly = true), trip(), today).first { it.key == ReadyGo.MAPS }.detail.contains("not the map pictures"))
        assertTrue(ReadyGo.evaluate(ReadyFacts(mapSaved = true), trip(), today).first { it.key == ReadyGo.MAPS }.ok)
    }

    @Test fun everyNonAutomaticFailureHasAPlaceToFixIt() {
        val failing = ReadyGo.evaluate(ReadyFacts(), trip(), today).filter { !it.ok }
        assertTrue(failing.all { ReadyGo.fixFor(it.key) != null || ReadyGo.isManual(it.key) })
    }

    // ---------- Packing ----------
    @Test fun suggestionsGrowWithDaysButStopAtAWeekOfClothes() {
        fun tops(days: Int) = PackPlan.suggest("vn", days, TripPurpose.LEISURE, 1, 0, emptyList()).first { it.text == "Tops or T-shirts" }.qty
        assertEquals(3, tops(3)); assertEquals(7, tops(7)); assertEquals(7, tops(30)); assertEquals(7, tops(0))
    }

    @Test fun purposeAndChildrenChangeTheList() {
        val biz = PackPlan.suggest("vn", 5, TripPurpose.BUSINESS, 1, 0, emptyList())
        assertTrue(biz.any { it.group == PackPlan.G_BUSINESS && it.text.startsWith("Laptop") })
        assertTrue(PackPlan.suggest("vn", 5, TripPurpose.LEISURE, 1, 0, emptyList()).none { it.group == PackPlan.G_BUSINESS })
        assertTrue(PackPlan.suggest("vn", 5, TripPurpose.FAMILY, 2, 2, emptyList()).any { it.group == PackPlan.G_KIDS })
        assertTrue(PackPlan.suggest("vn", 5, TripPurpose.LEISURE, 1, 0, emptyList()).none { it.group == PackPlan.G_KIDS })
    }

    @Test fun forecastAndDestinationAddWhatTheyAsk() {
        val hot = listOf(WeatherDay("2026-12-10", 33.0, 25.0, 12.0, 80, 63))
        val s = PackPlan.suggest("vn", 5, TripPurpose.LEISURE, 1, 0, hot)
        assertTrue(s.any { it.group == PackPlan.G_WEATHER && it.text.startsWith("Umbrella") })
        assertTrue(s.any { it.group == PackPlan.G_WEATHER && it.text == "Sunscreen" })
        assertTrue(PackPlan.suggest("vn", 5, TripPurpose.LEISURE, 1, 0, emptyList()).none { it.group == PackPlan.G_WEATHER })
        assertTrue(s.any { it.text.startsWith("Plug adapter (here: type") })      // from the app's country data
        assertTrue(s.first { it.text == "Power bank" }.bag == Bag.CABIN)
    }

    @Test fun missingLeavesOutWhatIsAlreadyOnTheList() {
        val all = PackPlan.suggest("vn", 5, TripPurpose.LEISURE, 1, 0, emptyList())
        val m = PackPlan.missing(all, listOf("passport", " SOCKS "))
        assertEquals(all.size - 2, m.size)
    }

    @Test fun weightTotalsSplitCabinAndChecked() {
        val t = PackPlan.totals(listOf(PackMeta(2, 150, Bag.CHECKED), PackMeta(1, 2200, Bag.CABIN), PackMeta(1, 0, Bag.CHECKED)))
        assertEquals(2200L, t.cabinG); assertEquals(300L, t.checkedG); assertEquals(2500L, t.totalG); assertEquals(1, t.unweighed)
        assertEquals("850 g", PackPlan.kg(850)); assertEquals("2.5 kg", PackPlan.kg(2500))
        assertEquals("4.5 kg under your 7 kg limit", PackPlan.limitText(2500, 7.0))
        assertTrue(PackPlan.limitText(8000, 7.0)!!.contains("OVER"))
        assertNull(PackPlan.limitText(100, null))
    }

    @Test fun metaAndTemplatesSurviveSaving() {
        val m = mapOf(PackPlan.metaKey("t1", "pack", " Socks ") to PackMeta(4, 50, Bag.CABIN, 123L))
        assertEquals(m, PackPlan.decodeMeta(PackPlan.encodeMeta(m)))
        assertTrue(PackPlan.decodeMeta("garbage").isEmpty())
        val tpl = PackTemplate("Business week", listOf(TemplateItem("Business essentials", "Laptop", 1, 2200, Bag.CABIN)))
        val saved = PackPlan.saveTemplate(emptyList(), tpl)!!
        assertEquals(saved, PackPlan.decodeTemplates(PackPlan.encodeTemplates(saved)))
        assertEquals(1, PackPlan.saveTemplate(saved, tpl.copy(name = "business WEEK"))!!.size)       // same name replaces
        assertNull(PackPlan.saveTemplate(saved, PackTemplate("  ", tpl.items))); assertNull(PackPlan.saveTemplate(saved, PackTemplate("Empty", emptyList())))
        assertTrue(PackPlan.templateAdds(tpl, listOf("laptop")).isEmpty())
        assertEquals(1, PackPlan.templateAdds(tpl, listOf("socks")).size)
    }

    @Test fun beforeYouLeaveTasksAndReminders() {
        val tasks = PackPlan.beforeYouLeave(TripPurpose.LEISURE).map { it.text.lowercase() }
        for (w in listOf("check-in", "currency", "hotel", "airport transport", "charge", "offline")) assertTrue(w, tasks.any { it.contains(w) })
        assertTrue(tasks.none { it.contains("6 months") })
        assertTrue(PackPlan.beforeYouLeave(TripPurpose.BUSINESS).size > tasks.size)
        val now = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val at = PackPlan.reminderAt(trip(), 1, now)!!
        val day = java.time.Instant.ofEpochMilli(at).atZone(trip().zone)
        assertEquals(today.plusDays(8), day.toLocalDate()); assertEquals(9, day.hour)
        assertNull(PackPlan.reminderAt(trip(), 30, now))                    // would be in the past
        assertNull(PackPlan.reminderAt(trip(null, null), 1, now))           // no dates
    }

    // ---------- Pickup card ----------
    @Test fun pickupDefaultNameComesFromTheTripTravellers() {
        assertEquals("Asha Rao", PickupLayout.defaultName(listOf(" Asha Rao ", "Ravi"), "Me"))
        assertEquals("Me", PickupLayout.defaultName(emptyList(), " Me "))
        assertEquals("", PickupLayout.defaultName(listOf(" "), null))
    }

    @Test fun textAlwaysFitsItsBox() {
        val names = listOf("Asha", "Mr and Mrs Alexander Rao-Menon", "Dr. Maximilian Bartholomew Featherstonehaugh-Cholmondeley III", "x".repeat(60))
        for (n in names) for ((w, h) in listOf(360f to 600f, 700f to 330f)) {
            val sp = PickupLayout.fitSp(n, w - 32, h / 3, 110)
            assertTrue("$n at ${w}x$h gave $sp", sp == 12 || PickupLayout.linesNeeded(n, w - 32, sp) * sp * 1.15f <= h / 3 + 0.01f)
        }
        assertTrue(PickupLayout.fitSp("Asha", 328f, 200f, 110) > PickupLayout.fitSp("Dr. Maximilian Bartholomew Featherstonehaugh-Cholmondeley III", 328f, 200f, 110))
        assertEquals(1, PickupLayout.linesNeeded("Asha Rao", 328f, 40))
        assertTrue(PickupLayout.linesNeeded("a".repeat(50), 100f, 20) > 1)
    }

    @Test fun sizesShareTheCardAndSmallIsSmaller() {
        val t = PickupText("Welcome", "Asha Rao", "Acme Ltd", "Mumbai to Hanoi")
        val big = PickupLayout.sizes(t, false, PickupSize.AUTO, 360f, 560f)
        val small = PickupLayout.sizes(t, false, PickupSize.SMALL, 360f, 560f)
        assertTrue(big.name > big.company && big.name > big.welcome)
        assertTrue(small.name < big.name)
        assertEquals(0, PickupLayout.sizes(t.copy(company = ""), false, PickupSize.AUTO, 360f, 560f).company)
        assertTrue(PickupLayout.sizes(t, true, PickupSize.AUTO, 360f, 560f).logoDp > 0)
        assertEquals(0, big.logoDp)
        val land = PickupLayout.sizes(t, false, PickupSize.AUTO, 700f, 330f)
        assertTrue(land.name in 12..80)
    }

    @Test fun bilingualOnlyWhenTheTranslationDiffers() {
        assertFalse(PickupLayout.bilingual(PickupText()))
        assertFalse(PickupLayout.bilingual(PickupText(welcomeT = "welcome")))
        assertTrue(PickupLayout.bilingual(PickupText(welcomeT = "Chao mung")))
    }

    @Test fun pickupSettingsRoundTrip() {
        val s = PickupSettings(PickupText("Welcome", "Asha", "Acme", "Hi", "Chao mung", "Xin chao"), PickupSize.MEDIUM, white = false, langCode = "vi", hasLogo = true)
        assertEquals(s, PickupSettings.fromJson(PickupSettings.toJson(s)))
        assertNull(PickupSettings.fromJson("nope")); assertNull(PickupSettings.fromJson(null))
    }

    // ---------- Hotel ----------
    @Test fun mapAndTurnByTurnAreNeverMixedUp() {
        assertTrue(HotelBack.mapStatus(true, false).startsWith("Offline MAP: available"))
        assertTrue(HotelBack.mapStatus(false, true).contains("not the map pictures"))
        assertTrue(HotelBack.mapStatus(false, false).contains("not saved"))
        assertTrue(HotelBack.NAV_STATUS.contains("not available") && HotelBack.NAV_STATUS.contains("Organic Maps"))
    }

    @Test fun distanceIsLabelledAnEstimate() {
        assertTrue(HotelBack.distanceText(1234.0, 12).startsWith("About 1.2 km in a straight line, from your last known position (12 min old)"))
        assertTrue(HotelBack.distanceText(1234.0, 12).contains("estimate"))
        assertTrue(HotelBack.distanceText(430.0, 0).startsWith("About 430 m"))
        assertTrue(HotelBack.distanceText(5.0, 0).startsWith("You are at the hotel"))
        assertTrue(HotelBack.distanceText(9000.0, 300).contains("5 h old"))
    }

    @Test fun hotelHelpers() {
        assertEquals("+84901234567", HotelBack.dialable(" +84 (90) 123-4567 "))
        val text = HotelBack.shareText("Hotel Rex", "", "141 Nguyen Hue", "+84 28 3829 2185", LatLon(10.77, 106.70))
        assertTrue(text.contains("Hotel Rex") && text.contains("141 Nguyen Hue") && text.contains("openstreetmap"))
        val m = mapOf("t1" to HotelLocal("141 Nguyen Hue, Quan 1", LocalSource.TRANSLATED))
        assertEquals(m, HotelBack.decodeLocal(HotelBack.encodeLocal(m)))
        assertTrue(HotelBack.decodeLocal("x").isEmpty())
        assertTrue(LocalSource.TRANSLATED.label.contains("Machine translation"))
    }
}
