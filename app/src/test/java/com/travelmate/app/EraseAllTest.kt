package com.travelmate.app

import com.travelmate.app.security.EraseAll
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EraseAllTest {
    @Test fun onlyTheWordEraseConfirms() {
        assertTrue(EraseAll.confirmed("ERASE"))
        assertTrue(EraseAll.confirmed("  erase "))
        assertFalse(EraseAll.confirmed(""))
        assertFalse(EraseAll.confirmed("ERAS"))
        assertFalse(EraseAll.confirmed("ERASE ALL"))
        assertFalse(EraseAll.confirmed("yes"))
    }

    @Test fun decoyNeverGetsTheButton() {
        assertFalse(EraseAll.available(decoy = true))
        assertTrue(EraseAll.available(decoy = false))
    }
}
