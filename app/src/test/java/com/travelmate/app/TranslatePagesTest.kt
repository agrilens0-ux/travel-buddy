package com.travelmate.app

import com.travelmate.app.logic.AutoDetect
import com.travelmate.app.logic.Favourites
import com.travelmate.app.logic.LanguageCount
import com.travelmate.app.logic.ListenChoice.Step
import com.travelmate.app.logic.LiveText
import com.travelmate.app.logic.Sos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatePagesTest {
    // ---- auto detect ----
    @Test fun autoDetectOffWhenToggleOff() = assertEquals(AutoDetect.State.OFF, AutoDetect.state(false, listOf(Step.GEMINI)))

    @Test fun autoDetectActiveOnlyWithGeminiOrWhisperFirst() {
        assertEquals(AutoDetect.State.ACTIVE, AutoDetect.state(true, listOf(Step.GEMINI, Step.GOOGLE_ONLINE)))
        assertEquals(AutoDetect.State.ACTIVE, AutoDetect.state(true, listOf(Step.WHISPER)))
    }

    @Test fun googleSpeechCannotDetect() {
        assertEquals(AutoDetect.State.NEEDS_ENGINE, AutoDetect.state(true, listOf(Step.GOOGLE_ONLINE, Step.GEMINI)))
        assertEquals(AutoDetect.State.NEEDS_ENGINE, AutoDetect.state(true, listOf(Step.VOSK)))
        assertEquals(AutoDetect.State.NEEDS_ENGINE, AutoDetect.state(true, emptyList()))
        assertEquals("Auto detect needs Gemini or Whisper listening", AutoDetect.hint(AutoDetect.State.NEEDS_ENGINE, null))
    }

    @Test fun detectedLanguageShownWhenKnown() {
        assertEquals("Detected: Hindi", AutoDetect.hint(AutoDetect.State.ACTIVE, "Hindi"))
        assertTrue(AutoDetect.hint(AutoDetect.State.ACTIVE, null).startsWith("Listening for any language"))
    }

    @Test fun identifiedTagsAreCleaned() {
        val known = setOf("en", "hi", "zh")
        assertEquals("hi", AutoDetect.fromIdentified("hi", known))
        assertEquals("zh", AutoDetect.fromIdentified("zh-Latn", known))
        assertNull(AutoDetect.fromIdentified("und", known))
        assertNull(AutoDetect.fromIdentified("xx", known))
        assertNull(AutoDetect.fromIdentified(null, known))
    }

    @Test fun directionFollowsWhoSpoke() {
        assertEquals("es" to "hi", AutoDetect.direction("es", "en", "hi"))      // a third language goes to the target
        assertEquals("hi" to "en", AutoDetect.direction("hi", "en", "hi"))      // the target language itself goes back to From
        assertEquals("en" to "hi", AutoDetect.direction(null, "en", "hi"))      // nothing detected: as picked
    }

    // ---- live text ----
    @Test fun partialsAreTranslatedOnlyWhenTheyChange() {
        assertFalse(LiveText.shouldTranslate("", ""))
        assertFalse(LiveText.shouldTranslate("hi", ""))
        assertTrue(LiveText.shouldTranslate("hello there", ""))
        assertFalse(LiveText.shouldTranslate("Hello there ", "hello there"))
        assertTrue(LiveText.shouldTranslate("hello there my friend", "hello there"))
    }

    @Test fun finalReplacesLive() {
        val live = LiveText.merge("old", "alt", "hello wor", "hallo wel")!!
        assertTrue(live.live); assertEquals("hallo wel", live.translated)
        val done = LiveText.merge("hello world", "hallo welt", "", "")!!
        assertFalse(done.live); assertEquals("hallo welt", done.translated)
        assertNull(LiveText.merge(null, null, "", ""))
    }

    // ---- favourites ----
    @Test fun englishSideNeedsEnglish() {
        assertEquals("Water, please", Favourites.englishSide("Water, please", "Agua, por favor", "en", "es"))
        assertEquals("Water, please", Favourites.englishSide("Agua, por favor", " Water, please ", "es", "en"))
        assertNull(Favourites.englishSide("a", "b", "es", "fr"))
    }

    @Test fun savingAKnownPhraseJustStarsIt() {
        val r = Favourites.save(emptySet(), emptyList(), "thank you")
        assertEquals(setOf("Thank you"), r.favs)
        assertTrue(r.own.isEmpty())
        assertEquals("Already in your saved phrases.", Favourites.save(r.favs, r.own, "Thank you").message)
    }

    @Test fun savingANewPhraseAddsItToMyPhrases() {
        val r = Favourites.save(emptySet(), emptyList(), "Please take me to Hotel Sunrise")
        assertEquals(listOf("Please take me to Hotel Sunrise"), r.own)
        assertTrue("Please take me to Hotel Sunrise" in r.favs)
    }

    @Test fun savingWithoutEnglishExplains() {
        val r = Favourites.save(emptySet(), emptyList(), null)
        assertTrue(r.favs.isEmpty()); assertTrue(r.message.contains("English"))
        assertEquals("Type a phrase first.", Favourites.save(emptySet(), emptyList(), "a").message)
    }

    // ---- SOS ----
    @Test fun sosHasTheEssentials() {
        val p = Sos.phrases().map { it.lowercase() }
        listOf("need help", "doctor", "police", "ambulance", "lost", "allergic").forEach { w -> assertTrue(w, p.any { w in it }) }
        assertEquals(p.size, p.map { it.trimEnd('.') }.distinct().size)
    }

    @Test fun sosFallsBackToEnglishWhenNotTranslated() {
        val rows = Sos.rows(mapOf("I need help." to "Ayuda"), packReady = true)
        assertEquals("Ayuda", Sos.bigText(rows.first { it.english == "I need help." }))
        val other = rows.first { it.english != "I need help." }
        assertNull(other.translated)
        assertEquals(other.english, Sos.bigText(other))
        assertNotNull(rows.firstOrNull())
        assertTrue(Sos.rows(emptyMap(), packReady = false).all { it.offlineMissing })
    }

    // ---- honest language count ----
    @Test fun languageCountIncludesEnglishAndNeverSaysHundred() {
        assertEquals(59, LanguageCount.total(58))
        assertFalse(LanguageCount.line(59).contains("100"))
        assertTrue(LanguageCount.line(59).startsWith("59 languages"))
    }
}
