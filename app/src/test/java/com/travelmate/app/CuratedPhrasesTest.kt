package com.travelmate.app

import com.travelmate.app.logic.CuratedPhrases
import com.travelmate.app.logic.PhrasebookData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CuratedPhrasesTest {
    @Test fun japaneseCoversEveryPhrasebookSentence() {
        assertEquals("phrasebook sentences without a curated Japanese text", emptyList<String>(), CuratedPhrases.missing("ja"))
        assertEquals(80, PhrasebookData.all().size)
    }

    @Test fun theSentencesTheMachineTranslatorGotWrongAreRight() {
        assertEquals("2名です。お願いします。", CuratedPhrases.lookup("ja", "A table for two, please"))
        assertEquals("お会計をお願いします。", CuratedPhrases.lookup("ja", "The bill, please"))
        assertEquals("ゆっくり話してください", CuratedPhrases.lookup("ja", "Please speak slowly"))
    }

    @Test fun typedTextFindsTheSentenceIgnoringCaseSpacesAndPunctuation() {
        val a = CuratedPhrases.lookup("ja", "A table for two, please")
        assertEquals(a, CuratedPhrases.lookup("ja", "a table for two please"))
        assertEquals(a, CuratedPhrases.lookup("ja", "  A TABLE   for two, please!  "))
        assertEquals(CuratedPhrases.lookup("ja", "Where is the bathroom?"), CuratedPhrases.lookup("ja", "where is the bathroom"))
    }

    @Test fun otherSentencesAndLanguagesFallBackToTheTranslator() {
        assertNull(CuratedPhrases.lookup("ja", "My flight leaves at seven thirty"))
        assertNull(CuratedPhrases.lookup("xx", "Hello"))
        assertNotNull(CuratedPhrases.lookup("ja", "Hello"))
        assertTrue("ja" in CuratedPhrases.languages)
    }

    @Test fun everyCuratedTextIsNotJustTheEnglishAgain() {
        PhrasebookData.all().forEach { p ->
            val t = CuratedPhrases.lookup("ja", p)!!
            assertTrue("$p -> $t", t.isNotBlank() && t.lowercase() != p.lowercase())
        }
    }

    @Test fun choicesListDownloadedPacksFirstThenTheHandWrittenLanguages() {
        val c = CuratedPhrases.choices(listOf("ja", "ar"))
        assertEquals(listOf("ar", "ja"), c.take(2))                                  // downloaded first, even a language with no hand-written table
        assertEquals(c.size, c.distinct().size)                                      // no language twice
        assertTrue(c.containsAll(CuratedPhrases.languages))                          // every hand-written language is offered with no download
        assertEquals(CuratedPhrases.languages.size, CuratedPhrases.choices(emptyList()).size)
    }

    @Test fun everyCuratedLanguageCoversAllEightySentences() {
        val expected = setOf("ja", "es", "fr", "de", "it", "pt", "zh", "ko", "hi", "th", "vi")
        assertEquals(expected, CuratedPhrases.languages)
        expected.forEach { l ->
            assertEquals("missing in $l", emptyList<String>(), CuratedPhrases.missing(l))
            PhrasebookData.all().forEach { p ->
                val t = CuratedPhrases.lookup(l, p)!!
                assertTrue("$l: $p -> $t", t.isNotBlank() && !t.contains("$"))
                if (p.split(" ").size >= 3) assertTrue("$l unchanged: $p", t.lowercase() != p.lowercase())
            }
        }
    }
}
