package com.travelmate.app

import com.travelmate.app.logic.Splitter
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Dinars (KWD, BHD, OMR) have three decimals, but amounts are kept to two. The person typing must be told why, not just "invalid". */
class ThreeDecimalAmountTest {
    @Test fun threeDecimalsGetAnExplanationAndStillAreNotStored() {
        assertNull(Splitter.parseMinor("1.234"))
        assertNotNull(Splitter.tooManyDecimals("1.234"))
        assertNotNull(Splitter.tooManyDecimals("12,3456"))
    }

    @Test fun normalAndNonsenseAmountsGetNoDecimalMessage() {
        assertNull(Splitter.tooManyDecimals("12.34"))
        assertNull(Splitter.tooManyDecimals("12"))
        assertNull(Splitter.tooManyDecimals("abc"))
        assertNull(Splitter.tooManyDecimals(""))
        assertNull(Splitter.tooManyDecimals("-1.234"))
    }
}
