package com.travelmate.app.ai

/** The AI services the user can choose from. Each uses the user's own key; nothing goes through any server of ours. */
enum class Provider(
    val id: String,
    val label: String,
    val defaultBase: String,
    val keyPrefix: String?,
    val keyHelp: String,
    val note: String,
) {
    CLAUDE("claude", "Claude (Anthropic)", "https://api.anthropic.com", "sk-ant-", "Create a key at console.anthropic.com", "Careful, accurate answers."),
    OPENAI("openai", "ChatGPT (OpenAI)", "https://api.openai.com/v1", "sk-", "Create a key at platform.openai.com/api-keys", "Widely used, many model sizes."),
    GEMINI("gemini", "Gemini (Google)", "https://generativelanguage.googleapis.com/v1beta", "AIza", "Create a key at aistudio.google.com/apikey", "Fast, has a free tier in many regions."),
    CUSTOM("custom", "Other (OpenAI-compatible)", "", null, "Any service that speaks the OpenAI chat format: DeepSeek, Mistral, Groq, OpenRouter, a server on your own network", "Enter its web address and model name."),
    ;

    companion object {
        fun fromId(id: String?): Provider = entries.firstOrNull { it.id == id } ?: CLAUDE
    }

    /** Light sanity check on what was pasted, so an obvious mistake is caught before anything is saved. */
    fun looksLikeKey(key: String): Boolean {
        val k = key.trim()
        if (k.length < 12 || k.any { it.isWhitespace() }) return false
        return keyPrefix == null || k.startsWith(keyPrefix)
    }

    /** Only web addresses over HTTPS are accepted (plain HTTP only for a server on this same phone, used in tests). */
    fun validBase(url: String): Boolean {
        val u = url.trim().trimEnd('/')
        return u.startsWith("https://") && u.length > 12 && !u.contains(' ') ||
            u.startsWith("http://127.0.0.1") || u.startsWith("http://localhost")
    }
}

/** Chooses sensible models from the list a provider returns, so the user starts with a cheap, current one. */
object ModelPicker {
    private val blocked = Regex("""embed|whisper|tts|dall|image|audio|realtime|transcribe|moderation|davinci|babbage|search|computer|vision-preview|aqa|imagen|veo|live|guard""", RegexOption.IGNORE_CASE)

    /** Chat-capable models only, newest-looking first. */
    fun chatModels(provider: Provider, ids: List<String>): List<String> {
        val clean = ids.map { it.removePrefix("models/") }.filter { !blocked.containsMatchIn(it) }.distinct()
        val keep = when (provider) {
            Provider.OPENAI -> clean.filter { it.startsWith("gpt-") || Regex("""^o\d""").containsMatchIn(it) || it.startsWith("chatgpt-") }
            Provider.GEMINI -> clean.filter { it.startsWith("gemini-") || it.startsWith("gemma-") }
            else -> clean
        }
        return keep.sortedWith(compareByDescending<String> { version(it) }.thenBy { it })
    }

    private fun version(id: String): Double =
        Regex("""(\d+(?:\.\d+)?)""").find(id)?.value?.toDoubleOrNull() ?: 0.0

    /** The cheapest sensible default for [provider] from [ids], or null if nothing suitable. */
    fun pickCheap(provider: Provider, ids: List<String>): String? {
        val list = chatModels(provider, ids)
        return when (provider) {
            Provider.CLAUDE -> list.firstOrNull { it == "claude-haiku-5-5" } ?: list.firstOrNull { "haiku" in it } ?: list.firstOrNull()
            Provider.OPENAI -> list.firstOrNull { Regex("""^gpt-\d+(\.\d+)?-mini$""").matches(it) } ?: list.firstOrNull { "mini" in it && !it.contains("preview") }
                ?: list.firstOrNull { it.startsWith("gpt-") }
            Provider.GEMINI -> list.firstOrNull { Regex("""^gemini-\d+(\.\d+)?-flash$""").matches(it) } ?: list.firstOrNull { "flash" in it && "lite" !in it && "preview" !in it }
                ?: list.firstOrNull { "flash" in it } ?: list.firstOrNull()
            Provider.CUSTOM -> null
        }
    }

    /** Models that spend hidden "thinking" tokens, so they need a bigger output allowance. */
    fun isReasoning(provider: Provider, model: String): Boolean = when (provider) {
        Provider.OPENAI -> Regex("""^(o\d|gpt-5)""").containsMatchIn(model)
        Provider.GEMINI -> Regex("""^gemini-(2\.5|3)""").containsMatchIn(model)
        else -> false
    }
}
