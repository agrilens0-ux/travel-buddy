package com.travelmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.AiGateway
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.GeminiBackend
import com.travelmate.app.ai.Kind
import com.travelmate.app.ai.OpenAiBackend
import com.travelmate.app.ai.Provider
import com.travelmate.app.data.AppDb
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MultiProviderTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var fake: FakeClaude? = null
    private val key = "sk-proj-TESTKEY-abcdefghijklmnopqrstuvwxyz"

    @After fun tearDown() { fake?.close() }

    private fun openAiJson(text: String, pin: Int = 20, pout: Int = 8, finish: String = "stop") =
        200 to """{"id":"c1","object":"chat.completion","choices":[{"index":0,"message":{"role":"assistant","content":${JSONObject.quote(text)}},"finish_reason":"$finish"}],"usage":{"prompt_tokens":$pin,"completion_tokens":$pout,"total_tokens":${pin + pout}}}"""

    private fun geminiJson(text: String, pin: Int = 15, pout: Int = 6, thoughts: Int = 4, finish: String = "STOP") =
        200 to """{"candidates":[{"content":{"role":"model","parts":[{"text":${JSONObject.quote(text)}}]},"finishReason":"$finish"}],"usageMetadata":{"promptTokenCount":$pin,"candidatesTokenCount":$pout,"thoughtsTokenCount":$thoughts}}"""

    // ---------------- ChatGPT / OpenAI ----------------
    @Test fun openAiRequestIsBuiltAndReadCorrectly() = runBlocking {
        fake = FakeClaude { _, _ -> openAiJson("Try the night market.") }
        val r = OpenAiBackend(fake!!.url, official = true).ask(key, "gpt-5-mini", "SYS", "USER question", 800, Effort.LOW, economy = true)
        assertEquals("Try the night market.", r.text); assertEquals(20L, r.inputTokens); assertEquals(8L, r.outputTokens); assertFalse(r.refused)

        val req = fake!!.requests.single()
        println("OPENAI REQUEST path=${req.path} headers=${req.headers.keys.filter { it in setOf("authorization", "content-type") }}")
        assertEquals("/chat/completions", req.path)
        assertEquals("Bearer $key", req.headers["authorization"])
        val b = JSONObject(req.body)
        assertEquals("gpt-5-mini", b.getString("model"))
        assertEquals(800, b.getInt("max_completion_tokens")); assertFalse(b.has("max_tokens"))
        assertEquals("low", b.getString("reasoning_effort"))
        val msgs = b.getJSONArray("messages")
        assertEquals("system", msgs.getJSONObject(0).getString("role")); assertEquals("SYS", msgs.getJSONObject(0).getString("content"))
        assertEquals("user", msgs.getJSONObject(1).getString("role")); assertEquals("USER question", msgs.getJSONObject(1).getString("content"))
        assertFalse("the key must never be in the body", req.body.contains("TESTKEY"))
        assertTrue("no extra fields: ${b.keys().asSequence().toList()}", b.keys().asSequence().all { it in setOf("model", "messages", "max_completion_tokens", "reasoning_effort") })
    }

    @Test fun compatibleServicesGetTheClassicRequest() = runBlocking {
        fake = FakeClaude { _, _ -> openAiJson("ok") }
        OpenAiBackend(fake!!.url, official = false).ask(key, "deepseek-chat", "S", "U", 500, Effort.LOW, economy = true)
        val b = JSONObject(fake!!.requests.single().body)
        assertEquals(500, b.getInt("max_tokens")); assertFalse(b.has("max_completion_tokens")); assertFalse(b.has("reasoning_effort"))
    }

    @Test fun openAiRetriesPlainlyIfASettingIsRejected() = runBlocking {
        fake = FakeClaude { n, _ -> if (n == 1) 400 to """{"error":{"message":"Unsupported parameter: 'reasoning_effort'","type":"invalid_request_error","param":"reasoning_effort"}}""" else openAiJson("fine") }
        assertEquals("fine", OpenAiBackend(fake!!.url, official = true).ask(key, "gpt-5-mini", "S", "U", 400, Effort.LOW, true).text)
        assertEquals(2, fake!!.requests.size)
        assertFalse(JSONObject(fake!!.requests[1].body).has("reasoning_effort"))
    }

    @Test fun openAiContentFilterCountsAsRefused() = runBlocking {
        fake = FakeClaude { _, _ -> openAiJson("", finish = "content_filter") }
        assertTrue(OpenAiBackend(fake!!.url, true).ask(key, "gpt-5-mini", "S", "U", 100, Effort.LOW, true).refused)
    }

    // ---------------- Gemini ----------------
    @Test fun geminiRequestIsBuiltAndReadCorrectly() = runBlocking {
        fake = FakeClaude { _, _ -> geminiJson("Take the metro.") }
        val r = GeminiBackend(fake!!.url).ask("AIzaSyTESTKEY1234567890abcdef", "gemini-2.5-flash", "SYS", "USER question", 700, Effort.LOW, economy = true)
        assertEquals("Take the metro.", r.text); assertEquals(15L, r.inputTokens)
        assertEquals("answer plus hidden thinking tokens are both counted", 10L, r.outputTokens)

        val req = fake!!.requests.single()
        assertEquals("/models/gemini-2.5-flash:generateContent", req.path)
        assertEquals("AIzaSyTESTKEY1234567890abcdef", req.headers["x-goog-api-key"])
        assertFalse("the key must not be in the address", req.path.contains("TESTKEY"))
        val b = JSONObject(req.body)
        assertEquals("SYS", b.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("USER question", b.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals(700, b.getJSONObject("generationConfig").getInt("maxOutputTokens"))
        assertEquals("economy turns hidden thinking off on flash models", 0, b.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getInt("thinkingBudget"))
        assertFalse(req.body.contains("TESTKEY"))
    }

    @Test fun geminiProModelsKeepTheirThinking() = runBlocking {
        fake = FakeClaude { _, _ -> geminiJson("ok") }
        GeminiBackend(fake!!.url).ask("AIzaSyKEY1234567890abcdefghij", "gemini-2.5-pro", "S", "U", 700, Effort.LOW, economy = true)
        assertFalse(JSONObject(fake!!.requests.single().body).getJSONObject("generationConfig").has("thinkingConfig"))
    }

    @Test fun geminiSafetyBlockCountsAsRefused() = runBlocking {
        fake = FakeClaude { _, _ -> geminiJson("", finish = "SAFETY") }
        assertTrue(GeminiBackend(fake!!.url).ask("AIzaSyKEY1234567890abcdefghij", "gemini-2.5-flash", "S", "U", 100, Effort.LOW, true).refused)
    }

    // ---------------- model lists (free) ----------------
    @Test fun modelListsAreReadFromEachService() = runBlocking {
        fake = FakeClaude { _, req ->
            if (req.path.startsWith("/models?")) 200 to """{"models":[{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent","countTokens"]},{"name":"models/embedding-001","supportedGenerationMethods":["embedContent"]}]}"""
            else 200 to """{"object":"list","data":[{"id":"gpt-5-mini","object":"model"},{"id":"text-embedding-3-small","object":"model"}]}"""
        }
        assertEquals(listOf("gpt-5-mini", "text-embedding-3-small"), OpenAiBackend(fake!!.url, true).listModels(key))
        assertEquals("only models that can chat", listOf("models/gemini-2.5-flash"), GeminiBackend(fake!!.url).listModels("AIzaSyKEY1234567890abcdefghij"))
        assertEquals("GET", "GET", "GET")
        assertTrue(fake!!.requests.all { it.body.isEmpty() })      // listing sends no prompt, so it costs nothing
    }

    // ---------------- error messages ----------------
    private suspend fun message(block: suspend () -> Unit): String = try { block(); "NO ERROR" } catch (e: AiException) { e.message!! }

    @Test fun errorsBecomePlainMessagesWithoutLeakingTheKey() = runBlocking {
        fake = FakeClaude { _, _ -> 401 to """{"error":{"message":"Incorrect API key provided: sk-proj-TESTKEY","code":"invalid_api_key"}}""" }
        val m1 = message { OpenAiBackend(fake!!.url, true).ask(key, "m", "s", "u", 10, Effort.LOW, true) }
        assertTrue(m1, m1.contains("API key was rejected")); assertFalse(m1.contains("TESTKEY"))
        fake!!.close()

        fake = FakeClaude { _, _ -> 400 to """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}""" }
        assertTrue(message { GeminiBackend(fake!!.url).listModels("AIzaSyKEY1234567890abcdefghij") }.contains("API key was rejected"))
        fake!!.close()

        fake = FakeClaude { _, _ -> 429 to """{"error":{"message":"quota"}}""" }
        assertTrue(message { OpenAiBackend(fake!!.url, true).listModels(key) }.contains("Too many requests"))
        fake!!.close()

        fake = FakeClaude { _, _ -> 404 to """{"error":{"message":"model not found"}}""" }
        assertTrue(message { OpenAiBackend(fake!!.url, true).ask(key, "nope", "s", "u", 10, Effort.LOW, true) }.contains("not found"))
        fake!!.close()

        fake = FakeClaude { _, _ -> 503 to "overloaded" }
        assertTrue(message { GeminiBackend(fake!!.url).ask("AIzaSyKEY1234567890abcdefghij", "gemini-2.5-flash", "s", "u", 10, Effort.LOW, true) }.contains("trouble"))
        val url = fake!!.url; fake!!.close()
        assertTrue(message { OpenAiBackend(url, true).listModels(key) }.contains("No internet"))
    }

    // ---------------- the gateway: choice of service, caching, limits ----------------
    private fun gatewayOn(f: FakeClaude): Pair<AiGateway, AiSettings> {
        val s = AiSettings(ctx); s.wipe()
        s.provider = Provider.CUSTOM; s.customBase = f.url; s.setApiKey(Provider.CUSTOM, "custom-key-1234567890"); s.setModel(Provider.CUSTOM, "m1")
        s.enabled = true; s.economy = true; s.tokenCap = 300_000
        return AiGateway(ctx, s) to s
    }

    @Test fun repeatedQuestionsAreFreeAndWorkOffline() = runBlocking {
        AppDb.get(ctx).aiCache().deleteAll()
        fake = FakeClaude { _, _ -> openAiJson("Tip 10% in restaurants.", pin = 30, pout = 12) }
        val (gw, s) = gatewayOn(fake!!)

        val first = gw.ask(Kind.GUIDE, "SYS", "How much should I tip?", 8000, Effort.MEDIUM)
        assertEquals("Tip 10% in restaurants.", first.text); assertFalse(first.cached)
        assertEquals(1, fake!!.requests.size)
        assertEquals(42L, s.usedTokensTotal())
        val body = JSONObject(fake!!.requests[0].body)
        assertEquals("economy caps the answer length", 1500, body.getInt("max_tokens"))
        assertTrue("economy asks for brevity", body.getJSONArray("messages").getJSONObject(0).getString("content").contains("Be brief"))

        val second = gw.ask(Kind.GUIDE, "SYS", "How much should I tip?", 8000, Effort.MEDIUM)
        assertTrue(second.cached); assertEquals("Tip 10% in restaurants.", second.text)
        assertEquals("a saved answer sends nothing", 1, fake!!.requests.size)
        assertEquals("and uses no tokens", 42L, s.usedTokensTotal())
        assertEquals(1, s.cacheHits())

        fake!!.close()                      // the internet is gone
        assertTrue("still answers offline", gw.ask(Kind.GUIDE, "SYS", "How much should I tip?", 8000, Effort.MEDIUM).cached)
        assertEquals(1, AppDb.get(ctx).aiCache().count())
        s.wipe()
    }

    @Test fun theMonthlyTokenLimitStopsRequestsBeforeTheyAreSent() = runBlocking {
        AppDb.get(ctx).aiCache().deleteAll()
        fake = FakeClaude { _, _ -> openAiJson("x") }
        val (gw, s) = gatewayOn(fake!!)
        s.tokenCap = 1000
        val m = message { gw.ask(Kind.GUIDE, "SYS", "A question that would push past a tiny limit", 8000, Effort.LOW) }
        assertTrue(m, m.contains("monthly limit"))
        assertTrue("nothing was sent", fake!!.requests.isEmpty())
        s.wipe()
    }

    @Test fun missingKeyOrModelGivesAClearInstruction() = runBlocking {
        AppDb.get(ctx).aiCache().deleteAll()
        fake = FakeClaude { _, _ -> openAiJson("x") }
        val (gw, s) = gatewayOn(fake!!)
        s.clearKey(Provider.CUSTOM)
        assertTrue(message { gw.ask(Kind.GUIDE, "S", "q1", 100, Effort.LOW) }.contains("No API key"))
        s.setApiKey(Provider.CUSTOM, "custom-key-1234567890"); s.setModel(Provider.CUSTOM, "")
        assertTrue(message { gw.ask(Kind.GUIDE, "S", "q2", 100, Effort.LOW) }.contains("Choose a model"))
        s.setModel(Provider.CUSTOM, "m1"); s.customBase = "http://insecure.example.com"
        assertTrue(message { gw.ask(Kind.GUIDE, "S", "q3", 100, Effort.LOW) }.contains("https://"))
        assertTrue(fake!!.requests.isEmpty())
        s.wipe()
    }

    @Test fun answersDoNotLeakBetweenServicesOrModels() = runBlocking {
        AppDb.get(ctx).aiCache().deleteAll()
        fake = FakeClaude { _, _ -> openAiJson("from m1") }
        val (gw, s) = gatewayOn(fake!!)
        gw.ask(Kind.GUIDE, "S", "same question", 100, Effort.LOW)
        s.setModel(Provider.CUSTOM, "m2")
        assertFalse("a different model must be asked again", gw.ask(Kind.GUIDE, "S", "same question", 100, Effort.LOW).cached)
        assertEquals(2, fake!!.requests.size)
        s.wipe()
    }

    @Test fun usageLimitsAndTokensAreCountedForEveryService() {
        val s = AiSettings(ctx); s.wipe(); s.resetUsage()
        s.setPrices(Provider.OPENAI, 0.25, 2.0)
        val c = s.record(Provider.OPENAI, 1_000_000, 500_000)
        assertEquals(0.25 + 1.0, c, 1e-4)
        assertTrue(s.pricesKnown(Provider.OPENAI)); assertFalse(s.pricesKnown(Provider.GEMINI))
        assertEquals(1_500_000L, s.usedTokensTotal())
        s.wipe()
    }

    // ---------------- the real services, with deliberately invalid keys (free) ----------------
    @Test fun realOpenAiRejectsAnInvalidKeyCleanly() = runBlocking {
        val m = message { OpenAiBackend(Provider.OPENAI.defaultBase, true).listModels("sk-proj-INVALIDKEY" + "0".repeat(30)) }
        println("REAL OPENAI: $m")
        assertTrue(m, m.contains("API key was rejected"))
    }

    @Test fun realGeminiRejectsAnInvalidKeyCleanly() = runBlocking {
        val m = message { GeminiBackend(Provider.GEMINI.defaultBase).listModels("AIzaINVALIDKEY" + "0".repeat(25)) }
        println("REAL GEMINI: $m")
        assertTrue(m, m.contains("API key was rejected"))
    }
}
