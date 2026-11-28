package com.travelmate.app

import com.travelmate.app.lang.LangData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LangDataTest {
    @Test fun vietnamSuggestsOnlyVietnamese() = assertEquals(listOf("vi"), LangData.suggest("VN"))

    @Test fun englishSpeakingAndUnknownSuggestNothing() {
        assertTrue(LangData.suggest("us").isEmpty())
        assertTrue(LangData.suggest(null).isEmpty())
        assertTrue(LangData.suggest("").isEmpty())
        assertTrue(LangData.suggest("zz").isEmpty())
    }

    @Test fun movingCountriesMarksOldPackUnused() {
        // was in India (hindi downloaded), now in Vietnam
        assertEquals(listOf("hi"), LangData.unused(setOf("hi", "vi"), "vn"))
        // base language is never listed for deletion
        assertTrue(LangData.unused(setOf("en"), "vn").isEmpty())
    }

    @Test fun namesAreReadable() {
        assertEquals("Vietnamese", LangData.name("vi"))
        assertEquals("Vietnam", LangData.countryName("vn"))
    }
}
