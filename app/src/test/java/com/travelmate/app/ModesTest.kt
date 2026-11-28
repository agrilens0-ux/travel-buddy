package com.travelmate.app

import com.travelmate.app.logic.CardParser
import com.travelmate.app.logic.Reliability
import com.travelmate.app.logic.SosLogic
import com.travelmate.app.logic.TravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesTest {
    @Test fun cardIsReadIntoFields() {
        val p = CardParser.parse(listOf("TRAN MINH Co., Ltd", "Nguyen Van An", "Sales Director", "Tel: +84 28 3822 1234", "an.nguyen@tranminh.vn", "www.tranminh.vn"))
        assertEquals("Nguyen Van An", p.name)
        assertEquals("TRAN MINH Co., Ltd", p.company)
        assertEquals("Sales Director", p.role)
        assertEquals("+84 28 3822 1234", p.phone)
        assertEquals("an.nguyen@tranminh.vn", p.email)
    }

    @Test fun emptyCardGivesEmptyFields() {
        val p = CardParser.parse(emptyList())
        assertEquals("", p.name); assertEquals("", p.email); assertEquals("", p.phone)
    }

    @Test fun shortNumbersAreNotPhones() {
        assertEquals("", CardParser.parse(listOf("Room 1234")).phone)
    }

    @Test fun smsHasLinkAndNote() {
        val s = SosLogic.smsBody(10.77690, 106.70090, 12f, 0, "Ninad")
        assertTrue(s.contains("mlat=10.77690&mlon=106.70090"))
        assertTrue(s.contains("This is Ninad"))
        assertTrue(s.contains("accurate to about 12 m"))
        assertFalse(s.contains("minutes ago"))
        assertTrue(SosLogic.smsBody(1.0, 2.0, null, 30).contains("30 minutes ago"))
    }

    @Test fun smsTargetKeepsOnlyDialable() = assertEquals("smsto:+84901234567", SosLogic.smsTarget("+84 90-123 4567"))

    @Test fun everyModeHasSixTilesAndTips() {
        TravelMode.entries.forEach { assertEquals(it.name, 6, it.tiles.size); assertTrue(it.tips.isNotEmpty()) }
        assertTrue(TravelMode.SENIOR.textScale > 1f)
        assertEquals(TravelMode.HOLIDAY, TravelMode.from("nonsense"))
        assertEquals(TravelMode.BUSINESS, TravelMode.from("BUSINESS"))
    }

    @Test fun businessModeLeadsWithMeetingsAndClients() {
        val keys = TravelMode.BUSINESS.tiles.map { it.key }
        assertTrue("meet" in keys && "clients" in keys)
    }

    @Test fun reliabilityFlagsProblems() {
        val r = Reliability.evaluate(true, false)
        assertEquals(listOf(true, false), r.map { it.ok })
    }
}
