package com.travelmate.app

import com.travelmate.app.logic.Capabilities
import com.travelmate.app.logic.OfflineResources
import com.travelmate.app.logic.TravelContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSuggestionTest {
    private val calm = TravelContext(online = true, batteryPercent = 80, offline = OfflineResources(mapAreas = 1, hotelSaved = true, languagePacks = setOf("ja")), destinationLanguages = listOf("ja"))

    @Test fun nothingIsShownWhenNothingNeedsAttention() = assertNull(Capabilities.homeLine(calm))

    @Test fun lowBatteryComesFirst() {
        val l = Capabilities.homeLine(calm.copy(batteryPercent = 12, charging = false))
        assertNotNull(l); assertTrue(l!!.text.contains("Battery is at 12%"))
        assertNull(Capabilities.homeLine(calm.copy(batteryPercent = 12, charging = true)))        // charging: no nag
    }

    @Test fun aPlanStartingSoonIsShown() {
        val now = 1_000_000_000_000L
        val l = Capabilities.homeLine(calm.copy(nowMillis = now, nextPlanTitle = "Train to Kyoto", nextPlanMillis = now + 45 * 60_000L))
        assertNotNull(l); assertTrue(l!!.text.contains("Train to Kyoto") && l.text.contains("45 min"))
    }

    @Test fun offlineWithNoSavedMapIsShown() {
        val l = Capabilities.homeLine(calm.copy(online = false, offline = calm.offline.copy(mapAreas = 0)))
        assertNotNull(l); assertEquals("Trip", l!!.group)
    }

    @Test fun lowPrioritySuggestionsAreLeftToTheReadinessChips() {
        // no hotel saved is only priority 70: Home already shows it in "Ready to go"
        assertNull(Capabilities.homeLine(calm.copy(offline = calm.offline.copy(hotelSaved = false))))
    }
}
