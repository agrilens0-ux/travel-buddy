import SwiftUI
import TravelMateCore

/// The one set of distances used on every screen (the Android `ui/theme/Spacing.kt`): tiny gaps 4, between related things 8,
/// between rows and blocks 12, around content 16, between sections 24, corner 24, nothing you tap smaller than 48 points.
enum Space {
    static let xs: CGFloat = 4
    static let s: CGFloat = 8
    static let m: CGFloat = 12
    static let l: CGFloat = 16
    static let xl: CGFloat = 24
    /// Padding at the left and right edge of every screen.
    static let screen: CGFloat = l
    /// Gap between the blocks (cards, rows) in a screen's list.
    static let between: CGFloat = m
    /// Padding inside a card.
    static let card: CGFloat = l
    static let corner: CGFloat = 24
    static let minTouch: CGFloat = 48
}

extension View {
    /// Makes sure whatever this is applied to is at least 48 points tall, so it is easy to hit with one thumb.
    func touchTarget() -> some View { self.frame(minHeight: Space.minTouch) }
}

/// The second level of a main tab: a few big, short choices in one block (never a scrolling row). With big text and more than three
/// choices it wraps onto two lines instead of squeezing the words.
struct SegmentedTabs: View {
    let labels: [String]
    let selected: String
    let pick: (String) -> Void
    @Environment(\.dynamicTypeSize) private var type

    var body: some View {
        let big = type >= .xxLarge && labels.count > 3
        let perRow = big ? (labels.count + 1) / 2 : labels.count
        let rows = stride(from: 0, to: labels.count, by: perRow).map { Array(labels[$0..<min($0 + perRow, labels.count)]) }
        VStack(spacing: Space.xs) {
            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                HStack(spacing: Space.xs) {
                    ForEach(row, id: \.self) { l in
                        let on = l == selected
                        Button { pick(l) } label: {
                            Text(NavData.tabLabel(l)).font(.subheadline.weight(on ? .bold : .medium)).lineLimit(1).minimumScaleFactor(0.8)
                                .foregroundStyle(on ? Brand.ink : Brand.ivory)
                                .frame(maxWidth: .infinity, minHeight: Space.minTouch)
                                .background(on ? Brand.gold : Color.clear, in: Capsule())
                                .contentShape(Capsule())
                        }
                        .buttonStyle(.plain).accessibilityIdentifier("sub-" + l).accessibilityLabel(NavData.tabLabel(l)).accessibilityAddTraits(on ? .isSelected : [])
                    }
                }
            }
        }
        .padding(Space.xs).background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 28))
    }
}

/// One tappable line: icon, a short title, one line saying what it is for, an arrow. Used by the Menu and the Trip page.
struct NavRow: View {
    let icon: String
    let title: String
    let hint: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: Space.m) {
                Image(systemName: icon).font(.title3).foregroundStyle(Brand.gold).frame(width: 30)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                    Text(hint).font(.footnote).foregroundStyle(Brand.muted).multilineTextAlignment(.leading)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right").font(.footnote).foregroundStyle(Brand.muted)
            }
            .padding(.vertical, Space.s).frame(minHeight: Space.minTouch).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityIdentifier("nav-" + title).accessibilityLabel(title).accessibilityHint(hint)
    }
}

/// A heading for a block of the dashboard, with an optional small action on the right.
struct HomeSection: View {
    let title: String
    var actionLabel: String? = nil
    var action: () -> Void = {}
    var body: some View {
        HStack {
            Text(title).font(.headline).foregroundStyle(Brand.ivory).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            if let a = actionLabel { Button(a, action: action).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
        }
        .padding(.top, Space.xs)
    }
}
