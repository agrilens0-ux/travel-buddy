package com.travelmate.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.travelmate.app.compare.SiteReader
import com.travelmate.app.compare.UnlockSite
import com.travelmate.app.compare.UnlockStore

/**
 * The visible browser of the one-time unlock. A REAL person opens the travel site here, passes its robot check HIMSELF, and taps Done: the app then
 * keeps that site's own cookies (see [UnlockStore]) and the hidden reader uses them from then on. The app never clicks, solves or hides anything
 * on this page. It uses the same user agent as the hidden reader (a pass is tied to it); it may only leave the site's own domains through the
 * page's sub-frames (the check widget), never as a page.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun UnlockDialog(site: UnlockSite, url: String, onFinished: (captured: Boolean) -> Unit) {
    val ctx = LocalContext.current
    var web by remember { mutableStateOf<WebView?>(null) }
    var title by remember { mutableStateOf("") }
    var offSite by remember { mutableStateOf(false) }
    val store = remember { UnlockStore.get(ctx) }

    DisposableEffect(Unit) {
        UnlockStore.sessionOpen = true
        // a clean jar first: whatever the hidden reader left there must not be mistaken for this session
        CookieManager.getInstance().removeAllCookies(null)
        onDispose {
            UnlockStore.sessionOpen = false
            web?.let { runCatching { it.stopLoading(); it.destroy() } }
            web = null
        }
    }

    fun finish(keep: Boolean) {
        var kept = false
        if (keep) kept = store.capture(site.id) > 0
        // nothing stays in the shared cookie jar: every hidden read starts clean and only gets this site's own kept cookies
        runCatching { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush(); WebStorage.getInstance().deleteAllData(); web?.clearCache(true); web?.clearHistory() }
        onFinished(kept)
    }

    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Unlock ${site.name}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Pass the site's check yourself, like on any phone. Wait until you can see prices, then tap Done. The app never clicks or solves anything for you, and only keeps ${site.name}'s own cookies on this phone.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (offSite) Text("A link to another website was not opened here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { finish(false) }) { Text("Cancel") }
                        TextButton(onClick = { web?.let { if (it.canGoBack()) it.goBack() } }) { Text("Back") }
                        OutlinedButton(onClick = { finish(true) }) { Text("Done") }
                    }
                    if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                    WebView(c).also { wv ->
                        wv.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        wv.settings.apply {
                            javaScriptEnabled = true; domStorageEnabled = true
                            userAgentString = SiteReader.desktopUserAgent()          // the same as the hidden reader: a pass belongs to the browser that earned it
                            useWideViewPort = true; loadWithOverviewMode = true
                            setSupportZoom(true); builtInZoomControls = true; displayZoomControls = false
                            javaScriptCanOpenWindowsAutomatically = false; setSupportMultipleWindows(false)
                            cacheMode = WebSettings.LOAD_DEFAULT
                            allowFileAccess = false; allowContentAccess = false
                        }
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)          // the check widget of the site may need its own cookie
                        wv.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, r: WebResourceRequest): Boolean {
                                val scheme = r.url.scheme ?: ""
                                if (scheme != "https" && scheme != "http") return true
                                if (!r.isForMainFrame) return false
                                if (site.owns(r.url.host)) { offSite = false; return false }
                                offSite = true; return true
                            }
                            override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) { title = view.title ?: u }
                            override fun onPageFinished(view: WebView, u: String) { title = view.title ?: u }
                        }
                        web = wv
                        wv.loadUrl(url)
                    }
                })
            }
        }
    }
}

/**
 * Opens the visible unlock browser for [siteId] with the search of [q] already filled in (the reader's own address when the site has a reader,
 * else the page's link for it, else the site's home page). After Done the site is read again by itself ([com.travelmate.app.compare.SearchManager.afterUnlock]).
 */
@Composable
fun UnlockHost(siteId: String, q: com.travelmate.app.logic.compare.CompareQuery, links: List<com.travelmate.app.logic.compare.CompareLink>, cities: com.travelmate.app.logic.compare.CompareData?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val site = com.travelmate.app.compare.UnlockSites.byId(siteId)
    if (site == null) { onClose(); return }
    val url = remember(siteId, q) { com.travelmate.app.compare.UnlockSources.unlockUrl(site, q, links) }
    UnlockDialog(site, url) { captured ->
        if (captured) com.travelmate.app.compare.SearchManager.afterUnlock(ctx, siteId, cities)
        onClose()
    }
}
