package com.travelmate.app

import com.travelmate.app.money.RateStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestPassAndroidTest {
    @Test fun offlineRateFailureIsPlainWords() {
        val t = RateStore.failText(java.net.UnknownHostException("open.er-api.com"))
        assertTrue(t.startsWith("No internet"))
        assertFalse(t.contains("Exception"))
        assertFalse(RateStore.failText(IllegalStateException("x")).contains("Exception"))
    }
}
