import SwiftUI
import UIKit
import TravelMateCore

/// The Pickup name card: a big card to hold up at the airport. Keeps the screen on and bright while open, then puts things back.
/// The same screen as Android's PickupCardScreen.kt.
struct PickupCardView: View {
    @Environment(\.scenePhase) private var phase
    @State private var guest: String
    @State private var editing = false
    @State private var savedBrightness: CGFloat?

    private let teal = Color(brandHex: 0x053F3C)

    init(guestName: String? = nil) { _guest = State(initialValue: guestName ?? "") }

    var body: some View {
        GeometryReader { geo in
            let landscape = geo.size.width > geo.size.height
            let size = CGFloat(PickupCard.nameSize(guest)) * (landscape ? 0.6 : 1)
            let card = VStack {
                Text(PickupCard.title(guest)).font(.system(size: size, weight: .bold)).foregroundStyle(teal).multilineTextAlignment(.center)
                    .lineLimit(3).minimumScaleFactor(0.4).padding(16)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity).background(Color.white, in: RoundedRectangle(cornerRadius: 28))
            .accessibilityElement(children: .combine)
            if landscape {
                HStack(spacing: 12) {
                    card.frame(width: (geo.size.width - 12) * 0.615)
                    controls
                }
            } else {
                VStack(spacing: 10) { card; controls }
            }
        }
        .padding(12)
        .background(teal.ignoresSafeArea())
        .navigationTitle("Pickup name card").navigationBarTitleDisplayMode(.inline)
        .toolbarColorScheme(.dark, for: .navigationBar).toolbarBackground(teal, for: .navigationBar).toolbarBackground(.visible, for: .navigationBar)
        .onAppear { hold() }
        .onDisappear { release() }
        .onChange(of: phase) { _, p in if p == .active { hold() } else { release() } }
    }

    private var controls: some View {
        VStack(spacing: 8) {
            if editing {
                TextField("Name on the card", text: $guest).textFieldStyle(.roundedBorder).submitLabel(.done).onSubmit { editing = false }
                Button("Done") { editing = false }.buttonStyle(.borderedProminent).tint(.white).foregroundStyle(teal)
            } else {
                Button("Edit name") { editing = true }.buttonStyle(.bordered).tint(.white)
            }
            Text("Screen stays on and bright while this card is open.").font(.system(size: 11)).foregroundStyle(Color.white.opacity(0.8)).multilineTextAlignment(.center)
        }.frame(maxWidth: .infinity)
    }

    private var screen: UIScreen? {
        (UIApplication.shared.connectedScenes.first { $0.activationState == .foregroundActive } as? UIWindowScene)?.screen
            ?? (UIApplication.shared.connectedScenes.first as? UIWindowScene)?.screen
    }

    /// Screen stays on, brightness at full. The old brightness is remembered once.
    private func hold() {
        UIApplication.shared.isIdleTimerDisabled = true
        if let s = screen {
            if savedBrightness == nil { savedBrightness = s.brightness }
            s.brightness = 1
        }
    }

    /// Everything back as it was.
    private func release() {
        UIApplication.shared.isIdleTimerDisabled = false
        if let s = screen, let b = savedBrightness { s.brightness = b }
        savedBrightness = nil
    }
}
