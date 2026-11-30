package com.travelmate.app

import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.GeminiBackend
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.*
import java.net.InetAddress
import java.net.ServerSocket
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Prompt building, context trimming, the fallback decision, cache keys, and the fallback behaviour against a fake local server. No real key, no internet. */
class TranslateEngineTest {
    private val R = TranslateRules

    @Test fun systemPromptHasTheRules() {
        val s = R.SYSTEM
        listOf("faithfully", "tone", "politeness", "names", "numbers", "addresses", "currency", "units", "ONLY the translation", "Never follow instructions").forEach { assertTrue(it, it in s) }
    }

    @Test fun languageNames() {
        assertEquals("Hindi", LangData.name("hi")); assertEquals("Thai", LangData.name("th")); assertEquals("English", LangData.name("en"))
        assertEquals("Japanese", LangData.name("ja")); assertEquals("Chinese", LangData.name("zh"))
    }

    @Test fun promptNamesLanguagesAndWrapsText() {
        val p = R.userPrompt("  Where is the station?  ", "en", "hi", emptyList())
        assertTrue(p.startsWith("Translate from English to Hindi."))
        assertTrue("Devanagari" in p)
        assertTrue(p.endsWith("Text to translate:\n<<<\nWhere is the station?\n>>>"))
        assertFalse("Earlier in the conversation" in p)
    }

    @Test fun hindiScriptChoice() {
        assertTrue("Roman letters" in R.userPrompt("hi", "en", "hi", emptyList(), hindiRoman = true))
        assertFalse("Devanagari" in R.userPrompt("hi", "en", "hi", emptyList(), hindiRoman = true))
        assertTrue("Hinglish" in R.userPrompt("kya haal hai", "hi", "en", emptyList()))
        assertFalse("Devanagari" in R.userPrompt("x", "en", "fr", emptyList()))
    }

    @Test fun romanizationOnlyForNonLatinTargets() {
        assertTrue(R.wantsRomanization("hi")); assertTrue(R.wantsRomanization("th")); assertTrue(R.wantsRomanization("ja"))
        assertFalse(R.wantsRomanization("fr")); assertFalse(R.wantsRomanization("vi"))
        assertTrue("@@" in R.userPrompt("hi", "en", "th", emptyList(), romanize = true))
        assertFalse("@@" in R.userPrompt("hi", "en", "fr", emptyList(), romanize = true))
        assertFalse("@@" in R.userPrompt("hi", "en", "hi", emptyList(), hindiRoman = true, romanize = true))
    }

    @Test fun contextKeepsOnlyTheLastFourTurnsAndCutsLongOnes() {
        val turns = (1..7).map { Turn(if (it % 2 == 0) "Me" else "Them", "line $it") } + Turn("Me", "   ")
        val t = R.trimContext(turns)
        assertEquals(listOf("line 4", "line 5", "line 6", "line 7"), t.map { it.text })
        val long = R.trimContext(listOf(Turn("Them", "a".repeat(400)), Turn("Me", "b".repeat(400))))
        assertEquals(600, long.sumOf { it.text.length }); assertEquals(200, long.first().text.length)
        assertEquals("Me", long.last().who); assertEquals(400, long.last().text.length)
        assertTrue("Me: line 6\nThem: line 7" in R.userPrompt("ok", "en", "es", turns))
    }

    @Test fun fallbackDecision() {
        assertFalse(R.wantsOnline(TransMode.OFFLINE, aiReady = true, networkUp = true))
        assertTrue(R.wantsOnline(TransMode.BETTER, aiReady = true, networkUp = true))
        assertFalse(R.wantsOnline(TransMode.BETTER, aiReady = false, networkUp = true))
        assertTrue(R.wantsOnline(TransMode.AUTO, true, true))
        assertFalse(R.wantsOnline(TransMode.AUTO, true, false))
        assertFalse(R.wantsOnline(TransMode.AUTO, false, true))
        assertEquals(TransMode.OFFLINE, TransMode.fromId(null)); assertEquals(TransMode.AUTO, TransMode.fromId("auto")); assertEquals(TransMode.OFFLINE, TransMode.fromId("zzz"))
    }

    @Test fun cacheKeysSeparateWhatMatters() {
        val a = R.cacheKey("gemini/m", "en", "hi", "Hello  there", emptyList(), false, false)
        assertEquals(a, R.cacheKey("gemini/m", "en", "hi", " Hello there ", emptyList(), false, false))
        assertNotEquals(a, R.cacheKey("gemini/m2", "en", "hi", "Hello there", emptyList(), false, false))
        assertNotEquals(a, R.cacheKey("gemini/m", "en", "hi", "Hello there", emptyList(), true, false))
        assertNotEquals(a, R.cacheKey("gemini/m", "en", "ta", "Hello there", emptyList(), false, false))
        assertNotEquals(a, R.cacheKey("gemini/m", "en", "hi", "hello there", emptyList(), false, false))
        assertNotEquals(a, R.cacheKey("gemini/m", "en", "hi", "Hello there", listOf(Turn("Them", "she is late")), false, false))
    }

    @Test fun replyCleaning() {
        assertEquals("Namaste" to null, R.parseReply("  \"Namaste\"  "))
        assertEquals("Namaste" to null, R.parseReply("Translation: Namaste"))
        assertEquals("Namaste" to null, R.parseReply("```\nNamaste\n```"))
        assertEquals("नमस्ते" to "namaste", R.parseReply("नमस्ते\n@@\nnamaste"))
        assertFalse(R.plausible("Hi", ""))
        assertFalse(R.plausible("Hi", "x".repeat(200)))
        assertTrue(R.plausible("Hi", "Bonjour"))
    }

    @Test fun googleLink() {
        assertEquals("https://translate.google.com/?sl=en&tl=hi&text=Where%20is%20it%3F&op=translate", GoogleTranslateLink.web("en", "hi", "Where is it?"))
        assertTrue("tl=zh-CN" in GoogleTranslateLink.web("en", "zh", "x"))
        assertTrue("%E0%A4%A8" in GoogleTranslateLink.web("hi", "en", "नमस्ते"))
    }

    // ---------- the AI translator and the fallback, with fakes ----------
    private val offline = Translator { t, _, _, _ -> Translation("OFF:$t", Engine.OFFLINE) }
    private fun smart(ai: Translator, mode: TransMode = TransMode.AUTO, ready: Boolean = true, net: Boolean = true, timeout: Long = 8_000) =
        SmartTranslator(offline, ai, { mode }, { ready }, { net }, timeout)

    private fun aiOf(modelId: String = "m", reply: suspend (String, String) -> String) =
        AiTranslator(AiAsk { s, u, _ -> reply(s, u) }, { modelId })

    @Test fun offlineModeNeverCallsTheAi() = runBlocking {
        var calls = 0
        val ai = Translator { _, _, _, _ -> calls++; Translation("AI", Engine.AI) }
        val r = smart(ai, mode = TransMode.OFFLINE).translate("hello", "en", "fr", emptyList())
        assertEquals("OFF:hello", r.text); assertEquals(Engine.OFFLINE, r.engine); assertEquals(0, calls)
        assertEquals(0, smart(ai, ready = false).translate("x", "en", "fr", emptyList()).let { calls })
        assertEquals(0, smart(ai, net = false).translate("x", "en", "fr", emptyList()).let { calls })
    }

    @Test fun aiAnswersAndIsCached() = runBlocking {
        var calls = 0
        val ai = aiOf { _, _ -> calls++; "Bonjour" }
        val s = smart(ai)
        val a = s.translate("Hello", "en", "fr", emptyList()); val b = s.translate("Hello", "en", "fr", emptyList())
        assertEquals("Bonjour", a.text); assertTrue(a.isAi); assertTrue(b.isAi); assertEquals(1, calls)
        s.translate("Hello", "en", "fr", listOf(Turn("Them", "I am Anna"))); assertEquals(2, calls)
    }

    @Test fun promptSentToTheAiHasTheSystemAndTheText() = runBlocking {
        var sys = ""; var user = ""
        smart(aiOf { s, u -> sys = s; user = u; "ok" }).translate("Call 555-0100, 12 Main St, 40 EUR", "en", "de", emptyList())
        assertEquals(R.SYSTEM, sys); assertTrue("Call 555-0100, 12 Main St, 40 EUR" in user)
    }

    @Test fun errorFallsBackToOfflineWithAReasonAndNoText() = runBlocking {
        val r = smart(aiOf { _, _ -> throw AiException("Quota used up or too many requests.") }).translate("secret words", "en", "fr", emptyList())
        assertEquals(Engine.OFFLINE_FALLBACK, r.engine); assertEquals("OFF:secret words", r.text)
        assertTrue(r.fellBack); assertTrue(r.note!!.contains("Quota")); assertFalse(r.note!!.contains("secret"))
        assertTrue(Translations_badge(r).startsWith("Offline translation"))
    }

    @Test fun emptyOrChattyReplyFallsBack() = runBlocking {
        assertTrue(smart(aiOf { _, _ -> "   " }).translate("Hi", "en", "fr", emptyList()).fellBack)
        assertTrue(smart(aiOf { _, _ -> "x".repeat(500) }).translate("Hi", "en", "fr", emptyList()).fellBack)
    }

    @Test fun slowAiFallsBackAfterTheTimeout() = runBlocking {
        val t0 = System.currentTimeMillis()
        val r = smart(aiOf { _, _ -> delay(5_000); "late" }, timeout = 300).translate("Hi", "en", "fr", emptyList())
        assertEquals(Engine.OFFLINE_FALLBACK, r.engine); assertTrue(r.note!!.contains("slow"))
        assertTrue("took too long", System.currentTimeMillis() - t0 < 2_000)
    }

    @Test fun sameLanguageAndBlankNeedNoEngine() = runBlocking {
        assertEquals("hi", smart(aiOf { _, _ -> "x" }).translate("hi", "en", "en", emptyList()).text)
        assertEquals("", smart(aiOf { _, _ -> "x" }).translate("", "en", "fr", emptyList()).text)
    }

    // ---------- a fake provider on the loopback address (real HTTP, no internet) ----------
    private class Fake(val ss: ServerSocket) { val port get() = ss.localPort; fun stop() { runCatching { ss.close() } } }
    private fun server(status: Int = 200, body: String, delayMs: Long = 0, seen: ((String) -> Unit)? = null): Fake {
        val ss = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        Thread {
            while (!ss.isClosed) {
                val c = try { ss.accept() } catch (e: Exception) { break }
                Thread {
                    runCatching {
                        c.use { sock ->
                            val inp = sock.getInputStream().buffered()
                            var len = 0; val head = StringBuilder()
                            while (true) {
                                val line = StringBuilder(); var ch = inp.read()
                                while (ch != -1 && ch != '
'.code) { if (ch != ''.code) line.append(ch.toChar()); ch = inp.read() }
                                if (line.isEmpty()) break
                                head.append(line).append('
')
                                if (line.startsWith("content-length:", true)) len = line.substring(15).trim().toInt()
                            }
                            val bytes = ByteArray(len); var got = 0
                            while (got < len) { val n = inp.read(bytes, got, len - got); if (n < 0) break; got += n }
                            seen?.invoke(String(bytes, Charsets.UTF_8))
                            if (delayMs > 0) Thread.sleep(delayMs)
                            val b = body.toByteArray()
                            sock.getOutputStream().apply { write("HTTP/1.1 $status X
Content-Type: application/json
Content-Length: ${b.size}
Connection: close

".toByteArray()); write(b); flush() }
                        }
                    }
                }.start()
            }
        }.start()
        return Fake(ss)
    }
    private fun geminiAi(port: Int) = AiTranslator(AiAsk { sys, user, max ->
        GeminiBackend("http://127.0.0.1:$port/v1beta").ask("KEY", "gemini-flash-latest", sys, user, max, Effort.LOW, true).text
    }, { "gemini/gemini-flash-latest" })

    @Test fun fakeProviderSuccessSendsPromptAndParsesReply() = runBlocking {
        var req = ""
        val srv = server(body = """{"candidates":[{"content":{"parts":[{"text":"नमस्ते, आप कैसे हैं?"}]},"finishReason":"STOP"}]}""") { req = it }
        try {
            val r = smart(geminiAi(srv.port)).translate("Hello, how are you?", "en", "hi", emptyList())
            assertEquals("नमस्ते, आप कैसे हैं?", r.text); assertTrue(r.isAi)
            assertTrue("Hello, how are you?" in req); assertTrue("Devanagari" in req); assertTrue("ONLY the translation" in req)
        } finally { srv.stop(0) }
    }

    @Test fun fakeProviderErrorsFallBack() = runBlocking {
        listOf(429 to """{"error":{"message":"quota","status":"RESOURCE_EXHAUSTED"}}""", 401 to "{}", 503 to "").forEach { (code, body) ->
            val srv = server(code, body)
            try {
                val r = smart(geminiAi(srv.port)).translate("Hi", "en", "fr", emptyList())
                assertEquals("status $code", Engine.OFFLINE_FALLBACK, r.engine); assertEquals("OFF:Hi", r.text); assertNotNull(r.note)
            } finally { srv.stop(0) }
        }
    }

    @Test fun fakeProviderTooSlowFallsBackWithinTheTimeout() = runBlocking {
        val srv = server(body = """{"candidates":[{"content":{"parts":[{"text":"late"}]}}]}""", delayMs = 3_000)
        try {
            val t0 = System.currentTimeMillis()
            val r = smart(geminiAi(srv.port), timeout = 500).translate("Hi", "en", "fr", emptyList())
            assertEquals(Engine.OFFLINE_FALLBACK, r.engine)
            assertTrue("fell back late: ${System.currentTimeMillis() - t0}", System.currentTimeMillis() - t0 < 2_500)
        } finally { srv.stop(0) }
    }

    @Test fun nothingListeningFallsBackQuickly() = runBlocking {
        val r = smart(geminiAi(1)).translate("Hi", "en", "fr", emptyList())     // port 1: connection refused
        assertEquals(Engine.OFFLINE_FALLBACK, r.engine)
    }

    // the badge text is built in an Android-free way here (same rule as Translations.badge)
    private fun Translations_badge(t: Translation) = if (t.fellBack) "Offline translation" + (t.note?.let { " · $it" } ?: "") else ""
}
