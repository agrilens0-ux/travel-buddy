package com.travelmate.app

import com.travelmate.app.security.PinDelay
import org.junit.Assert.assertEquals
import org.junit.Test

class PinDelayTest {
    @Test fun scheduleEscalatesAndCaps() {
        assertEquals(0L, PinDelay.delayFor(4))
        assertEquals(30_000L, PinDelay.delayFor(5))
        assertEquals(60_000L, PinDelay.delayFor(6))
        assertEquals(300_000L, PinDelay.delayFor(7))
        assertEquals(900_000L, PinDelay.delayFor(8))
        assertEquals(1_800_000L, PinDelay.delayFor(9))
        assertEquals(1_800_000L, PinDelay.delayFor(50))
    }

    @Test fun stateMachine() {
        var s = PinDelay.State()
        repeat(4) { s = PinDelay.afterWrong(s, 1000, 1000); assertEquals(0L, PinDelay.remainingMs(s, 1000, 1000)) }
        s = PinDelay.afterWrong(s, 1000, 1000)
        assertEquals(30_000L, PinDelay.remainingMs(s, 1000, 1000))
        assertEquals(20_000L, PinDelay.remainingMs(s, 1000, 11_000))
        assertEquals(0L, PinDelay.remainingMs(s, 1000, 40_000))
        s = PinDelay.afterCorrect()
        assertEquals(0, s.attempts); assertEquals(0L, PinDelay.remainingMs(s, 1, 1))
    }

    @Test fun clockChangesDoNotShortenTheWait() {
        val s = PinDelay.afterWrong(PinDelay.State(4), 1_000_000, 500_000)
        // wall clock set a day ahead while the phone stays on: uptime still rules
        assertEquals(30_000L, PinDelay.remainingMs(s, 1_000_000 + 86_400_000, 500_000))
        // restarted (uptime smaller): wall clock used
        assertEquals(20_000L, PinDelay.remainingMs(s, 1_010_000, 100))
        // restarted and the clock moved back: full wait
        assertEquals(30_000L, PinDelay.remainingMs(s, 5, 100))
    }

    @Test fun describe() {
        assertEquals("30 seconds", PinDelay.describe(30_000))
        assertEquals("1 minute", PinDelay.describe(60_000))
        assertEquals("4 minutes 10 seconds", PinDelay.describe(250_000))
        assertEquals("1 second", PinDelay.describe(1))
    }
}
