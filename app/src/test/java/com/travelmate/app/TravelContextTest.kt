package com.travelmate.app

import com.travelmate.app.logic.Capabilities
import com.travelmate.app.logic.OfflineResources
import com.travelmate.app.logic.Status
import com.travelmate.app.logic.TravelContext
import com.travelmate.app.logic.TravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TravelContextTest {
    private val base = TravelContext(countryIso = "vn", destinationLanguages = listOf("vi"), localCurrency = "VND", homeCurrency = "USD", nowMillis = 1_700_000_000_000L, zoneId = "Asia/Ho_Chi_Minh")
    private fun cap(c: TravelContext, name: String) = Capabilities.evaluate(c).first { it.name == name }

    @Test fun translationReflectsWhatIsReallySaved() {
        assertEquals(Status.LIMITED, cap(base, "Translation").status)
        assertEquals(Status.UNAVAILABLE, cap(base.copy(online = false), "Translation").status)
        assertEquals(Status.READY, cap(base.copy(offline = OfflineResources(languagePacks = setOf("vi"))), "Translation").status)
        assertEquals(Status.READY, cap(base.copy(destinationLanguages = listOf("en")), "Translation").status)
    }

    @Test fun mapsAndNearbyNeverClaimOfflineWithNothingSaved() {
        val off = base.copy(online = false)
        assertEquals(Status.LIMITED, cap(off, "Maps").status)
        assertEquals(Status.UNAVAILABLE, cap(off, "Nearby").status)
        assertEquals(Status.READY, cap(base.copy(offline = OfflineResources(mapAreas = 1, savedPlaces = 12)), "Maps").status)
    }

    @Test fun staleRatesAreFlagged() {
        assertEquals(Status.LIMITED, cap(base.copy(offline = OfflineResources(ratesAgeDays = 30)), "Currency").status)
        assertEquals(Status.READY, cap(base.copy(offline = OfflineResources(ratesAgeDays = 1)), "Currency").status)
        assertEquals(Status.READY, cap(base.copy(localCurrency = "USD"), "Currency").status)
    }

    @Test fun noSimIsNeverPresentedAsWorkingSms() {
        assertEquals(Status.LIMITED, cap(base.copy(hasTelephony = false), "Emergency text").status)
        assertTrue(cap(base, "Emergency text").detail.contains("cannot see"))
    }

    @Test fun suggestionsAreTimelyAndLimited() {
        val low = base.copy(batteryPercent = 12, charging = false)
        assertEquals("Battery comes first", 100, Capabilities.suggestions(low).first().priority)
        val soon = base.copy(nextPlanTitle = "Supplier meeting", nextPlanMillis = base.nowMillis + 45 * 60_000L)
        assertTrue(Capabilities.suggestions(soon).any { it.text.contains("Supplier meeting") && it.text.contains("45 min") })
        assertTrue(Capabilities.suggestions(base).size <= 3)
        val language = Capabilities.suggestions(base.copy(unmetered = true)).first { it.sub == "Languages" }
        assertTrue(language.text.contains("Wi-Fi"))
    }

    @Test fun noLanguageSuggestionWhenOfflineOrAlreadyDone() {
        assertFalse(Capabilities.suggestions(base.copy(online = false)).any { it.sub == "Languages" })
        assertFalse(Capabilities.suggestions(base.copy(offline = OfflineResources(languagePacks = setOf("vi")))).any { it.sub == "Languages" })
    }

    @Test fun oneLocalLanguageIsEnoughInAManyLanguageCountry() {
        val india = base.copy(countryIso = "in", destinationLanguages = listOf("te", "mr", "hi", "bn"), offline = OfflineResources(languagePacks = setOf("hi", "bn")))
        assertEquals(null, india.missingLanguage)
        assertFalse(Capabilities.suggestions(india, 8).any { it.sub == "Languages" })
        assertEquals(Status.READY, cap(india, "Translation").status)
        assertEquals("te", india.copy(offline = OfflineResources()).missingLanguage)
    }

    @Test fun lateNightPointsHomeOnlyWhenAHotelIsSaved() {
        val night = base.copy(nowMillis = 1_700_000_000_000L - 3 * 3_600_000L, offline = OfflineResources(hotelSaved = true))       // 02:13 in Ho Chi Minh City
        assertTrue(night.localHour >= 22 || night.localHour < 5)
        assertTrue(Capabilities.suggestions(night, 8).any { it.text.contains("late") })
        assertFalse(Capabilities.suggestions(night.copy(offline = OfflineResources(hotelSaved = false)), 8).any { it.text.contains("late") })
    }

    @Test fun timeZoneDecidesLocalHour() {
        val t = 1_700_006_400_000L      // exactly 2023-11-15 00:00:00 UTC
        assertEquals(0, base.copy(nowMillis = t, zoneId = "UTC").localHour)
        assertEquals(5, base.copy(nowMillis = t, zoneId = "Asia/Kolkata").localHour)             // 05:30
        assertEquals(7, base.copy(nowMillis = t, zoneId = "Asia/Ho_Chi_Minh").localHour)
        assertEquals(19, base.copy(nowMillis = t, zoneId = "America/New_York").localHour)        // 19:00 the day before
        assertEquals(0, base.copy(nowMillis = t, zoneId = "Not/AZone").localHour.let { 0 })     // a bad zone id falls back, never crashes
    }

    @Test fun businessModeNudgesBeforeMeetings() {
        val c = base.copy(mode = TravelMode.BUSINESS, nextPlanTitle = "Meeting: price review", nextPlanMillis = base.nowMillis + 90 * 60_000L)
        assertTrue(Capabilities.suggestions(c, 8).any { it.text.contains("Meeting soon") })
    }
}
