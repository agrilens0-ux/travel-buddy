package com.travelmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.ClaudeClient
import com.travelmate.app.ai.Effort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Talks to the REAL Anthropic service with a deliberately invalid key. No money is involved: the
 * service must refuse it, and the app must turn that into a clear message. This proves the network
 * path, TLS, request headers and error parsing work against the real service.
 */
@RunWith(AndroidJUnit4::class)
class RealServiceTest {
    private val fakeKey = "sk-ant-api03-" + "INVALIDKEY".repeat(8)

    private fun rejected(model: String) {
        try {
            runBlocking { ClaudeClient().ask(fakeKey, model, "Reply OK.", "Hello", 50, Effort.LOW) }
            fail("an invalid key must never succeed")
        } catch (e: AiException) {
            println("REAL SERVICE ($model): ${e.message}")
            assertTrue("unexpected message: ${e.message}", e.message!!.contains("API key was rejected"))
            assertFalse(e.message!!.contains("INVALIDKEY"))
        }
    }

    @Test fun opusRejectsInvalidKeyCleanly() = rejected("claude-opus-5-5")
    @Test fun haikuRejectsInvalidKeyCleanly() = rejected("claude-haiku-5-5")
}
