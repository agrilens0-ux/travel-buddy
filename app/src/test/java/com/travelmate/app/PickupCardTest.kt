package com.travelmate.app

import com.travelmate.app.logic.PickupCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PickupCardTest {
    @Test fun pickupCardHelpers() {
        assertEquals("Welcome Asha Rao", PickupCard.title(" Asha Rao "))
        assertEquals("Welcome", PickupCard.title(null))
        assertEquals("Welcome", PickupCard.title("  "))
        assertEquals(64, PickupCard.nameSizeSp("Asha"))
        assertTrue(PickupCard.nameSizeSp("Mr and Mrs Alexander Rao-Menon") < PickupCard.nameSizeSp("Asha Rao Menon"))
        assertEquals(28, PickupCard.nameSizeSp("x".repeat(80)))
    }
}
