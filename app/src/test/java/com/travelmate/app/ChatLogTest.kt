package com.travelmate.app

import com.travelmate.app.logic.ChatLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.DateFormat
import java.time.LocalDate
import java.util.Locale
import java.util.TimeZone

class ChatLogTest {
    private fun l(mine: Boolean, big: String, small: String, t: Long) = ChatLog.Line(mine, big, small, t)

    @Test fun searchNeedsEveryWordInEitherLanguage() {
        val x = l(false, "Where is the station?", "Ga tàu ở đâu?", 0)
        assertTrue(ChatLog.matches("station", x)); assertTrue(ChatLog.matches("ga TÀU", x)); assertTrue(ChatLog.matches("where đâu", x))
        assertFalse(ChatLog.matches("airport", x)); assertTrue(ChatLog.matches("   ", x))
    }

    @Test fun dayLabels() {
        val f = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.US)
        val today = LocalDate.of(2026, 11, 26)
        assertEquals("Today", ChatLog.dayLabel(today, today, f)); assertEquals("Yesterday", ChatLog.dayLabel(today.minusDays(1), today, f))
        assertTrue(ChatLog.dayLabel(today.minusDays(5), today, f).contains("2026"))
    }

    @Test fun exportIsOldestFirstWithDayBreaks() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val d = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.US); val t = DateFormat.getTimeInstance(DateFormat.SHORT, Locale.US)
        val day = 86_400_000L
        val s = ChatLog.export(listOf(l(true, "Xin chào", "Hello", 2 * day + 1000), l(false, "Hi\nthere", "", day + 1000)), d, t)
        assertTrue(s.indexOf("Them: Hi there") < s.indexOf("Me: Xin chào"))
        assertTrue(s.contains("    Hello")); assertEquals(2, s.lines().count { it.matches(Regex("""[A-Z][a-z]{2} \d+, \d{4}""")) })
    }
}
