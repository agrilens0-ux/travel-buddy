package com.travelmate.app

import com.travelmate.app.data.Client
import com.travelmate.app.data.Event
import com.travelmate.app.logic.ClientTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.DateFormat
import java.util.Locale

class ClientToolsTest {
    private val a = Client(id = 1, name = "Nguyen Van A", company = "Hanoi Textiles", role = "Buyer", phone = "+84 90 1", email = "a@x.vn", notes = "Wants 5% off", tags = "Supplier, hanoi")
    private val b = Client(id = 2, name = "Priya, S.", company = "Pune Parts", notes = "=SUM(1)", tags = "supplier")

    @Test fun tagsAreCleaned() {
        assertEquals(listOf("a", "B", "c"), ClientTools.tags(" a, B ;; c , A,"))
        assertEquals(8, ClientTools.tags("1,2,3,4,5,6,7,8,9,10").size)
        assertEquals(24, ClientTools.tags("x".repeat(40)).single().length)
        assertEquals(listOf("Supplier", "hanoi"), ClientTools.allTags(listOf(a, b)))
    }

    @Test fun filterNeedsAllWordsAndOptionalTag() {
        val l = listOf(a, b)
        assertEquals(listOf(a), ClientTools.filter(l, "hanoi buyer"))
        assertEquals(2, ClientTools.filter(l, "", "supplier").size)
        assertEquals(listOf(a), ClientTools.filter(l, "textiles", "SUPPLIER"))
        assertTrue(ClientTools.filter(l, "zzz").isEmpty())
        assertEquals(2, ClientTools.filter(l, "  ").size)
    }

    @Test fun vCardIsEscapedAndComplete() {
        val v = ClientTools.vCard(listOf(b.copy(notes = "line1\nline2; ok")))
        assertTrue(v.startsWith("BEGIN:VCARD\r\nVERSION:3.0")); assertTrue(v.contains("FN:Priya\\, S."))
        assertTrue(v.contains("NOTE:line1\\nline2\\; ok\\nTags: supplier")); assertTrue(v.trimEnd().endsWith("END:VCARD"))
        assertTrue(!v.contains("TEL"))
    }

    @Test fun csvStopsFormulas() {
        val c = ClientTools.csv(listOf(b))
        assertEquals("name,company,role,phone,email,tags,notes", c.lines()[0])
        assertTrue(c.contains("\"Priya, S.\"")); assertTrue(c.contains("'=SUM(1)"))
    }

    @Test fun prepCardUsesEarlierNotesAndCounts() {
        val fmt = DateFormat.getDateInstance(DateFormat.SHORT, Locale.US)
        val past = Event(id = 1, title = "Meeting: x", timeMillis = 1_000_000_000_000, notes = "Agreed sample", clientId = 1)
        val now = Event(id = 2, title = "Meeting: y", timeMillis = 1_100_000_000_000, clientId = 1)
        val later = Event(id = 3, title = "Follow up", timeMillis = 1_200_000_000_000, clientId = 1)
        val card = ClientTools.prepCard(a, now, listOf(past, now, later), 1_050_000_000_000, fmt)
        assertTrue(card.any { it.startsWith("Last notes") && "Agreed sample" in it }); assertTrue(card.any { it.startsWith("1 more planned") })
        assertTrue(ClientTools.prepCard(a, past, listOf(past), 0, fmt).any { "First recorded" in it })
        assertTrue(ClientTools.prepCard(null, now, emptyList(), 0, fmt).single().startsWith("No client linked"))
    }
}
