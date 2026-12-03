import SwiftUI
import Charts
import TravelMateCore

/// Money > Insights, built from the Android InsightsScreen: total spent, where it went (a ring), the last 7 days, the trip budget and CSV reports.
/// The numbers come from `Insights.summarize` in TravelMateCore (the same logic as Android, proven by the shared vectors).
struct InsightsView: View {
    @Environment(ExpenseStore.self) private var store
    @Environment(RateStore.self) private var rates
    @Environment(TripSettings.self) private var settings
    @AppStorage("tm_allowance") private var allowanceRaw = ""
    @State private var heading: String? = nil
    @State private var budgetText = ""
    @State private var share: MoneyShareItem? = nil
    @State private var status = ""
    @State private var days30 = false
    @State private var businessOnly = false

    static func color(_ c: Cat) -> Color {
        switch c {
        case .food: return Color(brandHex: 0x0B9A8F); case .transport: return Color(brandHex: 0x2F6FDE); case .stay: return Color(brandHex: 0x7E57C2)
        case .shopping: return Color(brandHex: 0xE0A030); case .fun: return Color(brandHex: 0xD6477F); case .other: return Color(brandHex: 0x8A9A98); case .fees: return Color(brandHex: 0xC0504D)
        }
    }

    private func money(_ v: Double, _ home: String) -> String { CurrencyLogic.format(v, code: home) + " " + home }
    private func weekday(_ epochDay: Int64) -> String { ["M", "T", "W", "T", "F", "S", "S"][Int(((epochDay % 7) + 7 + 3) % 7)] }     // epoch day 0 was a Thursday

    var body: some View {
        let home = rates.homeCurrency; let rateMap = rates.rates
        let all = store.expenses
        let names = Ledgers.names(all, extra: store.ledgers.created)
        let items = Ledgers.filter(all, ledger: heading)
        let s = Insights.summarize(items, home: home, rates: rateMap, today: DocumentReminders.localToday(), zone: .current)
        ScrollView {
            VStack(spacing: Space.between) {
                BrandHeader(title: "Spending insights", subtitle: "Where the money goes, per day and against budget", icon: "chart.pie.fill")
                if names.count > 1 {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: Space.s) {
                            MoneyChip(text: "All headings", selected: heading == nil) { heading = nil }
                            ForEach(names, id: \.self) { h in MoneyChip(text: h + (tripLedger?.lowercased() == h.lowercased() ? " (this trip)" : ""), selected: heading?.lowercased() == h.lowercased()) { heading = h } }
                        }
                    }
                }
                if items.isEmpty {
                    BrandCard { Text("Add a few expenses and this page turns them into charts: where the money goes, how much per day, and how you are doing against your budget.").font(.subheadline).foregroundStyle(Brand.ivory) }
                } else {
                    totalCard(s, items: items, home: home, rateMap: rateMap)
                    dayCard(items, home: home, rateMap: rateMap)
                    ringCard(s, home: home, shares: ChartData.byCategory(items, home: home, rates: rateMap))
                    personCard(items, home: home, rateMap: rateMap)
                }
                budgetCard(s, home: home)
                if !items.isEmpty { reportsCard(items) }
                BrandCard(title: "More money tools") {
                    NavigationLink { AllowanceView() } label: { toolRow("banknote.fill", "Daily allowance", "What you may spend each day") }.buttonStyle(.plain)
                    NavigationLink { PaymentCompareView() } label: { toolRow("creditcard.fill", "Card, ATM or desk?", "Where money costs least") }.buttonStyle(.plain)
                }
                BrandFooter()
            }.padding(.horizontal, Space.screen).padding(.top, Space.xs)
        }
        .scrollDismissesKeyboard(.interactively)
        .sheet(item: $share) { MoneyShareSheet(url: $0.url) }
        .onAppear { syncBudgetText(rates.homeCurrency) }
        .onChange(of: heading) { _, _ in syncBudgetText(rates.homeCurrency) }
    }

    private func toolRow(_ icon: String, _ title: String, _ hint: String) -> some View {
        HStack(spacing: Space.m) {
            Image(systemName: icon).font(.title3).foregroundStyle(Brand.gold).frame(width: 30)
            VStack(alignment: .leading, spacing: 2) { Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory); Text(hint).font(.footnote).foregroundStyle(Brand.muted) }
            Spacer(minLength: 0); Image(systemName: "chevron.right").font(.footnote).foregroundStyle(Brand.muted)
        }.padding(.vertical, Space.s).frame(minHeight: Space.minTouch).contentShape(Rectangle())
    }

    private func totalCard(_ s: Insights.Summary, items: [Expense], home: String, rateMap: [String: Double]) -> some View {
        let daily = Allowance.decode(allowanceRaw).dailyHome
        func paid(_ p: String) -> Double { items.filter { $0.payment == p && $0.category != Insights.settlement }.reduce(0) { $0 + (Insights.homeValue($1, home: home, rates: rateMap) ?? 0) } }
        let cash = paid("Cash"), card = paid("Card")
        return BrandCard(title: "Total spent") {
            Text(money(s.total, home)).font(Brand.display(32, weight: .bold)).foregroundStyle(Brand.ivory)
            Text("About \(CurrencyLogic.format(s.dailyAverage, code: home)) \(home) per day" + (s.businessTotal > 0 ? " · \(CurrencyLogic.format(s.businessTotal, code: home)) business" : "")).font(.subheadline).foregroundStyle(Brand.ivory)
            if daily > 0 {
                let over = s.dailyAverage > daily
                Text((over ? "Over" : "Within") + " your daily allowance of \(money(daily, home)) on average").font(.footnote).foregroundStyle(over ? Brand.danger : Brand.gold)
            }
            let other = max(s.total - cash - card, 0)
            if cash > 0 || card > 0 { Text("Cash \(CurrencyLogic.format(cash, code: home)) · Card \(CurrencyLogic.format(card, code: home)) · Other \(CurrencyLogic.format(other, code: home)) \(home)").font(.footnote).foregroundStyle(Brand.muted) }
            let fees = MoneyOverview.build(items, heading: nil, home: home, rates: rateMap, budgetHome: nil, today: 0).fees
            if fees > 0 { Text("Includes \(money(fees, home)) of ATM and exchange fees.").font(.footnote).foregroundStyle(Brand.muted) }
            if s.unconverted > 0 { Text("\(s.unconverted) expense(s) in other currencies are not counted yet. Update rates in Money > Currency.").font(.footnote).foregroundStyle(Brand.danger) }
        }
    }

    private var tripLedger: String? { ActiveTripBridge.source.active(today: DocumentReminders.localToday())?.ledger }

    /// By day: bars for the last 7 or 30 days with guide lines, and the scale said in words.
    private func dayCard(_ items: [Expense], home: String, rateMap: [String: Double]) -> some View {
        let today = DocumentReminders.localToday()
        let data = ChartData.perDay(items, home: home, rates: rateMap, days: days30 ? 30 : 7, today: today)
        let top = ChartData.niceMax(data.map { $0.amount }.max() ?? 0)
        return BrandCard(title: "By day") {
            HStack(spacing: Space.s) { MoneyChip(text: "7 days", selected: !days30) { days30 = false }; MoneyChip(text: "30 days", selected: days30) { days30 = true } }
            Chart {
                ForEach(data, id: \.day) { d in BarMark(x: .value("Day", Date(timeIntervalSince1970: Double(d.day) * 86_400 + 43_200), unit: .day), y: .value("Spent", d.amount)).foregroundStyle(Brand.gold).cornerRadius(3) }
            }
            .chartYScale(domain: 0...top)
            .chartYAxis { AxisMarks(position: .leading, values: [0, top / 2, top]) { _ in AxisGridLine(stroke: StrokeStyle(lineWidth: 0.5)).foregroundStyle(Brand.muted.opacity(0.4)); AxisValueLabel().foregroundStyle(Brand.muted) } }
            .chartXAxis { AxisMarks(values: .stride(by: .day, count: days30 ? 7 : 1)) { _ in AxisValueLabel(format: .dateTime.day(), centered: true).foregroundStyle(Brand.muted) } }
            .frame(height: 170).accessibilityIdentifier("chart-by-day")
            Text("Scale: up to \(CurrencyLogic.format(top, code: home)) \(home) per day. Days with nothing spent show no bar.").font(.footnote).foregroundStyle(Brand.muted)
        }
    }

    /// By person: each person's equal share of what was spent, only with two or more people.
    @ViewBuilder private func personCard(_ items: [Expense], home: String, rateMap: [String: Double]) -> some View {
        let people = ChartData.perPerson(items, home: home, rates: rateMap)
        if people.count >= 2 {
            BrandCard(title: "By person") {
                Chart { ForEach(people, id: \.name) { p in BarMark(x: .value("Share", p.amount), y: .value("Person", p.name)).foregroundStyle(Brand.gold).cornerRadius(3).annotation(position: .trailing) { Text(CurrencyLogic.format(p.amount, code: home)).font(.caption2).foregroundStyle(Brand.ivory) } } }
                    .chartXAxis(.hidden).chartYAxis { AxisMarks { _ in AxisValueLabel().foregroundStyle(Brand.ivory) } }
                    .frame(height: CGFloat(max(people.count, 2)) * 40).accessibilityIdentifier("chart-by-person")
                MoneyHint("People share each expense equally. Amounts in \(home).")
            }
        }
    }

    private func ringCard(_ s: Insights.Summary, home: String, shares: [ChartData.Share]) -> some View {
        let total = s.slices.reduce(0) { $0 + $1.amount }
        let top = s.slices.first
        return BrandCard(title: "Where it went") {
            HStack(spacing: Space.l) {
                ZStack {
                    Canvas { ctx, size in
                        let stroke: CGFloat = 26, rect = CGRect(origin: .zero, size: size).insetBy(dx: stroke / 2, dy: stroke / 2)
                        var start = -90.0
                        for sl in s.slices {
                            let sweep = total > 0 ? sl.amount / total * 360 : 0
                            var p = Path(); p.addArc(center: CGPoint(x: rect.midX, y: rect.midY), radius: rect.width / 2, startAngle: .degrees(start), endAngle: .degrees(start + max(sweep - 1.5, 0.5)), clockwise: false)
                            ctx.stroke(p, with: .color(Self.color(sl.cat)), style: StrokeStyle(lineWidth: stroke, lineCap: .butt))
                            start += sweep
                        }
                    }.frame(width: 150, height: 150)
                    VStack(spacing: 0) {
                        Text(top?.cat.rawValue ?? "").font(.caption.weight(.medium)).foregroundStyle(Brand.muted)
                        Text("\(top.map { Int($0.amount / (s.total > 0 ? s.total : 1) * 100) } ?? 0)%").font(.title2.weight(.semibold)).foregroundStyle(Brand.ivory)
                    }
                }
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(s.slices, id: \.cat) { sl in
                        HStack(spacing: Space.s) {
                            Circle().fill(Self.color(sl.cat)).frame(width: 12, height: 12)
                            Text("\(sl.cat.rawValue)  \(CurrencyLogic.format(sl.amount, code: home))  \(shares.first { $0.label == sl.cat.rawValue }.map { "\($0.percent)%" } ?? "")").font(.footnote).foregroundStyle(Brand.ivory)
                        }
                    }
                }
            }
            if let b = s.biggestTitle { Text("Biggest: \(b.isEmpty ? "an expense with no name" : b) (\(money(s.biggestAmount, home)))").font(.footnote).foregroundStyle(Brand.muted) }
        }
    }

    private func weekCard(_ s: Insights.Summary) -> some View {
        let mx = max(s.perDay.map { $0.amount }.max() ?? 0, 0.0001)
        return BrandCard(title: "Last 7 days") {
            HStack(alignment: .bottom) {
                ForEach(s.perDay, id: \.day) { d in
                    VStack(spacing: 4) {
                        ZStack(alignment: .bottom) {
                            RoundedRectangle(cornerRadius: 8).fill(Brand.cardRaised).frame(width: 28, height: 96)
                            RoundedRectangle(cornerRadius: 8).fill(Brand.gold).frame(width: 28, height: d.amount > 0 ? max(4, 96 * d.amount / mx) : 0)
                        }
                        Text(weekday(d.day)).font(.caption2).foregroundStyle(Brand.muted)
                    }.frame(maxWidth: .infinity)
                }
            }.frame(height: 130)
        }
    }

    private func budgetCard(_ s: Insights.Summary, home: String) -> some View {
        let budget = MoneyOverviewCard.budgetHome(heading: heading, ledgers: store.ledgers, settings: settings, home: home, rates: rates.rates) ?? 0
        return BrandCard(title: heading == nil ? "Trip budget (\(home))" : "Budget for \(heading ?? "") (\(home))") {
            TextField("Total budget", text: $budgetText).keyboardType(.decimalPad).moneyField()
                .onChange(of: budgetText) { _, v in
                    let f = v.filter { $0.isNumber || $0 == "." }; if f != v { budgetText = f }
                    if let h = heading { store.ledgers.setBudget(heading: h, currency: home, amount: Double(f)) } else { settings.budget = Double(f) ?? 0 }
                }
            if budget > 0 {
                let used = Insights.budgetUsed(spent: s.total, budget: budget)
                ProgressView(value: min(max(used, 0), 1)).tint(used >= 1 ? Brand.danger : Brand.gold)
                let level = Budgets.level(spent: s.total, budget: budget)
                Text(Budgets.message(level, spent: s.total, budget: budget, home: home) ?? "\(Int(used * 100))% used · \(money(budget - s.total, home)) left")
                    .font(.subheadline).foregroundStyle(level == .over ? Brand.danger : Brand.ivory)
            }
            MoneyHint("The same budget is shown on the Money overview. Alerts show at 80% and 100%.")
        }
    }

    private func syncBudgetText(_ home: String) {
        let b = MoneyOverviewCard.budgetHome(heading: heading, ledgers: store.ledgers, settings: settings, home: home, rates: rates.rates) ?? 0
        let t = b > 0 ? String(format: "%.0f", b) : ""
        if t != budgetText { budgetText = t }
    }

    private func reportsCard(_ items: [Expense]) -> some View {
        BrandCard(title: "Reports") {
            Text("Share a spreadsheet (CSV) or a PDF report with your accountant or travel companions. Only you decide who gets it. Receipt photos are not included.").font(.footnote).foregroundStyle(Brand.muted)
            Toggle("Business expenses only", isOn: $businessOnly).tint(Brand.gold).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch)
            HStack(spacing: Space.s) {
                Button("Share spreadsheet (CSV)") { export(items, businessOnly: businessOnly) }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("share-csv")
                Button("Share PDF report") { exportPdf() }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("share-pdf")
            }
            if businessOnly && !items.contains(where: { $0.business }) { Text("Nothing here is marked as a business expense yet.").font(.footnote).foregroundStyle(Brand.danger) }
            if !status.isEmpty { Text(status).font(.footnote).foregroundStyle(Brand.muted) }
        }
    }

    private func exportPdf() {
        let home = rates.homeCurrency
        let rep = ExpenseReport.build(store.expenses, from: .min, to: .max, businessOnly: businessOnly, home: home, ledger: heading)
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("travelmate-expense-report.pdf")
        do { try MoneyReportPdf.make(title: "Expense report", sections: ExpenseReport.sections(rep, periodText: "Everything", businessOnly: businessOnly)).write(to: f, options: .atomic); share = MoneyShareItem(url: f); status = "" }
        catch { status = "Could not create the report: \(error.localizedDescription)" }
    }

    private func export(_ items: [Expense], businessOnly: Bool) {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(businessOnly ? "business-expenses.csv" : "trip-expenses.csv")
        do { try Insights.toCsv(items, businessOnly: businessOnly, zone: .current).write(to: url, atomically: true, encoding: .utf8); share = MoneyShareItem(url: url); status = "" }
        catch { status = "Could not create the report: \(error.localizedDescription)" }
    }
}
