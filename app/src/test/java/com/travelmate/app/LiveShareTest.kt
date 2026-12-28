package com.travelmate.app

import com.travelmate.app.logic.LiveShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveShareTest {
    @Test fun choicesAreClampedToTheOfferedOnes() {
        assertEquals(240, LiveShare.clampMinutes(240))
        assertEquals(LiveShare.DEFAULT_MIN, LiveShare.clampMinutes(7))
        assertEquals("2 h", LiveShare.label(120))
    }

    @Test fun activeOnlyBeforeTheEndTime() {
        assertTrue(LiveShare.active(1_000L, 999L))
        assertFalse(LiveShare.active(1_000L, 1_000L))
        assertFalse(LiveShare.active(0L, 5L))
    }

    @Test fun remainingTimeInWords() {
        assertEquals("2 h 5 min left", LiveShare.remaining(125 * 60_000L, 0L))
        assertEquals("30 min left", LiveShare.remaining(30 * 60_000L, 0L))
        assertEquals("less than a minute left", LiveShare.remaining(10_000L, 0L))
    }

    @Test fun updateMessageHasTheLinkNameAndTrail() {
        val m = LiveShare.updateBody(10.12345, 20.54321, 12f, 0, "Asha", 40, emergency = true)
        assertTrue(m.startsWith("I need help. This is Asha."))
        assertTrue(m.contains("mlat=10.12345&mlon=20.54321"))
        assertTrue(m.contains("(40 points)"))
        assertTrue(LiveShare.updateBody(1.0, 2.0, null, 9, "", 0, emergency = false).startsWith("Location update. My location:"))
        assertTrue(LiveShare.updateBody(1.0, 2.0, null, 9, "", 0, emergency = false).contains("from 9 minutes ago"))
    }
}
