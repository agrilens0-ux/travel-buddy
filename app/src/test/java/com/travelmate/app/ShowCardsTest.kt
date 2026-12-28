package com.travelmate.app

import com.travelmate.app.logic.ShowCards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShowCardsTest {
    @Test fun everyCardHasTextForEveryLanguage() {
        for (c in ShowCards.all) for (l in ShowCards.languages) {
            assertTrue("${c.english} missing $l", !c.local[l].isNullOrBlank())
        }
    }

    @Test fun categoriesAreKnownAndEnglishIsUnique() {
        assertTrue(ShowCards.all.all { it.category in ShowCards.categories })
        assertTrue(ShowCards.categories.all { ShowCards.inCategory(it).isNotEmpty() })
        assertEquals(ShowCards.all.size, ShowCards.all.map { it.english }.toSet().size)
    }

    @Test fun lookupFindsCardsAndPhrasebook() {
        assertEquals("我需要医生。", ShowCards.local("zh", "I need a doctor."))
        assertTrue(ShowCards.local("ja", "Thank you") != null)
        assertEquals(null, ShowCards.local("xx", "I need a doctor."))
    }
}
