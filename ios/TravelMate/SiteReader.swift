import UIKit
import WebKit
import TravelMateCore

/// Loads ONE search page in a hidden WKWebView (never shown to the person), reads `document.body.innerText` about twice a second until the site's
/// results are there or the time is up, scrolls and clicks "load more" like a person would, and says how it ended.
/// Desktop page, a private non-persistent data store every time (no cookies or storage kept, except the one site a person unlocked: its own kept
/// cookies are put back), images, fonts, media and ad/tracking hosts are not downloaded. No evasion: no fingerprint changes, no proxy, no captcha help.
/// A block page is reported, nothing else. This is the iPhone twin of Android's SiteReader.kt; it has been compiled but NOT run against live sites.
@MainActor
final class SiteReader: NSObject, WKNavigationDelegate {
    enum End { case results, timeout, blocked, noLoad, staticPage }
    struct Outcome { let snapshots: [String]; let end: End; let http: Int; let error: String?; let finalUrl: String; let seconds: Double; let note: String }

    private static let adHosts = ["doubleclick.net", "googlesyndication.com", "google-analytics.com", "googletagmanager.com", "googletagservices.com", "facebook.net", "connect.facebook.com",
                                  "hotjar.com", "criteo.", "adservice.", "taboola.com", "outbrain.com", "scorecardresearch.com", "clarity.ms", "amazon-adsystem.com", "adnxs.com", "moatads.com",
                                  "branch.io", "appsflyer.com", "segment.io", "segment.com", "mixpanel.com", "clevertap", "webengage", "newrelic.com", "nr-data.net", "sentry.io"]
    private static var rules: WKContentRuleList?

    /// Pictures, fonts and media are never downloaded; neither are ad and tracking hosts. The page itself and its scripts always load.
    private static func ruleList() async -> WKContentRuleList? {
        if let r = rules { return r }
        var list: [[String: Any]] = [["trigger": ["url-filter": ".*", "resource-type": ["image", "font", "media"]], "action": ["type": "block"]]]
        for h in adHosts { list.append(["trigger": ["url-filter": NSRegularExpression.escapedPattern(for: h)], "action": ["type": "block"]]) }
        guard let d = try? JSONSerialization.data(withJSONObject: list), let json = String(data: d, encoding: .utf8) else { return nil }
        rules = try? await WKContentRuleListStore.default().compileContentRuleList(forIdentifier: "compare-block", encodedContentRuleList: json)
        return rules
    }

    private var started = false, finished = false
    private var http = 0
    private var mainError: String?
    private var finalUrl = ""
    private var webView: WKWebView?

    func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) { started = true; finalUrl = webView.url?.absoluteString ?? finalUrl }
    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) { finished = true; finalUrl = webView.url?.absoluteString ?? finalUrl }
    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) { note(error) }
    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) { note(error) }
    private func note(_ e: Error) { if (e as NSError).code != NSURLErrorCancelled { mainError = e.localizedDescription } }
    func webView(_ webView: WKWebView, decidePolicyFor navigationResponse: WKNavigationResponse, decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void) {
        if navigationResponse.isForMainFrame, let r = navigationResponse.response as? HTTPURLResponse, r.statusCode >= 400 { http = r.statusCode }
        decisionHandler(.allow)
    }

    private func eval(_ js: String) async -> String {
        guard let wv = webView else { return "" }
        return ((try? await wv.evaluateJavaScript(js)) as? String) ?? ""
    }

    private func clickText(_ pattern: String) async -> String {
        let p = pattern.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "'", with: "\\'")
        return await eval("(function(){var rx=new RegExp('\(p)','i');var els=document.querySelectorAll('button,a,[role=button],[role=link]');for(var i=0;i<els.length;i++){var t=(els[i].innerText||'').trim();if(t.length>0&&t.length<60&&rx.test(t)){els[i].click();return t;}}return '';})()")
    }

    private func scroll(_ px: Int) async {
        _ = await eval("(function(){window.scrollBy(0,\(px));document.querySelectorAll('*').forEach(function(e){if(e.scrollHeight>e.clientHeight+200&&e.clientHeight>300){var s=getComputedStyle(e).overflowY;if(s==='auto'||s==='scroll')e.scrollTop+=\(px);}});return 'ok';})()")
    }

    private func now() -> Double { CFAbsoluteTimeGetCurrent() * 1000 }
    private func pause(_ ms: Double) async { try? await Task.sleep(nanoseconds: UInt64(ms * 1_000_000)) }

    /// A web view that is not attached to a window gets little time from iOS, so the hidden reader sits far off screen inside the app window, invisible and untouchable.
    private func attach(_ wv: WKWebView) {
        let window = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap { $0.windows }.first { $0.isKeyWindow }
        wv.isUserInteractionEnabled = false; wv.alpha = 0.01; wv.isAccessibilityElement = false; wv.accessibilityElementsHidden = true
        window?.insertSubview(wv, at: 0)
    }

    private func teardown() {
        guard let wv = webView else { return }
        wv.stopLoading(); wv.navigationDelegate = nil; wv.removeFromSuperview(); webView = nil
    }

    private func clean(_ text: String) -> String { text.replacingOccurrences(of: "\u{00A0}", with: " ").replacingOccurrences(of: "\u{202F}", with: " ").replacingOccurrences(of: "\u{2009}", with: " ") }

    func read(url: String, src: LiveSource, nights: Int, unlock: UnlockStore?) async -> Outcome {
        let t0 = now()
        let cfg = WKWebViewConfiguration()
        cfg.websiteDataStore = .nonPersistent()
        cfg.mediaTypesRequiringUserActionForPlayback = .all
        cfg.defaultWebpagePreferences.allowsContentJavaScript = true
        cfg.defaultWebpagePreferences.preferredContentMode = .desktop
        cfg.preferences.javaScriptCanOpenWindowsAutomatically = false
        if let r = await Self.ruleList() { cfg.userContentController.add(r) }
        let wv = WKWebView(frame: CGRect(x: -5000, y: 0, width: 1400, height: 900), configuration: cfg)
        wv.customUserAgent = compareDesktopUserAgent
        wv.navigationDelegate = self
        webView = wv
        attach(wv)
        defer { teardown() }

        var snaps: [String] = []
        var end = End.timeout
        var note = ""
        let unlockId = UnlockSites.byId(src.id)?.id        // a site the person unlocked once: its own kept cookies are put back
        if let id = unlockId, let u = unlock { for c in u.cookies(id) { if let h = c.http { await cfg.websiteDataStore.httpCookieStore.setCookie(h) } } }
        if let u = URL(string: url) { wv.load(URLRequest(url: u)) } else { return Outcome(snapshots: [], end: .noLoad, http: 0, error: "bad address", finalUrl: url, seconds: 0, note: "bad address") }

        let deadline = t0 + Double(src.timeoutMs)
        var bestText = "", lastText = ""
        var bestRows = 0
        var matchedAt: Double = -1, blockedSince: Double = -1, stableSince = t0, lastNudge: Double = 0
        var stableLen = -1

        func poll() async -> (String, Int) {
            let raw = await eval("(document.title||'')+'\\u0001'+(document.body ? document.body.innerText : '')")
            let text = clean(raw.substringAfter("\u{1}", missing: ""))
            let n = await Task.detached(priority: .userInitiated) { LiveSources.rowCount(src, text: text, nights: nights) }.value
            if n > bestRows || (n == bestRows && text.utf16.count > bestText.utf16.count) { bestText = text; bestRows = n }
            lastText = text
            return (text, n)
        }

        while now() < deadline && !Task.isCancelled {
            await pause(500)
            if mainError != nil && !started { end = .noLoad; break }
            let (text, n) = await poll()
            let t = now()
            if n >= src.readyRows { if matchedAt < 0 { matchedAt = t }; if t - matchedAt >= Double(src.settleMs) { end = .results; break } else { continue } }
            // a robot-check or rate-limit page gets 6 s to clear by itself (nothing is done to help it); then it is a block
            if ((http == 403 || http == 429) && n < 2) || Guards.looksBlocked(text, rowCount: n) {
                if blockedSince < 0 { blockedSince = t }
                if t - blockedSince > 6000 || http == 429 { end = .blocked; note = (400...599).contains(http) ? "HTTP \(http)" : "robot check"; break }
            } else { blockedSince = -1 }
            if text.utf16.count != stableLen { stableLen = text.utf16.count; stableSince = t }
            // an unlocked site whose list stays empty gets a person's nudge: a gentle scroll every 3 s (lazy lists only draw cards in view)
            else if unlockId != nil && n == 0 && finished && t - stableSince > 3000 && t - lastNudge > 3000 { lastNudge = t; await scroll(700) }
            if finished && t - t0 > 12_000 && t - stableSince > 8000 { end = .staticPage; break }
        }
        if Task.isCancelled { return Outcome(snapshots: [], end: .timeout, http: http, error: nil, finalUrl: finalUrl, seconds: (now() - t0) / 1000, note: "cancelled") }
        if end == .timeout && bestRows >= src.readyRows { end = .results }
        if end == .results || bestRows > 0 {
            snaps.append(bestText)
            for c in src.clicks where !Task.isCancelled { if !(await clickText(c)).isEmpty { await pause(1200); snaps.append((await poll()).0) } }
            for _ in 0..<src.scrolls where !Task.isCancelled { await scroll(src.scrollPx); await pause(900); snaps.append((await poll()).0) }
        } else { snaps.append(lastText.isEmpty ? bestText : lastText) }
        if mainError != nil && snaps.allSatisfy({ $0.utf16.count < 40 }) { end = .noLoad; note = mainError ?? "" }
        else if !started { end = .noLoad; note = "no page loaded" }
        if end == .results, let id = unlockId, let u = unlock {            // the site accepted the pass: keep the cookies it just handed out
            let all = await cfg.websiteDataStore.httpCookieStore.allCookies()
            u.refresh(id, from: all.map { StoredCookie($0) })
        }
        var seen = Set<String>(); let uniq = snaps.filter { seen.insert($0).inserted }
        return Outcome(snapshots: uniq, end: end, http: http, error: mainError, finalUrl: finalUrl, seconds: (now() - t0) / 1000, note: note)
    }
}
