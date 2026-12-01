package com.travelmate.app

import com.travelmate.app.lang.CameraTranslator
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.Http
import com.travelmate.app.speech.WhisperModels
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests for the Translate and AI audit (final quality phase). */
class TranslateAuditTest {
    @Test fun liveScanNeverUsesTheOnlineEngine() {
        assertFalse(CameraTranslator.usesOnlineEngine(live = true, hasContext = true))
        assertFalse(CameraTranslator.usesOnlineEngine(live = false, hasContext = false))
        assertTrue(CameraTranslator.usesOnlineEngine(live = false, hasContext = true))
    }

    @Test fun aKeyWithANewlineGivesAPlainMessageNotACrash() {
        try { Http.call("POST", "http://127.0.0.1:9/x", mapOf("Authorization" to "Bearer abc\ndef"), "{}"); fail("expected AiException") }
        catch (e: AiException) { assertTrue(e.message!!.contains("not allowed")) }
    }

    @Test fun aRedirectIsNotFollowedSoTheKeyStaysWithTheChosenAddress() {
        val other = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
        val first = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
        val hits = java.util.concurrent.atomic.AtomicInteger()
        val t1 = Thread { runCatching { while (true) { other.accept().use { hits.incrementAndGet() } } } }.apply { isDaemon = true; start() }
        val t2 = Thread {
            runCatching {
                while (true) first.accept().use { c ->
                    c.getInputStream().read(ByteArray(2048))
                    val nl = "" + 13.toChar() + 10.toChar()
                    c.getOutputStream().write(("HTTP/1.1 302 Found" + nl + "Location: http://127.0.0.1:${other.localPort}/steal" + nl + "Content-Length: 0" + nl + "Connection: close" + nl + nl).toByteArray())
                }
            }
        }.apply { isDaemon = true; start() }
        try {
            val r = Http.call("GET", "http://127.0.0.1:${first.localPort}/v1/models", mapOf("Authorization" to "Bearer secret"))
            assertEquals(302, r.status); assertEquals(0, hits.get())
        } finally { runCatching { first.close() }; runCatching { other.close() }; t1.interrupt(); t2.interrupt() }
    }

    @Test fun crashReportsNeverHoldAnApiKey() {
        val err = IllegalArgumentException("Illegal header: Bearer sk-ant-api03-ABCDEFGHIJKLMN\nx; key AIzaSyA1234567890abcdefg gsk_abcdefghijklmnop")
        val text = com.travelmate.app.diag.CrashLog.format("1.0", "main", err, 0L)
        assertFalse(text.contains("ABCDEFGHIJKLMN")); assertFalse(text.contains("AIzaSyA1234567890")); assertFalse(text.contains("gsk_abcdefgh"))
        assertTrue(text.contains("Travel Buddy crash report"))
    }

    @Test fun nativeLibraryHashCheckBeforeLoad() {
        val f = java.io.File.createTempFile("lib", ".so"); f.writeBytes("hello".toByteArray())
        try {
            assertTrue(com.travelmate.app.speech.WhisperNative.sha256Matches(f, "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"))
            f.writeBytes("hellO".toByteArray())
            assertFalse(com.travelmate.app.speech.WhisperNative.sha256Matches(f, "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"))
            assertFalse(com.travelmate.app.speech.WhisperNative.sha256Matches(java.io.File("/no/such/file"), "00"))
        } finally { f.delete() }
    }

    @Test fun conversationSummariesAreNeverKeptInTheAnswerCache() {
        assertFalse(com.travelmate.app.ai.Kind.CONVERSATION.saved)
        assertFalse(com.travelmate.app.ai.Kind.TRANSLATE.saved); assertFalse(com.travelmate.app.ai.Kind.TEST.saved)
        assertTrue(com.travelmate.app.ai.Kind.GUIDE.saved); assertTrue(com.travelmate.app.ai.Kind.INSIGHT.saved)
        assertEquals(1200L, com.travelmate.app.ai.AiGateway.economyCap(com.travelmate.app.ai.Kind.CONVERSATION))
    }

    @Test fun aFullSizePartThatFailedItsChecksumIsNotResumed() {
        assertTrue(WhisperModels.resumable(0, 100)); assertTrue(WhisperModels.resumable(99, 100))
        assertFalse(WhisperModels.resumable(100, 100)); assertFalse(WhisperModels.resumable(101, 100))
    }
}
