package com.travelmate.app

import com.travelmate.app.logic.ChatRules
import com.travelmate.app.logic.LangPick
import com.travelmate.app.logic.PackProgress
import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.logic.PhrasebookStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslateTabTest {
    private val names = mapOf("en" to "English", "hi" to "Hindi", "ja" to "Japanese", "fr" to "French", "ar" to "Arabic", "jv" to "Javanese")
    private val nm: (String) -> String = { names.getValue(it) }
    private val all = listOf("en", "ar", "fr", "hi", "ja", "jv")

    @Test fun missingPackMessageNamesTheLanguage() {
        assertEquals("Download Hindi first (tap Download), then send again. After that it works with no internet.", ChatRules.needPackMessage(listOf("Hindi")))
        assertTrue(ChatRules.needPackMessage(listOf("Hindi", "Japanese")).startsWith("Download Hindi and Japanese first"))
        assertEquals("", ChatRules.needPackMessage(emptyList()))
    }

    @Test fun recentGoesFirstAndIsCapped() {
        var r = emptyList<String>()
        listOf("hi", "ja", "fr", "ar", "jv").forEach { r = LangPick.rememberUse(r, it) }
        assertEquals(listOf("jv", "ar", "fr", "ja"), r)
        assertEquals(listOf("fr", "jv", "ar", "ja"), LangPick.rememberUse(r, "fr"))
        assertEquals(r, LangPick.decode(LangPick.encode(r)))
        assertEquals(emptyList<String>(), LangPick.decode(null))
    }

    @Test fun pickerOrder() {
        assertEquals(listOf("ja", "en", "hi", "ar", "fr", "jv"), LangPick.order(all, listOf("ja"), setOf("hi"), "", "en", nm))
        assertEquals(listOf("en", "ar", "fr", "hi", "ja", "jv"), LangPick.order(all, emptyList(), emptySet(), "", "en", nm))
        assertEquals("en", LangPick.order(all, listOf("zz"), emptySet(), "", "en", nm).first())
        assertEquals(listOf("ja", "jv"), LangPick.order(all, emptyList(), emptySet(), "J", "en", nm))
        // "an" appears at the start of nothing and inside Hindi? no: only Japanese, Javanese ("Japanese" has "an" inside)
        assertEquals(listOf("ja", "jv"), LangPick.order(all, emptyList(), emptySet(), "an", "en", nm).filter { it == "ja" || it == "jv" })
        assertEquals(emptyList<String>(), LangPick.order(all, emptyList(), emptySet(), "zzz", "en", nm))
    }

    @Test fun phrasebookNeverOpensEmpty() {
        val first = PhrasebookData.categories.keys.first()
        assertEquals(first, PhrasebookStart.category(PhrasebookData.FAVOURITES, 0, 0, first))
        assertEquals(PhrasebookData.FAVOURITES, PhrasebookStart.category(PhrasebookData.FAVOURITES, 2, 0, first))
        assertEquals(first, PhrasebookStart.category(null, 5, 5, first))
        assertEquals("Food", PhrasebookStart.category("Food", 0, 0, first))
        assertEquals(first, PhrasebookStart.category(PhrasebookData.OWN, 3, 0, first))
    }

    @Test fun packProgressText() {
        assertNull(PackProgress.percent(0, 0))
        assertEquals(50, PackProgress.percent(15L * 1024 * 1024, 0))
        assertEquals(99, PackProgress.percent(900L * 1024 * 1024, 0))
        assertEquals(40, PackProgress.percent(40, 100))
        assertEquals("Downloading Japanese 40%… tap to cancel", PackProgress.label("Japanese", 40, true))
        assertEquals("Downloading Japanese… tap to cancel", PackProgress.label("Japanese", null, true))
        assertEquals("Waiting for internet… tap to cancel", PackProgress.label("Japanese", 40, false))
    }

    @Test fun languagesPageOffersWhatThePairsNeed() {
        assertEquals(listOf("hi"), LangPick.neededCodes(listOf("en", "hi", "en", "hi", "en", "hi"), emptySet()))
        assertEquals(listOf("ja"), LangPick.neededCodes(listOf("en", "hi", "ja", "en"), setOf("hi")))
        assertEquals(emptyList<String>(), LangPick.neededCodes(listOf("en", "hi", ""), setOf("hi")))
    }
}
