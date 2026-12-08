package com.travelmate.app

import com.travelmate.app.data.ConvKind
import com.travelmate.app.data.ConvLine
import com.travelmate.app.data.ConversationStore
import com.travelmate.app.logic.AutoGain
import com.travelmate.app.logic.BestResult
import com.travelmate.app.logic.ConvSummary
import com.travelmate.app.logic.SpeechRetry
import com.travelmate.app.logic.SpeechTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ListenLogicTest {
    @Test fun bestResultPicksHighestConfidence() {
        assertEquals("two", BestResult.pick(listOf("one", "two", "three"), floatArrayOf(0.2f, 0.9f, 0.5f)))
    }

    @Test fun bestResultFallsBackToFirstWhenScoresUnknown() {
        assertEquals("one", BestResult.pick(listOf("one", "two"), null))
        assertEquals("one", BestResult.pick(listOf("one", "two"), floatArrayOf(-1f, -1f)))
        assertEquals("one", BestResult.pick(listOf("one", "two"), floatArrayOf(0.5f)))          // wrong size: ignored
    }

    @Test fun bestResultSkipsBlanksAndHandlesEmpty() {
        assertEquals("real", BestResult.pick(listOf("  ", "real"), floatArrayOf(0.9f, 0.1f)))
        assertEquals("real", BestResult.pick(listOf("", " real "), null))
        assertNull(BestResult.pick(listOf("", " "), null))
        assertNull(BestResult.pick(null, null))
    }

    @Test fun retryOnlyWhenNothingWasHeardAndTriesRemain() {
        assertTrue(SpeechRetry.shouldRetry(true, false, 0))
        assertTrue(SpeechRetry.shouldRetry(true, false, SpeechRetry.MAX_RETRIES - 1))
        assertFalse(SpeechRetry.shouldRetry(true, false, SpeechRetry.MAX_RETRIES))
        assertFalse(SpeechRetry.shouldRetry(true, true, 0))             // something was heard: use it
        assertFalse(SpeechRetry.shouldRetry(false, false, 0))           // a real error (network, busy) is not a retry case
    }

    @Test fun patienceValuesAreLongerThanTheOldOnes() {
        assertTrue(SpeechTuning.COMPLETE_SILENCE_MS > 1_800L)
        assertTrue(SpeechTuning.OFFLINE_END_PAUSE_MS > 1_100L)
        assertTrue(SpeechTuning.MAX_RESULTS > 1)
        assertTrue(SpeechRetry.CATCH_FAIL.startsWith("I did not catch that"))
    }

    @Test fun autoGainLiftsQuietSpeech() {
        val g = AutoGain()
        var buf = ShortArray(100) { if (it % 2 == 0) 800 else -800 }
        repeat(60) { buf = ShortArray(100) { i -> if (i % 2 == 0) 800 else -800 }; g.apply(buf, buf.size) }
        assertTrue("gain should rise for a quiet voice, was ${g.gain}", g.gain > 4f)
        assertTrue(buf.maxOf { it.toInt() } > 4_000)
    }

    @Test fun autoGainLeavesSilenceAndLoudSpeechAlone() {
        val quiet = AutoGain()
        val silence = ShortArray(100) { (it % 3 - 1).toShort() }
        quiet.apply(silence, silence.size)
        assertEquals(1f, quiet.gain, 0.0001f)
        val loud = AutoGain()
        val buf = ShortArray(100) { if (it % 2 == 0) 20_000 else -20_000 }
        loud.apply(buf, buf.size)
        assertEquals(1f, loud.gain, 0.0001f)
        assertEquals(20_000, buf[0].toInt())
    }

    @Test fun autoGainDropsAtOnceAndNeverClips() {
        val g = AutoGain()
        repeat(60) { val b = ShortArray(100) { i -> if (i % 2 == 0) 800 else -800 }; g.apply(b, b.size) }
        val shout = ShortArray(100) { if (it % 2 == 0) 30_000 else -30_000 }
        g.apply(shout, shout.size)
        assertEquals(1f, g.gain, 0.0001f)
        assertTrue(shout.all { it in -32768..32767 })
    }

    @Test fun chatHasItsOwnHistoryAndSummary() {
        val f = File.createTempFile("conv", ".json"); f.deleteOnExit()
        val s = ConversationStore(f)
        s.add(ConvKind.CHAT, "es", listOf(ConvLine(true, "Hello", "Hola", 1), ConvLine(false, "Adiós", "Goodbye", 2)), now = 5)
        s.add(ConvKind.TALK, "es", listOf(ConvLine(false, "a", "b", 3)), now = 6)
        assertEquals(1, s.list(ConvKind.CHAT).size)
        assertEquals(1, s.list(ConvKind.TALK).size)
        assertEquals(0, s.list(ConvKind.SPEAK).size)
        val c = s.list(ConvKind.CHAT).single()
        assertEquals("Type conversation, Spanish, T5", ConvSummary.title(ConvKind.CHAT, "Spanish", c.endedAt) { "T$it" })
        assertTrue(ConvSummary.offline(c, "Spanish") { "T$it" }.contains("(them 1, you 1)"))
        s.clear(ConvKind.CHAT)
        assertEquals(0, s.list(ConvKind.CHAT).size)
        assertEquals(1, s.list(ConvKind.TALK).size)
    }
}
