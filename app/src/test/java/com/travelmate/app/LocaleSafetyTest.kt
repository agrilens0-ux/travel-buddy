package com.travelmate.app

import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Nav
import com.travelmate.app.logic.SosLogic
import com.travelmate.app.nearby.Nearby
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Coordinates go into links and messages that other phones read, so they must never change with the traveller's language. */
class LocaleSafetyTest {
    private lateinit var saved: Locale
    @Before fun remember() { saved = Locale.getDefault() }
    @After fun restore() { Locale.setDefault(saved) }

    private val locales = listOf(Locale("ar", "EG"), Locale("hi", "IN"), Locale("fa", "IR"), Locale("th", "TH", "TH"), Locale("de", "DE"), Locale("fr", "FR"), Locale("vi", "VN"), Locale("tr", "TR"))
    private val p = LatLon(10.7769, 106.7009)

    private fun onlyAsciiDigitsAndDots(s: String) = s.all { it.code < 128 }

    @Test fun linksAndMessagesAreIdenticalInEveryLocale() {
        Locale.setDefault(Locale.US)
        val geo = Geo.geoUri(p.lat, p.lon, "Hotel")
        val sms = SosLogic.smsBody(p.lat, p.lon, 12f, 0, "Sam")
        val dec = Nav.decimal(p)
        val share = Nav.shareText("Here", p)
        val query = Nearby.query(p.lat, p.lon, 1000)
        for (l in locales) {
            Locale.setDefault(l)
            assertEquals("geo uri in $l", geo, Geo.geoUri(p.lat, p.lon, "Hotel"))
            assertEquals("sms in $l", sms, SosLogic.smsBody(p.lat, p.lon, 12f, 0, "Sam"))
            assertEquals("decimal in $l", dec, Nav.decimal(p))
            assertEquals("share in $l", share, Nav.shareText("Here", p))
            assertEquals("overpass query in $l", query, Nearby.query(p.lat, p.lon, 1000))
            assertTrue("ascii only in $l", onlyAsciiDigitsAndDots(geo + sms + dec + query))
        }
    }

    @Test fun turkishLocaleDoesNotBreakCaseHandling() {
        Locale.setDefault(Locale("tr", "TR"))
        // the classic bug: "TITLE".lowercase() becoming dotless-i under Turkish rules breaks keyword matching
        assertEquals(com.travelmate.app.logic.Intent.HOTEL, com.travelmate.app.logic.Assistant.classify("TAKE ME TO MY HOTEL"))
        assertEquals(com.travelmate.app.logic.Intent.LOST_PASSPORT, com.travelmate.app.logic.Assistant.classify("I LOST MY PASSPORT"))
    }

    @Test fun distanceTextIsStable() {
        for (l in locales) { Locale.setDefault(l); assertFalse(Geo.format(1.234).contains("٫")); assertTrue(onlyAsciiDigitsAndDots(Geo.format(12.5))) }
    }
}
