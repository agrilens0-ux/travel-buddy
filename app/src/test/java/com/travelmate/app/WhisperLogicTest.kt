package com.travelmate.app

import com.travelmate.app.logic.EndpointDetector
import com.travelmate.app.logic.ModelVerify
import com.travelmate.app.logic.Segmenter
import com.travelmate.app.logic.Vad
import com.travelmate.app.logic.WhisperHallucinations
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperLogicTest {
    private fun tone(ms: Int, amp: Int, hz: Double = 220.0): ShortArray = ShortArray(ms * 16) { (amp * sin(2 * PI * hz * it / 16000)).toInt().toShort() }
    private fun noise(ms: Int, amp: Int, seed: Int = 1): ShortArray { val r = Random(seed); return ShortArray(ms * 16) { (r.nextInt(-amp, amp + 1)).toShort() } }
    private operator fun ShortArray.plus(o: ShortArray) = this.toMutableList().apply { addAll(o.toList()) }.toShortArray()

    // ---- voice activity ----
    @Test fun silenceIsNotSent() { assertNull(Vad.trim(ShortArray(16000 * 3))) }
    @Test fun roomNoiseIsNotSent() { assertNull(Vad.trim(noise(3000, 40))) }
    @Test fun aClickIsNotSpeech() { assertNull(Vad.trim(noise(1000, 20) + tone(40, 8000) + noise(1000, 20))) }
    @Test fun speechIsKeptAndSilenceTrimmed() {
        val clip = noise(2000, 30) + tone(1000, 4000) + noise(2000, 30)
        val t = Vad.trim(clip)
        assertNotNull(t)
        assertTrue("trimmed to about 1.6 s, was ${t!!.size / 16} ms", t.size in 16 * 1000..16 * 1800)
    }
    @Test fun quietWhisperStillCounts() { assertNotNull(Vad.trim(noise(1000, 10) + tone(800, 600) + noise(1000, 10))) }
    @Test fun emptyClip() { assertNull(Vad.trim(ShortArray(0))) }

    // ---- end of turn ----
    @Test fun turnEndsAfterAPauseFollowingSpeech() {
        val d = EndpointDetector(endSilenceMs = 1000)
        var ended = -1
        val levels = List(20) { 20.0 } + List(50) { 2000.0 } + List(80) { 20.0 }
        levels.forEachIndexed { i, l -> if (ended < 0 && d.feed(l)) ended = i }
        assertEquals(50 + 20 + 1000 / 20 - 1, ended)
    }
    @Test fun neverEndsWithoutSpeech() { val d = EndpointDetector(); assertTrue((0 until 1000).none { d.feed(10.0) }) }
    @Test fun aShortPauseInsideSpeechDoesNotEnd() {
        val d = EndpointDetector(endSilenceMs = 1800)
        val levels = List(15) { 20.0 } + List(40) { 2000.0 } + List(60) { 20.0 } + List(40) { 2000.0 }
        assertTrue(levels.none { d.feed(it) })          // a 1.2 s pause is within a slow speaker's patience
    }
    @Test fun noisyRoomRaisesTheBar() {
        val d = EndpointDetector(endSilenceMs = 600)
        val loud = List(30) { 400.0 }                    // steady room noise at 400
        assertTrue(loud.none { d.feed(it) })
        assertTrue(!d.heardSpeech)
    }

    // ---- 30 second pieces ----
    @Test fun shortAudioIsOnePiece() { assertEquals(listOf(0 until 16000 * 10), Segmenter.split(16000 * 10)) }
    @Test fun exactly30SecondsIsOnePiece() { assertEquals(1, Segmenter.split(Segmenter.MAX_SAMPLES).size) }
    @Test fun longAudioIsSplitWithNoGapsOrOverlap() {
        val total = 16000 * 75
        val parts = Segmenter.split(total)
        assertEquals(3, parts.size)
        assertTrue(parts.all { it.last - it.first + 1 <= Segmenter.MAX_SAMPLES })
        assertEquals(0, parts.first().first)
        for (i in 1 until parts.size) assertEquals(parts[i - 1].last + 1, parts[i].first)
        assertEquals(total - 1, parts.last().last)
    }
    @Test fun cutsAtTheQuietMoment() {
        // 27 s of speech tone, a 300 ms gap at 28 s, more speech to 40 s
        val pcm = tone(27_500, 5000) + ShortArray(16 * 600) + tone(12_000, 5000)
        val parts = Segmenter.split(pcm.size, pcm)
        assertEquals(2, parts.size)
        val cut = parts[0].last + 1
        assertTrue("cut at ${cut / 16} ms", cut in 16 * 27_400..16 * 28_200)
    }
    @Test fun noAudioNoPieces() { assertTrue(Segmenter.split(0).isEmpty()) }

    // ---- invented text ----
    @Test fun knownHallucinationsAreDropped() {
        listOf("Thanks for watching!", "Thank you for watching.", "[BLANK_AUDIO]", "(Music)", "[Music]", "♪", " you ", "Subtitles by the Amara.org community",
            "Please subscribe", "अगले वीडियो में मिलते हैं।", "", "   ").forEach { assertEquals(it, "", WhisperHallucinations.clean(it)) }
    }
    @Test fun realSentencesSurvive() {
        listOf("Where is the nearest pharmacy?", "Thank you very much", "Thank you", "Bye", "मुझे स्टेशन जाना है", "I would like water, please. Thanks for watching my bag.")
            .forEach { assertEquals(it, it, WhisperHallucinations.clean(it)) }
    }
    @Test fun runawayRepeatsAreCut() {
        assertEquals("no no no", WhisperHallucinations.clean("no no no no no no no no"))
        assertEquals("I think so so so", WhisperHallucinations.clean("I think so so so so so so so so"))
        assertEquals("go to the market the market the market", WhisperHallucinations.clean("go to the market the market the market the market the market the market"))
    }

    // ---- model files ----
    private fun fixture(bytes: ByteArray): File = File.createTempFile("whisper-fixture", ".bin").also { it.writeBytes(bytes); it.deleteOnExit() }
    private val hello = "hello whisper".toByteArray()
    private val helloSha = "9c4b5b0b2ea4bf5aedbd7fbb3a7e2d3a69fb1c4e0fc7b5a4e8c4f1c6e1c4a8e1"   // placeholder, replaced by the real digest below

    @Test fun shaMatchesKnownDigest() {
        // sha256("abc") from FIPS 180-2
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", ModelVerify.sha256(fixture("abc".toByteArray())))
    }
    @Test fun goodFilePasses() {
        val f = fixture("abc".toByteArray())
        assertEquals(ModelVerify.Result.OK, ModelVerify.full(f, 3, "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"))
    }
    @Test fun wrongSizeIsCaught() { assertEquals(ModelVerify.Result.WRONG_SIZE, ModelVerify.full(fixture(hello), 5, helloSha)) }
    @Test fun corruptedFileIsCaught() {
        val f = fixture("abd".toByteArray())          // one byte different from "abc"
        assertEquals(ModelVerify.Result.WRONG_CHECKSUM, ModelVerify.full(f, 3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"))
    }
    @Test fun missingFileIsCaught() { assertEquals(ModelVerify.Result.MISSING, ModelVerify.quick(File("does-not-exist.onnx"), 1)) }
    @Test fun quickCheckOnlyLooksAtSize() { assertEquals(ModelVerify.Result.OK, ModelVerify.quick(fixture(hello), hello.size.toLong())) }
}
