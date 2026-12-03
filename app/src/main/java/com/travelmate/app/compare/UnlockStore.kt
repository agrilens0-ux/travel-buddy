package com.travelmate.app.compare

import android.content.Context
import android.webkit.CookieManager
import com.travelmate.app.data.KeyValue
import com.travelmate.app.data.PrefsKeyValue
import org.json.JSONObject

/**
 * One travel website that may show a robot check to the hidden reader and that a person can "unlock" once in a visible browser.
 * [domains] are the ONLY domains whose cookies are ever kept or given back for it (the site and its sub-domains). [extraHosts] are
 * sub-domains probed as well when cookies are read. [home] is the address opened when no search is known.
 */
data class UnlockSite(val id: String, val name: String, val domains: List<String>, val home: String, val extraHosts: List<String> = emptyList()) {
    /** Is [host] the site's own domain or one of its sub-domains? (The only test that decides whether a cookie or a page belongs to the site.) */
    fun owns(host: String?): Boolean {
        val h = host?.lowercase()?.trimEnd('.') ?: return false
        return domains.any { h == it || h.endsWith(".$it") }
    }
}

/** The sites that can be unlocked. Ids are the live source ids (see [UnlockSources]) or, for sites without a reader yet, a plain id. */
object UnlockSites {
    val ALL: List<UnlockSite> = listOf(
        UnlockSite("kayak", "Kayak", listOf("kayak.co.in", "kayak.com"), "https://www.kayak.co.in/flights"),
        UnlockSite("momondo", "Momondo", listOf("momondo.in", "momondo.com"), "https://www.momondo.in/flights"),
        UnlockSite("skyscanner", "Skyscanner", listOf("skyscanner.co.in", "skyscanner.net", "skyscanner.com"), "https://www.skyscanner.co.in/"),
        UnlockSite("ixigo", "ixigo", listOf("ixigo.com"), "https://www.ixigo.com/flights"),
        UnlockSite("yatra", "Yatra", listOf("yatra.com"), "https://www.yatra.com/flights"),
        UnlockSite("emt", "EaseMyTrip", listOf("easemytrip.com"), "https://www.easemytrip.com/flights.html"),
        UnlockSite("ct", "Cleartrip", listOf("cleartrip.com"), "https://www.cleartrip.com/flights"),
        UnlockSite("gb", "Goibibo", listOf("goibibo.com"), "https://www.goibibo.com/flights/"),
        UnlockSite("mmt", "MakeMyTrip", listOf("makemytrip.com"), "https://www.makemytrip.com/flights/"),
        UnlockSite("gh", "Google Hotels", listOf("google.com"), "https://www.google.com/travel/hotels?hl=en"),
        UnlockSite("agoda", "Agoda", listOf("agoda.com"), "https://www.agoda.com/"),
    )
    fun byId(id: String): UnlockSite? = ALL.firstOrNull { it.id == id }
}

/** The WebView cookie jar, behind a small interface so the store can be tested without Android. */
interface CookieJarAccess {
    /** The `name=value; name2=value2` header for [url] (null when none). */
    fun header(url: String): String?
    fun set(url: String, cookie: String)
    fun removeAll()
    fun flush()
}

class WebViewCookieJar : CookieJarAccess {
    private val cm get() = CookieManager.getInstance()
    override fun header(url: String): String? = runCatching { cm.getCookie(url) }.getOrNull()
    override fun set(url: String, cookie: String) { runCatching { cm.setCookie(url, cookie) } }
    override fun removeAll() { runCatching { cm.removeAllCookies(null) } }
    override fun flush() { runCatching { cm.flush() } }
}

/**
 * The one-time unlock of a site: the cookies the site gave to a REAL person who passed its robot check in the visible browser, kept for that site
 * only. Rules (no evasion): only cookies of the site's own domains are read or restored (never another site's, never a third party's); a pass
 * that stops working is dropped ("Unlock again"); [forget] removes one site, [forgetAll] and the erase-all list remove everything; the file
 * `tm_compare_unlock` is on the wipe list and is not in the backup (BackupSettings is a whitelist, and Android backup is switched off).
 * Nothing here solves, clicks or hides anything.
 */
class UnlockStore(private val kv: KeyValue, private val jar: CookieJarAccess = WebViewCookieJar(), private val now: () -> Long = System::currentTimeMillis) {
    companion object {
        const val PREFS = "tm_compare_unlock"
        /** A pass older than this is shown as "old"; the site decides whether it still works. */
        const val OLD_MS = 30L * 24 * 3_600_000
        @Volatile private var inst: UnlockStore? = null
        fun get(ctx: Context): UnlockStore = inst ?: synchronized(this) { inst ?: UnlockStore(PrefsKeyValue(ctx.applicationContext, PREFS)).also { inst = it } }
        /** The visible unlock screen is open: no search starts meanwhile (the cookie jar is shared by every WebView of the app). */
        @Volatile var sessionOpen = false
    }

    private fun key(id: String) = "ck_$id"
    private fun atKey(id: String) = "at_$id"
    private fun againKey(id: String) = "again_$id"

    /** Parses a `a=b; c=d` header into pairs (values may contain `=`). */
    internal fun parse(header: String?): Map<String, String> =
        (header ?: "").split(';').mapNotNull { p -> val i = p.indexOf('='); if (i <= 0) null else p.substring(0, i).trim() to p.substring(i + 1).trim() }.toMap()

    private fun hosts(site: UnlockSite): List<String> = (site.domains.flatMap { listOf(it, "www.$it") } + site.extraHosts).distinct()

    /** Reads the site's cookies from the jar (own domains only) and keeps them. Returns how many were kept; 0 keeps nothing and leaves the site locked. */
    fun capture(siteId: String): Int {
        val site = UnlockSites.byId(siteId) ?: return 0
        val out = JSONObject()
        var n = 0
        for (h in hosts(site)) {
            if (!site.owns(h)) continue
            val m = parse(jar.header("https://$h/"))
            if (m.isEmpty()) continue
            val o = JSONObject(); m.forEach { (k, v) -> o.put(k, v) }
            out.put(h, o); n += m.size
        }
        if (n == 0) return 0
        kv.put(key(siteId), out.toString()); kv.put(atKey(siteId), now().toString()); kv.put(againKey(siteId), null)
        return n
    }

    /** Puts the kept cookies of [siteId] into the jar (scoped to the site's domain). Returns true when there was something to put. */
    fun restore(siteId: String): Boolean {
        val site = UnlockSites.byId(siteId) ?: return false
        val saved = runCatching { JSONObject(kv.get(key(siteId)) ?: return false) }.getOrNull() ?: return false
        var any = false
        for (h in saved.keys()) {
            if (!site.owns(h)) continue                       // a stored cookie of a foreign host is never given back
            val o = saved.getJSONObject(h)
            val dom = site.domains.first { h == it || h.endsWith(".$it") }
            for (k in o.keys()) {
                if (k.isBlank() || k.any { it == ';' || it == ' ' }) continue
                jar.set("https://$h/", "$k=${o.getString(k)}; Domain=$dom; Path=/; Secure")
                any = true
            }
        }
        if (any) jar.flush()
        return any
    }

    fun hasPass(siteId: String): Boolean = kv.get(key(siteId)) != null
    /** True when a pass is kept and the site did not refuse it since. */
    fun isUnlocked(siteId: String): Boolean = hasPass(siteId) && kv.get(againKey(siteId)) == null
    /** True when a pass was kept but the site refused it: the row says "Unlock again". */
    fun needsUnlockAgain(siteId: String): Boolean = kv.get(againKey(siteId)) != null
    fun unlockedAt(siteId: String): Long = kv.get(atKey(siteId))?.toLongOrNull() ?: 0L
    fun isOld(siteId: String): Boolean = hasPass(siteId) && now() - unlockedAt(siteId) > OLD_MS

    /** The site refused the kept pass (robot check again): remember it, so the button reads "Unlock again". The cookies are dropped. */
    fun markRefused(siteId: String) { if (isUnlocked(siteId)) { kv.put(key(siteId), null); kv.put(againKey(siteId), now().toString()) } }

    /** The site accepted the pass: keep whatever fresh cookies it handed out (the pass slides along). Only when the site is unlocked. */
    fun refresh(siteId: String) { if (isUnlocked(siteId)) { val at = unlockedAt(siteId); if (capture(siteId) > 0) kv.put(atKey(siteId), at.toString()) } }

    /** "Forget unlock" for one site. */
    fun forget(siteId: String) { kv.put(key(siteId), null); kv.put(atKey(siteId), null); kv.put(againKey(siteId), null) }
    fun forgetAll() { UnlockSites.ALL.forEach { forget(it.id) } }

    /** Short phrase for the Sources sheet. */
    fun label(siteId: String): String = when {
        isUnlocked(siteId) -> "Unlocked" + ageText(siteId)
        needsUnlockAgain(siteId) -> "Unlock expired: unlock again"
        else -> "Needs a one-time unlock"
    }

    private fun ageText(siteId: String): String {
        val d = ((now() - unlockedAt(siteId)) / 86_400_000L).toInt()
        return if (d <= 0) " today" else if (d == 1) " 1 day ago" else " $d days ago"
    }
}
