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

class PageSearchMenuPagesTest {
    private fun first(q: String) = PageSearch.find(q).firstOrNull()?.sub
    @Test fun menuPagesCanBeFound() {
        assertEquals("Compass", first("compass")); assertEquals("Privacy", first("privacy")); assertEquals("Vault", first("password"))
        assertEquals("Help", first("help")); assertEquals("ShowLocal", first("show local")); assertEquals("Kit", first("medical"))
        assertEquals("Offline", first("offline center")); assertEquals("AllSettings", first("settings")); assertEquals("Intel", first("facts"))
        assertEquals("TravelTools", first("torch")); assertEquals("Travels", first("schengen")); assertEquals("MyDetails", first("my details"))
        assertTrue("AllSettings" in PageSearch.find("dark mode").map { it.sub })
        assertTrue("ShowLocal" in PageSearch.find("allergy").map { it.sub })
    }
    @Test fun everyMenuPageIsSearchable() {
        com.travelmate.app.ui.MoreMenuData.sections.flatMap { it.second }.forEach { item ->
            val found = PageSearch.searchable.any { it.sub == item.sub }
            // Backup and security is the existing "backup" tile (sub Safety), Emergency numbers is "sos"
            assertTrue(item.sub, found || item.sub in setOf("SOS", "Languages", "Essentials", "Time", "Safety", "Notes"))
        }
    }
    @Test fun homeEditorCatalogueIsUnchanged() { assertEquals(39, Shortcuts.all.size) }
}
