package com.travelmate.app.lang

import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.travelmate.app.logic.CameraOverlay
import kotlinx.coroutines.tasks.await

/**
 * Translates the text blocks of the camera page. Keeps one translator open per language pair (so the second block is fast),
 * and remembers every answer by (text, language pair): a sign that stays in view is translated once, never again.
 * Create one per camera session and call [close] when leaving the page.
 */
class CameraTranslator {
    private val clients = HashMap<String, Translator>()
    private val cache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 300
    }

    /** What is already known for this text and pair, or null. */
    @Synchronized fun cached(text: String, from: String, to: String): String? = cache[CameraOverlay.cacheKey(text, from, to)]

    @Synchronized fun remember(text: String, from: String, to: String, translated: String) { cache[CameraOverlay.cacheKey(text, from, to)] = translated }

    /** Translation of [text], from the cache when possible. Null when it could not be translated (e.g. a pack is missing). */
    suspend fun translate(text: String, from: String, to: String): String? {
        if (from == to) return text
        cached(text, from, to)?.let { return it }
        val out = runCatching { engine(text.trim(), from, to) }.getOrNull()?.trim()
        if (out.isNullOrEmpty()) return null
        remember(text, from, to, out)
        return out
    }

    /**
     * THE ONE PLACE where the translation engine for the camera page is chosen. Today: the offline ML Kit translator.
     * To use the AI / online layer instead, replace the body with:  Translations.translate(text, from, to, "text seen through the camera")
     * (live scanning should keep the offline engine, because camera frames and their text must not leave the phone in live mode).
     */
    private suspend fun engine(text: String, from: String, to: String): String = mlKit(text, from, to)

    private suspend fun mlKit(text: String, from: String, to: String): String {
        val key = "$from>$to"
        val t = synchronized(clients) {
            clients.getOrPut(key) { Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build()) }
        }
        return t.translate(text).await()
    }

    @Synchronized fun clearCache() { cache.clear() }

    fun close() {
        synchronized(clients) { clients.values.forEach { runCatching { it.close() } }; clients.clear() }
    }
}
