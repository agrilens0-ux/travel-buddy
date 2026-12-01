package com.travelmate.app

import com.travelmate.app.ui.TodayLogic
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayLogicTest {
    @Test fun waitsUntilJustAfterMidnight() {
        assertEquals(60_000L + 1_000L, TodayLogic.msUntilNextDay(LocalDateTime.of(2026, 12, 31, 23, 59, 0)))
        assertEquals(24 * 3_600_000L + 1_000L, TodayLogic.msUntilNextDay(LocalDateTime.of(2026, 1, 1, 0, 0, 0)))
    }
}
