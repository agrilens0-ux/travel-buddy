package com.travelmate.app

import com.travelmate.app.logic.CompassLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompassLogicTest {
    @Test fun words() {
        assertEquals("N", CompassLogic.word(0.0))
        assertEquals("N", CompassLogic.word(359.0))
        assertEquals("NE", CompassLogic.word(47.0))
        assertEquals("E", CompassLogic.word(90.0))
        assertEquals("SE", CompassLogic.word(135.0))
        assertEquals("S", CompassLogic.word(180.0))
        assertEquals("SW", CompassLogic.word(225.0))
        assertEquals("W", CompassLogic.word(270.0))
        assertEquals("NW", CompassLogic.word(315.0))
        assertEquals("N", CompassLogic.word(-10.0))
    }

    @Test fun headingText() {
        assertEquals("NE 47°", CompassLogic.headingText(47.2))
        assertEquals("N 0°", CompassLogic.headingText(359.6))
        assertEquals("W 270°", CompassLogic.headingText(-90.0))
    }

    @Test fun calibration() {
        assertTrue(CompassLogic.needsCalibration(0))
        assertTrue(CompassLogic.needsCalibration(1))
        assertFalse(CompassLogic.needsCalibration(2))
        assertFalse(CompassLogic.needsCalibration(3))
    }

    @Test fun positionAndAltitude() {
        assertEquals("21.028500, 105.854200", CompassLogic.positionText(21.0285, 105.8542))
        assertEquals("-33.868800, 151.209300", CompassLogic.positionText(-33.8688, 151.2093))
        assertEquals("not known", CompassLogic.altitudeText(null))
        assertEquals("124 m", CompassLogic.altitudeText(123.6))
    }

    @Test fun smoothingTakesTheShortWayRound() {
        assertEquals(-20.0, CompassLogic.shortestTurn(10.0, 350.0), 1e-9)
        assertEquals(358.0, CompassLogic.smooth(350.0, 10.0, 0.4), 1e-9)
        assertEquals(90.0, CompassLogic.smooth(null, 90.0), 1e-9)
    }
}
