import SwiftUI
import TravelMateCore

/// The Money overview card (Android MoneyOverviewCard): spent so far at the saved rates, budget bar and alerts at 80% and 100%, cash / card / other,
/// fees, the top categories, amounts with no rate listed on their own, and how old the rates are. Every number comes from `MoneyOverview.build`.
struct MoneyOverviewCard: View {
    @Environment(ExpenseStore.self) private var store
    @Environment(RateStore.self) private var rates
    @Environment(TripSettings.self) private var settings
    /// The heading shown (nil = all headings).
    let heading: String?
    @State private var asking = false
    @State private var budgetText = ""

    private func money(_ v: Double, _ home: String) -> String { CurrencyLogic.format(v, code: home) + " " + home }

    /// The budget in the home currency: the heading's own budget, or the older single trip budget for "All headings".
    static func budgetHome(heading: String?, ledgers: LedgerStore, settings: TripSettings, home: String, rates: [String: Double]) -> Double? {
        if let h = heading { return ledgers.budget(for: h).flatMap { Budgets.inHome($0, home: home, rates: rates) } }
        return settings.budget > 0 ? settings.budget : nil
    }

    static func ageDays(_ rates: RateStore, now: Date = Date()) -> Int64? { rates.fetchedAt.map { max(Int64(now.timeIntervalSince($0) / 86_400), 0) } }

    var body: some View {
        let home = rates.homeCurrency, rateMap = rates.rates
        let budgetHome = Self.budgetHome(heading: heading, ledgers: store.ledgers, settings: settings, home: home, rates: rateMap)
        let o = MoneyOverview.build(store.expenses, heading: heading, home: home, rates: rateMap, budgetHome: budgetHome, today: DocumentReminders.localToday())
        let trip = ActiveTripBridge.source.active(today: DocumentReminders.localToday())
        let age = Self.ageDays(rates)
        BrandCard(title: "Money overview") {
            Text(heading ?? "All folders").font(.subheadline).foregroundStyle(Brand.muted)
            if let t = trip, let h = heading, t.ledger.lowercased() == h.lowercased() { Text("Your trip: \(t.name)").font(.footnote).foregroundStyle(Brand.gold) }
            Text(money(o.spent, home)).font(Brand.display(34, weight: .bold)).foregroundStyle(Brand.ivory).padding(.top, Space.xs).accessibilityIdentifier("overview-spent")
            Text(o.count == 0 ? "Nothing spent yet" : "\(o.count) expense\(o.count == 1 ? "" : "s"), today \(money(o.today, home))").font(.subheadline).foregroundStyle(Brand.ivory)
            if let b = o.budget {
                ProgressView(value: min(max(o.used, 0), 1)).tint(o.level == .over ? Brand.danger : Brand.gold).padding(.top, Space.xs)
                Text("Budget \(money(b, home))").font(.footnote).foregroundStyle(Brand.muted)
                if let msg = Budgets.message(o.level, spent: o.spent, budget: b, home: home) {
                    Text(msg).font(.subheadline.weight(.semibold)).foregroundStyle(o.level == .over ? Brand.danger : Brand.gold)
                        .padding(Space.m).frame(maxWidth: .infinity, alignment: .leading)
                        .background((o.level == .over ? Brand.danger : Brand.gold).opacity(0.14), in: RoundedRectangle(cornerRadius: 12)).accessibilityIdentifier("budget-banner")
                }
            }
            if o.spent > 0 {
                Text("Cash \(CurrencyLogic.format(o.cash, code: home))  ·  Card \(CurrencyLogic.format(o.card, code: home))  ·  Other \(CurrencyLogic.format(o.other, code: home)) \(home)").font(.footnote).foregroundStyle(Brand.ivory).padding(.top, Space.xs)
                if o.fees > 0 { Text("Includes \(money(o.fees, home)) of ATM and exchange fees.").font(.footnote).foregroundStyle(Brand.muted) }
                let shares = ChartData.shares(o.byCategory.map { ($0.label, $0.amount) })
                ForEach(Array(shares.prefix(4)), id: \.label) { s in
                    HStack(spacing: Space.s) {
                        Text(s.label).font(.footnote).foregroundStyle(Brand.ivory).frame(width: 84, alignment: .leading)
                        GeometryReader { g in
                            ZStack(alignment: .leading) {
                                Capsule().fill(Brand.cardRaised)
                                Capsule().fill(Brand.gold).frame(width: max(4, g.size.width * CGFloat(s.percent) / 100))
                            }
                        }.frame(height: 8)
                        Text("\(s.percent)%").font(.footnote.weight(.semibold)).foregroundStyle(Brand.ivory).frame(width: 40, alignment: .trailing)
                    }.frame(minHeight: 24)
                }
            }
            if !o.unconverted.isEmpty {
                Text("Not added in (no \(home) rate known): " + o.unconverted.map { "\(Splitter.format($0.minor)) \($0.code)" }.joined(separator: ", ")).font(.footnote).foregroundStyle(Brand.danger)
            }
            Text(rates.rates.isEmpty ? "No exchange rates saved yet, so amounts in other currencies are listed separately."
                 : "\(RateAge.text(age)) (rates of \(RateAge.dateLabel(Int64((rates.fetchedAt?.timeIntervalSince1970 ?? 0) * 1000)))). Each expense keeps the rate saved when it was added.")
                .font(.footnote).foregroundStyle(RateAge.level(age) == .stale ? Brand.danger : Brand.muted)
            Button(o.budget == nil ? "Set a budget" : "Change budget") {
                budgetText = o.budget.map { JFormat.fixed($0, 2) } ?? ""; asking = true
            }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("set-budget")
        }
        .alert(heading == nil ? "Trip budget in \(home)" : "Budget for \(heading!) in \(home)", isPresented: $asking) {
            TextField("Amount (empty removes it)", text: $budgetText).keyboardType(.decimalPad)
            Button("Save") { save(home: home) }
            Button("Cancel", role: .cancel) {}
        } message: { Text("Alerts show at 80% and when the budget is used up.") }
    }

    private func save(home: String) {
        let v = Double(budgetText.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: "."))
        let amount = v.flatMap { $0 > 0 && $0.isFinite ? $0 : nil }
        if let h = heading { store.ledgers.setBudget(heading: h, currency: home, amount: amount) }
        else { settings.budget = amount ?? 0 }
    }
}


/// The short totals line above the Expenses pages (everything but Summary): Today, This trip (or the folder name, or All folders), the budget share and amounts with no rate.
struct MoneyStrip: View {
    @Environment(ExpenseStore.self) private var store
    @Environment(RateStore.self) private var rates
    @Environment(TripSettings.self) private var settings
    let heading: String?
    private func money(_ v: Double, _ home: String) -> String { CurrencyLogic.format(v, code: home) + " " + home }

    var body: some View {
        let home = rates.homeCurrency, rateMap = rates.rates
        let budgetHome = MoneyOverviewCard.budgetHome(heading: heading, ledgers: store.ledgers, settings: settings, home: home, rates: rateMap)
        let o = MoneyOverview.build(store.expenses, heading: heading, home: home, rates: rateMap, budgetHome: budgetHome, today: DocumentReminders.localToday())
        let trip = ActiveTripBridge.source.active(today: DocumentReminders.localToday())
        let label: String = {
            if let h = heading { if let t = trip, t.ledger.lowercased() == h.lowercased() { return "This trip" }; return h }
            return "All folders"
        }()
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 0) { Text("Today").font(.caption).foregroundStyle(Brand.muted); Text(money(o.today, home)).font(.headline).foregroundStyle(Brand.ivory).accessibilityIdentifier("strip-today") }
                Spacer(minLength: Space.m)
                VStack(alignment: .trailing, spacing: 0) { Text(label).font(.caption).foregroundStyle(Brand.muted).lineLimit(1); Text(money(o.spent, home)).font(.headline).foregroundStyle(Brand.ivory).accessibilityIdentifier("strip-total") }
            }
            if let b = o.budget { Text("Budget \(Int(min(max(o.used, 0), 9.99) * 100))% used of \(money(b, home))").font(.caption).foregroundStyle(o.level == .over ? Brand.danger : Brand.gold) }
            if !o.unconverted.isEmpty { Text("Not added in (no \(home) rate known): " + o.unconverted.map { "\(Splitter.format($0.minor)) \($0.code)" }.joined(separator: ", ")).font(.caption).foregroundStyle(Brand.danger) }
        }
        .padding(Space.m).frame(maxWidth: .infinity, alignment: .leading)
        .background(Brand.card, in: RoundedRectangle(cornerRadius: 20)).overlay(RoundedRectangle(cornerRadius: 20).stroke(Brand.gold.opacity(0.3), lineWidth: 1))
    }
}
