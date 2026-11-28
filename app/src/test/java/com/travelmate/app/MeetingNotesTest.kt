package com.travelmate.app

import com.travelmate.app.data.Event
import com.travelmate.app.logic.MeetingNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingNotesTest {
    private val h = 3_600_000L
    private fun m(id: Long, title: String, at: Long) = Event(id = id, title = title, timeMillis = at)

    @Test fun picksTheMeetingNearestNowWithinTheWindow() {
        val now = 100 * h
        val l = listOf(m(1, "Meeting: far", now + 20 * h), m(2, "Meeting: soon", now + 2 * h), m(3, "Meeting: just began", now - h), m(4, "Dinner", now), m(5, "Meeting: old", now - 5 * h))
        assertEquals(3L, MeetingNotes.pick(l, now)!!.id)
        assertEquals(2L, MeetingNotes.pick(l.filter { it.id != 3L }, now)!!.id)
        assertNull(MeetingNotes.pick(listOf(m(1, "Dinner", now), m(2, "Meeting: far", now + 20 * h)), now))
    }

    @Test fun appendAddsLinesWithoutRepeats() {
        assertEquals("- Price is 5 USD", MeetingNotes.append("", "  Price is   5 USD "))
        val a = MeetingNotes.append("- one", "two")!!
        assertEquals("- one\n- two", a); assertEquals(a, MeetingNotes.append(a, "two"))
        assertNull(MeetingNotes.append("x", "   "))
    }

    @Test fun veryLongNotesKeepTheNewestPart() {
        var s = ""
        repeat(400) { s = MeetingNotes.append(s, "line number $it with some padding to make it longer")!! }
        assertTrue(s.length <= MeetingNotes.MAX_NOTES); assertTrue(s.endsWith("line number 399 with some padding to make it longer")); assertTrue(s.startsWith("- "))
    }
}
