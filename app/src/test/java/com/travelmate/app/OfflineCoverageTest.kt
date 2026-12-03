package com.travelmate.app

import com.travelmate.app.logic.OfflineCoverage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCoverageTest {
    private val box = doubleArrayOf(10.0, 20.0, 11.0, 21.0)

    @Test fun insideBox() {
        assertTrue(OfflineCoverage.inside(box, 10.5, 20.5))
        assertFalse(OfflineCoverage.inside(box, 12.0, 20.5))
    }

    @Test fun blankOnlyWhenOfflineZoomedInAndOutside() {
        assertTrue(OfflineCoverage.blankHere(false, 10.0, 50.0, 50.0, listOf(box)))
        assertFalse(OfflineCoverage.blankHere(true, 10.0, 50.0, 50.0, listOf(box)))
        assertFalse(OfflineCoverage.blankHere(false, 3.0, 50.0, 50.0, listOf(box)))
        assertFalse(OfflineCoverage.blankHere(false, 10.0, 10.5, 20.5, listOf(box)))
        assertTrue(OfflineCoverage.blankHere(false, 8.0, 0.0, 0.0, emptyList()))
    }

    @Test fun centreAndMessages() {
        assertEquals(10.5 to 20.5, OfflineCoverage.centre(box))
        assertTrue(OfflineCoverage.message(true).contains("saved area"))
        assertTrue(OfflineCoverage.message(false).contains("Offline Map"))
    }
}
