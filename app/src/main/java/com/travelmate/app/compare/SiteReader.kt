package com.travelmate.app.compare

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.travelmate.app.compare.parsers.Guards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

/**
 * Loads ONE search page in an off-screen WebView (never shown, never attached to a window), reads `document.body.innerText` about twice a second
 * until the site's results are there or the time is up, scrolls and clicks "load more" like a person would, and says how it ended.
 * Desktop user agent so the page has the text the parsers expect; a private session every time (no cookies or storage kept); images, fonts, media
 * and ad/tracking scripts are not downloaded. No evasion: no fingerprint changes, no proxy, no captcha help. A block page is reported, nothing else.
 */
class SiteReader(private val app: Context) {

    enum class End { RESULTS, TIMEOUT, BLOCKED, NO_LOAD, STATIC }

    /** What a read produced: the page texts to parse, how it ended and what it cost. */
    class Outcome(
        val snapshots: List<String>, val end: End, val http: Int, val error: String?, val finalUrl: String, val seconds: Double, val rxBytes: Long, val note: String = "",
    )

    companion object {
        const val TAG = "CompareLive"
        private val AD_HOSTS = listOf(
            "doubleclick.net", "googlesyndication.com", "google-analytics.com", "googletagmanager.com", "googletagservices.com",
            "facebook.net", "connect.facebook.com", "hotjar.com", "criteo.", "adservice.", "taboola.com", "outbrain.com",
            "scorecardresearch.com", "clarity.ms", "amazon-adsystem.com", "adnxs.com", "moatads.com", "branch.io", "appsflyer.com",
            "segment.io", "segment.com", "mixpanel.com", "clevertap", "webengage", "newrelic.com", "nr-data.net", "sentry.io",
        )
        private val BLOCK_EXT = Regex("""\.(png|jpe?g|gif|webp|avif|svg|ico|woff2?|ttf|otf|eot|mp4|webm|mp3|m4a|ogg)(\?|$)""", RegexOption.IGNORE_CASE)

        /** The WebView's own Chrome version, so the desktop user agent is at least consistent with the engine. */
        fun desktopUserAgent(): String {
            val v = try { WebView.getCurrentWebViewPackage()?.versionName?.substringBefore('.') } catch (_: Throwable) { null } ?: "131"
            return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$v.0.0.0 Safari/537.36"
        }

        /** Should this sub-request be dropped (pictures, fonts, media, ad and tracking hosts)? The page itself and its scripts always load. */
        fun shouldBlock(url: String, host: String, isMainFrame: Boolean): Boolean = !isMainFrame && (BLOCK_EXT.containsMatchIn(url) || AD_HOSTS.any { host.contains(it) })
    }

    private class Probe {
        @Volatile var started = false
        @Volatile var finished = false
        @Volatile var httpStatus = 0
        @Volatile var mainError: String? = null
        @Volatile var finalUrl = ""
    }

    private fun jsString(raw: String?): String {
        if (raw == null || raw == "null") return ""
        return try { JSONTokener(raw).nextValue() as? String ?: "" } catch (_: Throwable) { "" }
    }

    private suspend fun eval(wv: WebView, js: String): String = suspendCancellableCoroutine { c ->
        try { wv.evaluateJavascript(js) { if (c.isActive) c.resume(jsString(it)) } } catch (e: Throwable) { if (c.isActive) c.resume("") }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun newWebView(probe: Probe): WebView {
        val wv = WebView(app)
        wv.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true
            userAgentString = desktopUserAgent()
            useWideViewPort = true; loadWithOverviewMode = true
            loadsImagesAutomatically = false; blockNetworkImage = true
            mediaPlaybackRequiresUserGesture = true
            cacheMode = WebSettings.LOAD_DEFAULT
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            allowFileAccess = false; allowContentAccess = false
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
        wv.layout(0, 0, 1400, 900)            // never attached to a window: a manual layout gives the page a desktop-sized viewport
        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, r: WebResourceRequest): WebResourceResponse? {
                if (shouldBlock(r.url.toString(), r.url.host ?: "", r.isForMainFrame))
                    return WebResourceResponse("text/plain", "UTF-8", 200, "OK", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                return null
            }
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { probe.started = true; probe.finalUrl = url }
            override fun onPageFinished(view: WebView, url: String) { probe.finished = true; probe.finalUrl = url }
            override fun onReceivedHttpError(view: WebView, r: WebResourceRequest, e: WebResourceResponse) { if (r.isForMainFrame) probe.httpStatus = e.statusCode }
            override fun onReceivedError(view: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.isForMainFrame) probe.mainError = e.description?.toString() ?: "error ${e.errorCode}" }
        }
        return wv
    }

    /** Reads of unlocked sites running right now: the cookie jar is shared by every WebView, so while one runs nobody wipes it. */
    private val unlockedActive = java.util.concurrent.atomic.AtomicInteger(0)

    /** Private session: nothing from an earlier run is kept (the shared cookie jar is only wiped when no unlocked-site read depends on it). */
    private fun cleanSession(wv: WebView, wipeJar: Boolean = true) {
        runCatching {
            if (wipeJar) { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush(); WebStorage.getInstance().deleteAllData() }
            wv.clearCache(true); wv.clearHistory()
        }
    }

    /** The search ended: nothing of any site stays in the cookie jar (the kept unlock cookies live in [UnlockStore], not here). */
    fun endSearch() { runCatching { if (unlockedActive.get() == 0) { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush() } } }

    private suspend fun clickText(wv: WebView, pattern: String): String {
        val js = "(function(){var rx=new RegExp(${org.json.JSONObject.quote(pattern)},'i');" +
            "var els=document.querySelectorAll('button,a,[role=button],[role=link]');" +
            "for(var i=0;i<els.length;i++){var t=(els[i].innerText||'').trim();if(t.length>0&&t.length<60&&rx.test(t)){els[i].click();return t;}}return '';})()"
        return eval(wv, js)
    }

    private suspend fun scroll(wv: WebView, px: Int) {
        eval(wv, "(function(){window.scrollBy(0,$px);document.querySelectorAll('*').forEach(function(e){if(e.scrollHeight>e.clientHeight+200&&e.clientHeight>300){var s=getComputedStyle(e).overflowY;if(s==='auto'||s==='scroll')e.scrollTop+=$px;}});return 'ok';})()")
    }

    /** Reads one source. Safe to call from any coroutine (the WebView work happens on the main thread). Cancelling the coroutine destroys the WebView. */
    suspend fun read(url: String, src: LiveSource, nights: Int): Outcome = withContext(Dispatchers.Main.immediate) {
        val probe = Probe()
        val t0 = SystemClock.elapsedRealtime()
        val rx0 = TrafficStats.getUidRxBytes(Process.myUid())
        val wv = newWebView(probe)
        val snaps = ArrayList<String>()
        var end = End.TIMEOUT
        var note = ""
        val unlockId = UnlockSites.byId(src.id)?.id          // a site the user unlocked once: its own kept cookies are put back (see UnlockStore)
        var countedUnlock = false
        try {
            if (unlockId != null) { unlockedActive.incrementAndGet(); countedUnlock = true; cleanSession(wv, wipeJar = false); UnlockStore.get(app).restore(unlockId) }
            else cleanSession(wv, wipeJar = unlockedActive.get() == 0)
            wv.loadUrl(url)
            val deadline = t0 + src.timeoutMs
            var bestText = ""; var bestRows = 0
            var lastText = ""
            var matchedAt = -1L; var blockedSince = -1L
            var stableLen = -1; var stableSince = t0; var lastNudge = 0L
            suspend fun poll(): Pair<String, Int> {
                val raw = eval(wv, "(document.title||'')+'\\u0001'+(document.body ? document.body.innerText : '')")
                val text = raw.substringAfter('\u0001', "").replace(' ', ' ').replace(' ', ' ').replace(' ', ' ')
                val n = LiveSources.rowCount(src, text, nights)
                if (n > bestRows || (n == bestRows && text.length > bestText.length)) { bestText = text; bestRows = n }
                lastText = text
                return text to n
            }
            while (SystemClock.elapsedRealtime() < deadline) {
                delay(500)
                if (probe.mainError != null && !probe.started) { end = End.NO_LOAD; break }
                val (text, n) = poll()
                val now = SystemClock.elapsedRealtime()
                if (n >= src.readyRows) { if (matchedAt < 0) matchedAt = now; if (now - matchedAt >= src.settleMs) { end = End.RESULTS; break } else continue }
                // a robot-check or rate-limit page gets 6 s to clear by itself (nothing is done to help it); then it is a block
                val http = probe.httpStatus
                if ((http == 403 || http == 429) && n < 2 || Guards.looksBlocked(text, n)) {
                    if (blockedSince < 0) blockedSince = now
                    if (now - blockedSince > 6_000 || http == 429) { end = End.BLOCKED; note = if (http in 400..599) "HTTP $http" else "robot check"; break }
                } else blockedSince = -1
                // a page that finished loading and no longer changes is not going to give results (a form, a "no results" page)
                if (text.length != stableLen) { stableLen = text.length; stableSince = now }
                // an unlocked site whose list stays empty gets a person's nudge: a gentle scroll every 3 s (lazy lists only draw cards in view)
                else if (unlockId != null && n == 0 && probe.finished && now - stableSince > 3_000 && now - lastNudge > 3_000) { lastNudge = now; scroll(wv, 700) }
                if (probe.finished && now - t0 > 12_000 && now - stableSince > 8_000) { end = End.STATIC; break }
            }
            if (end == End.TIMEOUT && bestRows >= src.readyRows) end = End.RESULTS
            if (end == End.RESULTS || bestRows > 0) {
                snaps += bestText
                for (c in src.clicks) { if (clickText(wv, c).isNotEmpty()) { delay(1200); val (t, _) = poll(); snaps += t } }
                for (i in 0 until src.scrolls) { scroll(wv, src.scrollPx); delay(900); val (t, _) = poll(); snaps += t }
            } else snaps += lastText.ifBlank { bestText }
            if (probe.mainError != null && snaps.all { it.length < 40 }) { end = End.NO_LOAD; note = probe.mainError ?: "" }
            else if (!probe.started) { end = End.NO_LOAD; note = "no page loaded" }
            if (unlockId != null && end == End.RESULTS) UnlockStore.get(app).refresh(unlockId)          // the site accepted the pass: keep the cookies it just handed out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "read failed", e)
            end = End.NO_LOAD; note = "${e.javaClass.simpleName}"
        } finally {
            if (countedUnlock) unlockedActive.decrementAndGet()
            withContext(NonCancellable) {
                try { wv.stopLoading(); wv.loadUrl("about:blank"); wv.visibility = View.GONE; wv.destroy() } catch (_: Throwable) {}
            }
        }
        val rx1 = TrafficStats.getUidRxBytes(Process.myUid())
        val sec = (SystemClock.elapsedRealtime() - t0) / 1000.0
        Log.i(TAG, "READ ${src.name} end=$end s=${"%.1f".format(sec)} snaps=${snaps.size} http=${probe.httpStatus} rx=${if (rx0 >= 0 && rx1 >= 0) rx1 - rx0 else -1} note=$note")
        Outcome(snaps.distinct(), end, probe.httpStatus, probe.mainError, probe.finalUrl, sec, if (rx0 >= 0 && rx1 >= 0) rx1 - rx0 else -1, note)
    }
}
