package com.travelmate.app

import com.travelmate.app.logic.SosLogic
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SosNoPositionTest {
    @Test fun theMessageStillAsksForHelpWithoutAPosition() {
        val m = SosLogic.smsBodyNoPosition("Asha")
        assertTrue(m.startsWith("I need help. This is Asha."))
        assertTrue(m.contains("could not find my GPS position"))
        assertFalse(m.contains("openstreetmap"))                 // no link, no invented coordinates
        assertTrue(SosLogic.smsBodyNoPosition().startsWith("I need help. My phone"))
    }
}
