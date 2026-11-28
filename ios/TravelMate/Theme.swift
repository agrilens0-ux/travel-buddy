import SwiftUI

/// The Travel Buddy look, the same as the Android app: obsidian black, champagne gold, ivory text, serif headings.
/// Every screen uses these names so the two apps stay "same to same".
enum Brand {
    static let obsidian = Color(brandHex: 0x08080A)
    static let card = Color(brandHex: 0x121217)
    static let cardRaised = Color(brandHex: 0x1D1D25)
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

    /// The serif used for headings (Cormorant Garamond, bundled with the app). Falls back to the system serif if the font file is missing.
    static func display(_ size: CGFloat, weight: Font.Weight = .semibold) -> Font {
        .custom("Cormorant Garamond", size: size).weight(weight)
    }
}

extension Color {
    /// 0xRRGGBB
    init(brandHex: UInt32) {
        self.init(.sRGB, red: Double((brandHex >> 16) & 0xFF) / 255, green: Double((brandHex >> 8) & 0xFF) / 255, blue: Double(brandHex & 0xFF) / 255, opacity: 1)
    }
}

/// A rounded dark card with a thin gold edge, used for every block of content.
struct BrandCard<Content: View>: View {
    var title: String? = nil
    @ViewBuilder var content: () -> Content
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let title { Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.muted) }
            content()
        }
        .padding(16).frame(maxWidth: .infinity, alignment: .leading)
        .background(Brand.card, in: RoundedRectangle(cornerRadius: 22))
        .overlay(RoundedRectangle(cornerRadius: 22).stroke(Brand.gold.opacity(0.16), lineWidth: 1))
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

/// "Made with love from India" footer line.
struct BrandFooter: View {
    var body: some View {
        VStack(spacing: 6) {
            Image(systemName: "safari").font(.title2).foregroundStyle(Brand.gold)
            HStack(spacing: 5) {
                Text("Made with").foregroundStyle(Brand.muted)
                Image(systemName: "heart.fill").foregroundStyle(Color(brandHex: 0xE5484D)).font(.caption)
                Text("from India").foregroundStyle(Brand.muted)
            }.font(.caption)
        }.frame(maxWidth: .infinity).padding(.vertical, 18)
    }
}
