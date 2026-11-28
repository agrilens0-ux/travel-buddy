package com.travelmate.app

import com.travelmate.app.data.Crumb
import com.travelmate.app.data.Event
import com.travelmate.app.data.Expense
import com.travelmate.app.data.Stay
import com.travelmate.app.logic.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Real-life situations that could go wrong, one test each (S01..). Each says what a sensible traveller expects.
 * A failing test here is a real bug or limit, not a test mistake. Scenarios that need a phone or screen are listed in docs/QA_SCENARIOS.md.
 */
class ScenariosTest {
    private fun ex(title: String, minor: Long, cur: String, by: String, with: String, cat: String = "") =
        Expense(title = title, amountMinor = minor, currency = cur, category = cat, paidBy = by, participants = with, dateMillis = 0L, business = false)

    // ===================== money: typing amounts =====================
    @Test fun s01_absurdlyLongNumberDoesNotCrash() { assertNull(Splitter.parseMinor("99999999999999999999")) }
    @Test fun s02_amountThatOverflowsWhenTimes100IsRefused() { assertNull(Splitter.parseMinor("92233720368547758")) }
    @Test fun s03_tooManyDecimalsAreRefused() { assertNull(Splitter.parseMinor("0.001")); assertNull(Splitter.parseMinor("1.234")) }
    @Test fun s04_normalWaysOfTypingAnAmount() {
        assertEquals(1250L, Splitter.parseMinor("12,50")); assertEquals(1250L, Splitter.parseMinor("12.5")); assertEquals(700L, Splitter.parseMinor(" 7 "))
        for (bad in listOf("-5", "1e3", "", "0", "0.00", "abc", "12.", ".5", "1 000")) assertNull("'$bad'", Splitter.parseMinor(bad))
    }
    @Test fun s05_sameFriendTypedWithDifferentCapitalsIsOnePerson() {
        val t = Splitter.settle(listOf(ex("Dinner", 1000, "USD", "raj", "Raj, Me")))
        assertEquals(1, t.size); assertEquals("Me", t[0].from); assertEquals(500L, t[0].amountMinor)
    }
    @Test fun s06_threeWaySplitLeavesNoMissingCent() {
        val b = Splitter.balances(listOf(ex("Taxi", 1000, "USD", "Me", "Me, A, B")), "USD")
        assertEquals(0L, b.values.sum()); assertEquals(666L, b["Me"]); assertEquals(listOf(333L, 333L), b.entries.filter { it.key != "Me" }.map { -it.value })
        // and when it does not divide evenly the odd cent goes to someone, never missing
        assertEquals(0L, Splitter.balances(listOf(ex("Tea", 1001, "USD", "Me", "Me, A, B")), "USD").values.sum())
    }
    @Test fun s07_payerWhoDidNotShareIsRepaidInFull() {
        val t = Splitter.settle(listOf(ex("Gift", 500, "USD", "Raj", "Me")))
        assertEquals(listOf(Transfer("Me", "Raj", 500, "USD")), t)
    }
    @Test fun s08_twoCurrenciesAreSettledSeparately() {
        val t = Splitter.settle(listOf(ex("A", 1000, "USD", "Me", "Me, Raj"), ex("B", 200000, "VND", "Raj", "Me, Raj")))
        assertEquals(setOf("USD", "VND"), t.map { it.currency }.toSet()); assertEquals(2, t.size)
    }
    @Test fun s09_markingAsPaidClearsTheDebt() {
        val list = listOf(ex("Dinner", 1000, "USD", "Raj", "Me, Raj"), ex("Raj paid back", 500, "USD", "Me", "Raj", cat = Insights.SETTLEMENT))
        assertTrue(Splitter.settle(list).isEmpty())
    }
    @Test fun s10_expenseWithNobodySharingIsIgnoredNotCrashing() { assertTrue(Splitter.settle(listOf(ex("x", 100, "USD", "Me", " , "))).isEmpty()) }
    @Test fun s11_europeanDecimalCommaIsNotTenTimesTooBig() {
        assertEquals(12.5, CurrencyLogic.parseAmount("12,50")!!, 1e-9)
        assertEquals(1500.0, CurrencyLogic.parseAmount("1,500")!!, 1e-9)
        assertEquals(1234.56, CurrencyLogic.parseAmount("1,234.56")!!, 1e-9)
        assertEquals(1234.56, CurrencyLogic.parseAmount("1.234,56")!!, 1e-9)
        assertNull(CurrencyLogic.parseAmount("abc")); assertNull(CurrencyLogic.parseAmount("-5")); assertNull(CurrencyLogic.parseAmount("NaN")); assertNull(CurrencyLogic.parseAmount("Infinity"))
    }
    @Test fun s12_badRatesNeverGiveNonsense() {
        val r = mapOf("USD" to 1.0, "VND" to 25000.0, "BAD" to 0.0)
        assertNull(CurrencyLogic.convert(10.0, "USD", "BAD", r)); assertNull(CurrencyLogic.convert(10.0, "USD", "XXX", r)); assertEquals(10.0, CurrencyLogic.convert(10.0, "usd", "USD", r)!!, 1e-9)
        assertEquals(250000.0, CurrencyLogic.convert(10.0, "USD", "VND", r)!!, 1e-6)
    }
    @Test fun s13_bigAndSmallMoneyIsReadable() {
        assertEquals("1,234,567", CurrencyLogic.format(1234567.0, "VND")); assertEquals("12.50", CurrencyLogic.format(12.5, "USD")); assertEquals("0.00", CurrencyLogic.format(0.0))
    }
    @Test fun s14_menuPricesWithDotThousands() { assertEquals(listOf(65000.0, 5000.0, 120000.0), Prices.extract("Pho bo 65.000  Tra da 5.000  Combo 2 120,000")) }
    @Test fun s15_timesPercentagesAndPhoneNumbersAreNotPrices() { assertEquals(listOf(45000.0), Prices.extract("Open 12:30 - 22:00, VAT 10%, call 0901234567, soup 45.000")) }

    // ===================== spoken expenses =====================
    @Test fun s16_roomNumberIsNotTheAmount() {
        val d = VoiceParser.parse("room 302 cost 500 dollars", "VND")!!; assertEquals(50000L, d.amountMinor); assertEquals("USD", d.currency)
    }
    @Test fun s17_normalSpokenExpense() {
        val d = VoiceParser.parse("lunch 500 dong split with Raj", "USD")!!
        assertEquals(50000L, d.amountMinor); assertEquals("VND", d.currency); assertEquals(listOf("Me", "Raj"), d.people); assertEquals("Lunch", d.title)
    }
    @Test fun s18_numberOfPeopleIsNotTheAmount() { assertEquals(30000L, VoiceParser.parse("taxi 2 people 300 baht", "USD")!!.amountMinor) }
    @Test fun s19_shortHandThousands() { val d = VoiceParser.parse("1.5k yen ramen", "USD")!!; assertEquals(150000L, d.amountMinor); assertEquals("JPY", d.currency) }
    @Test fun s20_noNumberMeansNoExpense() { assertNull(VoiceParser.parse("", "USD")); assertNull(VoiceParser.parse("lunch with Raj", "USD")) }
    @Test fun s21_absurdSpokenAmountIsRefused() { assertNull(VoiceParser.parse("99999999999999999999 dong", "USD")) }

    // ===================== time =====================
    @Test fun s22_midnightIsShownRight() {
        val t = Instant.parse("2026-11-26T19:35:00Z")   // 01:05 in Kolkata
        assertEquals("1:05 AM", HomeClock.time(t, ZoneId.of("Asia/Kolkata"), false, java.util.Locale.US)); assertEquals("01:05", HomeClock.time(t, ZoneId.of("Asia/Kolkata"), true, java.util.Locale.US))
    }
    @Test fun s23_quarterHourTimeZonesAreNotShownAsDecimals() {
        val t = Instant.parse("2026-11-26T12:00:00Z")
        assertEquals("15 min ahead of home", HomeClock.difference(t, ZoneId.of("Asia/Kathmandu"), ZoneId.of("Asia/Kolkata")))
        assertEquals("15 min behind home", HomeClock.difference(t, ZoneId.of("Asia/Kolkata"), ZoneId.of("Asia/Kathmandu")))
        assertEquals("1 h 45 min ahead of home", HomeClock.difference(t, ZoneId.of("Asia/Kathmandu"), ZoneId.of("Asia/Dubai")))
        assertEquals("5.5 h ahead of home", HomeClock.difference(t, ZoneId.of("Asia/Kolkata"), ZoneId.of("Europe/London")))
        assertEquals("30 min behind home", HomeClock.difference(t, ZoneId.of("Australia/Adelaide"), ZoneId.of("Australia/Sydney")))   // in November both are on summer time
    }
    @Test fun s24_acrossTheDateLine() {
        val t = Instant.parse("2026-11-26T20:00:00Z")
        assertEquals("tomorrow", HomeClock.dayNote(t, ZoneId.of("Pacific/Honolulu"), ZoneId.of("Pacific/Auckland")))
    }
    @Test fun s25_worldClockListLimits() {
        var l = emptyList<String>(); for (z in listOf("Asia/Tokyo", "Europe/Paris", "America/New_York", "Asia/Dubai", "Europe/London", "Australia/Sydney", "Asia/Seoul")) l = WorldClock.add(l, z)
        assertEquals(WorldClock.MAX, l.size); assertEquals(l.size, WorldClock.add(l, l.last()).size); assertEquals(l, WorldClock.add(l, "Nope/Zone")); assertEquals(l, WorldClock.add(l, "UTC"))
    }
    @Test fun s26_workingHoursEdges() {
        fun at(h: Int, m: Int) = Instant.parse("2026-11-26T%02d:%02d:00Z".format(h, m))
        val z = ZoneId.of("UTC"); assertFalse(WorldClock.isWorking(z, at(8, 59))); assertTrue(WorldClock.isWorking(z, at(9, 0))); assertTrue(WorldClock.isWorking(z, at(17, 59))); assertFalse(WorldClock.isWorking(z, at(18, 0)))
    }
    @Test fun s27_datesTypedInDifferentWays() {
        assertNull(ExpiryLogic.parseDate("29/02/2027")); assertNotNull(ExpiryLogic.parseDate("29/02/2028")); assertNotNull(ExpiryLogic.parseDate("2027-3-5"))
        assertNull(ExpiryLogic.parseDate("31-04-2027")); assertNull(ExpiryLogic.parseDate("15/03/27")); assertNull(ExpiryLogic.parseDate("")); assertNotNull(ExpiryLogic.parseDate(" 2027-03-15 "))
        assertEquals(ExpiryLogic.parseDate("2027-03-15"), ExpiryLogic.parseDate("15/03/2027"))
    }
    @Test fun s28_passportWarningWindow() {
        val today = LocalDate.of(2026, 11, 27)
        assertNotNull(ExpiryLogic.passportWarning("Passport", today.plusDays(100).toEpochDay(), today)); assertNull(ExpiryLogic.passportWarning("Passport", today.plusDays(300).toEpochDay(), today))
        assertNull(ExpiryLogic.passportWarning("Visa", today.plusDays(10).toEpochDay(), today))
        assertEquals(ExpiryLogic.Status.EXPIRED, ExpiryLogic.status(today.minusDays(1).toEpochDay(), today)); assertEquals(ExpiryLogic.Status.URGENT, ExpiryLogic.status(today.toEpochDay(), today))
    }
    @Test fun s29_reminderTimingEdges() {
        val now = 1_000_000L
        assertNull(Reminders.delayMillis(now - 1, now)); assertNull(Reminders.delayMillis(now, now))
        assertEquals(5_000L, Reminders.delayMillis(now + 10 * 60_000L, now))                                 // event in 10 min: remind almost at once
        assertEquals(45 * 60_000L, Reminders.delayMillis(now + 60 * 60_000L, now))
        assertEquals("in 1 h 30 min", Reminders.describeLead(now + 90 * 60_000L, now)); assertEquals("in 3 days", Reminders.describeLead(now + 3 * 86_400_000L, now)); assertEquals("now", Reminders.describeLead(now, now))
    }
    @Test fun s30_staysAndGaps() {
        val today = 20_000L
        assertTrue(Travels.plan(null, null, today) is Travels.Move.Nothing); assertTrue(Travels.plan(null, "x", today) is Travels.Move.Nothing)
        val fr = Stay(country = "fr", startDay = today - 5, endDay = today - 1)
        assertTrue(Travels.plan(fr, "FR", today) is Travels.Move.Extend)
        assertTrue(Travels.plan(fr.copy(endDay = today - 31), "fr", today) is Travels.Move.Create)       // gap of 31 days: a new stay
        assertTrue(Travels.plan(fr, "de", today) is Travels.Move.Create)
        assertTrue(Travels.plan(fr.copy(endDay = today), "fr", today) is Travels.Move.Nothing)
    }
    @Test fun s31_schengenWindowSlides() {
        val today = 30_000L
        val old = Stay(country = "fr", startDay = today - 400, endDay = today - 300)
        val recent = Stay(country = "de", startDay = today - 59, endDay = today)          // 60 days
        assertEquals(60, Travels.schengenUsed(listOf(old, recent), today)); assertEquals(30, Travels.schengenLeft(listOf(old, recent), today))
        assertEquals(0, Travels.schengenLeft(listOf(Stay(country = "es", startDay = today - 179, endDay = today)), today))   // 180 days: never below zero
        assertEquals(0, Travels.schengenUsed(listOf(Stay(country = "gb", startDay = today - 50, endDay = today)), today))     // UK is not Schengen
        assertNull(Travels.schengenNextRelief(emptyList(), today))
    }
    @Test fun s32_overlappingStaysCountEachDayOnce() {
        val today = 30_000L
        val a = Stay(country = "fr", startDay = today - 10, endDay = today - 5); val b = Stay(country = "it", startDay = today - 8, endDay = today - 3)
        assertEquals(8, Travels.schengenUsed(listOf(a, b), today))
    }

    // ===================== directions =====================
    private fun routeJson(points: Int): String {
        val coords = (0 until points).joinToString(",") { "[${2.0 + it * 0.00001},${48.0 + it * 0.00001}]" }
        return """{"code":"Ok","routes":[{"distance":${points * 1.5},"duration":${points * 1.1},"geometry":{"type":"LineString","coordinates":[$coords]},"legs":[{"steps":[
            {"distance":10,"name":"A","maneuver":{"type":"depart","location":[2.0,48.0],"bearing_after":10}},
            {"distance":0,"name":"","maneuver":{"type":"arrive","location":[${2.0 + (points - 1) * 0.00001},${48.0 + (points - 1) * 0.00001}]}}]}]}]}"""
    }
    @Test fun s33_aVeryLongRouteIsKeptSmallEnoughForThePhone() {
        val r = Routing.parse(routeJson(60_000), "Far", Routing.DRIVE, 0)
        assertTrue("points=${r.points.size}", r.points.size <= 2_500); assertEquals(r.points.first().lat, 48.0, 1e-9)
        assertEquals(48.0 + 59_999 * 0.00001, r.points.last().lat, 1e-9)
    }
    @Test fun s34_strangeTurnTypesNeverCrash() {
        for (type in listOf("notification", "use lane", "exit rotary", "continue", "new name", "end of road", "unknown", "")) for (mod in listOf(null, "uturn", "sharp left", "weird"))
            assertTrue("$type/$mod", Routing.instruction(type, mod, "", null).isNotBlank())
        assertTrue(Routing.instruction("roundabout", null, "Ring", 12).contains("12"))
    }
    @Test fun s35_distanceTextAroundAKilometre() {
        assertEquals("1.0 km", Routing.distanceText(999.6)); assertEquals("990 m", Routing.distanceText(994.0)); assertEquals("0 m", Routing.distanceText(-5.0)); assertEquals("12.3 km", Routing.distanceText(12_345.0))
    }
    @Test fun s36_durationTextAroundAnHour() {
        assertEquals("1 h", Routing.durationText(3_576.0)); assertEquals("1 h 1 min", Routing.durationText(3_660.0)); assertEquals("1 min", Routing.durationText(0.0)); assertEquals("2 h 30 min", Routing.durationText(9_000.0))
    }
    @Test fun s37_savedRouteWithStreetNamesInAnyLanguage() {
        val r = Route("Quán Phở Hà Nội", Routing.WALK, 10.0, 5.0, listOf(LatLon(21.0, 105.0), LatLon(21.1, 105.1)), listOf(RouteStep("Rẽ trái vào Phố Huế \"A&B\"", 5.0, LatLon(21.0, 105.0))), 1)
        val back = Routing.decode(Routing.encode(r))!!; assertEquals(r.name, back.name); assertEquals(r.steps[0].text, back.steps[0].text)
    }
    @Test fun s38_damagedSavedRouteIsIgnored() {
        val good = Routing.encode(Route("x", Routing.WALK, 1.0, 1.0, listOf(LatLon(1.0, 1.0), LatLon(2.0, 2.0)), listOf(RouteStep("a", 1.0, LatLon(1.0, 1.0))), 1))
        assertNull(Routing.decode(good.take(good.length / 2))); assertNull(Routing.decode("{}")); assertNull(Routing.decode("")); assertNull(Routing.decode("null"))
    }
    @Test fun s39_gpsJitterNearTheLine() {
        val r = Routing.parse(routeJson(200), "x", Routing.WALK, 0)
        val p = r.points[100]
        // a point a given number of metres to the side of the line (perpendicular to its direction)
        fun aside(m: Double) = LatLon(p.lat - 0.559 * m / 110_540.0, p.lon + 0.829 * m / (111_320.0 * Math.cos(Math.toRadians(p.lat))))
        assertFalse(Guidance.progress(r, aside(24.0)).offRoute); assertFalse(Guidance.progress(r, aside(50.0)).offRoute)
        assertTrue(Guidance.progress(r, aside(75.0)).offRoute)
    }
    @Test fun s40_routeWithOnlyAnArrivalStep() {
        val r = Route("x", Routing.WALK, 100.0, 60.0, listOf(LatLon(0.0, 0.0), LatLon(0.001, 0.0)), listOf(RouteStep("You have arrived", 0.0, LatLon(0.001, 0.0))), 0)
        val p = Guidance.progress(r, LatLon(0.0, 0.0)); assertFalse(p.arrived); assertEquals(0, p.stepIndex)
    }
    @Test fun s41_theRouteServiceSaysNothingUseful() {
        for (bad in listOf("", "null", "[]", "{\"code\":\"Ok\"}", "{\"code\":\"Ok\",\"routes\":[{}]}", "{\"code\":\"InvalidQuery\"}"))
            try { Routing.parse(bad, "x", Routing.WALK, 0); throw AssertionError("accepted: $bad") } catch (e: RoutingException) { assertTrue(e.message!!.isNotBlank()) }
    }

    // ===================== plan and leaving =====================
    @Test fun s42_leaveByForAShortWalkAndALongRide() {
        val at = 10_000_000_000L
        assertTrue(LeaveBy.estimate(0.0, at).leaveAtMillis < at); assertTrue(LeaveBy.estimate(0.0, at).travelMinutes >= 1)
        assertTrue(LeaveBy.estimate(500.0, at).walking); assertFalse(LeaveBy.estimate(5_000.0, at).walking)
    }
    @Test fun s43_meetingNotesStayReadableAndBounded() {
        var n = ""; repeat(400) { n = MeetingNotes.append(n, "point number $it with a few extra words to make it longer")!! }
        assertTrue(n.length <= MeetingNotes.MAX_NOTES); assertTrue(n.startsWith("- ")); assertTrue(n.trimEnd().endsWith("point number 399 with a few extra words to make it longer"))
        assertNull(MeetingNotes.append("x", "   ")); assertEquals("- hi", MeetingNotes.append("- hi", "hi"))
    }
    @Test fun s44_whichMeetingGetsTheNote() {
        val now = 100_000_000L; val h = 3_600_000L
        val a = Event(id = 1, title = "Meeting: A", timeMillis = now - 2 * h); val b = Event(id = 2, title = "Meeting: B", timeMillis = now + 3 * h); val c = Event(id = 3, title = "Lunch", timeMillis = now)
        assertEquals(1L, MeetingNotes.pick(listOf(a, b, c), now)!!.id); assertNull(MeetingNotes.pick(listOf(c, a.copy(timeMillis = now - 4 * h), b.copy(timeMillis = now + 13 * h)), now))
    }
    @Test fun s45_calendarFileCannotBeBrokenByATitle() {
        val e = Event(id = 1, title = "Lunch\rBEGIN:VEVENT\nEND:VCALENDAR; with, odd\\chars", timeMillis = 1_800_000_000_000L, notes = "line1\r\nline2")
        val text = Ics.build(listOf(e), 0L)
        val lines = text.split("\r\n")
        assertEquals("only one event", 1, lines.count { it == "BEGIN:VEVENT" }); assertEquals(1, lines.count { it == "END:VCALENDAR" })
        assertTrue(lines.none { it.startsWith("END:VCALENDAR") && it != "END:VCALENDAR" })
        assertFalse("a lone carriage return would split a line", text.replace("\r\n", "").contains('\r'))
    }
    @Test fun s46_calendarFileWithManyEventsAndLongTitle() {
        val long = "x".repeat(300); val text = Ics.build((1..50).map { Event(id = it.toLong(), title = long, timeMillis = 1_800_000_000_000L + it) }, 0L)
        assertEquals(50, text.split("\r\n").count { it == "BEGIN:VEVENT" }); assertTrue(text.split("\r\n").all { it.length <= 76 })
    }

    // ===================== reports =====================
    @Test fun s47_reportWithNothingInIt() {
        val r = ExpenseReport.build(emptyList(), 0, 1, true, "INR")
        assertEquals(0L, r.totalHomeMinor); assertTrue(ExpenseReport.csv(r).trim().lines().last().startsWith("TOTAL")); assertEquals(3, ExpenseReport.sections(r, "x", true).size)
    }
    @Test fun s48_bigReportIsFast() {
        val list = (1..5000).map { Expense(title = "Item $it", amountMinor = 1000L + it, currency = "USD", category = "", paidBy = "Me", participants = "Me", dateMillis = it.toLong(), business = true, homeMinor = 80_000L, homeCurrency = "INR") }
        val t0 = System.nanoTime(); val r = ExpenseReport.build(list, 0, 10_000, true, "INR"); ExpenseReport.csv(r); ExpenseReport.sections(r, "x", true)
        assertTrue("took ${(System.nanoTime() - t0) / 1_000_000} ms", (System.nanoTime() - t0) / 1_000_000 < 2_000); assertEquals(5000 * 80_000L, r.totalHomeMinor)
    }
    @Test fun s49_currencyCodesInAnyCapitalsGroupTogether() {
        val l = listOf(Expense(title = "a", amountMinor = 100, currency = "usd", category = "", paidBy = "Me", participants = "Me", dateMillis = 5, business = true, homeMinor = 8000, homeCurrency = "inr"))
        val r = ExpenseReport.build(l, 0, 10, true, "INR"); assertEquals(8000L, r.totalHomeMinor); assertTrue(r.notConverted.isEmpty())
    }
    @Test fun s50_oddTitlesGetACategoryWithoutCrashing() {
        for (t in listOf("", "   ", "???", "😀😀", "Tax1", "a".repeat(5000), "grab a coffee", "Hotel bar drinks", "Airport taxi")) assertNotNull(Insights.categorize(t))
        assertEquals(Cat.FOOD, Insights.categorize("grab a coffee")); assertEquals(Cat.TRANSPORT, Insights.categorize("Airport taxi")); assertEquals(Cat.OTHER, Insights.categorize("???"))
    }

    // ===================== facts =====================
    @Test fun s51_countryCodeTypedAnyWay() {
        assertNotNull(Essentials.forCountry("GB ")); assertNotNull(Essentials.forCountry(" vn")); assertNull(Essentials.forCountry(null)); assertNull(Essentials.forCountry("")); assertNull(Essentials.forCountry("zz"))
    }
    @Test fun s52_adviceForAdaptersAcrossTheWorld() {
        val us = Essentials.forCountry("us")!!; val uk = Essentials.forCountry("gb")!!; val ie = Essentials.forCountry("ie")!!
        assertTrue(Essentials.powerAdvice(us, uk).contains("adapter")); assertTrue(Essentials.powerAdvice(us, uk).contains("different")); assertTrue(Essentials.powerAdvice(uk, ie).contains("should fit"))
    }
    @Test fun s53_everyCountryHasConsistentData() {
        for ((code, e) in Essentials.byCountry) {
            assertEquals(code, 2, code.length); assertTrue("$code plugs", e.plugs.isNotBlank()); assertTrue("$code volts", e.volts in 90..260); assertTrue("$code hz", e.hz == 50 || e.hz == 60)
            assertTrue("$code drive", e.drive == "Left" || e.drive == "Right"); assertTrue("$code dial", e.dial.startsWith("+")); assertNotNull("$code currency", CurrencyLogic.currencyOf(code)); assertTrue("$code emergency", EmergencyData.forCountry(code).isNotEmpty())
        }
    }
    @Test fun s54_holidayListWithJunk() {
        assertTrue(Intel.parseHolidays("").isEmpty()); assertTrue(Intel.parseHolidays("[1,2,3]").isEmpty()); assertTrue(Intel.parseHolidays("{\"a\":1}").isEmpty())
        assertEquals(1, Intel.parseHolidays("""[{"date":"2027-01-01","name":"New Year","global":"yes"},{"date":"2027-01-01","name":"New Year"}]""").size)
    }
    @Test fun s55_arrivalDetection() {
        assertFalse(ArrivalLogic.needsSetup("vn", "VN")); assertFalse(ArrivalLogic.needsSetup("vn", null)); assertFalse(ArrivalLogic.needsSetup(null, "")); assertTrue(ArrivalLogic.needsSetup(null, "th")); assertTrue(ArrivalLogic.needsSetup("vn", "th"))
        assertEquals("", ArrivalLogic.flag("1a")); assertEquals("", ArrivalLogic.flag("usa")); assertEquals("", ArrivalLogic.flag(null)); assertTrue(ArrivalLogic.flag("vn").isNotEmpty())
    }

    // ===================== maps and walking =====================
    @Test fun s56_distancesAcrossTheWorld() {
        assertEquals(0.0, Geo.distanceKm(10.0, 10.0, 10.0, 10.0), 1e-9); assertEquals(20_015.0, Geo.distanceKm(0.0, 0.0, 0.0, 180.0), 30.0)
        assertTrue("across the date line is short", Geo.distanceKm(0.0, 179.9, 0.0, -179.9) < 30.0); assertEquals(111.2, Geo.distanceKm(0.0, 0.0, 1.0, 0.0), 0.5)
    }
    @Test fun s57_impossibleCoordinates() {
        assertFalse(Geo.validLat(Double.NaN)); assertFalse(Geo.validLon(181.0)); assertFalse(Geo.validLat(-90.0001)); assertTrue(Geo.validLat(90.0)); assertTrue(Geo.validLon(-180.0))
    }
    @Test fun s58_headingAndTurns() {
        assertEquals(0.0, Nav.bearing(LatLon(0.0, 0.0), LatLon(1.0, 0.0)), 0.01); assertEquals(90.0, Nav.bearing(LatLon(0.0, 0.0), LatLon(0.0, 1.0)), 0.01)
        assertEquals(20.0, Nav.turnAngle(350.0, 10.0), 0.01); assertEquals(-20.0, Nav.turnAngle(10.0, 350.0), 0.01); assertEquals("N", Nav.cardinal(359.0)); assertEquals("NE", Nav.cardinal(45.0))
    }
    @Test fun s59_breadcrumbsIgnoreBadFixes() {
        val a = LatLon(10.0, 10.0)
        assertFalse(Trail.shouldRecord(a, LatLon(10.1, 10.1), 200f)); assertFalse(Trail.shouldRecord(a, LatLon(10.00001, 10.0), 5f)); assertTrue(Trail.shouldRecord(a, LatLon(10.001, 10.0), 5f)); assertTrue(Trail.shouldRecord(null, a, null))
    }
    @Test fun s60_retraceWithNoTrailOrOnTheTrail() {
        assertNull(Trail.retraceTarget(emptyList(), LatLon(0.0, 0.0))); assertEquals(0.0, Trail.length(emptyList()), 0.0)
        val trail = (0..10).map { LatLon(it * 0.001, 0.0) }
        val t = Trail.retraceTarget(trail, LatLon(0.01, 0.0))!!; assertTrue(t.lat < 0.01)
        assertEquals(trail.first(), Trail.retraceTarget(trail, LatLon(0.0, 0.0)))
    }
    @Test fun s61_gpxWithSpecialCharactersAndBadPoints() {
        assertNull(Gpx.build(emptyList())); assertNull(Gpx.build(listOf(Crumb(lat = 100.0, lon = 0.0, timeMillis = 1))))
        val x = Gpx.build(listOf(Crumb(lat = 1.0, lon = 2.0, timeMillis = 1)), "A&B <\"x\">", "Hôtel <1>" to LatLon(1.0, 2.0))!!
        assertTrue(x.contains("A&amp;B &lt;&quot;x&quot;&gt;")); assertTrue(x.contains("Hôtel &lt;1&gt;")); assertFalse(x.contains("<\"x\">"))
    }
    @Test fun s62_whichSafePlaceToWalkBackTo() {
        val home = SafePlace("Hotel", "hotel", LatLon(0.0, 0.0)); val air = SafePlace("Airport", "airport", LatLon(0.0, 0.2)); val car = SafePlace("Car", "parking", LatLon(0.0, 0.001))
        assertNull(SafePlaces.choose(emptyList(), LatLon(0.0, 0.0))); assertEquals("Hotel", SafePlaces.choose(listOf(home.copy(primary = true), air), LatLon(0.0, 0.19))!!.name)
        assertEquals("Airport", SafePlaces.choose(listOf(home, air, car), LatLon(0.0, 0.19))!!.name); assertEquals("Car", SafePlaces.choose(listOf(car), null)!!.name)
    }

    // ===================== listening and reading =====================
    @Test fun s63_continuousListeningFilter() {
        assertFalse(TalkFilter.usable("", null, 0)); assertFalse(TalkFilter.usable("um", null, 0)); assertFalse(TalkFilter.usable("ok", null, 0)); assertTrue(TalkFilter.usable("where is the station", null, 0))
        assertFalse(TalkFilter.usable("Where is the station", "where is the station", 3_000)); assertTrue(TalkFilter.usable("where is the station", "where is the station", 9_000))
        assertTrue(TalkFilter.usable("你好", null, 0)); assertFalse(TalkFilter.usable("好", null, 0))
    }
    @Test fun s64_receiptsInDifferentLanguages() {
        assertEquals("135000", ReceiptParser.parse(listOf("QUÁN PHỞ 24", "Phở bò 65.000", "TỔNG CỘNG 135.000")).total)
        assertEquals("12.50", ReceiptParser.parse(listOf("Cafe Roma", "Total 12,50 €")).total); assertEquals("EUR", ReceiptParser.parse(listOf("Cafe Roma", "Total 12,50 €")).currency)
        assertEquals("110", ReceiptParser.parse(listOf("Shop", "SUBTOTAL 100", "TAX 10", "TOTAL 110")).total)
        assertNull(ReceiptParser.parse(listOf("hello world")).total); assertNull(ReceiptParser.parse(emptyList()).total)
    }
    @Test fun s65_everySpeechErrorHasAHelpfulSentence() {
        for (code in -5..20) assertTrue("code $code", SpeechErrors.explain(code, "Thai").length > 10)
    }
    @Test fun s66_searchingChatIgnoresAccentsAndCase() {
        val line = ChatLog.Line(false, "Where is the station?", "Ga tàu ở đâu? Xin chào", 0)
        assertTrue(ChatLog.matches("STATION", line)); assertTrue(ChatLog.matches("xin chao", line)); assertTrue(ChatLog.matches("ga tau o dau", line)); assertTrue(ChatLog.matches("", line)); assertFalse(ChatLog.matches("bus", line))
    }
    @Test fun s67_weatherFromAnOddReply() {
        assertTrue(WeatherLogic.parse("").isEmpty()); assertTrue(WeatherLogic.parse("<html>").isEmpty()); assertTrue(WeatherLogic.parse("{\"daily\":{}}").isEmpty())
        val ragged = """{"daily":{"time":["2026-11-27","2026-11-28","2026-11-29"],"temperature_2m_max":[30.1,null],"temperature_2m_min":[20.0,21.0,22.0]}}"""
        assertEquals(1, WeatherLogic.parse(ragged).size)
    }
    @Test fun s68_weatherAdviceForExtremes() {
        val hot = listOf(WeatherDay("2026-11-27", 38.0, 28.0, 0.0, 0, 0)); val wet = listOf(WeatherDay("2026-11-27", 24.0, 20.0, 30.0, 90, 63)); val cold = listOf(WeatherDay("2026-11-27", 2.0, -5.0, 0.0, 0, 71))
        for (d in listOf(hot, wet, cold)) { assertTrue(WeatherLogic.summary(d).isNotBlank()); assertTrue(WeatherLogic.packingExtras(d).isNotEmpty()) }
        assertEquals("", WeatherLogic.summary(emptyList()))
    }
    @Test fun s69_weatherFreshness() { assertTrue(WeatherLogic.isStale(0, 1_000)); assertFalse(WeatherLogic.isStale(1_000, 1_000 + 5 * 3_600_000L)); assertTrue(WeatherLogic.isStale(1_000, 1_000 + 7 * 3_600_000L)) }
    @Test fun s70_lowStorage() { assertFalse(FreeSpace.enough(60L * 1024 * 1024, 30L * 1024 * 1024)); assertTrue(FreeSpace.enough(100L * 1024 * 1024, 30L * 1024 * 1024)); assertEquals(0L, FreeSpace.mb(-5)) }
    @Test fun s71_documentTrashCountdown() {
        val day = 86_400_000L; assertEquals(30, DocTrash.daysLeft(0, 0)); assertEquals(0, DocTrash.daysLeft(0, 45 * day)); assertEquals(1, DocTrash.daysLeft(0, 29 * day))
    }
    @Test fun s72_ratesAndTrendsWithGaps() {
        val h = RateTrend.record(emptyMap(), 100, mapOf("USD" to 1.0, "VND" to 25000.0), setOf("VND", "USD", "XXX"))
        assertEquals(1, h.size); assertTrue(RateTrend.record(h, 101, emptyMap(), setOf("VND")) == h)
        var hh = h; for (d in 101..140) hh = RateTrend.record(hh, d.toLong(), mapOf("USD" to 1.0, "VND" to 25000.0 + d), setOf("VND", "USD")); assertTrue(hh.size <= RateTrend.MAX_DAYS)
        assertNull(RateTrend.changePercent(listOf(1.0))); assertNull(RateTrend.changePercent(listOf(0.0, 5.0))); assertEquals(1.0, RateTrend.unitFor(2.0), 0.0); assertEquals(1000.0, RateTrend.unitFor(0.0001), 0.0)
        assertEquals(RateTrend.MAX_FAVOURITES, (1..10).fold(emptyList<RateTrend.Pair>()) { l, i -> RateTrend.add(l, RateTrend.Pair("USD", "C$i".take(3).padEnd(3, 'X'))) }.size)
    }
    @Test fun s73_packingListForEveryKindOfTrip() {
        for (m in TravelMode.entries) { assertTrue(Packing.packingTemplate(m).values.flatten().isNotEmpty()); assertTrue(Packing.homeTemplate(m).values.flatten().isNotEmpty()) }
        val t = Packing.packingTemplate(TravelMode.BUSINESS); val first = t.values.flatten().first()
        assertTrue(Packing.items(Packing.PACK, t, setOf(first)).none { it.text == first })
    }
    @Test fun s74_checkInWithOddNumbers() {
        assertEquals("time is up", CheckInLogic.remainingText(5, 5)); assertTrue(CheckInLogic.remainingText(Long.MAX_VALUE, 0).endsWith("left"))
        assertTrue(CheckInLogic.alertText("9:00", "A".repeat(300), 91.0, 181.0, Float.NaN, -3).isNotBlank())
    }
    @Test fun s75_homeClockWithStrangeZones() {
        assertNull(HomeClock.parse("Mars/Olympus")); assertNull(HomeClock.parse("")); assertEquals("Ho Chi Minh", HomeClock.city("Asia/Saigon")); assertEquals("Kolkata", HomeClock.city("Asia/Calcutta"))
        val t = Instant.parse("2026-03-29T01:30:00Z")   // Europe changes its clocks this night
        assertTrue(HomeClock.difference(t, ZoneId.of("Europe/Paris"), ZoneId.of("Asia/Kolkata")).isNotBlank())
    }
}
