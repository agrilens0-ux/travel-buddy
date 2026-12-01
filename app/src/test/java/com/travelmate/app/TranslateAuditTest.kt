package com.travelmate.app

import com.travelmate.app.lang.CameraTranslator
import com.sun.net.httpserver.HttpServer
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.Http
import com.travelmate.app.speech.WhisperModels
import java.net.InetSocketAddress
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
        try { Http.call("POST", "http://127.0.0.1:9/x", mapOf("Authorization" to "Bearer abc
def"), "{}"); fail("expected AiException") }
        catch (e: AiException) { assertTrue(e.message!!.contains("not allowed")) }
    }

    @Test fun aRedirectIsNotFollowedSoTheKeyStaysWithTheChosenAddress() {
        val seen = java.util.concurrent.atomic.AtomicInteger()
        val other = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { createContext("/") { ex -> seen.incrementAndGet(); ex.sendResponseHeaders(200, -1); ex.close() }; start() }
        val first = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { ex -> ex.responseHeaders.add("Location", "http://127.0.0.1:${other.address.port}/steal"); ex.sendResponseHeaders(302, -1); ex.close() }; start()
        }
        try {
            val r = Http.call("GET", "http://127.0.0.1:${first.address.port}/v1/models", mapOf("Authorization" to "Bearer secret"))
            assertEquals(302, r.status); assertEquals(0, seen.get())
        } finally { first.stop(0); other.stop(0) }
    }

    @Test fun aFullSizePartThatFailedItsChecksumIsNotResumed() {
        assertTrue(WhisperModels.resumable(0, 100)); assertTrue(WhisperModels.resumable(99, 100))
        assertFalse(WhisperModels.resumable(100, 100)); assertFalse(WhisperModels.resumable(101, 100))
    }
}
