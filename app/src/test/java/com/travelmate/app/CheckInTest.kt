package com.travelmate.app

import com.travelmate.app.logic.CheckInLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckInTest {
    private val t0 = 1_000_000_000L
    private fun min(m: Long) = m * 60_000L

    @Test fun remainingTextCountsDownAndThenCountsUp() {
        assertEquals("1 h 20 min left", CheckInLogic.remainingText(t0 + min(80), t0))
        assertEquals("2 h left", CheckInLogic.remainingText(t0 + min(120), t0))
        assertEquals("1 min left", CheckInLogic.remainingText(t0 + 20_000, t0))       // seconds count as a minute
        assertEquals("time is up", CheckInLogic.remainingText(t0, t0))
        assertEquals("time is up 12 min ago", CheckInLogic.remainingText(t0, t0 + min(12)))
        assertEquals("time is up 1 h 5 min ago", CheckInLogic.remainingText(t0, t0 + min(65)))
    }

    @Test fun dueIsExactlyAtTheDeadline() {
        assertFalse(CheckInLogic.isDue(t0 + 1, t0)); assertTrue(CheckInLogic.isDue(t0, t0)); assertTrue(CheckInLogic.isDue(t0, t0 + 5))
    }

    @Test fun extendingCountsFromTheLaterOfDeadlineAndNow() {
        assertEquals(t0 + min(30) + min(60), CheckInLogic.extended(t0 + min(30), t0, 60))   // still waiting: add to the deadline
        assertEquals(t0 + min(50) + min(60), CheckInLogic.extended(t0, t0 + min(50), 60))   // overdue: a full new hour from now
    }

    @Test fun alertTextHasPositionOrSaysItIsUnknown() {
        val withPos = CheckInLogic.alertText("15:30", "Asha", 10.77689, 106.70081, 12f, 7)
        assertTrue(withPos.contains("15:30") && withPos.contains("This is Asha."))
        assertTrue(withPos.contains("mlat=10.77689&mlon=106.70081") && withPos.contains("accurate to about 12 m") && withPos.contains("7 minutes ago"))
        assertTrue(withPos.contains("have not confirmed that I am okay"))
        val noPos = CheckInLogic.alertText("15:30", "", null, null, null, 0)
        assertTrue(noPos.contains("could not read my position") && !noPos.contains("This is") && !noPos.contains("openstreetmap"))
        assertFalse("a fresh position needs no age note", CheckInLogic.alertText("9:00", "", 1.0, 2.0, null, 2).contains("minutes ago"))
    }

    @Test fun customLengthStepsAndStaysInRange() {
        assertEquals(30, CheckInLogic.stepUp(15)); assertEquals(105, CheckInLogic.stepUp(90)); assertEquals(150, CheckInLogic.stepUp(120))
        assertEquals(540, CheckInLogic.stepUp(480)); assertEquals(CheckInLogic.MAX_MINUTES, CheckInLogic.stepUp(CheckInLogic.MAX_MINUTES))
        assertEquals(CheckInLogic.MIN_MINUTES, CheckInLogic.stepDown(CheckInLogic.MIN_MINUTES)); assertEquals(60, CheckInLogic.stepDown(75))
        for (start in listOf(15, 60, 120, 300, 480, 600)) assertEquals("+ then - returns to $start", start, CheckInLogic.stepDown(CheckInLogic.stepUp(start)))
        assertEquals(CheckInLogic.MIN_MINUTES, CheckInLogic.clamp(1)); assertEquals(CheckInLogic.MAX_MINUTES, CheckInLogic.clamp(99_999)); assertEquals(90, CheckInLogic.clamp(90))
        assertEquals("1 h 30 min", CheckInLogic.choiceLabel(90)); assertEquals("15 min", CheckInLogic.choiceLabel(15)); assertEquals("24 h", CheckInLogic.choiceLabel(1440))
    }

    @Test fun choicesAndLabels() {
        assertEquals(listOf("30 min", "1 h", "2 h", "4 h", "8 h"), CheckInLogic.choices.map { CheckInLogic.choiceLabel(it) })
        assertTrue(CheckInLogic.lostPhoneSteps.size >= 6 && CheckInLogic.prepSteps.isNotEmpty())
    }
}
