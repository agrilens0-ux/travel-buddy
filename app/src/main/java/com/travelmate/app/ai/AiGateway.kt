package com.travelmate.app.ai

import android.content.Context
import com.travelmate.app.data.AiCacheEntry
import com.travelmate.app.data.AppDb
import java.security.MessageDigest

enum class Kind(val saved: Boolean = true) { GUIDE, INSIGHT, PLAN, TEST(false), TRANSLATE(false), CONVERSATION(false) }

/**
 * The one place every AI request goes through. It picks the service the user chose, keeps answers short in
 * economy mode, refuses to pass the monthly token limit, remembers answers so a repeat question is free and
 * works offline, and keeps this month's usage.
 */
class AiGateway(
    context: Context,
    val settings: AiSettings,
    private val backendFor: (Provider) -> AiBackend = { p -> defaultBackend(p, settings) },
) {
    private val app = context.applicationContext

    companion object {
        const val MAX_SAVED = 150
        const val IMAGE_TOKENS = 1600L      // rough allowance for one photo when checking the monthly limit
        private const val DAY = 86_400_000L

        fun defaultBackend(p: Provider, s: AiSettings): AiBackend = when (p) {
            Provider.CLAUDE -> ClaudeBackend(ClaudeClient())
            Provider.OPENAI -> OpenAiBackend(p.defaultBase, official = true)
            Provider.GEMINI -> GeminiBackend(p.defaultBase)
            Provider.CUSTOM -> OpenAiBackend(s.customBase, official = false)
        }

        /** Short answers cost fewer tokens. Hidden "thinking" also counts, so the limits leave a little room for it. */
        fun economyCap(kind: Kind): Long = when (kind) { Kind.GUIDE -> 1500L; Kind.INSIGHT -> 1200L; Kind.PLAN -> 3500L; Kind.TEST -> 64L; Kind.TRANSLATE -> 2000L }

        fun hash(provider: Provider, model: String, system: String, user: String): String =
            MessageDigest.getInstance("SHA-256").digest("${provider.id}|$model|$system|$user".toByteArray())
                .joinToString("") { "%02x".format(it) }
    }

    /** The output allowance that will really be used. Economy mode lowers it. */
    fun effectiveMax(kind: Kind, requested: Long): Long = if (settings.economy) minOf(requested, economyCap(kind)) else requested

    /** Translations keep their exact prompt (no "be brief"), and are never saved in the answer cache. */
    private fun systemFor(kind: Kind, system: String) =
        if (settings.economy && kind != Kind.TRANSLATE) "$system\nBe brief: use as few words as possible while staying accurate and useful." else system

    /** Whether the saved answer for this exact request exists, so the UI can say "no tokens needed". */
    suspend fun cachedAnswer(kind: Kind, system: String, user: String): AiCacheEntry? {
        if (kind == Kind.TEST || kind == Kind.TRANSLATE) return null
        val p = settings.provider
        val e = AppDb.get(app).aiCache().get(hash(p, settings.model(p), systemFor(kind, system), user)) ?: return null
        val ttl = if (kind == Kind.PLAN) DAY else 30 * DAY
        return if (System.currentTimeMillis() - e.timeMillis <= ttl) e else null
    }

    /** [keep] false: neither the question nor the answer is saved in the answer cache (private text such as a conversation). */
    suspend fun ask(kind: Kind, system: String, user: String, maxTokens: Long, effort: Effort, keep: Boolean = true): AiResult {
        val p = settings.provider
        val model = settings.model(p)
        val sys = systemFor(kind, system)
        val cache = AppDb.get(app).aiCache()

        // 1. a saved answer: free, instant, and works with no internet
        (if (keep) cachedAnswer(kind, system, user) else null)?.let {
            settings.noteCacheHit()
            return AiResult(it.answer, 0, 0, refused = false, cached = true)
        }

        // 2. checks before spending anything
        val key = settings.apiKey(p) ?: throw AiException("No API key saved for ${p.label}. Add it in Menu > AI settings.")
        if (model.isBlank()) throw AiException("Choose a model for ${p.label} in Settings.")
        if (p == Provider.CUSTOM && !p.validBase(settings.customBase)) throw AiException("Enter the service's web address (it must start with https://) in Settings.")
        val max = effectiveMax(kind, maxTokens)
        val worst = Pricing.estimateTokens(sys + user) + max
        if (settings.usedTokensTotal() + worst > settings.tokenCap)
            throw AiException("This could pass your monthly limit of ${settings.tokenCap / 1000}K tokens. Raise it in Settings, or turn on economy mode.")

        // 3. ask the chosen service
        val effortUsed = if (settings.economy) Effort.LOW else effort
        val r = backendFor(p).ask(key, model, sys, user, max, effortUsed, settings.economy)

        // 4. keep count, and keep the answer
        settings.record(p, r.inputTokens, r.outputTokens)
        if (keep && kind != Kind.TEST && kind != Kind.TRANSLATE && !r.refused && r.text.isNotBlank()) {
            cache.put(AiCacheEntry(hash(p, model, sys, user), kind.name, user, r.text.trim(), System.currentTimeMillis()))
            cache.trim(MAX_SAVED)
        }
        return r
    }

    /**
     * Sends ONE photo to the chosen service and returns its answer. Never saved in the answer cache.
     * Call this only after the user tapped to send. The photo should already be a small JPEG.
     */
    suspend fun askImage(system: String, user: String, jpeg: ByteArray, maxTokens: Long): AiResult {
        val p = settings.provider
        val model = settings.model(p)
        val key = settings.apiKey(p) ?: throw AiException("No API key saved for ${p.label}. Add it in Menu > AI settings.")
        if (model.isBlank()) throw AiException("Choose a model for ${p.label} in Settings.")
        if (p == Provider.CUSTOM && !p.validBase(settings.customBase)) throw AiException("Enter the service's web address (it must start with https://) in Settings.")
        val worst = Pricing.estimateTokens(system + user) + IMAGE_TOKENS + maxTokens
        if (settings.usedTokensTotal() + worst > settings.tokenCap)
            throw AiException("This could pass your monthly limit of ${settings.tokenCap / 1000}K tokens. Raise it in Settings.")
        val r = backendFor(p).askImage(key, model, systemFor(Kind.GUIDE, system), user, jpeg, maxTokens)
        settings.record(p, r.inputTokens, r.outputTokens)
        return r
    }

    /**
     * Sends ONE short recording (WAV bytes) to the chosen service and returns the transcript. Only Gemini listens; other services
     * answer with a plain message. Counts against the monthly limit. Never saved in the answer cache, never logged.
     */
    suspend fun askAudio(system: String, user: String, wav: ByteArray, maxTokens: Long = GeminiListen.MAX_OUT_TOKENS): AiResult {
        val p = settings.provider
        if (p != Provider.GEMINI) throw AiException(GeminiListen.NOT_GEMINI)
        val model = settings.model(p)
        val key = settings.apiKey(p) ?: throw AiException("No API key saved for ${p.label}. Add it in Menu > AI settings.")
        if (model.isBlank()) throw AiException("Choose a model for ${p.label} in Settings.")
        val worst = Pricing.estimateTokens(system + user) + GeminiListen.estimateTokens(wav.size) + maxTokens
        if (settings.usedTokensTotal() + worst > settings.tokenCap)
            throw AiException("This could pass your monthly limit of ${settings.tokenCap / 1000}K tokens. Raise it in Settings.")
        val r = backendFor(p).askAudio(key, model, system, user, wav, maxTokens)
        settings.record(p, r.inputTokens, r.outputTokens)
        return r
    }

    /** Free: asks the service which models this key can use. A working list also proves the key is valid. */
    suspend fun listModels(p: Provider = settings.provider): List<String> {
        val key = settings.apiKey(p) ?: throw AiException("Save a key for ${p.label} first.")
        if (p == Provider.CUSTOM && !p.validBase(settings.customBase)) throw AiException("Enter the web address first (it must start with https://).")
        val ids = backendFor(p).listModels(key)
        return ModelPicker.chatModels(p, ids).ifEmpty { ids }
    }

    /** Removes saved answers older than 30 days. Called when the app opens. */
    suspend fun tidy() { AppDb.get(app).aiCache().prune(System.currentTimeMillis() - 30 * DAY) }
}
