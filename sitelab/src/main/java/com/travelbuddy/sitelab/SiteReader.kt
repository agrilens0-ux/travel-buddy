package com.travelbuddy.sitelab

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceError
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
 * Loads one search page in an off-screen WebView (never shown), reads document.body.innerText every ~500 ms until the site's
 * "results are here" condition or a timeout, optionally clicks / scrolls, and says what kind of page it was.
 * No evasion: no fingerprint changes, no proxy, no captcha help. A block is reported and that is all.
 */
class SiteReader(private val app: Context) {

    companion object {
        const val TAG = "SiteLab"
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
    }

    private class Probe {
        @Volatile var started = false
        @Volatile var finished = false
        @Volatile var httpStatus = 0
        @Volatile var mainError: String? = null
        @Volatile var finalUrl = ""
        @Volatile var requests = 0
        @Volatile var blocked = 0
    }

    private fun jsString(raw: String?): String {
        if (raw == null || raw == "null") return ""
        return try { JSONTokener(raw).nextValue() as? String ?: "" } catch (_: Throwable) { "" }
    }

    private suspend fun eval(wv: WebView, js: String): String = suspendCancellableCoroutine { c ->
        try { wv.evaluateJavascript(js) { c.resume(jsString(it)) } } catch (e: Throwable) { c.resume("") }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun newWebView(probe: Probe, ua: String): WebView {
        val wv = WebView(app)
        wv.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true
            userAgentString = ua
            useWideViewPort = true; loadWithOverviewMode = true
            loadsImagesAutomatically = false; blockNetworkImage = true
            mediaPlaybackRequiresUserGesture = true
            cacheMode = WebSettings.LOAD_DEFAULT
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
        wv.layout(0, 0, 1400, 900)            // never attached to a window: a manual layout gives the page a desktop-sized viewport
        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, r: WebResourceRequest): WebResourceResponse? {
                probe.requests++
                val u = r.url.toString()
                val host = r.url.host ?: ""
                if (!r.isForMainFrame && (BLOCK_EXT.containsMatchIn(u) || AD_HOSTS.any { host.contains(it) })) {
                    probe.blocked++
                    return WebResourceResponse("text/plain", "UTF-8", 200, "OK", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { probe.started = true; probe.finalUrl = url }
            override fun onPageFinished(view: WebView, url: String) { probe.finished = true; probe.finalUrl = url }
            override fun onReceivedHttpError(view: WebView, r: WebResourceRequest, e: android.webkit.WebResourceResponse) {
                if (r.isForMainFrame) probe.httpStatus = e.statusCode
            }
            override fun onReceivedError(view: WebView, r: WebResourceRequest, e: WebResourceError) {
                if (r.isForMainFrame) probe.mainError = e.description?.toString() ?: "error ${e.errorCode}"
            }
        }
        return wv
    }

    /** Private session: nothing from an earlier run is kept. */
    private fun cleanSession(wv: WebView) {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        wv.clearCache(true)
        wv.clearHistory()
    }

    private suspend fun clickText(wv: WebView, pattern: String): String {
        val js = "(function(){var rx=new RegExp(${org.json.JSONObject.quote(pattern)},'i');" +
            "var els=document.querySelectorAll('button,a,[role=button],[role=link],li,div,span');" +
            "for(var i=0;i<els.length;i++){var t=(els[i].innerText||'').trim();if(t.length>0&&t.length<60&&rx.test(t)){els[i].click();return t;}}return '';})()"
        return eval(wv, js)
    }

    private suspend fun scroll(wv: WebView, px: Int) { eval(wv, "(function(){window.scrollBy(0,$px);document.querySelectorAll('*').forEach(function(e){if(e.scrollHeight>e.clientHeight+200&&e.clientHeight>300){var s=getComputedStyle(e).overflowY;if(s==='auto'||s==='scroll')e.scrollTop+=$px;}});return 'ok';})()") }

    /**
     * Background-behaviour probe, not a site test: loads example.com, runs a 1 s JS timer and a 5 s fetch of a tiny static file, and polls every
     * 500 ms for [durationMs]. Logs every 10 s how many timer ticks / fetches happened and the longest gap between two polls.
     */
    suspend fun soak(durationMs: Long, log: (String) -> Unit) = withContext(Dispatchers.Main.immediate) {
        val probe = Probe()
        val wv = newWebView(probe, desktopUserAgent())
        try {
            wv.loadUrl("https://example.com/")
            delay(3000)
            eval(wv, "window.__t=0;window.__f=0;window.__e=0;setInterval(function(){window.__t++},1000);setInterval(function(){fetch('https://www.gstatic.com/generate_204',{cache:'no-store',mode:'no-cors'}).then(function(){window.__f++}).catch(function(){window.__e++})},5000);'ok'")
            val t0 = SystemClock.elapsedRealtime(); var last = t0; var maxGap = 0L; var lastLog = t0; var polls = 0
            while (SystemClock.elapsedRealtime() - t0 < durationMs) {
                delay(500)
                val now = SystemClock.elapsedRealtime(); maxGap = maxOf(maxGap, now - last); last = now; polls++
                if (now - lastLog >= 10_000) {
                    lastLog = now
                    val s = eval(wv, "window.__t+','+window.__f+','+window.__e")
                    log("SOAK t=${(now - t0) / 1000}s polls=$polls maxPollGapMs=$maxGap jsTicks,fetchOk,fetchErr=$s")
                    maxGap = 0
                }
            }
        } finally { withContext(NonCancellable) { try { wv.destroy() } catch (_: Throwable) {} } }
    }

    /** Runs one job and fills the result. Safe to call from any coroutine; the WebView work happens on the main thread. */
    suspend fun read(job: Job, url: String, res: RunResult, onProgress: () -> Unit = {}) = withContext(Dispatchers.Main.immediate) {
        val site = job.site
        val probe = Probe()
        val t0 = SystemClock.elapsedRealtime()
        val rx0 = TrafficStats.getUidRxBytes(Process.myUid())
        res.startedAtMs = System.currentTimeMillis(); res.state = PageState.RUNNING; res.url = url
        val wv = newWebView(probe, desktopUserAgent())
        try {
            cleanSession(wv)
            wv.loadUrl(url)
            var best = ""; var bestFound = Classifier.Found(0, 0, "", emptyList())
            var lastText = ""; var lastPoll = SystemClock.elapsedRealtime()
            var blockedSince = -1L; var errorSince = -1L
            var matchedAt = -1L; var preClicked = false
            val deadline = t0 + site.timeoutMs
            var finishedEarly = false
            var lastTitle = ""
            var stableLen = -1; var stableSince = t0; var staticPage = false

            fun sec() = (SystemClock.elapsedRealtime() - t0) / 1000.0
            suspend fun pollOnce(): Triple<String, Classifier.Found, Boolean> {
                val now = SystemClock.elapsedRealtime()
                res.maxPollGapMs = maxOf(res.maxPollGapMs, now - lastPoll); lastPoll = now
                val raw = eval(wv, "(document.title||'')+'\\u0001'+(document.body ? document.body.innerText : '')")
                lastTitle = raw.substringBefore('\u0001', "")
                val text = raw.substringAfter('\u0001', "").replace(' ', ' ').replace(' ', ' ').replace(' ', ' ')
                val f = Classifier.findPrices(text)
                val marker = Classifier.resultsMarker(site, text, f)
                if (f.count > bestFound.count || (marker && f.count >= bestFound.count)) { best = text; bestFound = f }
                lastText = text
                return Triple(text, f, marker)
            }

            while (SystemClock.elapsedRealtime() < deadline) {
                delay(500)
                if (probe.mainError != null && !probe.finished && !probe.started) break
                if (probe.mainError != null && lastText.length < 40) { if (SystemClock.elapsedRealtime() - t0 > 3000) break }
                val (text, f, marker) = pollOnce()
                if (res.visibility.isEmpty()) res.visibility = eval(wv, "document.visibilityState")
                onProgress()
                if (!preClicked && site.preClicks.isNotEmpty() && SystemClock.elapsedRealtime() - t0 > 3000) {
                    preClicked = true; site.preClicks.forEach { clickText(wv, it) }
                }
                if (marker) {
                    if (res.firstPricesSec < 0) res.firstPricesSec = sec()
                    if (matchedAt < 0) matchedAt = SystemClock.elapsedRealtime()
                    if (SystemClock.elapsedRealtime() - matchedAt >= site.settleMs) { finishedEarly = true; break }
                    continue
                }
                val (st, _) = Classifier.classify(site, lastTitle + "\n" + text, f, probe.httpStatus, probe.started, marker = false)
                val now = SystemClock.elapsedRealtime()
                // a page that has finished and has not changed for 12 s is a static page (form, promo): stop waiting
                if (text.length != stableLen) { stableLen = text.length; stableSince = now }
                if (probe.finished && now - t0 > 15_000 && now - stableSince > 12_000) { staticPage = true; break }
                // A robot-check page gets 10 s to clear itself; nothing is done to help it.
                if (st == PageState.BLOCKED) { if (blockedSince < 0) blockedSince = now; if (now - blockedSince > 10_000) break } else blockedSince = -1
                if (st == PageState.ERROR && probe.finished) { if (errorSince < 0) errorSince = now; if (now - errorSince > 5_000) break } else errorSince = -1
            }

            if (finishedEarly || matchedAt >= 0) {
                // interactions after the results are there: click "show more", scroll, read again after every step
                for (c in site.clicks) { if (clickText(wv, c).isNotEmpty()) { delay(1200); pollOnce() } }
                for (i in 0 until site.scrolls) { scroll(wv, site.scrollPx); delay(900); pollOnce(); onProgress() }
            }
            // final state
            val finalText = if (best.length > lastText.length || bestFound.count > 0) best else lastText
            val f = Classifier.findPrices(finalText)
            val marker = Classifier.resultsMarker(site, finalText, f)
            val (state0, note0) = Classifier.classify(site, lastTitle + "\n" + finalText, f, probe.httpStatus, probe.started, marker)
            var state = state0; var note = note0
            if (probe.mainError != null && (finalText.length < 40 || finalText.startsWith("Webpage not available"))) { state = PageState.NO_LOAD; note = "load error: ${probe.mainError}" }
            else if (!probe.started && finalText.length < 40) { state = PageState.NO_LOAD; note = "no page loaded in ${site.timeoutMs / 1000} s" }
            else if (state == PageState.BLANK && probe.finished.not()) { state = PageState.NO_LOAD; note = "page never finished loading, text empty" }
            if (state == PageState.PRICES && !marker && site.waitRegex != null) { state = PageState.FORM_ONLY }
            if (state == PageState.PRICES && !site.prefilled && site.waitRegex == null) { state = PageState.FORM_ONLY; note = "home page: prices shown are promotions, not this search" }
            if (state == PageState.PRICES && site.kind == Kind.HOTELS && site.prefilled && job.target.id != "home") {
                val hits = Regex(Regex.escape(job.target.label), RegexOption.IGNORE_CASE).findAll(finalText).count()
                if (hits < 2) { state = PageState.FORM_ONLY; note = "destination not honoured by the link (page does not mention ${job.target.label}); final url ${probe.finalUrl.take(60)}" }
            }
            val timedOut =!finishedEarly && matchedAt < 0 && !staticPage
            res.state = state
            res.note = listOf(res.note, note, if (timedOut && state == PageState.PRICES) "timed out waiting, prices found anyway" else if (timedOut && state != PageState.BLOCKED) "timed out" else "").filter { it.isNotEmpty() }.joinToString("; ")
            res.waitMatched = marker
            res.prices = f.count; res.minPrice = f.min; res.currency = f.currency
            res.sampleRows = f.rows
            res.textLength = finalText.length
            res.textHead = finalText.replace(Regex("\\s+"), " ").take(400)
            if (state == PageState.PRICES) res.fullText = finalText.take(20_000)
            res.finalUrl = probe.finalUrl; res.httpStatus = probe.httpStatus
            res.title = try { wv.title ?: "" } catch (_: Throwable) { "" }
        } catch (e: CancellationException) {
            res.state = PageState.ERROR; res.note = "cancelled"; throw e
        } catch (e: Throwable) {
            res.state = PageState.ERROR; res.note = "exception: ${e.javaClass.simpleName} ${e.message}"
            Log.w(TAG, "read failed", e)
        } finally {
            res.seconds = (SystemClock.elapsedRealtime() - t0) / 1000.0
            res.requests = probe.requests; res.blockedRequests = probe.blocked
            val rx1 = TrafficStats.getUidRxBytes(Process.myUid())
            res.rxBytes = if (rx0 >= 0 && rx1 >= 0) rx1 - rx0 else -1
            withContext(NonCancellable) {
                try { wv.stopLoading(); wv.loadUrl("about:blank"); wv.visibility = View.GONE; wv.destroy() } catch (_: Throwable) {}
            }
            Log.i(TAG, "RUN site=${site.name} target=${res.target} state=${res.state} s=${"%.1f".format(res.seconds)} prices=${res.prices} min=${res.minPrice} rx=${res.rxBytes} note=${res.note}")
        }
    }
}
