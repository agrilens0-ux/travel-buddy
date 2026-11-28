import SwiftUI
import UIKit
import CoreText

/// The Travel Buddy look, the same as the Android app: obsidian black, champagne gold, ivory text, serif headings.
/// Every screen uses these names so the two apps stay "same to same".
enum Brand {
    static let obsidian = Color(brandHex: 0x08080A)
    static let card = Color(brandHex: 0x121217)
    static let cardRaised = Color(brandHex: 0x1D1D25)
    static let softCard = Color(brandHex: 0x26211A)          // secondaryContainer: the dashboard tiles
    static let gold = Color(brandHex: 0xD8B768)
    static let goldDeep = Color(brandHex: 0xC59F37)
    static let goldBright = Color(brandHex: 0xFAECC8)
    static let ivory = Color(brandHex: 0xF4F2EC)
    static let muted = Color(brandHex: 0xC9C3B3)
    static let ink = Color(brandHex: 0x1A1405)               // dark text on gold
    static let danger = Color(brandHex: 0xFF8A80)

    /// Warm dark bronze fading to obsidian: hero panels.
    static let heroGradient = LinearGradient(colors: [Color(brandHex: 0x3A2F14), Color(brandHex: 0x1B160C), Color(brandHex: 0x0B0B0E)], startPoint: .topLeading, endPoint: .bottomTrailing)
    /// Gold surfaces: main buttons and the highlighted card.
    static let goldGradient = LinearGradient(colors: [Color(brandHex: 0xE8CC88), Color(brandHex: 0xD8B768), Color(brandHex: 0xB88A2E)], startPoint: .leading, endPoint: .trailing)

    /// The serif used for headings: Cormorant Garamond, bundled with the app (a variable font, so the weight is set as an axis).
    /// Falls back to the system serif if the font file is missing.
    static func uiDisplay(_ size: CGFloat, weight: CGFloat = 600) -> UIFont {
        if let base = UIFont(name: "CormorantGaramond-Light", size: size) {
            let wght = NSNumber(value: 2003265652)         // the 'wght' axis tag
            let desc = base.fontDescriptor.addingAttributes([UIFontDescriptor.AttributeName(rawValue: kCTFontVariationAttribute as String): [wght: NSNumber(value: Double(weight))]])
            return UIFont(descriptor: desc, size: size)
        }
        let sys = UIFont.systemFont(ofSize: size, weight: weight >= 700 ? .bold : .semibold)
        return UIFont(descriptor: sys.fontDescriptor.withDesign(.serif) ?? sys.fontDescriptor, size: size)
    }

    static func display(_ size: CGFloat, weight: Font.Weight = .semibold) -> Font {
        let w: CGFloat = weight == .bold ? 700 : weight == .medium ? 500 : 600
        return Font(uiDisplay(size, weight: w))
    }

    /// Dark bars and the gold tint for the whole app. Called once at start.
    static func applyAppearance() {
        let nav = UINavigationBarAppearance()
        nav.configureWithOpaqueBackground()
        nav.backgroundColor = UIColor(obsidian); nav.shadowColor = UIColor(gold.opacity(0.25))
        nav.titleTextAttributes = [.foregroundColor: UIColor(ivory), .font: uiDisplay(20, weight: 700)]
        nav.largeTitleTextAttributes = [.foregroundColor: UIColor(ivory), .font: uiDisplay(34, weight: 700)]
        UINavigationBar.appearance().standardAppearance = nav
        UINavigationBar.appearance().scrollEdgeAppearance = nav
        UINavigationBar.appearance().compactAppearance = nav
        UINavigationBar.appearance().tintColor = UIColor(gold)

        let tab = UITabBarAppearance()
        tab.configureWithOpaqueBackground()
        tab.backgroundColor = UIColor(card); tab.shadowColor = UIColor(gold.opacity(0.25))
        for item in [tab.stackedLayoutAppearance, tab.inlineLayoutAppearance, tab.compactInlineLayoutAppearance] {
            item.normal.iconColor = UIColor(muted); item.normal.titleTextAttributes = [.foregroundColor: UIColor(muted)]
            item.selected.iconColor = UIColor(gold); item.selected.titleTextAttributes = [.foregroundColor: UIColor(gold)]
        }
        UITabBar.appearance().standardAppearance = tab
        UITabBar.appearance().scrollEdgeAppearance = tab

        UITableView.appearance().backgroundColor = UIColor(obsidian)
        UICollectionView.appearance().backgroundColor = UIColor(obsidian)
        UITextField.appearance().tintColor = UIColor(gold)
        UITextView.appearance().tintColor = UIColor(gold)
    }
}

extension Color {
    /// 0xRRGGBB
    init(brandHex: UInt32) {
        self.init(.sRGB, red: Double((brandHex >> 16) & 0xFF) / 255, green: Double((brandHex >> 8) & 0xFF) / 255, blue: Double(brandHex & 0xFF) / 255, opacity: 1)
    }
}

extension View {
    /// The look of the whole app: always dark, gold tint, obsidian behind lists. Put once at the root.
    func brandRoot() -> some View {
        self.preferredColorScheme(.dark).tint(Brand.gold).scrollContentBackground(.hidden).background(Brand.obsidian.ignoresSafeArea())
    }
    /// A full-screen obsidian page behind a scroll view or list.
    func brandPage() -> some View { self.scrollContentBackground(.hidden).background(Brand.obsidian.ignoresSafeArea()) }
}

/// The Travel Buddy symbol (the same drawing as the Android ic_buddy_mark): gold ring, meridian, three latitude lines, compass needle with a dark centre dot.
struct BuddyMark: View {
    var size: CGFloat = 40
    var body: some View {
        Canvas { ctx, sz in
            let s = min(sz.width, sz.height) / 60
            func p(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: x * s, y: y * s) }
            ctx.stroke(Path(ellipseIn: CGRect(x: 7 * s, y: 7 * s, width: 46 * s, height: 46 * s)), with: .color(Brand.gold), lineWidth: 3 * s)
            var mer = Path()
            mer.move(to: p(30, 7)); mer.addCurve(to: p(30, 53), control1: p(19, 16), control2: p(19, 44)); mer.addCurve(to: p(30, 7), control1: p(41, 44), control2: p(41, 16)); mer.closeSubpath()
            ctx.stroke(mer, with: .color(Brand.gold.opacity(0.7)), lineWidth: 2.2 * s)
            var lat = Path()
            for (y, x0, x1) in [(30.0, 7.0, 53.0), (18.0, 11.0, 49.0), (42.0, 11.0, 49.0)] { lat.move(to: p(x0, y)); lat.addLine(to: p(x1, y)) }
            ctx.stroke(lat, with: .color(Brand.gold.opacity(0.5)), lineWidth: 1.8 * s)
            var needle = Path()
            needle.move(to: p(47, 13)); needle.addLine(to: p(35, 35)); needle.addLine(to: p(13, 47)); needle.addLine(to: p(25, 25)); needle.closeSubpath()
            ctx.fill(needle, with: .color(Brand.goldBright)); ctx.stroke(needle, with: .color(Brand.goldDeep), lineWidth: 1.5 * s)
            ctx.fill(Path(ellipseIn: CGRect(x: (30 - 2.6) * s, y: (30 - 2.6) * s, width: 5.2 * s, height: 5.2 * s)), with: .color(Color(brandHex: 0x1B160C)))
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// A rounded dark card with a thin gold edge, used for every block of content.
struct BrandCard<Content: View>: View {
    var title: String? = nil
    @ViewBuilder var content: () -> Content
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            if let title { Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.muted) }
            content()
        }
        .padding(16).frame(maxWidth: .infinity, alignment: .leading)
        .background(Brand.card, in: RoundedRectangle(cornerRadius: 24))
        .overlay(RoundedRectangle(cornerRadius: 24).stroke(Brand.gold.opacity(0.16), lineWidth: 1))
    }
}

/// The header at the top of a page (the Android ScreenHeader): bronze gradient, gold hairline, a round icon, a serif title and one line.
struct BrandHeader: View {
    let title: String
    var subtitle: String? = nil
    var icon: String? = nil
    var body: some View {
        HStack(spacing: 12) {
            if let icon { Image(systemName: icon).font(.title3).foregroundStyle(.white).frame(width: 44, height: 44).background(Color.white.opacity(0.2), in: Circle()) }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(Brand.display(24, weight: .bold)).foregroundStyle(.white)
                if let subtitle { Text(subtitle).font(.footnote).foregroundStyle(.white.opacity(0.8)) }
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 16).padding(.vertical, 14)
        .background(Brand.heroGradient, in: RoundedRectangle(cornerRadius: 24))
        .overlay(RoundedRectangle(cornerRadius: 24).stroke(Brand.gold.opacity(0.35), lineWidth: 1))
    }
}

/// A heading between cards, the same on every page.
struct BrandSectionTitle: View {
    let text: String
    var body: some View { Text(text).font(Brand.display(20, weight: .bold)).foregroundStyle(Brand.ivory).padding(.top, 6) }
}

/// A small rounded label ("India", "Business").
struct BrandPill: View {
    let text: String
    var body: some View {
        Text(text).font(.subheadline.weight(.medium)).foregroundStyle(.white)
            .padding(.horizontal, 12).padding(.vertical, 5).background(Color.white.opacity(0.2), in: Capsule())
    }
}

/// The big gold button.
struct GoldButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline).foregroundStyle(Brand.ink)
            .frame(maxWidth: .infinity, minHeight: 50)
            .background(Brand.goldGradient, in: Capsule())
            .opacity(configuration.isPressed ? 0.85 : 1)
    }
}

/// A quieter button: gold text on a soft card.
struct SoftButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
            .padding(.horizontal, 16).frame(minHeight: 40)
            .background(Brand.softCard, in: Capsule())
            .opacity(configuration.isPressed ? 0.8 : 1)
    }
}

/// A text field with a gold hairline, for the Welcome page and forms outside a Form.
extension View {
    func brandField() -> some View {
        self.padding(14).background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Brand.gold.opacity(0.25), lineWidth: 1))
    }
}

/// The compass symbol and "Made with love from India", shown at the bottom of the main pages.
struct BrandFooter: View {
    var body: some View {
        VStack(spacing: 6) {
            BuddyMark(size: 34)
            HStack(spacing: 5) {
                Text("Made with").foregroundStyle(Brand.muted)
                Image(systemName: "heart.fill").foregroundStyle(Color(brandHex: 0xE5484D)).font(.caption)
                Text("from India").foregroundStyle(Brand.muted)
            }.font(.caption)
        }.frame(maxWidth: .infinity).padding(.vertical, 18)
    }
}
