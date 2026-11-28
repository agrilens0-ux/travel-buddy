package com.travelmate.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.ClaudeClient
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.Prompts
import com.travelmate.app.backup.Backup
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Pin
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.first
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

/** A tiny stand-in for the Claude service so the real SDK code can be tested without a real key. */
class FakeClaude(private val respond: (Int, Request) -> Pair<Int, String>) {
    data class Request(val path: String, val headers: Map<String, String>, val body: String)

    val requests = CopyOnWriteArrayList<Request>()
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val url get() = "http://127.0.0.1:${server.localPort}"

    init {
        Thread {
            while (!server.isClosed) {
                val s = try { server.accept() } catch (e: Exception) { break }
                try {
                    val input = s.getInputStream().buffered()
                    fun line(): String { val sb = StringBuilder(); while (true) { val c = input.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) sb.append(c.toChar()) }; return sb.toString() }
                    val first = line()
                    val headers = linkedMapOf<String, String>()
                    while (true) { val l = line(); if (l.isEmpty()) break; val i = l.indexOf(':'); if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim() }
                    val body = if (headers["transfer-encoding"]?.contains("chunked") == true) {
                        val out = java.io.ByteArrayOutputStream()
                        while (true) { val n = line().trim().toInt(16); if (n == 0) { line(); break }; val buf = ByteArray(n); var r = 0; while (r < n) r += input.read(buf, r, n - r); out.write(buf); line() }
                        out.toString("UTF-8")
                    } else {
                        val n = headers["content-length"]?.toInt() ?: 0
                        val buf = ByteArray(n); var r = 0; while (r < n) { val k = input.read(buf, r, n - r); if (k < 0) break; r += k }
                        String(buf, Charsets.UTF_8)
                    }
                    val req = Request(first.split(' ').getOrElse(1) { "" }, headers, body)
                    requests += req
                    val (status, json) = respond(requests.size, req)
                    val bytes = json.toByteArray()
                    s.getOutputStream().apply {
                        write("HTTP/1.1 $status X\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(bytes); flush()
                    }
                } catch (e: Exception) { } finally { runCatching { s.close() } }
            }
        }.apply { isDaemon = true }.start()
    }

    fun close() = server.close()

    companion object {
        fun ok(text: String, stop: String = "end_turn", inTok: Int = 12, outTok: Int = 5) =
            200 to """{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5","content":[{"type":"text","text":${JSONObject.quote(text)}}],
                |"stop_reason":"$stop","stop_sequence":null,"container":null,
                |"usage":{"input_tokens":$inTok,"output_tokens":$outTok,"cache_creation_input_tokens":null,"cache_read_input_tokens":null,"service_tier":null}}""".trimMargin()
        fun err(status: Int, type: String, msg: String) = status to """{"type":"error","error":{"type":"$type","message":"$msg"}}"""
    }
}

@RunWith(AndroidJUnit4::class)
class AiDeviceTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var fake: FakeClaude? = null
    private val key = "sk-ant-api03-TESTKEY-abcdefghijklmnopqrstuvwxyz"

    @After fun tearDown() { fake?.close() }

    private fun ask(model: String = "claude-opus-5-5", user: String = "Where can I eat in Hanoi?") = runBlocking {
        ClaudeClient(fake!!.url).ask(key, model, Prompts.GUIDE_SYSTEM, user, 8000, Effort.LOW)
    }

    @Test fun sendsOnlyWhatItShouldAndReadsTheReply() {
        fake = FakeClaude { _, _ -> FakeClaude.ok("Try bun cha near the old quarter.") }
        val r = ask()
        assertEquals("Try bun cha near the old quarter.", r.text)
        assertEquals(12L, r.inputTokens); assertEquals(5L, r.outputTokens); assertFalse(r.refused)

        val req = fake!!.requests.single()
        println("AI REQUEST path=${req.path} headers=${req.headers.filterKeys { it.startsWith("anthropic") }}")
        println("AI REQUEST all header names=${req.headers.keys} keyCarriedBy=${req.headers.filterValues { it.contains("TESTKEY") }.keys}")
        println("AI REQUEST body keys=${JSONObject(req.body).keys().asSequence().toList()}")
        assertTrue(req.path.contains("/v1/messages"))
        assertTrue("key not sent to the service", req.headers["authorization"]!!.contains(key))
        assertEquals("the key must travel in exactly one header", listOf("authorization"), req.headers.filterValues { it.contains("TESTKEY") }.keys.toList())
        assertFalse("the key must never be in the request body", req.body.contains("TESTKEY"))
        assertNotNull(req.headers["anthropic-version"])
        assertTrue("fallback beta flag missing: ${req.headers["anthropic-beta"]}", req.headers["anthropic-beta"]!!.contains("server-side-fallback-2026-07-01"))

        val body = JSONObject(req.body)
        assertEquals("claude-opus-5-5", body.getString("model"))
        assertEquals("default", body.getString("fallbacks"))
        assertEquals(8000, body.getInt("max_tokens"))
        assertEquals("low", body.getJSONObject("output_config").getString("effort"))
        val msgs = body.getJSONArray("messages")
        assertEquals(1, msgs.length())
        assertEquals("user", msgs.getJSONObject(0).getString("role"))
        assertTrue(msgs.toString().contains("Where can I eat in Hanoi?"))
        // nothing else rides along: only these fields exist in the request
        val allowed = setOf("model", "max_tokens", "system", "messages", "output_config", "fallbacks")
        assertTrue("unexpected fields: ${body.keys().asSequence().toSet() - allowed}", body.keys().asSequence().all { it in allowed })
        assertFalse("thinking must not be disabled on this model", body.has("thinking"))
        assertFalse("sampling parameters are not allowed on this model", body.has("temperature") || body.has("top_p") || body.has("top_k"))
    }

    @Test fun cheapestModelDoesNotUseFallbacks() {
        fake = FakeClaude { _, _ -> FakeClaude.ok("ok") }
        ask(model = "claude-haiku-5-5")
        val req = fake!!.requests.single()
        assertNull(req.headers["anthropic-beta"])
        assertFalse(JSONObject(req.body).has("fallbacks"))
        assertEquals("claude-haiku-5-5", JSONObject(req.body).getString("model"))
    }

    @Test fun refusalIsReportedNotShownAsAnswer() {
        fake = FakeClaude { _, _ -> FakeClaude.ok("", stop = "refusal") }
        assertTrue(ask().refused)
    }

    @Test fun badKeyGivesAFriendlyMessage() {
        fake = FakeClaude { _, _ -> FakeClaude.err(401, "authentication_error", "invalid x-api-key") }
        try { ask(); fail("should fail") } catch (e: AiException) {
            assertTrue(e.message!!, e.message!!.contains("API key was rejected"))
            assertFalse("the key must never appear in an error message", e.message!!.contains("TESTKEY"))
        }
        assertEquals("a bad key must not be retried repeatedly", 1, fake!!.requests.size)
    }

    @Test fun rateLimitGivesAFriendlyMessage() {
        fake = FakeClaude { _, _ -> FakeClaude.err(429, "rate_limit_error", "slow down") }
        try { ask(); fail("should fail") } catch (e: AiException) { assertTrue(e.message!!, e.message!!.contains("Too many requests")) }
    }

    @Test fun serverTroubleGivesAFriendlyMessage() {
        fake = FakeClaude { _, _ -> FakeClaude.err(500, "api_error", "boom") }
        try { ask(); fail("should fail") } catch (e: AiException) { assertTrue(e.message!!, e.message!!.contains("trouble")) }
    }

    @Test fun retriesWithoutFallbackIfTheServiceRejectsIt() {
        fake = FakeClaude { n, req ->
            if (n == 1 && req.headers.containsKey("anthropic-beta")) FakeClaude.err(400, "invalid_request_error", "fallbacks not supported")
            else FakeClaude.ok("worked without it")
        }
        assertEquals("worked without it", ask().text)
        assertEquals(2, fake!!.requests.size)
        assertFalse(JSONObject(fake!!.requests[1].body).has("fallbacks"))
        assertNull(fake!!.requests[1].headers["anthropic-beta"])
    }

    @Test fun noServerGivesAConnectionMessage() {
        fake = FakeClaude { _, _ -> FakeClaude.ok("x") }
        val url = fake!!.url
        fake!!.close()
        try { runBlocking { ClaudeClient(url).ask(key, "claude-opus-5-5", "s", "u", 100, Effort.LOW) }; fail("should fail") }
        catch (e: AiException) { assertTrue(e.message!!, e.message!!.contains("internet")) }
    }

    // ---- planner reply parsing ----
    @Test fun parsesPlannerJsonEvenWithFencesAndBadStops() {
        val reply = """Here you go:
            |```json
            |{"summary":"Relaxed old-town day","stops":[
            |{"time":"13:00","title":"Lunch","note":"Bun cha"},
            |{"time":"09:00","title":"Temple of Literature","note":"Check hours"},
            |{"time":"noon","title":"Bad time","note":""},
            |{"time":"15:30","title":"","note":"no title"}],
            |"tips":["Carry small cash"]}
            |```""".trimMargin()
        val p = Prompts.parsePlan(reply)!!
        assertEquals(listOf("09:00", "13:00"), p.stops.map { it.time })
        assertEquals("Temple of Literature", p.stops.first().title)
        assertEquals(listOf("Carry small cash"), p.tips)
        assertNull(Prompts.parsePlan("I could not make a plan."))
        assertNull(Prompts.parsePlan("{\"stops\":[]}"))
        assertNull(Prompts.parsePlan("{not json}"))
    }

    // ---- key storage ----
    @Test fun apiKeyIsEncryptedAtRestAndRemovable() {
        val s = AiSettings(ctx)
        s.wipe()
        assertFalse(s.hasKey())
        s.setApiKey(com.travelmate.app.ai.Provider.CLAUDE, key)
        assertTrue(s.hasKey())
        assertEquals(key, s.apiKey())
        assertEquals("…wxyz", s.keyHint())
        val raw = ctx.getSharedPreferences("tm_ai", Context.MODE_PRIVATE).all.values.joinToString { it.toString() }
        assertFalse("key stored in plain text", raw.contains("TESTKEY") || raw.contains("abcdefghij"))
        val prefsFile = java.io.File(ctx.applicationInfo.dataDir, "shared_prefs/tm_ai.xml").readText()
        assertFalse(prefsFile.contains("TESTKEY"))
        s.clearKey()
        assertFalse(s.hasKey()); assertNull(s.apiKey())
        s.wipe()
    }

    @Test fun usageIsTrackedAndOffByDefault() {
        val s = AiSettings(ctx); s.wipe()
        assertFalse("AI must be off until the user turns it on", s.enabled)
        assertTrue("economy mode starts on", s.economy)
        assertEquals("economy picks the cheapest Claude model until the user chooses", "claude-haiku-5-5", s.model())
        s.economy = false
        assertEquals("claude-opus-5-5", s.model())
        s.setModel(com.travelmate.app.ai.Provider.CLAUDE, "claude-opus-5-5")
        s.resetUsage()
        val c1 = s.record(com.travelmate.app.ai.Provider.CLAUDE, 1000, 500)
        assertEquals(4.0 / 1000 + 20.0 * 0.5 / 1000, c1, 1e-6)
        s.setModel(com.travelmate.app.ai.Provider.CLAUDE, "claude-haiku-5-5")
        s.record(com.travelmate.app.ai.Provider.CLAUDE, 2000, 1000)
        assertEquals(c1 + 0.0002 + 0.0005, s.usedUsd(), 1e-5)
        assertEquals(3000L to 1500L, s.usedTokens())
        s.resetUsage(); assertEquals(0.0, s.usedUsd(), 0.0)
        s.wipe()
    }

    // ---- pins and backup ----
    @Test fun pinsSurviveBackupAndRestore() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)
        db.pins().deleteAll()
        db.pins().insert(Pin(name = "My hotel", lat = 21.0285, lon = 105.8542, home = true))
        db.pins().insert(Pin(name = "Office", lat = 21.03, lon = 105.85, note = "Floor 5"))
        val pass = "backup password 1".toCharArray()
        val file = Backup.export(db, pass)
        db.pins().deleteAll()
        assertEquals(0, db.pins().all().first().size)
        Backup.restore(db, file, pass)
        val pins = db.pins().all().first()
        assertEquals(2, pins.size)
        assertEquals("My hotel", pins.first().name)               // hotel sorts first
        assertTrue(pins.first().home); assertEquals(21.0285, pins.first().lat, 1e-9)
        assertEquals("Floor 5", pins.single { it.name == "Office" }.note)

        val office = pins.single { it.name == "Office" }
        db.pins().clearHome(); db.pins().markHome(office.id)
        assertEquals("Office", db.pins().all().first().single { it.home }.name)
        db.pins().deleteAll()
    }
}
