import SwiftUI
import WebKit
import TravelMateCore

/// The visible browser of the one-time unlock (the Android UnlockScreen). A REAL person opens the travel site here, passes its robot check HIMSELF and
/// taps Done: the app then keeps that site's own cookies (see UnlockStore in the Core package) and the hidden reader uses them from then on. The app
/// never clicks, solves or hides anything on this page. It uses the same user agent as the hidden reader (a pass belongs to the browser that earned
/// it) and a private non-persistent data store that is thrown away afterwards, so nothing of any site stays in the app except the kept cookies of THIS
/// site. Main-frame pages are limited to the site's own domains. Never reachable in decoy mode (the live card is not shown there).
struct UnlockSheet: View {
    let siteId: String
    let q: CompareQuery
    let links: [CompareLink]
    let finished: (Bool) -> Void
    @Environment(CompareStores.self) private var cs
    @State private var model = UnlockBrowser()

    var body: some View {
        let site = UnlockSites.byId(siteId)
        VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 6) {
                Text("Unlock \(site?.name ?? "")").font(Brand.display(22, weight: .bold)).foregroundStyle(Brand.ivory)
                Text("Pass the site's check yourself, like on any phone. Wait until you can see prices, then tap Done. The app never clicks or solves anything for you, and only keeps \(site?.name ?? "the site")'s own cookies on this phone.")
                    .font(.footnote).foregroundStyle(Brand.muted)
                if model.offSite { Text("A link to another website was not opened here.").font(.footnote).foregroundStyle(Brand.danger) }
                HStack(spacing: Space.s) {
                    Button("Cancel") { end(false) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("unlock-cancel")
                    Button("Back") { model.back() }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("unlock-back")
                    Button("Done") { end(true) }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("unlock-done")
                }
                if !model.title.isEmpty { Text(model.title).font(.caption).foregroundStyle(Brand.muted).lineLimit(1) }
            }.padding(Space.l)
            if let site { UnlockWebView(browser: model, site: site, url: LiveSources.unlockUrl(site, q, links: links)) }
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .interactiveDismissDisabled()
        .onAppear { SearchManager.shared.unlockSessionOpen = true }
        .onDisappear { SearchManager.shared.unlockSessionOpen = false }
    }

    private func end(_ keep: Bool) {
        Task {
            var kept = false
            if keep, let site = UnlockSites.byId(siteId) {
                let all = await model.cookies()
                kept = cs.unlock.capture(site.id, from: all.map { StoredCookie($0) }) > 0
            }
            model.discard()          // nothing stays: the private data store goes away with the page
            finished(kept)
        }
    }
}

/// The web view of the unlock sheet and what the sheet needs from it.
@MainActor @Observable
final class UnlockBrowser {
    var title = ""
    var offSite = false
    fileprivate var web: WKWebView?
    func back() { if let w = web, w.canGoBack { w.goBack() } }
    func cookies() async -> [HTTPCookie] { guard let w = web else { return [] }; return await w.configuration.websiteDataStore.httpCookieStore.allCookies() }
    func discard() { web?.stopLoading(); web?.navigationDelegate = nil; web = nil }
}

struct UnlockWebView: UIViewRepresentable {
    let browser: UnlockBrowser
    let site: UnlockSite
    let url: String

    func makeCoordinator() -> Coordinator { Coordinator(browser: browser, site: site) }

    func makeUIView(context: Context) -> WKWebView {
        let cfg = WKWebViewConfiguration()
        cfg.websiteDataStore = .nonPersistent()          // a clean jar: whatever the hidden reader saw must not be mistaken for this session
        cfg.defaultWebpagePreferences.allowsContentJavaScript = true
        cfg.defaultWebpagePreferences.preferredContentMode = .desktop
        cfg.preferences.javaScriptCanOpenWindowsAutomatically = false
        let wv = WKWebView(frame: .zero, configuration: cfg)
        wv.customUserAgent = compareDesktopUserAgent          // the same as the hidden reader: a pass belongs to the browser that earned it
        wv.navigationDelegate = context.coordinator
        wv.allowsBackForwardNavigationGestures = true
        wv.accessibilityIdentifier = "unlock-web"
        browser.web = wv
        if let u = URL(string: url) { wv.load(URLRequest(url: u)) }
        return wv
    }
    func updateUIView(_ uiView: WKWebView, context: Context) {}

    final class Coordinator: NSObject, WKNavigationDelegate {
        let browser: UnlockBrowser, site: UnlockSite
        init(browser: UnlockBrowser, site: UnlockSite) { self.browser = browser; self.site = site }

        /// Only http(s) pages of the site's own domains open as a page; the check widget of the site may load as a sub-frame from elsewhere.
        func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            let u = navigationAction.request.url
            let scheme = u?.scheme?.lowercased() ?? ""
            if scheme != "https" && scheme != "http" { decisionHandler(.cancel); return }
            if navigationAction.targetFrame?.isMainFrame == false { decisionHandler(.allow); return }
            if site.owns(u?.host) { Task { @MainActor in browser.offSite = false }; decisionHandler(.allow) }
            else { Task { @MainActor in browser.offSite = true }; decisionHandler(.cancel) }
        }
        func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) { let t = webView.title ?? webView.url?.host ?? ""; Task { @MainActor in browser.title = t } }
        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) { let t = webView.title ?? webView.url?.host ?? ""; Task { @MainActor in browser.title = t } }
    }
}
