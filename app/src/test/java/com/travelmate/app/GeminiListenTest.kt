package com.travelmate.app

import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.GeminiBackend
import com.travelmate.app.ai.GeminiListen
import com.travelmate.app.ai.Http
import com.travelmate.app.ai.OpenAiBackend
import com.travelmate.app.ai.ClaudeBackend
import com.travelmate.app.ai.ClaudeClient
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Gemini listening: WAV, request body, reply parsing, errors, and a fake local server. No real key or network. */
class GeminiListenTest {
    private fun le16(b: ByteArray, at: Int) = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)
    private fun le32(b: ByteArray, at: Int) = le16(b, at) or (le16(b, at + 2) shl 16)

    @Test fun wavHeaderIsA16kMono16BitPcmFile() {
        val pcm = shortArrayOf(1, -2, 300, Short.MIN_VALUE, Short.MAX_VALUE)
        val w = GeminiListen.wav(pcm)
        assertEquals(44 + 10, w.size)
        assertEquals("RIFF", String(w, 0, 4)); assertEquals("WAVE", String(w, 8, 4)); assertEquals("fmt ", String(w, 12, 4)); assertEquals("data", String(w, 36, 4))
        assertEquals(36 + 10, le32(w, 4)); assertEquals(16, le32(w, 16)); assertEquals(1, le16(w, 20)); assertEquals(1, le16(w, 22))
        assertEquals(16_000, le32(w, 24)); assertEquals(32_000, le32(w, 28)); assertEquals(2, le16(w, 32)); assertEquals(16, le16(w, 34))
        assertEquals(10, le32(w, 40))
        assertEquals(1, le16(w, 44)); assertEquals(0xFFFE, le16(w, 46)); assertEquals(300, le16(w, 48))
        assertEquals(Short.MIN_VALUE.toInt() and 0xFFFF, le16(w, 50)); assertEquals(Short.MAX_VALUE.toInt(), le16(w, 52))
        assertEquals(44, GeminiListen.wav(ShortArray(0)).size)
    }

    @Test fun requestBodyHasPromptAndInlineAudio() {
        val wav = GeminiListen.wav(shortArrayOf(1, 2, 3))
        val j = JSONObject(GeminiBackend.body(GeminiListen.SYSTEM, GeminiListen.prompt("hi", "Hindi"), null, 400, noThinking = true, wav = wav))
        assertEquals(GeminiListen.SYSTEM, j.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        val parts = j.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals(2, parts.length())
        assertTrue(parts.getJSONObject(0).getString("text").contains("Hindi"))
        val audio = parts.getJSONObject(1).getJSONObject("inline_data")
        assertEquals("audio/wav", audio.getString("mime_type"))
        assertEquals(java.util.Base64.getEncoder().encodeToString(wav), audio.getString("data"))
        val g = j.getJSONObject("generationConfig")
        assertEquals(0, g.getInt("temperature")); assertEquals(400, g.getInt("maxOutputTokens"))
        // a normal text request is unchanged: no temperature, one part
        val t = JSONObject(GeminiBackend.body("S", "u", null, 200, noThinking = false))
        assertFalse(t.getJSONObject("generationConfig").has("temperature"))
        assertEquals(1, t.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").length())
    }

    @Test fun promptNamesTheLanguageAndTheScript() {
        val hi = GeminiListen.prompt("hi", "Hindi")
        assertTrue(hi.contains("Hindi (code hi)")); assertTrue(hi.contains("Devanagari")); assertTrue(hi.contains("English words in English letters"))
        assertTrue(GeminiListen.prompt("en", "English").contains("English (code en)"))
        assertTrue(GeminiListen.prompt("ar", "Arabic").contains("usual script"))
        assertTrue(GeminiListen.SYSTEM.contains("no translation")); assertTrue(GeminiListen.SYSTEM.contains(GeminiListen.NO_SPEECH))
    }

    @Test fun replyIsCleanedToPlainText() {
        assertEquals("where is the station", GeminiListen.clean("  where is the station \n"))
        assertEquals("मुझे पानी चाहिए", GeminiListen.clean("\"मुझे पानी चाहिए\""))
        assertEquals("hello there", GeminiListen.clean("```\nhello there\n```"))
        assertEquals("", GeminiListen.clean("NO_SPEECH")); assertEquals("", GeminiListen.clean("no speech")); assertEquals("", GeminiListen.clean("  "))
    }

    @Test fun replyParsingUsesTheNormalGeminiParser() {
        val r = GeminiBackend("x").parse("""{"candidates":[{"content":{"parts":[{"text":"Good morning"}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":40,"candidatesTokenCount":3}}""")
        assertEquals("Good morning", GeminiListen.clean(r.text)); assertEquals(40L, r.inputTokens)
    }

    @Test fun errorsAreMappedToPlainWords() {
        fun f(status: Int, body: String) = Http.failure(Http.Response(status, body)).message.orEmpty()
        assertTrue(f(429, """{"error":{"message":"quota","status":"RESOURCE_EXHAUSTED"}}""").contains("Quota used up"))
        assertTrue(f(400, """{"error":{"message":"API key not valid","status":"INVALID_ARGUMENT"}}""").contains("key is not valid"))
        assertTrue(f(503, "").contains("having trouble"))
        assertTrue(GeminiListen.fallbackNote("No internet connection, so far.").startsWith("Gemini listening did not work (No internet connection, so far)"))
        assertTrue(GeminiListen.fallbackNote("x").endsWith("Please speak again."))
    }

    @Test fun tokenEstimateGrowsWithTheClip() {
        assertEquals(32L, GeminiListen.estimateTokens(44))
        assertEquals(10 * 32L + 32L, GeminiListen.estimateTokens(44 + 10 * 32_000))
    }

    @Test fun otherProvidersSayTheyCannotListen() {
        val wav = GeminiListen.wav(ShortArray(10))
        for (b in listOf(OpenAiBackend("http://127.0.0.1:1", official = true), ClaudeBackend(ClaudeClient()))) {
            try { runBlocking { b.askAudio("k", "m", "s", "u", wav, 10) }; fail("should refuse") }
            catch (e: AiException) { assertEquals(GeminiListen.NOT_GEMINI, e.message); assertTrue(e.message!!.contains("Gemini")) }
        }
    }

    @Test fun noticeIsPlainAndMentionsTheKeyAndTheLimit() {
        val n = GeminiListen.notice()
        assertTrue(n.contains("your own key")); assertTrue(n.contains("no server")); assertTrue(n.contains("no copy"))
    }

    // ---- a fake Gemini server on this PC ----
    private fun withServer(status: Int, reply: String, check: (path: String, key: String?, body: String) -> Unit, run: (String) -> Unit) {
        val s = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val t = Thread {
            runCatching {
                s.accept().use { c ->
                    val inp = c.getInputStream().buffered()
                    fun line(): String { val sb = StringBuilder(); while (true) { val ch = inp.read(); if (ch < 0 || ch == '\n'.code) break; if (ch != '\r'.code) sb.append(ch.toChar()) }; return sb.toString() }
                    val path = line().split(" ")[1]
                    var key: String? = null; var len = 0
                    while (true) {
                        val h = line(); if (h.isEmpty()) break
                        val k = h.substringBefore(":").lowercase(); val v = h.substringAfter(":").trim()
                        if (k == "x-goog-api-key") key = v; if (k == "content-length") len = v.toInt()
                    }
                    val body = ByteArray(len).also { var n = 0; while (n < len) { val r = inp.read(it, n, len - n); if (r < 0) break; n += r } }
                    check(path, key, body.toString(Charsets.UTF_8))
                    val b = reply.toByteArray()
                    c.getOutputStream().apply { write("HTTP/1.1 $status X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
                }
            }
        }
        t.start()
        try { run("http://127.0.0.1:${s.localPort}/v1beta") } finally { t.join(3000); s.close() }
    }

    @Test fun fakeServerReceivesTheAudioRequestAndReturnsTheTranscript() {
        var seenPath = ""; var seenKey: String? = null; var seenBody = ""
        withServer(200, """{"candidates":[{"content":{"parts":[{"text":"मुझे स्टेशन जाना है"}]}}],"usageMetadata":{"promptTokenCount":60,"candidatesTokenCount":6}}""",
            { p, k, b -> seenPath = p; seenKey = k; seenBody = b }) { base ->
            val wav = GeminiListen.wav(ShortArray(1600) { (it % 50).toShort() })
            val r = runBlocking { GeminiBackend(base).askAudio("FAKEKEY", "gemini-2.5-flash", GeminiListen.SYSTEM, GeminiListen.prompt("hi", "Hindi"), wav, 400) }
            assertEquals("मुझे स्टेशन जाना है", GeminiListen.clean(r.text)); assertEquals(60L, r.inputTokens)
        }
        assertEquals("/v1beta/models/gemini-2.5-flash:generateContent", seenPath)
        assertEquals("the key goes in the header, never the address", "FAKEKEY", seenKey)
        val j = JSONObject(seenBody)
        assertEquals("audio/wav", j.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(1).getJSONObject("inline_data").getString("mime_type"))
        assertEquals(0, j.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getInt("thinkingBudget"))
    }

    @Test fun fakeServerErrorBecomesAPlainMessage() {
        withServer(429, """{"error":{"code":429,"message":"You exceeded your current quota","status":"RESOURCE_EXHAUSTED"}}""", { _, _, _ -> }) { base ->
            try { runBlocking { GeminiBackend(base).askAudio("K", "gemini-flash-latest", "s", "u", GeminiListen.wav(ShortArray(10)), 400) }; fail("should throw") }
            catch (e: AiException) { assertTrue(e.message, e.message!!.contains("Quota used up")); assertFalse(e.message!!.contains("K\"")) }
        }
    }

    @Test fun unreachableServerFailsFastWithAPlainMessage() {
        try { runBlocking { GeminiBackend("http://127.0.0.1:1/v1beta").askAudio("K", "m", "s", "u", GeminiListen.wav(ShortArray(10)), 400) }; fail("should throw") }
        catch (e: AiException) { assertTrue(e.message!!.contains("No internet")) }
    }
}
