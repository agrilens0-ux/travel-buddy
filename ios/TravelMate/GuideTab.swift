import SwiftUI
import TravelMateCore

// Explore > Guide, the same as Android (docs/NAVIGATION.md "Guide"): a free, offline Country guide, and an optional "Ask AI" mode.

struct GuideTab: View {
    @Environment(AppNav.self) private var nav
    @Environment(AiSettingsStore.self) private var ai
    @Environment(CountryService.self) private var countryService
    @State private var mode = "Country guide"
    @State private var chosen = ""
    @State private var loc = LocationService()

    private var iso: String {
        let c = chosen.isEmpty ? (countryService.current ?? "in") : chosen
        return Essentials.forCountry(c) != nil ? c : "in"                // falls back to India when the country has no guide
    }
    private func name(_ c: String) -> String { Locale(identifier: "en").localizedString(forRegionCode: c.uppercased()) ?? c.uppercased() }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Space.between) {
                BrandHeader(title: "Travel Guide", subtitle: "Pocket guide, tips, safety and local info", icon: "book.pages")
                SegmentedTabs(labels: ["Country guide", "Ask AI"], selected: mode) { mode = $0 }
                if mode == "Country guide" { countryGuide() } else { askAi() }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .background(Brand.obsidian.ignoresSafeArea())
        .onAppear { loc.start() }.onDisappear { loc.stop() }
        .onChange(of: loc.location) { _, l in countryService.update(from: l) }
    }

    // MARK: Country guide

    @ViewBuilder private func countryGuide() -> some View {
        let sections = CountryGuide.sections(iso: iso, currency: CurrencyLogic.currencyOf(iso))
        BrandCard {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(name(iso)).font(Brand.display(24, weight: .bold)).foregroundStyle(Brand.ivory).accessibilityIdentifier("guide-country")
                    Text("Works offline. Already on your phone.").font(.footnote).foregroundStyle(Brand.muted)
                }
                Spacer(minLength: 8)
                Menu {
                    ForEach(CountryGuide.countries().sorted { name($0) < name($1) }, id: \.self) { c in Button(name(c)) { chosen = c } }
                } label: { Text("Change").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minWidth: Space.minTouch, minHeight: Space.minTouch) }
                    .accessibilityIdentifier("guide-change")
            }
        }
        ForEach(sections, id: \.id) { s in
            ExpandSection(title: s.id.title, startOpen: s.id == .GLANCE) {
                ForEach(Array(s.lines.enumerated()), id: \.offset) { _, l in
                    Text(s.lines.count > 1 && s.id != .GLANCE ? "\u{2022}  " + l : l).font(.system(size: 14)).foregroundStyle(Brand.ivory.opacity(0.9)).lineSpacing(3)
                }
                if s.id == .PHRASES {
                    Button("Open Translate > Phrases") { nav.open("Translate", "Phrases") }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("guide-phrases")
                }
                ForEach(s.links, id: \.url) { l in
                    Button { openURLString(l.url) } label: { Text(l.title).font(.system(size: 14, weight: .semibold)).foregroundStyle(Brand.goldBright).multilineTextAlignment(.leading).frame(minHeight: Space.minTouch, alignment: .leading) }
                }
                if let src = s.source { Text("Source: " + src).font(.system(size: 12)).foregroundStyle(Brand.ivory.opacity(0.5)) }
            }
        }
        Text("Visa rules are not listed here: they depend on your passport and change often. Written tips come from Wikivoyage and are marked as a community source.").font(.footnote).foregroundStyle(Brand.muted)
    }

    // MARK: Ask AI

    @ViewBuilder private func askAi() -> some View {
        Text(NetState.shared.up ? "Needs internet and your own AI key." : "Needs internet. You are offline now.").font(.footnote).foregroundStyle(Brand.muted)
        if !ai.hasKey() {
            BrandCard(title: "Optional") {
                Text("Add your key in AI settings to ask questions, plan your day and more. The Country guide works without it.").foregroundStyle(Brand.ivory)
                Button("Open AI settings") { nav.open("More", "Settings") }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("guide-open-ai-settings")
            }
        } else {
            if !ai.enabled { Text("The AI guide is switched off, so nothing is ever sent. Turn it on in AI settings.").font(.footnote).foregroundStyle(Brand.danger) }
            NavRow(icon: "bubble.left.and.text.bubble.right", title: "Ask", hint: "Ask the guide a travel question") { nav.push("GuideAsk") }
            NavRow(icon: "calendar.badge.clock", title: "Plan my day", hint: "A day plan you can add to My plan") { nav.push("GuidePlanDay") }
            NavRow(icon: "questionmark.bubble", title: "What might they mean?", hint: "Their words and the translation") { nav.push("GuideInsight") }
            NavRow(icon: "gearshape", title: "AI settings", hint: "Key, limits and cost") { nav.open("More", "Settings") }
            Text("A camera guide is not available on iPhone. Camera translation is under Translate > Camera.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }
}
