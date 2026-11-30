package com.travelmate.app

import com.travelmate.app.logic.OfflineStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineStatusTest {
    @Test fun nothingSaved() {
        val l = OfflineStatus.lines(true, 0, 0, 0)
        assertTrue(l[0].startsWith("Map: needs internet")); assertTrue(l[1].contains("last list")); assertEquals(5, l.size)
    }

    @Test fun savedAreasAndOffline() {
        val l = OfflineStatus.lines(false, 2, 1, 3)
        assertTrue("2 saved areas" in l[0]); assertTrue(l[1].contains("saved areas")); assertTrue("3 saved" in l[2]); assertEquals("You are offline now.", l.last())
        assertTrue("1 saved area." in OfflineStatus.lines(true, 1, 0, 0)[0])
    }

    @Test fun chipIsShortAndHonest() {
        assertEquals("Online · no saved map yet", OfflineStatus.chip(true, 0))
        assertEquals("Offline · no saved map", OfflineStatus.chip(false, 0))
        assertEquals("Offline · 1 saved map", OfflineStatus.chip(false, 1))
        assertEquals("Online · 3 saved maps", OfflineStatus.chip(true, 3))
    }
}
