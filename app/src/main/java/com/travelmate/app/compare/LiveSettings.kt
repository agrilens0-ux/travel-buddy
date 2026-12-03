package com.travelmate.app.compare

import android.content.Context
import com.travelmate.app.data.KeyValue
import com.travelmate.app.data.PrefsKeyValue
import org.json.JSONObject

/**
 * The choices of the live comparison, kept in the settings file `tm_compare_live`:
 *  - `consent`: the first-use explanation was accepted (never part of a backup: every phone asks once);
 *  - `mobile`: allow mobile data (default false = Wi-Fi only);
 *  - `srcs`: which sources are switched on or off when different from their default;
 *  - `notify`: show a (generic) notification when a search finished while the app was in the background.
 */
class LiveSettings(private val kv: KeyValue) {
    constructor(ctx: Context) : this(PrefsKeyValue(ctx, PREFS))

    fun consented(): Boolean = kv.get(K_CONSENT) == "1"
    fun setConsented(on: Boolean) = kv.put(K_CONSENT, if (on) "1" else null)

    fun mobileDataAllowed(): Boolean = kv.get(K_MOBILE) == "1"
    fun setMobileDataAllowed(on: Boolean) = kv.put(K_MOBILE, if (on) "1" else "0")

    fun notifyWhenDone(): Boolean = kv.get(K_NOTIFY) == "1"
    fun setNotifyWhenDone(on: Boolean) = kv.put(K_NOTIFY, if (on) "1" else "0")

    private fun overrides(): JSONObject = runCatching { JSONObject(kv.get(K_SRCS) ?: "{}") }.getOrDefault(JSONObject())

    fun enabled(src: LiveSource): Boolean = overrides().let { if (it.has(src.id)) it.optBoolean(src.id, src.defaultOn) else src.defaultOn }

    fun setEnabled(src: LiveSource, on: Boolean) {
        val o = overrides()
        if (on == src.defaultOn) o.remove(src.id) else o.put(src.id, on)
        kv.put(K_SRCS, if (o.length() == 0) null else o.toString())
    }

    companion object {
        const val PREFS = "tm_compare_live"
        const val K_CONSENT = "consent"
        const val K_MOBILE = "mobile"
        const val K_NOTIFY = "notify"
        const val K_SRCS = "srcs"
    }
}
