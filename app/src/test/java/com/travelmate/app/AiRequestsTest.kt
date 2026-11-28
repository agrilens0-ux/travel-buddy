package com.travelmate.app

import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.ClaudeBackend
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.GeminiBackend
import com.travelmate.app.ai.GuidePhoto
import com.travelmate.app.ai.Http
import com.travelmate.app.ai.OpenAiBackend
import com.travelmate.app.logic.CameraSummary
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Requests are built and replies parsed from fixtures. No network, no real key. */
class AiRequestsTest {
    private fun fail(status: Int, body: String) = Http.failure(Http.Response(status, body)).message.orEmpty()

    @Test fun geminiUrlUsesModelsPathAndNoKey() {
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent",
            GeminiBackend.url("https://generativelanguage.googleapis.com/v1beta/", "gemini-flash-latest"))
        assertEquals("https://x/v1beta/models/gemini-3.8-flash:generateContent", GeminiBackend.url("https://x/v1beta", "models/gemini-3.8-flash"))
        assertFalse("?key=" in GeminiBackend.url("https://x/v1beta", "m"))
    }

    @Test fun geminiBodyShape() {
        val j = JSONObject(GeminiBackend.body("SYS", "hello", null, 200, noThinking = true))
        assertEquals("SYS", j.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        val c = j.getJSONArray("contents").getJSONObject(0)
        assertEquals("user", c.getString("role"))
        assertEquals("hello", c.getJSONArray("parts").getJSONObject(0).getString("text"))
        val g = j.getJSONObject("generationConfig")
        assertEquals(200, g.getInt("maxOutputTokens"))
        assertEquals(0, g.getJSONObject("thinkingConfig").getInt("thinkingBudget"))
    }

    @Test fun geminiBodyLeavesRoomForThinkingAndAddsImage() {
        val j = JSONObject(GeminiBackend.body("S", "u", byteArrayOf(1, 2, 3), 16, noThinking = false))
        assertTrue(j.getJSONObject("generationConfig").getInt("maxOutputTokens") >= 1024)
        assertFalse(j.getJSONObject("generationConfig").has("thinkingConfig"))
        val img = j.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(1).getJSONObject("inline_data")
        assertEquals("image/jpeg", img.getString("mime_type")); assertEquals("AQID", img.getString("data"))
    }

    @Test fun thinkingOffOnlyFor25() {
        assertTrue(GeminiBackend.canSkipThinking("gemini-2.5-flash", true, Effort.LOW))
        assertFalse(GeminiBackend.canSkipThinking("gemini-2.5-pro", true, Effort.LOW))
        assertFalse(GeminiBackend.canSkipThinking("gemini-flash-latest", true, Effort.LOW))
        assertFalse(GeminiBackend.canSkipThinking("gemini-3.8-flash", true, Effort.LOW))
        assertFalse(GeminiBackend.canSkipThinking("gemini-2.5-flash", false, Effort.MEDIUM))
    }

    @Test fun geminiParsesSuccess() {
        val r = GeminiBackend("x").parse("""{"candidates":[{"content":{"role":"model","parts":[{"text":"OK"}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":5,"candidatesTokenCount":1,"thoughtsTokenCount":3}}""")
        assertEquals("OK", r.text); assertEquals(5L, r.inputTokens); assertEquals(4L, r.outputTokens); assertFalse(r.refused)
    }

    @Test fun geminiParsesBlockedAndEmpty() {
        val b = GeminiBackend("x").parse("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        assertTrue(b.refused); assertEquals("", b.text)
        val s = GeminiBackend("x").parse("""{"candidates":[{"finishReason":"SAFETY"}]}""")
        assertTrue(s.refused)
        try { GeminiBackend("x").parse("not json"); fail("should throw") } catch (e: AiException) { assertTrue(e.message!!.contains("could not read")) }
    }

    @Test fun geminiErrorMessages() {
        val bad = fail(400, """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}""")
        assertTrue(bad, bad.contains("key is not valid"))
        val quota = fail(429, """{"error":{"code":429,"message":"You exceeded your current quota","status":"RESOURCE_EXHAUSTED"}}""")
        assertTrue(quota, quota.contains("Quota used up")); assertTrue(quota.contains("exceeded your current quota"))
        val nf = fail(404, """{"error":{"code":404,"message":"models/gemini-1.5-flash is not found for API version v1beta","status":"NOT_FOUND"}}""")
        assertTrue(nf, nf.contains("Model not found")); assertTrue(nf.contains("gemini-1.5-flash"))
        val denied = fail(403, """{"error":{"code":403,"message":"Your project has been denied access.","status":"PERMISSION_DENIED"}}""")
        assertTrue(denied, denied.contains("permission denied"))
        val region = fail(400, """{"error":{"code":400,"message":"User location is not supported for the API use.","status":"FAILED_PRECONDITION"}}""")
        assertTrue(region, region.contains("region"))
        assertTrue(fail(503, """{"error":{"status":"UNAVAILABLE"}}""").contains("trouble"))
        assertTrue(fail(401, "").contains("rejected"))
    }

    @Test fun errorMessagesNeverEchoAKey() {
        val m = fail(400, """{"error":{"message":"bad request for AIzaSyA1234567890abcdefghijkLMN here"}}""")
        assertFalse(m, m.contains("AIzaSyA1234567890"))
    }

    @Test fun openAiAndClaudeErrorsAndParsing() {
        assertTrue(fail(401, """{"error":{"message":"Incorrect API key provided: sk-abc","type":"invalid_request_error","code":"invalid_api_key"}}""").contains("key is not valid"))
        assertTrue(fail(401, """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""").contains("key is not valid"))
        val o = OpenAiBackend("https://x", true).parse("""{"choices":[{"message":{"content":"Hi"},"finish_reason":"stop"}],"usage":{"prompt_tokens":3,"completion_tokens":2}}""")
        assertEquals("Hi", o.text); assertEquals(3L, o.inputTokens)
        val c = ClaudeBackend.parseMessage("""{"content":[{"type":"text","text":"Hello"}],"stop_reason":"end_turn","usage":{"input_tokens":7,"output_tokens":2}}""")
        assertEquals("Hello", c.text); assertEquals(7L, c.inputTokens); assertFalse(c.refused)
        assertTrue(ClaudeBackend.parseMessage("""{"content":[],"stop_reason":"refusal"}""").refused)
    }

    @Test fun claudeImageBody() {
        val j = JSONObject(ClaudeBackend.imageBody("claude-haiku-5-5", "S", "What is this?", byteArrayOf(1, 2, 3), 500))
        assertEquals(500, j.getInt("max_tokens"))
        val parts = j.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("image", parts.getJSONObject(0).getString("type"))
        assertEquals("AQID", parts.getJSONObject(0).getJSONObject("source").getString("data"))
        assertEquals("What is this?", parts.getJSONObject(1).getString("text"))
    }

    // ---- Guide photo ----
    @Test fun photoSizing() {
        assertEquals(1280 to 960, GuidePhoto.targetSize(4000, 3000))
        assertEquals(960 to 1280, GuidePhoto.targetSize(3000, 4000))
        assertEquals(800 to 600, GuidePhoto.targetSize(800, 600))
        assertEquals(1, GuidePhoto.sampleSize(1000, 800))
        assertEquals(2, GuidePhoto.sampleSize(2600, 2000))
        assertEquals(4, GuidePhoto.sampleSize(5200, 4000))
    }

    @Test fun photoTexts() {
        assertTrue(GuidePhoto.question("").startsWith("What is this"))
        assertTrue(GuidePhoto.question("Rome, Italy").contains("Rome, Italy"))
        assertTrue(GuidePhoto.offlineText(emptyList()).contains("No readable text"))
        val t = GuidePhoto.offlineText(listOf(" Colosseo ", "", "Ingresso"))
        assertTrue(t.contains("Colosseo\nIngresso")); assertTrue(t.contains("cannot recognise what"))
        assertTrue(GuidePhoto.sendNotice("Gemini (Google)").contains("uploaded to Gemini (Google)"))
        assertTrue(GuidePhoto.SYSTEM.contains("History") && GuidePhoto.SYSTEM.contains("Visiting tips"))
    }

    // ---- Camera summary ----
    @Test fun cameraSummaryJoinsAndChunks() {
        assertEquals("a\nb", CameraSummary.joinOriginal(listOf(" a ", "", "b")))
        assertEquals(listOf("one\ntwo"), CameraSummary.chunks(listOf("one", "two"), 100))
        assertEquals(listOf("aaaa", "bbbb"), CameraSummary.chunks(listOf("aaaa", "bbbb"), 6))
        assertEquals(listOf("abc", "def", "g"), CameraSummary.chunks(listOf("abcdefg"), 3))
        assertTrue(CameraSummary.chunks(emptyList()).isEmpty())
        assertEquals("X\nY", CameraSummary.joinTranslated(listOf("X ", "", "Y")))
    }
}
