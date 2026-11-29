package com.travelmate.app

import com.travelmate.app.logic.SpeechErrors
import com.travelmate.app.logic.SpeechPlan
import com.travelmate.app.logic.TalkFilter
import com.travelmate.app.logic.TalkIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TalkLogicTest {
    @Test fun emptyAndTinyFragmentsAreDropped() {
        assertFalse(TalkFilter.usable("", null, 0)); assertFalse(TalkFilter.usable("   ", null, 0))
        assertFalse(TalkFilter.usable("a", null, 0)); assertFalse(TalkFilter.usable("ok", null, 0))
        assertTrue(TalkFilter.usable("hello", null, 0)); assertTrue(TalkFilter.usable("gracias", null, 0))
    }

    @Test fun fillerSoundsAreDropped() {
        assertFalse(TalkFilter.usable("Um.", null, 0)); assertFalse(TalkFilter.usable("hmm", null, 0))
        assertFalse(TalkFilter.usable("Hmm...", null, 0)); assertFalse(TalkFilter.usable("The", null, 0))
    }

    @Test fun repeatedSentenceWithinSecondsIsDropped() {
        assertFalse(TalkFilter.usable("How much is this", "how much is this", 3_000))
        assertTrue("later it is a new question", TalkFilter.usable("How much is this", "how much is this", 20_000))
        assertTrue(TalkFilter.usable("How much is that", "how much is this", 3_000))
    }

    @Test fun twoCharacterChineseJapaneseKoreanIsKept() {
        assertTrue(TalkFilter.usable("你好", null, 0)); assertTrue(TalkFilter.usable("ありがとう", null, 0)); assertTrue(TalkFilter.usable("감사", null, 0))
        assertFalse("one character alone is too little", TalkFilter.usable("好", null, 0))
    }

    @Test fun hindiAndBanglaTextIsKept() {
        assertTrue(TalkFilter.usable("नमस्ते", null, 0)); assertTrue(TalkFilter.usable("ধন্যবাদ", null, 0))
    }

    @Test fun silenceStopsListening() {
        assertNull(TalkIdle.reason(now = 60_000, startedAt = 0, lastActivity = 0))
        assertNotNull(TalkIdle.reason(now = 130_000, startedAt = 0, lastActivity = 0))
        assertNull("speech keeps it alive", TalkIdle.reason(now = 130_000, startedAt = 0, lastActivity = 100_000))
    }

    @Test fun neverListensForeverEvenWithSpeech() {
        assertTrue(TalkIdle.reason(now = 16 * 60_000, startedAt = 0, lastActivity = 16 * 60_000 - 1_000)!!.contains("15 minutes"))
    }

    @Test fun errorsAreExplainedInPlainWords() {
        assertEquals(SpeechErrors.NOTHING_HEARD, SpeechErrors.explain(7))           // ERROR_NO_MATCH
        assertTrue(SpeechErrors.explain(2).contains("internet"))                    // ERROR_NETWORK
        assertTrue(SpeechErrors.explain(12).contains("could not understand"))       // ERROR_LANGUAGE_NOT_SUPPORTED
        assertTrue("the message names the language", SpeechErrors.explain(12, "Spanish").contains("understand Spanish, offline or online"))
        assertTrue("old menu name is gone", !SpeechErrors.explain(12).contains("Translate >") && SpeechErrors.explain(12).contains("Menu > Language packs"))
        assertTrue(SpeechErrors.explain(2, "English", "Check the Google app.").contains("understand English. Check the Google app."))
        assertTrue(SpeechErrors.explain(9).contains("Microphone permission"))       // ERROR_INSUFFICIENT_PERMISSIONS
        assertTrue(SpeechErrors.explain(999).contains("999"))
    }

    @Test fun oldPhoneWithoutOfflineSpeechUsesTheOnlineService() {
        // Android 11 (a OnePlus 7): no on-device recogniser at all, only the normal system one
        assertEquals(listOf(SpeechPlan.Engine.SYSTEM), SpeechPlan.engines(30, onDeviceAvailable = false, systemAvailable = true))
        // an old Android never offers the on-device recogniser, even if a flag says so
        assertEquals(listOf(SpeechPlan.Engine.SYSTEM), SpeechPlan.engines(30, onDeviceAvailable = true, systemAvailable = true))
    }

    @Test fun newPhoneTriesOwnSpeechThenOnline() {
        assertEquals(listOf(SpeechPlan.Engine.ON_DEVICE, SpeechPlan.Engine.SYSTEM), SpeechPlan.engines(34, true, true))
        assertEquals("online is used when the on-device one is missing", listOf(SpeechPlan.Engine.SYSTEM), SpeechPlan.engines(34, false, true))
        assertEquals(listOf(SpeechPlan.Engine.ON_DEVICE), SpeechPlan.engines(34, true, false))
    }

    @Test fun nothingAvailableGivesAnEmptyPlanAndAClearMessage() {
        assertTrue(SpeechPlan.engines(34, false, false).isEmpty())
        assertTrue(SpeechPlan.NO_SERVICE.contains("Google app"))
    }

    @Test fun onlyLanguageErrorsFallBackToTheNextEngine() {
        assertTrue(SpeechPlan.fallbackAfter(12)); assertTrue(SpeechPlan.fallbackAfter(13))
        assertFalse(SpeechPlan.fallbackAfter(7)); assertFalse(SpeechPlan.fallbackAfter(2)); assertFalse(SpeechPlan.fallbackAfter(9))
    }

    @Test fun settingsButtonIsOfferedOnlyWhenSettingsCanFixIt() {
        assertTrue(SpeechErrors.needsSettings(12)); assertTrue(SpeechErrors.needsSettings(13)); assertTrue(SpeechErrors.needsSettings(2))
        assertFalse(SpeechErrors.needsSettings(7)); assertFalse(SpeechErrors.needsSettings(9))
    }

    @Test fun labelsSayPlainlyWhichEngineIsInUse() {
        assertTrue(SpeechPlan.label(SpeechPlan.Engine.SYSTEM, "English").contains("online"))
        assertTrue(SpeechPlan.label(SpeechPlan.Engine.SYSTEM, "English").contains("needs internet"))
        assertTrue(SpeechPlan.label(SpeechPlan.Engine.ON_DEVICE, "English").contains("without internet"))
    }
}
