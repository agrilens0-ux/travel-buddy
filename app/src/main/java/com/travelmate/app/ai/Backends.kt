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
}

internal object Http {
    data class Response(val status: Int, val body: String)

    fun call(method: String, url: String, headers: Map<String, String>, body: String? = null, readTimeoutMs: Int = 60_000): Response {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.requestMethod = method
            c.connectTimeout = 15_000; c.readTimeout = readTimeoutMs
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return Response(code, text)
        } catch (e: IOException) {
            throw AiException("No internet connection, or the service could not be reached.")
        }
    }

    /** Turns a failed response into a plain message. The response text is never shown whole, and the key never appears. */
    fun failure(r: Response): AiException {
        val text = r.body.lowercase()
        val msg = runCatching { JSONObject(r.body).optJSONObject("error")?.optString("message").orEmpty() }.getOrDefault("")
        return AiException(
            when {
                r.status == 401 || r.status == 403 || "api_key_invalid" in text || "api key not valid" in text || "invalid_api_key" in text ->
                    "Your API key was rejected. Check it in Settings."
                r.status == 404 -> "That model or address was not found. Pick another model in Settings."
                r.status == 429 -> "Too many requests, or your plan's quota is used up. Wait a bit or check your plan."
                r.status >= 500 -> "The AI service is having trouble right now. Try again shortly."
                else -> "The request was refused by the service" + if (msg.isNotBlank()) ": ${msg.take(160)}" else " (${r.status})."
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
    private fun modelPath(model: String) = "models/" + model.removePrefix("models/")

    override suspend fun ask(key: String, model: String, system: String, user: String, maxTokens: Long, effort: Effort, economy: Boolean): AiResult =
        withContext(Dispatchers.IO) {
            fun body(noThinking: Boolean) = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", user)))))
                .put("generationConfig", JSONObject().put("maxOutputTokens", maxTokens).also {
                    if (noThinking) it.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                })
                .toString()

            // Fast "flash" models can skip hidden thinking, which saves tokens. Other models keep it.
            val canSkip = (economy || effort == Effort.LOW) && "flash" in model
            var r = Http.call("POST", "$base/${modelPath(model)}:generateContent", headers(key), body(canSkip))
            if (r.status == 400 && canSkip && "thinking" in r.body.lowercase()) r = Http.call("POST", "$base/${modelPath(model)}:generateContent", headers(key), body(false))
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

class ClaudeBackend(private val client: ClaudeClient) : AiBackend {
    override suspend fun ask(key: String, model: String, system: String, user: String, maxTokens: Long, effort: Effort, economy: Boolean) =
        client.ask(key, model, system, user, maxTokens, effort)

    override suspend fun listModels(key: String): List<String> = client.listModels(key)
}
