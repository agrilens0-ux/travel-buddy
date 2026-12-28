package com.travelmate.app

import com.travelmate.app.logic.TipHelper
import com.travelmate.app.logic.UnitConv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TravelToolsTest {
    @Test fun distanceWeightVolumeLength() {
        assertEquals(6.2137, UnitConv.convert(0, 10.0, true), 1e-3)
        assertEquals(16.0934, UnitConv.convert(0, 10.0, false), 1e-3)
        assertEquals(2.2046, UnitConv.convert(1, 1.0, true), 1e-3)
        assertEquals(1.0, UnitConv.convert(3, 3.785411784, true), 1e-6)
        assertEquals(2.54, UnitConv.convert(4, 1.0, false), 1e-9)
    }

    @Test fun temperature() {
        assertEquals(32.0, UnitConv.convert(2, 0.0, true), 1e-9)
        assertEquals(212.0, UnitConv.convert(2, 100.0, true), 1e-9)
        assertEquals(37.0, UnitConv.convert(2, 98.6, false), 1e-9)
        assertEquals(-40.0, UnitConv.convert(2, -40.0, false), 1e-9)
    }

    @Test fun parseAndFormat() {
        assertEquals(12.5, UnitConv.parse(" 12,5 ")!!, 1e-9)
        assertNull(UnitConv.parse("abc"))
        assertNull(UnitConv.parse(""))
        assertEquals("12.5", UnitConv.format(12.5))
        assertEquals("3", UnitConv.format(3.0))
        assertEquals("0", UnitConv.format(-0.001))
        assertEquals("6.21", UnitConv.format(6.2137))
    }

    @Test fun tip() {
        val r = TipHelper.calc(80.0, 10.0, 4, false)!!
        assertEquals(8.0, r.tip, 1e-9)
        assertEquals(88.0, r.total, 1e-9)
        assertEquals(22.0, r.perPerson, 1e-9)
    }

    @Test fun tipRoundedUp() {
        val r = TipHelper.calc(45.30, 10.0, 2, true)!!
        assertEquals(50.0, r.total, 1e-9)
        assertEquals(4.70, r.tip, 1e-9)
        assertEquals(25.0, r.perPerson, 1e-9)
        assertEquals(88.0, TipHelper.calc(80.0, 10.0, 1, true)!!.total, 1e-9)   // already whole: no extra
    }

    @Test fun tipBadInput() {
        assertNull(TipHelper.calc(-1.0, 10.0, 2, false))
        assertNull(TipHelper.calc(10.0, -5.0, 2, false))
        assertNull(TipHelper.calc(10.0, 10.0, 0, false))
        assertNotNull(TipHelper.calc(0.0, 0.0, 1, false))
    }
}
