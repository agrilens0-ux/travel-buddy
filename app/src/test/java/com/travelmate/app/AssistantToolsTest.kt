package com.travelmate.app

import com.travelmate.app.logic.Action
import com.travelmate.app.logic.Assistant
import com.travelmate.app.logic.AssistantContext
import com.travelmate.app.logic.DocParser
import com.travelmate.app.logic.Intent
import com.travelmate.app.logic.LowPowerLogic
import com.travelmate.app.logic.PaymentCompare
import com.travelmate.app.logic.SearchItem
import com.travelmate.app.logic.Target
import com.travelmate.app.logic.UniversalSearch
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantToolsTest {
    private fun intent(s: String) = Assistant.classify(s)
    private val rates = mapOf("USD" to 1.0, "VND" to 25000.0, "INR" to 93.0)
    private val ctx = AssistantContext(hotelName = "Lotus Hotel", hotelKm = 2.3, nextPlanTitle = "Meeting with Nguyen Co.", nextPlanWhen = "10:00, in 40 min",
        languageName = "Vietnamese", languageReady = true, mapAreas = 1, savedAnswers = 2, ratesAgeDays = 1, emergencyNumber = "113",
        convert = { a, f, t -> com.travelmate.app.logic.CurrencyLogic.convert(a, f, t, rates) }, homeCurrency = "USD", localCurrency = "VND")

    // ---------------- the examples from the product brief ----------------
    @Test fun theEightExamplesRouteToTheRightModule() {
        assertEquals(Intent.SIGN_OR_MENU, intent("What does this sign mean?"))
        assertEquals(Intent.HOTEL, intent("How do I reach my hotel?"))
        assertEquals(Intent.NEARBY, intent("Find vegetarian food nearby"))
        assertEquals(Intent.LOST_PASSPORT, intent("I lost my passport"))
        assertEquals(Intent.NO_INTERNET, intent("I have no internet"))
        assertEquals(Intent.BUSINESS, intent("I need to speak with my supplier"))
        assertEquals(Intent.NEXT_STEP, intent("What should I do next?"))
        assertEquals("a fare question is a currency question first", Intent.CURRENCY, intent("Is this taxi fare of 150000 dong expensive in usd?"))
    }

    @Test fun otherEverydayRequests() {
        assertEquals(Intent.NEARBY, intent("nearest ATM"))
        assertEquals(Intent.NEARBY, intent("where is the nearest pharmacy"))
        assertEquals(Intent.EMERGENCY, intent("help me, there has been an accident"))
        assertEquals(Intent.THEFT, intent("my phone was stolen"))
        assertEquals(Intent.MEDICAL, intent("I have food poisoning"))
        assertEquals(Intent.EXPENSE, intent("I spent 500 dong on lunch"))
        assertEquals(Intent.ESSENTIALS, intent("do I need a plug adapter"))
        assertEquals(Intent.TIME, intent("what is the time difference with home"))
        assertEquals(Intent.TRANSLATE, intent("how do I say thank you in Vietnamese"))
        assertEquals("open questions go to the AI", Intent.UNKNOWN, intent("Why is the old quarter famous?"))
        assertEquals(Intent.UNKNOWN, intent(""))
    }

    @Test fun safetyWinsOverEverythingElse() {
        assertEquals(Intent.LOST_PASSPORT, intent("I lost my passport near the hotel, help me"))
        assertEquals(Intent.EMERGENCY, intent("emergency, find a hospital"))
    }

    @Test fun nearbyCategories() {
        assertEquals("VEG", Assistant.nearbyCategory(" find vegan food "))
        assertEquals("HOSPITAL", Assistant.nearbyCategory(" a doctor "))
        assertEquals("ATM", Assistant.nearbyCategory(" cash machine "))
        assertEquals("TRANSPORT", Assistant.nearbyCategory(" metro station "))
        assertNull(Assistant.nearbyCategory(" something "))
    }

    // ---------------- replies use what the phone knows ----------------
    @Test fun nextStepUsesThePlanAndTheHotel() {
        val r = Assistant.reply(Intent.NEXT_STEP, "what next", ctx)!!
        assertTrue(r.text.contains("Meeting with Nguyen Co.") && r.text.contains("2.3 km")); assertTrue(r.local)
        assertTrue(r.actions.any { it.target == Target.HOTEL_DIRECTIONS })
        val empty = Assistant.reply(Intent.NEXT_STEP, "what next", AssistantContext(country = "vn"))!!
        assertTrue(empty.actions.any { it.target == Target.PLANNER })
    }

    @Test fun hotelAnswerDependsOnWhetherOneIsPinned() {
        assertTrue(Assistant.reply(Intent.HOTEL, "x", ctx)!!.actions.first().target == Target.HOTEL_DIRECTIONS)
        val none = Assistant.reply(Intent.HOTEL, "x", AssistantContext())!!
        assertTrue(none.text.contains("not pinned")); assertEquals(Target.MAPS, none.actions.first().target)
    }

    @Test fun offlineAnswerListsWhatWorks() {
        val off = Assistant.reply(Intent.NO_INTERNET, "no internet", ctx.copy(online = false))!!
        assertTrue(off.text.startsWith("No internet")); assertTrue(off.text.contains("Vietnamese is downloaded")); assertTrue(off.text.contains("1 saved area"))
        assertTrue(off.text.contains("2 saved answers"))
        val bare = Assistant.reply(Intent.NO_INTERNET, "no internet", AssistantContext(online = false))!!
        assertTrue(bare.text.contains("no language downloaded yet") && bare.text.contains("no rates saved yet"))
    }

    @Test fun lostPassportGuidanceIsOfflineAndUsesTheSavedEmbassy() {
        val r = Assistant.reply(Intent.LOST_PASSPORT, "x", ctx.copy(embassyNote = "Embassy of India +84 24 3824 4989"))!!
        assertTrue(r.text.contains("police report") && r.text.contains("Embassy of India")); assertTrue(r.local)
        assertTrue(r.actions.any { it.target == Target.NEARBY && it.arg == "POLICE" })
        assertTrue(Assistant.reply(Intent.LOST_PASSPORT, "x", AssistantContext())!!.text.contains("save its details in Safety"))
    }

    @Test fun emergencyOffersOneTapCallWithTheLocalNumber() {
        val r = Assistant.reply(Intent.EMERGENCY, "emergency", ctx)!!
        assertTrue(r.actions.any { it.target == Target.CALL_EMERGENCY && it.arg == "113" })
    }

    @Test fun medicalNeverClaimsToDiagnose() {
        val r = Assistant.reply(Intent.MEDICAL, "sick", ctx)!!
        assertTrue(r.text.contains("cannot diagnose")); assertTrue(r.actions.any { it.arg == "HOSPITAL" })
    }

    @Test fun currencyQuestionsAreAnsweredFromSavedRates() {
        val ask = Assistant.currencyAsk("how much is 50000 dong in usd", "VND", "USD")!!
        assertEquals(50000.0, ask.amount, 0.0); assertEquals("VND", ask.from); assertEquals("USD", ask.to)
        val r = Assistant.reply(Intent.CURRENCY, "convert 50000 dong to usd", ctx)!!
        assertTrue(r.text.contains("2.00 USD")); assertTrue(r.text.contains("1 day ago"))
        assertEquals("USD", Assistant.currencyAsk("20 usd in vnd", null, "INR")!!.from)
        assertEquals("fills in the local currency when only one is named", "VND", Assistant.currencyAsk("how much is 5 usd", "VND", "USD")!!.to)
        assertNull(Assistant.currencyAsk("exchange rate", null, "USD"))
    }

    @Test fun expenseSentencesAreUnderstood() {
        val r = Assistant.reply(Intent.EXPENSE, "I spent 500 dong on lunch split with Raj", ctx)!!
        assertTrue(r.text.contains("Lunch") && r.text.contains("Raj"))
    }

    @Test fun unknownGetsNoLocalReply() = assertNull(Assistant.reply(Intent.UNKNOWN, "tell me a story", ctx))

    // ---------------- universal search ----------------
    private val items = listOf(
        SearchItem("Expense", "Lunch at Pho 24", "45,000 VND", Target.EXPENSES), SearchItem("Plan", "Meeting with Nguyen Co.", "10:00", Target.PLAN),
        SearchItem("Document", "India passport", "Passport", Target.DOCS), SearchItem("Place", "My hotel", "Hotel", Target.MAPS),
        SearchItem("Phrase", "Where is the bathroom?", "Phrasebook", Target.PHRASES), SearchItem("Screen", "Currency", "Convert money", Target.CURRENCY))

    @Test fun searchFindsAcrossEverythingAndRanksTitles() {
        assertEquals("India passport", UniversalSearch.search("passport", items).first().title)
        assertEquals(2, UniversalSearch.search("meeting", items + SearchItem("Answer", "Meeting etiquette", "saved", Target.PLANNER)).size)
        assertEquals(Target.PHRASES, UniversalSearch.search("bathroom", items).first().target)
        assertEquals("subtitle matches count", "Currency", UniversalSearch.search("convert", items).first().title)
        assertEquals("all the words must match", 0, UniversalSearch.search("lunch passport", items).size)
        assertTrue("too short a query returns nothing", UniversalSearch.search("a", items).isEmpty())
        assertEquals("Currency", UniversalSearch.search("CURRENCY", items).first().title)
    }

    // ---------------- tickets and bookings ----------------
    @Test fun aFlightBookingIsRead() {
        val r = DocParser.parse(listOf("E-TICKET ITINERARY", "Passenger: RAJ SHARMA", "Booking reference: X7K2QP", "Flight VN 301  Delhi to Hanoi", "Departure 12 Mar 2027 08:45", "Return 19 Mar 2027"))
        assertEquals("Ticket", r.type); assertEquals("X7K2QP", r.reference); assertEquals("2027-03-12", r.dateIso)
        assertTrue(r.title!!.startsWith("Flight")); assertTrue(r.notes.contains("Reference X7K2QP"))
    }

    @Test fun aHotelBookingIsRead() {
        val r = DocParser.parse(listOf("Lotus Boutique Hotel", "Reservation confirmation", "Confirmation number: 48213977", "Check-in: 2027-03-12", "Check-out: 2027-03-15", "3 nights"))
        assertEquals("Hotel", r.type); assertEquals("48213977", r.reference); assertEquals("2027-03-15", r.dateIso)
        assertTrue(r.notes.contains("Check-in 2027-03-12") && r.notes.contains("check-out 2027-03-15")); assertTrue(r.title!!.contains("Lotus"))
    }

    @Test fun dateStylesAreAllUnderstood() {
        assertEquals(listOf(LocalDate.of(2027, 3, 12)), DocParser.dates("on 12/03/2027"))
        assertEquals(listOf(LocalDate.of(2027, 3, 12)), DocParser.dates("March 12, 2027"))
        assertEquals(listOf(LocalDate.of(2027, 3, 12)), DocParser.dates("12th March 2027"))
        assertEquals(listOf(LocalDate.of(2027, 3, 12), LocalDate.of(2027, 3, 20)), DocParser.dates("2027-03-12 and 20 Mar 2027"))
        assertTrue(DocParser.dates("31/02/2027").isEmpty())
    }

    @Test fun unrecognisedTextGivesNothingInvented() {
        val r = DocParser.parse(listOf("hello world"))
        assertNull(r.type); assertNull(r.reference); assertNull(r.dateIso)
    }

    // ---------------- payment comparison ----------------
    @Test fun cardUsuallyBeatsADeskAndTheOptionsAreSortedCheapestFirst() {
        val o = PaymentCompare.compare(2_500_000.0, "VND", "USD", rates, cardFxPct = 3.0, atmFlatLocal = 50_000.0, atmFxPct = 3.0, deskMarginPct = 7.0)!!
        assertEquals(3, o.size); assertEquals("fair price is 100 USD", 100.0 * 1.03, o.first { it.name == "Card" }.totalHome, 1e-9)
        assertEquals("Card", o[0].name); assertEquals("Cash from an exchange desk", o[2].name)
        assertTrue(o.zipWithNext().all { (a, b) -> a.totalHome <= b.totalHome })
        assertEquals(107.0, o.first { it.name.contains("desk") }.totalHome, 1e-9)
        assertEquals("ATM flat fee 50,000 VND = 2 USD, then 3%", (100.0 + 2.0) * 1.03, o.first { it.name.contains("ATM") }.totalHome, 1e-9)
    }

    @Test fun unknownCurrencyGivesNoComparison() = assertNull(PaymentCompare.compare(10.0, "XXX", "USD", rates, 3.0, 0.0, 3.0, 5.0))

    @Test fun aZeroFeeCardIsTheFairPrice() {
        assertEquals(100.0, PaymentCompare.compare(2_500_000.0, "VND", "USD", rates, 0.0, 0.0, 0.0, 0.0)!!.minOf { it.totalHome }, 1e-9)
    }

    // ---------------- low battery ----------------
    @Test fun lowPowerRules() {
        assertTrue(LowPowerLogic.effective("auto", 15, false)); assertTrue(LowPowerLogic.effective("auto", 20, false))
        assertFalse(LowPowerLogic.effective("auto", 21, false)); assertFalse("charging cancels auto mode", LowPowerLogic.effective("auto", 5, true))
        assertTrue(LowPowerLogic.effective("on", 90, true)); assertFalse(LowPowerLogic.effective("off", 3, false))
        assertFalse("an unknown battery level (-1) never triggers it", LowPowerLogic.effective("auto", -1, false))
    }
}
