package com.travelmate.app.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One AI service. Every backend turns the same request into that service's own format. */
interface AiBackend {
    suspend fun ask(key: String, model: String, system: String, user: String, maxTokens: Long, effort: Effort, economy: Boolean): AiResult

    /** The models this key can use. Listing models costs nothing, so it doubles as a free key check. */
    suspend fun listModels(key: String): List<String>

    /** Asks about one photo (JPEG bytes). Only backends that accept images implement this. */
    suspend fun askImage(key: String, model: String, system: String, user: String, jpeg: ByteArray, maxTokens: Long): AiResult =
        throw AiException("This AI service cannot read photos. Choose Gemini, Claude or ChatGPT in Settings.")

    /** Transcribes one short clip (WAV bytes). Only Gemini accepts audio this way; the others say so plainly. */
    suspend fun askAudio(key: String, model: String, system: String, user: String, wav: ByteArray, maxTokens: Long): AiResult =
        throw AiException(GeminiListen.NOT_GEMINI)
}

internal object Http {
    data class Response(val status: Int, val body: String)

    fun call(method: String, url: String, headers: Map<String, String>, body: String? = null, readTimeoutMs: Int = 60_000, connectTimeoutMs: Int = 15_000): Response {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.requestMethod = method
            c.instanceFollowRedirects = false          // the key header must never follow a redirect to another address
            c.connectTimeout = connectTimeoutMs; c.readTimeout = readTimeoutMs
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return Response(code, text)
        } catch (e: IOException) {
            throw AiException("No internet connection, or the service could not be reached.")
        } catch (e: IllegalArgumentException) {
            throw AiException("The key or web address contains a character that is not allowed. Paste the key again in Settings.")
        }
    }

    /** Turns a failed response into a plain message. The response text is never shown whole, and the key never appears. */
    fun failure(r: Response): AiException {
        val text = r.body.lowercase()
        val err = runCatching { JSONObject(r.body).optJSONObject("error") }.getOrNull()
        val msg = err?.optString("message").orEmpty().replace(Regex("""AIza[\w-]{10,}|sk-[\w-]{10,}"""), "[key]")
        val status = err?.optString("status").orEmpty()
        val why = if (msg.isNotBlank()) " The service said: \"${msg.take(160)}\"" else ""
        return AiException(
            when {
                "api_key_invalid" in text || "api key not valid" in text || "invalid_api_key" in text || "invalid x-api-key" in text || "incorrect api key" in text ->
                    "The key is not valid. It was rejected by the service. Copy the whole key again from the provider's page and paste it in Settings."
                r.status == 401 -> "The key was rejected (not accepted by the service). Check it in Settings.$why"
                r.status == 403 && ("free_tier_verification_required" in text || "location" in text) ->
                    "The service says this account or region cannot use it yet (needs verification, billing or a supported country).$why"
                r.status == 403 -> "The key was refused (permission denied). It may be blocked, or its account has no access or no billing.$why"
                status == "FAILED_PRECONDITION" -> "The service says this account or region cannot use it yet (a free plan may not exist in your country; billing may be needed).$why"
                r.status == 404 -> "Model not found. That model name does not exist for this key (it may be retired). Pick another model in Settings.$why"
                r.status == 429 -> "Quota used up or too many requests. Wait a minute, or check the plan and limits of your account.$why"
                r.status >= 500 -> "The AI service is having trouble right now. Try again shortly."
                else -> "The request was refused by the service (${r.status}).$why"
            }
        )
    }
}

// ============================ OpenAI and compatible services ============================

/** ChatGPT, and any service that speaks the same chat format (DeepSeek, Mistral, Groq, OpenRouter, ...). */
class OpenAiBackend(private val base: String, private val official: Boolean) : AiBackend {
    private fun headers(key: String) = mapOf("Authorization" to "Bearer $key", "Content-Type" to "application/json")

    override suspend fun ask(key: String, model: String, system: String, user: String, maxTokens: Long, effort: Effort, economy: Boolean): AiResult =
        withContext(Dispatchers.IO) {
            fun body(withEffort: Boolean, officialStyle: Boolean) = JSONObject()
                .put("model", model)
                .put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", user)))
                .put(if (officialStyle) "max_completion_tokens" else "max_tokens", maxTokens)
                .also { if (withEffort) it.put("reasoning_effort", if (economy || effort == Effort.LOW) "low" else "medium") }
                .toString()

            val reasoning = official && ModelPicker.isReasoning(Provider.OPENAI, model)
            var r = Http.call("POST", "$base/chat/completions", headers(key), body(reasoning, official))
            // Some models or compatible services reject a setting. Retry once with the plainest request.
            if (r.status == 400 && ("reasoning_effort" in r.body || "max_tokens" in r.body || "max_completion_tokens" in r.body)) {
                r = Http.call("POST", "$base/chat/completions", headers(key), body(false, !official))
            }
            if (r.status !in 200..299) throw Http.failure(r)
            parse(r.body)
        }

    override suspend fun askImage(key: String, model: String, system: String, user: String, jpeg: ByteArray, maxTokens: Long): AiResult =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("model", model)
                .put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", JSONArray()
                        .put(JSONObject().put("type", "text").put("text", user))
                        .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64," + java.util.Base64.getEncoder().encodeToString(jpeg)))))))
                .put(if (official) "max_completion_tokens" else "max_tokens", maxOf(maxTokens, 1500L))
                .toString()
            val r = Http.call("POST", "$base/chat/completions", headers(key), body, 90_000)
            if (r.status !in 200..299) throw Http.failure(r)
            parse(r.body)
        }

    internal fun parse(body: String): AiResult {
        val j = try { JSONObject(body) } catch (e: JSONException) { throw AiException("The service sent a reply the app could not read.") }
        val choice = j.optJSONArray("choices")?.optJSONObject(0)
        val msg = choice?.optJSONObject("message")
        val text = msg?.optString("content").orEmpty().let { if (it == "null") "" else it }
        val refused = !msg?.optString("refusal").isNullOrBlank() && msg?.optString("refusal") != "null" || choice?.optString("finish_reason") == "content_filter"
        val u = j.optJSONObject("usage")
        return AiResult(text, u?.optLong("prompt_tokens") ?: 0L, u?.optLong("completion_tokens") ?: 0L, refused)
    }

    override suspend fun listModels(key: String): List<String> = withContext(Dispatchers.IO) {
        val r = Http.call("GET", "$base/models", headers(key), null, 30_000)
        if (r.status !in 200..299) throw Http.failure(r)
        val arr = runCatching { JSONObject(r.body).optJSONArray("data") }.getOrNull() ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("id")?.takeIf { s -> s.isNotBlank() } }
    }
}

// ============================ Google Gemini ============================

class GeminiBackend(private val base: String) : AiBackend {
    private fun headers(key: String) = mapOf("x-goog-api-key" to key, "Content-Type" to "application/json")

    companion object {
        /** The request web address. The key goes in the x-goog-api-key header, never in the address. */
        fun url(base: String, model: String) = "${base.trimEnd('/')}/models/${model.removePrefix("models/")}:generateContent"

        /** Only the 2.5 flash family accepts "thinkingBudget: 0". Other models are left alone so they never reject the request. */
        fun canSkipThinking(model: String, economy: Boolean, effort: Effort) =
            (economy || effort == Effort.LOW) && model.removePrefix("models/").startsWith("gemini-2.5") && "pro" !in model

        fun body(system: String, user: String, jpeg: ByteArray?, maxTokens: Long, noThinking: Boolean, wav: ByteArray? = null): String {
            val parts = JSONArray().put(JSONObject().put("text", user))
            if (jpeg != null) parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", java.util.Base64.getEncoder().encodeToString(jpeg))))
            if (wav != null) parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "audio/wav").put("data", java.util.Base64.getEncoder().encodeToString(wav))))
            // Newer models think silently and that counts against the limit, so leave room for it.
            val out = if (noThinking) maxTokens else maxOf(maxTokens, 1024L)
            return JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                .put("generationConfig", JSONObject().put("maxOutputTokens", out).also {
                    if (wav != null) it.put("temperature", 0)          // a transcript should not be creative
                    if (noThinking) it.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                })
                .toString()
        }
    }

    override suspend fun ask(key: String, model: String, system: String, user: String, maxTokens: Long, effort: Effort, economy: Boolean): AiResult =
        withContext(Dispatchers.IO) {
            val canSkip = canSkipThinking(model, economy, effort)
            var r = Http.call("POST", url(base, model), headers(key), body(system, user, null, maxTokens, canSkip))
            if (r.status == 400 && canSkip && "thinking" in r.body.lowercase()) r = Http.call("POST", url(base, model), headers(key), body(system, user, null, maxTokens, false))
            if (r.status !in 200..299) throw Http.failure(r)
            parse(r.body)
        }

    override suspend fun askImage(key: String, model: String, system: String, user: String, jpeg: ByteArray, maxTokens: Long): AiResult =
        withContext(Dispatchers.IO) {
            val r = Http.call("POST", url(base, model), headers(key), body(system, user, jpeg, maxTokens, false), 90_000)
            if (r.status !in 200..299) throw Http.failure(r)
            parse(r.body)
        }

    override suspend fun askAudio(key: String, model: String, system: String, user: String, wav: ByteArray, maxTokens: Long): AiResult =
        withContext(Dispatchers.IO) {
            val canSkip = canSkipThinking(model, economy = true, effort = Effort.LOW)
            // a short clip: fail fast (10 s) so the caller can use another listening engine
            fun send(noThinking: Boolean) = Http.call("POST", url(base, model), headers(key), body(system, user, null, maxTokens, noThinking, wav), GeminiListen.TIMEOUT_MS, 8_000)
            var r = send(canSkip)
            if (r.status == 400 && canSkip && "thinking" in r.body.lowercase()) r = send(false)
            if (r.status !in 200..299) throw Http.failure(r)
            parse(r.body)
        }

    internal fun parse(body: String): AiResult {
        val j = try { JSONObject(body) } catch (e: JSONException) { throw AiException("The service sent a reply the app could not read.") }
        val cand = j.optJSONArray("candidates")?.optJSONObject(0)
        val parts = cand?.optJSONObject("content")?.optJSONArray("parts")
        val text = if (parts == null) "" else (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("text").orEmpty() }
        val blocked = j.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty().isNotBlank() ||
            cand?.optString("finishReason") in setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII")
        val u = j.optJSONObject("usageMetadata")
        val out = (u?.optLong("candidatesTokenCount") ?: 0L) + (u?.optLong("thoughtsTokenCount") ?: 0L)
        return AiResult(text, u?.optLong("promptTokenCount") ?: 0L, out, blocked)
    }

    override suspend fun listModels(key: String): List<String> = withContext(Dispatchers.IO) {
        val out = mutableListOf<String>()
        var token: String? = null
        repeat(3) {
            val r = Http.call("GET", "$base/models?pageSize=200" + (token?.let { "&pageToken=$it" } ?: ""), headers(key), null, 30_000)
            if (r.status !in 200..299) throw Http.failure(r)
            val j = runCatching { JSONObject(r.body) }.getOrNull() ?: return@withContext out
            val arr = j.optJSONArray("models")
            if (arr != null) for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val methods = m.optJSONArray("supportedGenerationMethods")
                val ok = methods == null || (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                if (ok) m.optString("name").takeIf { it.isNotBlank() }?.let { out += it }
            }
            token = j.optString("nextPageToken").takeIf { it.isNotBlank() }
            if (token == null) return@withContext out
        }
        out
    }
}

// ============================ Claude (official SDK) ============================

class ClaudeBackend(private val client: ClaudeClient, private val base: String = "https://api.anthropic.com") : AiBackend {
    companion object {
        fun imageBody(model: String, system: String, user: String, jpeg: ByteArray, maxTokens: Long): String = JSONObject()
            .put("model", model).put("max_tokens", maxTokens).put("system", system)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray()
                .put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", java.util.Base64.getEncoder().encodeToString(jpeg))))
                .put(JSONObject().put("type", "text").put("text", user)))))
            .toString()

        fun parseMessage(body: String): AiResult {
            val j = try { JSONObject(body) } catch (e: JSONException) { throw AiException("The service sent a reply the app could not read.") }
            val arr = j.optJSONArray("content")
            val text = if (arr == null) "" else (0 until arr.length()).joinToString("") { arr.optJSONObject(it)?.takeIf { b -> b.optString("type") == "text" }?.optString("text").orEmpty() }
            val u = j.optJSONObject("usage")
            return AiResult(text, u?.optLong("input_tokens") ?: 0L, u?.optLong("output_tokens") ?: 0L, j.optString("stop_reason") == "refusal")
        }
    }

    override suspend fun askImage(key: String, model: String, system: String, user: String, jpeg: ByteArray, maxTokens: Long): AiResult =
        withContext(Dispatchers.IO) {
            val r = Http.call("POST", "$base/v1/messages", mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01", "content-type" to "application/json"),
                imageBody(model, system, user, jpeg, maxTokens), 90_000)
            if (r.status !in 200..299) throw Http.failure(r)
            parseMessage(r.body)
        }

    override suspend fun ask(key: String, model: String, system: String, user: String, maxTokens: Long, effort: Effort, economy: Boolean) =
        client.ask(key, model, system, user, maxTokens, effort)

    override suspend fun listModels(key: String): List<String> = client.listModels(key)
}
