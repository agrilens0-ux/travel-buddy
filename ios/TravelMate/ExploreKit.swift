import SwiftUI
import MapLibre
import TravelMateCore

// Small pieces shared by the Explore pages (Maps, Nearby, Places, Guide, Planner), so they look the same.

/// One row of chips (a single choice). Wraps onto the next line instead of scrolling when `wrap` is set.
struct ChipRow: View {
    let items: [(key: String, label: String)]
    let selected: String
    var idPrefix = "chip-"
    let pick: (String) -> Void
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: Space.s) {
                ForEach(items, id: \.key) { it in ExploreChip(label: it.label, on: it.key == selected) { pick(it.key) }.accessibilityIdentifier(idPrefix + it.key) }
            }.padding(.horizontal, 1)
        }
    }
}

struct ExploreChip: View {
    let label: String
    var on = false
    var icon: String? = nil
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) { if let icon { Image(systemName: icon).font(.caption) }; Text(label).font(.subheadline.weight(on ? .bold : .medium)).lineLimit(1) }
                .padding(.horizontal, Space.m).frame(minHeight: Space.minTouch)
                .foregroundStyle(on ? Brand.ink : Brand.ivory)
                .background(on ? AnyShapeStyle(Brand.goldGradient) : AnyShapeStyle(Brand.cardRaised), in: Capsule())
                .contentShape(Capsule())
        }.buttonStyle(.plain).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// A round 48 pt button that floats on a map.
struct RoundMapButton: View {
    let icon: String
    let label: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Image(systemName: icon).font(.headline).foregroundStyle(Brand.gold).frame(width: Space.minTouch, height: Space.minTouch)
                .background(Brand.card.opacity(0.92), in: Circle()).overlay(Circle().stroke(Brand.gold.opacity(0.4), lineWidth: 1))
        }.buttonStyle(.plain).accessibilityLabel(label)
    }
}

/// The three free OpenFreeMap styles (no key, no cost). Offline areas are always saved in Standard.
enum MapStyleChoice: String, CaseIterable, Identifiable {
    case standard = "Standard", bright = "Bright", light = "Light"
    var id: String { rawValue }
    var url: URL {
        switch self {
        case .standard: return URL(string: "https://tiles.openfreemap.org/styles/liberty")!
        case .bright: return URL(string: "https://tiles.openfreemap.org/styles/bright")!
        case .light: return URL(string: "https://tiles.openfreemap.org/styles/positron")!
        }
    }
}

/// A small coloured dot used as a map pin.
func dotImage(_ color: UIColor, size: CGFloat = 18) -> UIImage {
    UIGraphicsImageRenderer(size: CGSize(width: size, height: size)).image { ctx in
        let r = CGRect(x: 1.5, y: 1.5, width: size - 3, height: size - 3)
        color.setFill(); ctx.cgContext.fillEllipse(in: r)
        UIColor.white.setStroke(); ctx.cgContext.setLineWidth(2); ctx.cgContext.strokeEllipse(in: r)
    }
}

/// A short "N h" or "N days" text for how old a saved list is.
func ageText(_ at: Int64) -> String {
    let h = (Int64(Date().timeIntervalSince1970 * 1000) - at) / 3_600_000
    return h < 1 ? "under an hour" : (h < 48 ? "\(h) h" : "\(h / 24) days")
}

/// "1 Dec, 14:05" for the "Last updated" line.
func stampText(_ at: Int64) -> String {
    let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "d MMM, HH:mm"
    return f.string(from: Date(timeIntervalSince1970: Double(at) / 1000))
}

/// Puts chips side by side and wraps them onto the next line when the row is full.
struct FlowLayout: Layout {
    var spacing: CGFloat = 8
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let r = rows(proposal.width ?? 320, subviews)
        return CGSize(width: proposal.width ?? r.width, height: r.height)
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowH: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > bounds.minX && x + s.width > bounds.maxX { x = bounds.minX; y += rowH + spacing; rowH = 0 }
            v.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(s))
            x += s.width + spacing; rowH = max(rowH, s.height)
        }
    }
    private func rows(_ width: CGFloat, _ subviews: Subviews) -> (width: CGFloat, height: CGFloat) {
        var x: CGFloat = 0, y: CGFloat = 0, rowH: CGFloat = 0, maxW: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > width { x = 0; y += rowH + spacing; rowH = 0 }
            x += s.width + spacing; rowH = max(rowH, s.height); maxW = max(maxW, x - spacing)
        }
        return (maxW, y + rowH)
    }
}

func openURLString(_ s: String) { if let u = URL(string: s) { UIApplication.shared.open(u) } }
