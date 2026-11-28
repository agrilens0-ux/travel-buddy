package com.travelmate.app.ai

import android.content.Context
import android.util.Base64
import com.travelmate.app.data.DbKey

/**
 * AI settings. Off by default. Each service's key is encrypted with the phone's hardware-backed Keystore,
 * is never shown again after saving, never written to backups, and is removed by "Remove key".
 */
class AiSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tm_ai", Context.MODE_PRIVATE)
    private companion object { const val PLAIN = "plain:" }

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) { prefs.edit().putBoolean("enabled", v).apply() }

    var provider: Provider
        get() = Provider.fromId(prefs.getString("provider", Provider.CLAUDE.id))
        set(v) { prefs.edit().putString("provider", v.id).apply() }

    /** Economy mode: cheapest model by default, short answers, low thinking effort, answers remembered. */
    var economy: Boolean
        get() = prefs.getBoolean("economy", true)
        set(v) { prefs.edit().putBoolean("economy", v).apply() }

    var includeCountry: Boolean
        get() = prefs.getBoolean("country", true)
        set(v) { prefs.edit().putBoolean("country", v).apply() }

    /** Monthly spending limit in US dollars (only meaningful when the prices are known). */
    var capUsd: Double
        get() = prefs.getFloat("cap", 2f).toDouble()
        set(v) { prefs.edit().putFloat("cap", v.toFloat()).apply() }

    /** Monthly limit on tokens (words the AI reads and writes), counted for every service. */
    var tokenCap: Long
        get() = prefs.getLong("token_cap", 300_000L)
        set(v) { prefs.edit().putLong("token_cap", v).apply() }

    // ---------------- per-service key, model, address ----------------
    private fun keyName(p: Provider) = if (p == Provider.CLAUDE) "key" else "key_${p.id}"
    private fun modelName(p: Provider) = if (p == Provider.CLAUDE) "model_explicit" else "model_${p.id}"

    fun hasKey(p: Provider = provider) = prefs.contains(keyName(p)) && apiKey(p) != null          // a key the phone can no longer decrypt counts as missing, so the screen never says "saved" when it is unusable

    fun apiKey(p: Provider = provider): String? {
        val raw = prefs.getString(keyName(p), null) ?: return null
        return decode(raw)
    }

    // A key is normally sealed by the phone's secure hardware. If that hardware refuses (some phones do), the key
    // is kept in this app's private storage instead (other apps cannot read it) so that Save always works.
    private fun decode(raw: String): String? =
        if (raw.startsWith(PLAIN)) runCatching { String(Base64.decode(raw.removePrefix(PLAIN), Base64.NO_WRAP)) }.getOrNull()
        else runCatching { String(DbKey.open(Base64.decode(raw, Base64.NO_WRAP))) }.getOrNull()

    /** True when the saved key sits in app-private storage instead of the secure hardware. */
    fun keyIsPlain(p: Provider = provider) = prefs.getString(keyName(p), null)?.startsWith(PLAIN) == true

    fun keyHint(p: Provider = provider): String = apiKey(p)?.let { "…" + it.takeLast(4) } ?: ""

    fun setApiKey(p: Provider, key: String) {
        val bytes = key.trim().toByteArray()
        val stored = try { Base64.encodeToString(DbKey.seal(bytes), Base64.NO_WRAP) } catch (e: Exception) { PLAIN + Base64.encodeToString(bytes, Base64.NO_WRAP) }
        prefs.edit().putString(keyName(p), stored).commit()
    }

    /**
     * Saves the key, then reads it back. Returns null when it works, or a short reason when the phone's secure
     * hardware could not store or read it, so the screen never claims "saved" for a key that cannot be used.
     */
    fun saveAndVerify(p: Provider, key: String): String? {
        val want = key.trim()
        return try {
            setApiKey(p, want)
            val raw = prefs.getString(keyName(p), null) ?: return "the phone did not keep it"
            val back = decode(raw)
            if (back == want) null else "the saved copy did not match"
        } catch (e: Exception) {
            prefs.edit().remove(keyName(p)).commit()
            e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")
        }
    }

    /** True when a key is stored but the phone can no longer decrypt it (e.g. its secure-hardware key was reset). */
    fun keyUnreadable(p: Provider = provider) = prefs.contains(keyName(p)) && apiKey(p) == null

    fun clearKey(p: Provider = provider) { prefs.edit().remove(keyName(p)).commit() }

    /** The model the user chose, or null if none was chosen yet. */
    fun chosenModel(p: Provider = provider): String? = prefs.getString(modelName(p), null)?.takeIf { it.isNotBlank() }

    fun setModel(p: Provider, id: String) { prefs.edit().putString(modelName(p), id.trim()).apply() }

    /** The model that will actually be used: the chosen one, else a cheap default for the service. */
    fun model(p: Provider = provider): String = chosenModel(p) ?: when (p) {
        Provider.CLAUDE -> if (economy) "claude-haiku-5-5" else Pricing.DEFAULT_MODEL
        Provider.OPENAI -> "gpt-5-mini"
        Provider.GEMINI -> "gemini-flash-latest"      // gemini-2.5-flash is being retired; this name always points at the current Flash
        Provider.CUSTOM -> ""
    }

    var customBase: String
        get() = prefs.getString("custom_base", "") ?: ""
        set(v) { prefs.edit().putString("custom_base", v.trim().trimEnd('/')).apply() }

    fun baseUrl(p: Provider = provider): String = if (p == Provider.CUSTOM) customBase else p.defaultBase

    // ---------------- prices (US dollars per million tokens) ----------------
    fun priceIn(p: Provider = provider): Double =
        if (p == Provider.CLAUDE) Pricing.find(model(p)).inPerM else prefs.getFloat("pin_${p.id}", 0f).toDouble()

    fun priceOut(p: Provider = provider): Double =
        if (p == Provider.CLAUDE) Pricing.find(model(p)).outPerM else prefs.getFloat("pout_${p.id}", 0f).toDouble()

    fun setPrices(p: Provider, inPerM: Double, outPerM: Double) {
        prefs.edit().putFloat("pin_${p.id}", inPerM.toFloat()).putFloat("pout_${p.id}", outPerM.toFloat()).apply()
    }

    fun pricesKnown(p: Provider = provider) = priceIn(p) > 0.0 || priceOut(p) > 0.0

    fun cost(p: Provider, inTokens: Long, outTokens: Long): Double =
        inTokens / 1_000_000.0 * priceIn(p) + outTokens / 1_000_000.0 * priceOut(p)

    // ---------------- this month's usage (all services together) ----------------
    private fun rollover() {
        val now = Budget.monthKey()
        if (prefs.getString("month", null) != now) {
            prefs.edit().putString("month", now).putFloat("used", 0f).putLong("tin", 0).putLong("tout", 0).putInt("cached", 0).apply()
        }
    }

    fun usedUsd(): Double { rollover(); return prefs.getFloat("used", 0f).toDouble() }
    fun usedTokens(): Pair<Long, Long> { rollover(); return prefs.getLong("tin", 0) to prefs.getLong("tout", 0) }
    fun usedTokensTotal(): Long = usedTokens().let { it.first + it.second }
    fun cacheHits(): Int { rollover(); return prefs.getInt("cached", 0) }

    fun noteCacheHit() { rollover(); prefs.edit().putInt("cached", prefs.getInt("cached", 0) + 1).apply() }

    /** Adds a finished request to this month's totals and returns its estimated cost in dollars. */
    fun record(p: Provider, inTokens: Long, outTokens: Long): Double {
        rollover()
        val c = cost(p, inTokens, outTokens)
        prefs.edit()
            .putFloat("used", prefs.getFloat("used", 0f) + c.toFloat())
            .putLong("tin", prefs.getLong("tin", 0) + inTokens)
            .putLong("tout", prefs.getLong("tout", 0) + outTokens)
            .apply()
        return c
    }

    fun resetUsage() { prefs.edit().putString("month", Budget.monthKey()).putFloat("used", 0f).putLong("tin", 0).putLong("tout", 0).putInt("cached", 0).apply() }

    /** Removes every key and setting, e.g. when the app is wiped. */
    fun wipe() { prefs.edit().clear().commit() }
}
