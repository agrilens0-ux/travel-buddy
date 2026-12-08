package com.travelmate.app

import com.travelmate.app.logic.ListenChoice
import com.travelmate.app.logic.ListenChoice.Facts
import com.travelmate.app.logic.ListenChoice.Mode
import com.travelmate.app.logic.ListenChoice.OnlineEngine
import com.travelmate.app.logic.ListenChoice.Step
import com.travelmate.app.logic.ListenMisses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The engine decision table: one function decides for Speak, Talk and Chat. */
class ListenChoiceTest {
    private val phone = Facts(voskInstalled = true, onDeviceAvailable = true)          // a new phone with an offline model downloaded

    @Test fun autoWithInternetUsesGoogleOnlineBeforeTheWeakOfflineEngines() {
        // the bug: offline model or on-device engine came first. Online Google must now be first.
        assertEquals(listOf(Step.GOOGLE_ONLINE, Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(phone))
        assertEquals(Step.GOOGLE_ONLINE, ListenChoice.steps(Facts()).first())
    }

    @Test fun autoWithoutInternetUsesTheEnginesOnThePhone() {
        val f = phone.copy(networkUp = false)
        assertEquals(listOf(Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(f))
        assertEquals("No internet, so listening is done on this phone.", ListenChoice.offlineNote(f))
        assertNull(ListenChoice.offlineNote(phone))
    }

    @Test fun noInternetAndNothingOnThePhoneStillTriesTheGoogleServiceAsALastResort() {
        assertEquals(listOf(Step.GOOGLE_ONLINE), ListenChoice.steps(Facts(networkUp = false)))
        assertTrue(ListenChoice.steps(Facts(networkUp = false, systemAvailable = false)).isEmpty())
    }

    @Test fun onlineModeIsOnlineFirstAndFallsBackToThePhone() {
        assertEquals(listOf(Step.GOOGLE_ONLINE, Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(phone.copy(mode = Mode.ONLINE)))
        assertEquals("with no internet it falls back instead of failing", listOf(Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(phone.copy(mode = Mode.ONLINE, networkUp = false)))
        assertEquals("one line says why", "No internet, so listening is done on this phone.", ListenChoice.offlineNote(phone.copy(mode = Mode.ONLINE, networkUp = false)))
    }

    @Test fun offlineModeNeverUsesTheInternet() {
        for (net in listOf(true, false)) {
            val steps = ListenChoice.steps(phone.copy(mode = Mode.OFFLINE, networkUp = net, geminiReady = true, geminiConsent = true, onlineEngine = OnlineEngine.GEMINI))
            assertEquals(listOf(Step.VOSK, Step.ON_DEVICE), steps)
            assertFalse(Step.GOOGLE_ONLINE in steps); assertFalse(Step.GEMINI in steps)
        }
        val none = Facts(mode = Mode.OFFLINE)
        assertTrue(ListenChoice.steps(none).isEmpty())
        assertEquals(ListenChoice.NO_OFFLINE, ListenChoice.emptyMessage(none))
        assertNull(ListenChoice.offlineNote(none))
    }

    @Test fun languageSupportDecidesWhichOfflineEnginesExist() {
        // Hindi has no downloaded model: only the phone's own recogniser is the offline fallback
        assertEquals(listOf(Step.GOOGLE_ONLINE, Step.ON_DEVICE), ListenChoice.steps(phone.copy(voskInstalled = false)))
        // an old phone (Android 12 or older) has no on-device recogniser
        assertEquals(listOf(Step.GOOGLE_ONLINE, Step.VOSK), ListenChoice.steps(phone.copy(onDeviceAvailable = false)))
        assertEquals(listOf(Step.GOOGLE_ONLINE), ListenChoice.steps(Facts()))
    }

    @Test fun noSpeechServiceGivesAnEmptyPlanOnlyWhenNothingElseExists() {
        assertTrue(ListenChoice.steps(Facts(systemAvailable = false)).isEmpty())
        assertEquals(listOf(Step.VOSK), ListenChoice.steps(Facts(systemAvailable = false, voskInstalled = true)))
        assertEquals(ListenChoice.emptyMessage(Facts(systemAvailable = false)), com.travelmate.app.logic.SpeechPlan.NO_SERVICE)
    }

    @Test fun geminiIsUsedOnlyWhenChosenReadyAndAccepted() {
        val g = phone.copy(onlineEngine = OnlineEngine.GEMINI, geminiReady = true, geminiConsent = true)
        assertEquals(listOf(Step.GEMINI, Step.GOOGLE_ONLINE, Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(g))
        assertEquals(listOf(Step.GEMINI, Step.GOOGLE_ONLINE, Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(g.copy(mode = Mode.ONLINE)))
        // no key, or the notice was never accepted: never Gemini
        assertFalse(Step.GEMINI in ListenChoice.steps(g.copy(geminiReady = false)))
        assertFalse(Step.GEMINI in ListenChoice.steps(g.copy(geminiConsent = false)))
        // no internet: Gemini is skipped
        assertFalse(Step.GEMINI in ListenChoice.steps(g.copy(networkUp = false)))
    }

    @Test fun autoEscalatesToGeminiOnlyAfterTwoEmptyResultsAndOnlyIfAsked() {
        val base = phone.copy(geminiReady = true, geminiConsent = true)
        assertEquals(Step.GOOGLE_ONLINE, ListenChoice.steps(base.copy(helpWithGemini = true, googleMisses = 1)).first())
        assertEquals(Step.GEMINI, ListenChoice.steps(base.copy(helpWithGemini = true, googleMisses = 2)).first())
        assertEquals("not asked for: stays on Google", Step.GOOGLE_ONLINE, ListenChoice.steps(base.copy(helpWithGemini = false, googleMisses = 5)).first())
        assertEquals(Step.GOOGLE_ONLINE, ListenChoice.steps(base.copy(helpWithGemini = true, googleMisses = 5, geminiConsent = false)).first())
    }

    @Test fun clearerListeningWhisperKeepsItsPlaceInAutoAndOffline() {
        assertEquals(listOf(Step.WHISPER, Step.GOOGLE_ONLINE, Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(phone.copy(whisperReady = true)))
        assertEquals(listOf(Step.WHISPER, Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(phone.copy(whisperReady = true, mode = Mode.OFFLINE)))
        assertFalse("Online mode is explicit", Step.WHISPER in ListenChoice.steps(phone.copy(whisperReady = true, mode = Mode.ONLINE)))
        assertEquals(listOf(Step.WHISPER, Step.VOSK, Step.ON_DEVICE), ListenChoice.steps(phone.copy(whisperReady = true, networkUp = false)))
    }

    @Test fun misssCounterResetsOnTextAndCountsEmptyResults() {
        val m = ListenMisses()
        m.heard(false); m.heard(false); assertEquals(2, m.count)
        m.heard(true); assertEquals(0, m.count)
        m.heard(false); m.reset(); assertEquals(0, m.count)
    }

    @Test fun storedModeValues() {
        assertEquals(Mode.AUTO, Mode.fromPref(null)); assertEquals(Mode.AUTO, Mode.fromPref("auto"))
        assertEquals("the old 'phone service' value now means Online", Mode.ONLINE, Mode.fromPref("system"))
        assertEquals(Mode.OFFLINE, Mode.fromPref("offline"))
    }

    @Test fun noticeIsShownOnlyOnce() {
        assertTrue(ListenChoice.noticeNeeded(alreadyAccepted = false))
        assertFalse(ListenChoice.noticeNeeded(alreadyAccepted = true))
    }

    @Test fun namesAreThePlainWordsOnScreen() {
        assertEquals("Online (Google)", ListenChoice.name(Step.GOOGLE_ONLINE))
        assertEquals("Online (Gemini)", ListenChoice.name(Step.GEMINI))
        assertEquals("On this phone", ListenChoice.name(Step.ON_DEVICE))
        assertEquals("On this phone, works offline", ListenChoice.name(Step.VOSK))
        for (s in Step.entries) assertEquals(s, ListenChoice.fromKey(ListenChoice.key(s)))
    }
}
