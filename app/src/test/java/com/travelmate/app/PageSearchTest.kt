package com.travelmate.app

import com.travelmate.app.logic.PageSearch
import com.travelmate.app.logic.Shortcuts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSearchTest {
    @Test fun findsByWhatYouWantToDo() {
        assertEquals("docs", PageSearch.find("passport").first().key)
        assertEquals("weather", PageSearch.find("weather").first().key)
        assertEquals("compare", PageSearch.find("flight").first().key)
        assertTrue("group" in PageSearch.find("split").map { it.key })
        assertTrue("back" in PageSearch.find("lost").map { it.key })
    }

    @Test fun nameMatchBeatsKeywordMatch() {
        assertEquals("currency", PageSearch.find("currency").first().key)
        assertEquals("sos", PageSearch.find("sos").first().key)
    }

    @Test fun shortOrEmptyAndNonsenseGiveNothing() {
        assertTrue(PageSearch.find("").isEmpty()); assertTrue(PageSearch.find("p").isEmpty()); assertTrue(PageSearch.find("qqzzxx").isEmpty())
    }

    @Test fun everyWordMustMatch() {
        assertTrue(PageSearch.find("passport zzz").isEmpty())
        assertTrue("docs" in PageSearch.find("pass visa").map { it.key })
    }

    @Test fun everyPageCanBeFoundByItsOwnName() {
        Shortcuts.all.forEach { s -> assertTrue(s.label, PageSearch.find(s.label, limit = 40).any { it.sub == s.sub && it.group == s.group }) }
    }
}
