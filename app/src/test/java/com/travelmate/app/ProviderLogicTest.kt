package com.travelmate.app

import com.travelmate.app.ai.AiGateway
import com.travelmate.app.ai.Kind
import com.travelmate.app.ai.ModelPicker
import com.travelmate.app.ai.Provider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderLogicTest {
    @Test fun keyShapeChecks() {
        assertTrue(Provider.CLAUDE.looksLikeKey("sk-ant-api03-abcdefghijklmnop"))
        assertFalse(Provider.CLAUDE.looksLikeKey("sk-proj-abcdefghijklmnop"))
        assertTrue(Provider.OPENAI.looksLikeKey("sk-proj-abcdefghijklmnop"))
        assertTrue(Provider.GEMINI.looksLikeKey("AIzaSyA1234567890abcdefghijk"))
        assertFalse(Provider.GEMINI.looksLikeKey("sk-proj-abcdefghijklmnop"))
        assertTrue(Provider.CUSTOM.looksLikeKey("anything-long-enough"))
        assertFalse("too short", Provider.CUSTOM.looksLikeKey("short"))
        assertFalse("spaces mean a bad paste", Provider.OPENAI.looksLikeKey("sk-proj-abc def ghijklmnop"))
    }

    @Test fun onlyHttpsAddressesAreAccepted() {
        assertTrue(Provider.CUSTOM.validBase("https://api.groq.com/openai/v1"))
        assertTrue(Provider.CUSTOM.validBase("https://api.deepseek.com/v1/"))
        assertFalse("plain http would expose the key", Provider.CUSTOM.validBase("http://api.example.com/v1"))
        assertFalse(Provider.CUSTOM.validBase("api.example.com"))
        assertFalse(Provider.CUSTOM.validBase(""))
        assertFalse(Provider.CUSTOM.validBase("https://has space.com"))
        assertTrue("a server on this phone is allowed for tests", Provider.CUSTOM.validBase("http://127.0.0.1:8080"))
    }

    @Test fun providerFromSavedId() {
        assertEquals(Provider.GEMINI, Provider.fromId("gemini"))
        assertEquals(Provider.CLAUDE, Provider.fromId(null))
        assertEquals(Provider.CLAUDE, Provider.fromId("nonsense"))
        assertEquals(4, Provider.entries.size)
    }

    @Test fun openAiModelsAreFilteredToChatModels() {
        val ids = listOf("gpt-4o", "gpt-5-mini", "gpt-5", "text-embedding-3-small", "whisper-1", "dall-e-3", "gpt-4o-realtime-preview", "o3-mini", "tts-1", "gpt-4o-audio-preview", "babbage-002")
        val chat = ModelPicker.chatModels(Provider.OPENAI, ids)
        assertTrue("gpt-5-mini" in chat && "gpt-4o" in chat && "o3-mini" in chat)
        assertFalse(chat.any { "embed" in it || "whisper" in it || "dall" in it || "realtime" in it || "tts" in it || "audio" in it || "babbage" in it })
    }

    @Test fun cheapDefaultsAreChosen() {
        assertEquals("gpt-5-mini", ModelPicker.pickCheap(Provider.OPENAI, listOf("gpt-5", "gpt-5-mini", "gpt-4o-mini", "gpt-4o")))
        assertEquals("gemini-2.5-flash", ModelPicker.pickCheap(Provider.GEMINI, listOf("models/gemini-2.5-pro", "models/gemini-2.5-flash", "models/gemini-2.5-flash-lite", "models/embedding-001")))
        assertEquals("claude-haiku-5-5", ModelPicker.pickCheap(Provider.CLAUDE, listOf("claude-opus-5-5", "claude-haiku-5-5", "claude-sonnet-5-5")))
        assertNull("a custom service has no known default", ModelPicker.pickCheap(Provider.CUSTOM, listOf("whatever")))
        assertNull(ModelPicker.pickCheap(Provider.OPENAI, emptyList()))
    }

    @Test fun geminiListStripsThePrefixAndKeepsChatModels() {
        val chat = ModelPicker.chatModels(Provider.GEMINI, listOf("models/gemini-2.5-flash", "models/embedding-001", "models/imagen-3", "models/gemma-3-27b-it", "models/aqa"))
        assertEquals(setOf("gemini-2.5-flash", "gemma-3-27b-it"), chat.toSet())
    }

    @Test fun reasoningModelsAreRecognised() {
        assertTrue(ModelPicker.isReasoning(Provider.OPENAI, "gpt-5-mini"))
        assertTrue(ModelPicker.isReasoning(Provider.OPENAI, "o3-mini"))
        assertFalse(ModelPicker.isReasoning(Provider.OPENAI, "gpt-4o"))
        assertTrue(ModelPicker.isReasoning(Provider.GEMINI, "gemini-2.5-flash"))
        assertFalse(ModelPicker.isReasoning(Provider.CUSTOM, "gpt-5-mini"))
    }

    @Test fun economyCapsAreSmallerThanTheNormalOnes() {
        assertEquals(1500L, AiGateway.economyCap(Kind.GUIDE))
        assertTrue(AiGateway.economyCap(Kind.PLAN) < 12_000L)
        assertTrue(AiGateway.economyCap(Kind.TEST) <= 64L)
    }

    @Test fun cacheKeyChangesWithAnythingThatChangesTheAnswer() {
        val base = AiGateway.hash(Provider.OPENAI, "m1", "sys", "question")
        assertEquals(base, AiGateway.hash(Provider.OPENAI, "m1", "sys", "question"))
        assertFalse(base == AiGateway.hash(Provider.GEMINI, "m1", "sys", "question"))
        assertFalse(base == AiGateway.hash(Provider.OPENAI, "m2", "sys", "question"))
        assertFalse(base == AiGateway.hash(Provider.OPENAI, "m1", "sys2", "question"))
        assertFalse(base == AiGateway.hash(Provider.OPENAI, "m1", "sys", "question "))
        assertEquals(64, base.length)
    }
}
