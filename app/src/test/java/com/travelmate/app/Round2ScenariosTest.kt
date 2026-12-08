package com.travelmate.app

import com.travelmate.app.data.Client
import com.travelmate.app.data.DocumentItem
import com.travelmate.app.data.Event
import com.travelmate.app.data.Expense
import com.travelmate.app.logic.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Round 2 (S100 onwards): what people really type to the assistant, exports, map areas, allowances, printed sheets and shortcut tiles. */
class Round2ScenariosTest {
    private fun intent(s: String) = Assistant.classify(s)

    // ===================== the offline assistant: ways people really say things =====================
    @Test fun s100_somethingWasTaken() {
        for (s in listOf("someone stole my wallet", "My phone was stolen!", "I got pickpocketed", "my bag was snatched", "I've been robbed", "my wallet is gone", "I got scammed by a taxi driver"))
            assertEquals(s, Intent.THEFT, intent(s))
    }
    @Test fun s101_feelingIllOrHurt() {
        for (s in listOf("I need a doctor", "I have a bad headache", "I feel sick", "my stomach ache is terrible", "I think I have food poisoning", "I twisted my ankle", "I am bleeding", "I feel dizzy"))
            assertEquals(s, Intent.MEDICAL, intent(s))
        assertEquals("a hospital search is still a search", Intent.NEARBY, intent("find a hospital near me"))
    }
    @Test fun s102_feelingInDanger() {
        for (s in listOf("someone is following me", "I feel unsafe here", "help!", "HELP ME PLEASE", "I'm scared", "there was an accident", "call the police")) assertEquals(s, Intent.EMERGENCY, intent(s))
    }
    @Test fun s103_lostAndWantingToGoBack() { for (s in listOf("I am lost", "I'm lost", "I got lost", "take me back to my hotel", "how do I get back to the hotel")) assertEquals(s, Intent.HOTEL, intent(s)) }
    @Test fun s104_shortWordsInsideBiggerWordsAreNotMatched() {
        assertEquals(Intent.UNKNOWN, intent("tell me about the weather in Spain"))                       // "pain"
        assertEquals("'great' is not 'eat'", Intent.UNKNOWN, intent("find a great place to see the sunset"))
        assertNull(Assistant.nearbyCategory(Assistant.norm("a great seat")))                              // "eat"
        assertNull(Assistant.nearbyCategory(Assistant.norm("business class lounge")))                     // "bus"
        assertNull(Assistant.nearbyCategory(Assistant.norm("atmosphere")))                                 // "atm"
        assertEquals("FOOD", Assistant.nearbyCategory(Assistant.norm("where can I eat?"))); assertEquals("ATM", Assistant.nearbyCategory(Assistant.norm("Is there an ATM?")))
        assertEquals("TRANSPORT", Assistant.nearbyCategory(Assistant.norm("which bus goes there")))
    }
    @Test fun s105_everyDayQuestionsStillGoToTheRightPlace() {
        val cases = mapOf(
            "take me to my hotel" to Intent.HOTEL, "where is the nearest atm" to Intent.NEARBY, "find vegetarian food nearby" to Intent.NEARBY, "I lost my passport" to Intent.LOST_PASSPORT,
            "how much is 500 baht in dollars" to Intent.CURRENCY, "translate thank you into thai" to Intent.TRANSLATE, "I need a taxi" to Intent.TAXI, "back up my data" to Intent.BACKUP,
            "my phone battery is dying" to Intent.BATTERY, "what plug do I need in Japan" to Intent.ESSENTIALS, "do I tip in Vietnam" to Intent.ESSENTIALS, "jet lag tips" to Intent.TIME,
            "I spent 20 dollars on lunch" to Intent.EXPENSE, "remind me to call Raj" to Intent.REMINDER, "is tomorrow a bank holiday" to Intent.HOLIDAY, "what should I pack" to Intent.PACKING,
            "how many days have I spent in Europe" to Intent.TRAVELS, "what does this sign say" to Intent.SIGN_OR_MENU, "I have no internet" to Intent.NO_INTERNET, "my passport expires soon" to Intent.DOCUMENTS,
            "schedule a meeting with the supplier" to Intent.MEETING, "add a client" to Intent.CLIENT,
        )
        for ((s, want) in cases) assertEquals(s, want, intent(s))
    }
    @Test fun s106_everyIntentHasAnAnswerWithRealButtons() {
        for (i in Intent.entries) {
            val r = Assistant.reply(i, "find food", AssistantContext())
            if (i == Intent.UNKNOWN) assertNull(r) else { assertNotNull(i.name, r); assertTrue(i.name, r!!.text.isNotBlank()); assertTrue("${i.name} has no button", r.actions.isNotEmpty()); assertTrue(r.actions.all { it.label.isNotBlank() }) }
        }
    }
    @Test fun s107_oddInputToTheAssistant() {
        for (s in listOf("", "   ", "???", "😀😀😀", "مساعدة", "\u0000\u0001", "a".repeat(100_000), "help ".repeat(20_000))) assertNotNull(intent(s))
        assertEquals(Intent.UNKNOWN, intent("")); assertEquals(Intent.UNKNOWN, intent("     "))
        val t = System.nanoTime(); intent("find food near me please ".repeat(10_000)); assertTrue("slow", (System.nanoTime() - t) / 1_000_000 < 2_000)
    }
    @Test fun s108_currencyQuestionsTheWayPeopleAskThem() {
        var a = Assistant.currencyAsk("50000 dong in usd", "VND", "USD")!!; assertEquals(50000.0, a.amount, 0.0); assertEquals("VND", a.from); assertEquals("USD", a.to)
        a = Assistant.currencyAsk("how much is 20 usd in vnd", null, "INR")!!; assertEquals("USD", a.from); assertEquals("VND", a.to)
        a = Assistant.currencyAsk("100 euros to rupees", null, "USD")!!; assertEquals("EUR", a.from); assertEquals("INR", a.to)
        a = Assistant.currencyAsk("twenty dollars in rupees", null, "VND")!!; assertEquals(20.0, a.amount, 0.0); assertEquals("USD", a.from); assertEquals("INR", a.to)
        a = Assistant.currencyAsk("1.5 million dong", "USD", "VND")!!; assertEquals(1_500_000.0, a.amount, 0.0); assertEquals("USD", a.to)
        assertNull(Assistant.currencyAsk("what is the exchange rate", "USD", "VND")); assertNull(Assistant.currencyAsk("50 dollars in dollars", "USD", "USD"))
    }

    @Test fun s126_timesTheWayPeopleWriteThem() {
        fun t(s: String) = com.travelmate.app.ai.PlanTime.parse(s)
        assertEquals(java.time.LocalTime.of(14, 30), t("14:30")); assertEquals(java.time.LocalTime.of(9, 5), t("9:05")); assertEquals(java.time.LocalTime.of(9, 30), t("9.30")); assertEquals(java.time.LocalTime.of(0, 0), t("0:00"))
        assertEquals(java.time.LocalTime.of(14, 30), t("2:30pm")); assertEquals(java.time.LocalTime.of(14, 30), t("2:30 PM")); assertEquals(java.time.LocalTime.of(9, 0), t("9am")); assertEquals(java.time.LocalTime.of(9, 0), t(" 9 a.m. "))
        assertEquals(java.time.LocalTime.of(0, 15), t("12:15am")); assertEquals(java.time.LocalTime.of(12, 0), t("12pm")); assertEquals(java.time.LocalTime.of(23, 59), t("11:59 pm"))
        for (bad in listOf("", "9", "930", "25:00", "13pm", "0am", "9:60", "noon", "ab:cd", "9:5", "14:30pm", "1:2:3")) assertNull("'$bad'", t(bad))
    }

    @Test fun s125_aSavedRouteWithNoLineIsDamageNotARoute() {
        val ok = Routing.encode(Route("x", Routing.WALK, 1.0, 1.0, listOf(LatLon(1.0, 1.0), LatLon(2.0, 2.0)), emptyList(), 1))
        assertNotNull(Routing.decode(ok))
        assertNull(Routing.decode(Routing.encode(Route("x", Routing.WALK, 1.0, 1.0, listOf(LatLon(1.0, 1.0)), emptyList(), 1))))
        assertNull(Routing.decode(Routing.encode(Route("x", Routing.WALK, 1.0, 1.0, emptyList(), emptyList(), 1))))
    }

    // ===================== client contacts =====================
    private fun client(name: String, phone: String = "", notes: String = "", tags: String = "") = Client(name = name, company = "Acme", role = "Buyer", phone = phone, email = "", notes = notes, tags = tags)

    @Test fun s109_phoneNumbersInTheSpreadsheetStayAsTyped() {
        val csv = ClientTools.csv(listOf(client("Lan", phone = "+84 90 123 4567"), client("Bo", phone = "(555) 010-9999"), client("Cy", phone = "=1+1"), client("=cmd|' /C calc'!A0"), client("Di", phone = "-55 1234 56789")))
        val rows = csv.trim().split("\r\n")
        assertTrue(rows[1].contains(",+84 90 123 4567,")); assertTrue(rows[2].contains(",(555) 010-9999,"))
        assertTrue("formula in a phone cell is neutralised", rows[3].contains(",'=1+1,")); assertTrue("formula as a name is neutralised", rows[4].startsWith("'=cmd"))
    }
    @Test fun s110_contactFileCannotBeBrokenByANote() {
        val v = ClientTools.vCard(listOf(client("Lan", notes = "line1\rEND:VCARD\nBEGIN:VCARD\r\nFN:Evil; with, odd\\chars")))
        assertEquals(1, v.split("\r\n").count { it == "BEGIN:VCARD" }); assertEquals(1, v.split("\r\n").count { it == "END:VCARD" })
        assertFalse(v.replace("\r\n", "").contains('\r')); assertFalse(v.replace("\r\n", "").contains('\n'))
    }
    @Test fun s111_tagsAreTidied() {
        assertEquals(listOf("supplier", "Hanoi"), ClientTools.tags(" supplier , Hanoi,, SUPPLIER;hanoi ")); assertEquals(8, ClientTools.tags((1..20).joinToString(",") { "t$it" }).size)
        assertEquals(24, ClientTools.tags("x".repeat(100)).single().length); assertTrue(ClientTools.tags("").isEmpty()); assertTrue(ClientTools.tags(",,;;").isEmpty())
    }
    @Test fun s112_findingAClient() {
        val l = listOf(client("Lan Nguyen", phone = "+84 90 111", notes = "likes tea", tags = "supplier, hanoi"), client("Bo Tran", notes = "coffee", tags = "buyer"))
        assertEquals(1, ClientTools.filter(l, "lan tea").size); assertEquals(2, ClientTools.filter(l, "  ").size); assertEquals(0, ClientTools.filter(l, "lan coffee").size)
        assertEquals(1, ClientTools.filter(l, "", "BUYER").size); assertEquals(1, ClientTools.filter(l, "84 90").size)
    }

    // ===================== saving a map area =====================
    @Test fun s113_mapAreasBehaveAtTheEdgesOfTheWorld() {
        for (b in listOf(MapMath.boxAround(89.9, 0.0, 5.0), MapMath.boxAround(-89.9, 179.9, 5.0), MapMath.boxAround(0.0, -179.9, 5.0), MapMath.boxAround(0.0, 0.0, 0.0), MapMath.boxAround(10.0, 10.0, 100_000.0))) {
            assertTrue("$b", b[0] <= b[2] && b[1] <= b[3] && b[0] >= -180.0 && b[2] <= 180.0 && b[1] >= -85.0 && b[3] <= 85.0)
        }
        assertTrue(MapMath.tileCount(0.0, 0.0, 0.0, 0.0, 0, 15) >= 16); assertTrue(MapMath.tileCount(170.0, 0.0, -170.0, 1.0, 0, 8) > 0)         // a box that crosses the date line is counted, not crashed
    }
    @Test fun s114_biggerAreasGetLessDetailAndHugeOnesAreRefused() {
        val city = MapMath.boxAround(21.03, 105.85, 5.0); val country = MapMath.boxAround(21.03, 105.85, 400.0); val world = listOf(-180.0, -85.0, 180.0, 85.0)
        val zc = MapMath.bestMaxZoom(city[0], city[1], city[2], city[3]); val zk = MapMath.bestMaxZoom(country[0], country[1], country[2], country[3])
        assertNotNull(zc); assertTrue("city z=$zc country z=$zk", zk == null || zc!! > zk); assertNull(MapMath.bestMaxZoom(world[0], world[1], world[2], world[3])); assertFalse(MapMath.fitsAtAll(world[0], world[1], world[2], world[3]))
        assertTrue(MapMath.tileCount(city[0], city[1], city[2], city[3], 0, zc!!) <= MapMath.SAFE_TILE_LIMIT)
        assertEquals(0, MapMath.clampZoom(-3.0)); assertEquals(MapMath.MAX_ZOOM, MapMath.clampZoom(99.0)); assertEquals(12, MapMath.clampZoom(12.9)); assertNotNull(MapMath.mb(0))
    }

    // ===================== daily allowance (per-diem) =====================
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun spent(title: String, usd: Double, day: LocalDate, hour: Int, cat: String = "", settlement: Boolean = false) =
        Expense(title = title, amountMinor = Math.round(usd * 100), currency = "USD", category = if (settlement) Insights.SETTLEMENT else cat, paidBy = "Me", participants = "Me",
            dateMillis = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(), business = true)

    @Test fun s115_dailyAndCategoryLimits() {
        val day = LocalDate.of(2027, 2, 3); val s = AllowanceSettings(60.0, mapOf(Cat.FOOD to 25.0))
        val list = listOf(spent("Lunch", 20.0, day, 12), spent("Dinner", 12.0, day, 19), spent("Taxi", 30.0, day, 9), spent("Rahul paid back", 500.0, day, 10, settlement = true), spent("Other day", 90.0, day.plusDays(1), 12))
        val st = Allowance.status(s, list, day, "USD", emptyMap(), zone)
        assertEquals(62.0, st.spent, 1e-9); assertTrue(st.overDaily); assertEquals(1, st.overCaps.size); assertEquals(Cat.FOOD, st.overCaps[0].first); assertEquals(-2.0, st.left, 1e-9)
        assertEquals(listOf(day, day.plusDays(1)), Allowance.overDays(s, list, "USD", emptyMap(), zone))
    }
    @Test fun s116_lateEveningCountsOnTheDayItWasLocally() {
        val day = LocalDate.of(2027, 2, 3)
        val late = spent("Late dinner", 50.0, day, 23)          // 23:00 in Vietnam is 16:00 UTC: still the 3rd, not the 4th
        assertEquals(50.0, Allowance.status(AllowanceSettings(100.0), listOf(late), day, "USD", emptyMap(), zone).spent, 1e-9)
        assertEquals(0.0, Allowance.status(AllowanceSettings(100.0), listOf(late), day.plusDays(1), "USD", emptyMap(), zone).spent, 1e-9)
    }
    @Test fun s117_noAllowanceSetMeansNothingIsOver() { assertTrue(Allowance.overDays(AllowanceSettings(), listOf(spent("x", 1e6, LocalDate.of(2027, 1, 1), 1)), "USD", emptyMap(), zone).isEmpty()) }
    @Test fun s118_expensesInAMoneyWithNoRateAreLeftOutNotGuessed() {
        val day = LocalDate.of(2027, 2, 3); val e = spent("x", 100.0, day, 12).copy(currency = "XYZ")
        assertEquals(0.0, Allowance.status(AllowanceSettings(10.0), listOf(e), day, "USD", emptyMap(), zone).spent, 0.0)
        assertEquals(10.0, Allowance.status(AllowanceSettings(100.0), listOf(e), day, "USD", mapOf("USD" to 1.0, "XYZ" to 10.0), zone).spent, 1e-9)
    }
    @Test fun s119_savedAllowanceSurvivesGarbage() {
        val s = AllowanceSettings(60.0, mapOf(Cat.FOOD to 25.0, Cat.TRANSPORT to 15.5)); assertEquals(s, Allowance.decode(Allowance.encode(s)))
        assertFalse(Allowance.decode("daily=-5;Food=abc;Nothing=3;;==").enabled); assertFalse(Allowance.decode("").enabled)
    }

    // ===================== the printed trip sheet =====================
    @Test fun s120_theSheetNeverPrintsDocumentNumbers() {
        val doc = DocumentItem(type = "Passport", title = "India passport", number = "Z1234567", holder = "Asha", expiryDay = LocalDate.of(2030, 1, 1).toEpochDay(), notes = "secret note", photoFile = "")
        val s = TripSheet.sections("Vietnam", TripSheet.Hotel("Hotel A", "1 Main St", "+84 1"), emptyList<Event>(), listOf(doc), emptyList(), EmergencyData.forCountry("vn"), 0L)
        val all = s.joinToString("\n") { it.title + "\n" + it.lines.joinToString("\n") }
        assertFalse(all.contains("Z1234567")); assertFalse(all.contains("secret note")); assertTrue(all.contains("India passport")); assertTrue(all.contains("2030-01-01"))
    }
    @Test fun s121_aSheetWithNothingStillHasEmergencyNumbersAndNotes() {
        val s = TripSheet.sections(null, TripSheet.Hotel("", "", ""), emptyList(), emptyList(), emptyList(), EmergencyData.forCountry(null), 0L)
        assertEquals(listOf("Emergency numbers", "Notes"), s.map { it.title }); assertTrue(s[0].lines.single().contains("112"))
    }
    @Test fun s122_wrappingLongText() {
        assertEquals(listOf(""), TripSheet.wrap("", 10)); assertEquals(listOf("abcdefghij", "klm"), TripSheet.wrap("abcdefghijklm", 10)); assertEquals(listOf("one two", "three"), TripSheet.wrap("one two three", 9))
        assertTrue(TripSheet.wrap("word ".repeat(50_000), 95).all { it.length <= 95 }); assertEquals(listOf("a", "b"), TripSheet.wrap("a\nb", 10))
    }

    // ===================== shortcut tiles on the dashboard =====================
    @Test fun s123_everyShortcutTileOpensARealPage() {
        val pages = setOf("Speak", "Talk", "Type", "Camera", "Languages", "Assistant", "Guide", "Maps", "Nearby", "Back", "Plan", "Meetings", "Clients", "Ready", "Packing", "Menu",
            "Expenses", "Insights", "Currency", "Docs", "Essentials", "Time", "Intel", "Travels", "SOS", "Safety", "Vault", "Privacy", "Settings", "Phrases", "Taxi", "Search", "Home")
        for (m in TravelMode.entries) {
            assertTrue("${m.name} has no tiles", m.tiles.isNotEmpty())
            for (t in m.tiles) { assertTrue("${m.name}: tile '${t.label}' opens '${t.sub}'", t.sub in pages); assertTrue(t.label.isNotBlank() && t.key.isNotBlank()) }
            assertEquals("${m.name} tile keys repeat", m.tiles.size, m.tiles.map { it.key }.distinct().size)
        }
    }
    @Test fun s124_everyTravelModeHasTipsAndALabel() {
        for (m in TravelMode.entries) { assertTrue(m.label.isNotBlank() && m.blurb.isNotBlank()); assertTrue(m.tips.isNotEmpty()); assertTrue(m.textScale in 1f..2f) }
        assertTrue(TravelMode.SENIOR.textScale > 1f); assertEquals(1f, TravelMode.BUSINESS.textScale, 0f)
    }
}
