import SwiftUI
import TravelMateCore

/// A company daily allowance (per-diem) in the home currency, with optional limits for single categories. Saved as the same text Android uses ("daily=60.00;Food=25.00").
struct AllowanceView: View {
    @Environment(ExpenseStore.self) private var expenses
    @Environment(RateStore.self) private var rates
    @AppStorage("tm_allowance") private var raw = ""
    @State private var daily = ""
    @State private var caps: [Cat: String] = [:]
    @State private var note = ""

    var body: some View {
        let s = Allowance.decode(raw)
        let today = DocumentReminders.localToday()
        let st = Allowance.status(s, expenses.expenses, day: today, home: rates.homeCurrency, rates: rates.rates, zone: .current)
        let over = Allowance.overDays(s, expenses.expenses, home: rates.homeCurrency, rates: rates.rates, zone: .current)
        Form {
            if s.enabled {
                Section("Today") {
                    Text("Spent \(CurrencyLogic.format(st.spent)) \(rates.homeCurrency)" + (s.dailyHome > 0 ? " of \(CurrencyLogic.format(s.dailyHome))" : "")).font(.headline)
                    if s.dailyHome > 0 { Text(st.overDaily ? "Over the daily allowance by \(CurrencyLogic.format(-st.left)) \(rates.homeCurrency)." : "\(CurrencyLogic.format(st.left)) \(rates.homeCurrency) left today.").foregroundStyle(st.overDaily ? .red : .secondary) }
                    ForEach(st.overCaps, id: \.cat) { Text("\($0.cat.rawValue): \(CurrencyLogic.format($0.value)) over its limit of \(CurrencyLogic.format($0.cap))").foregroundStyle(.red).font(.footnote) }
                }
                if !over.isEmpty { Section("Days over the allowance") { ForEach(over, id: \.self) { Text(ExpiryLogic.format($0)) } } }
            }
            Section("Allowance in \(rates.homeCurrency)") {
                TextField("Daily allowance (0 = none)", text: $daily).keyboardType(.decimalPad)
                ForEach(Cat.allCases.filter { $0 != .other }, id: \.self) { c in
                    TextField("\(c.rawValue) limit per day (optional)", text: Binding(get: { caps[c] ?? "" }, set: { caps[c] = $0 })).keyboardType(.decimalPad)
                }
                Button("Save") { save() }
                if !note.isEmpty { Text(note).font(.footnote) }
            }
            Section { Text("Paying a friend back is not counted as spending. Expenses with no known \(rates.homeCurrency) amount are left out.").font(.footnote).foregroundStyle(.secondary) }
        }
        .navigationTitle("Daily allowance")
        .onAppear { let s = Allowance.decode(raw); daily = s.dailyHome > 0 ? String(format: "%.2f", s.dailyHome) : ""; caps = Dictionary(uniqueKeysWithValues: s.caps.map { ($0.0, String(format: "%.2f", $0.1)) }) }
    }

    private func save() {
        func num(_ t: String) -> Double? { let v = Double(t.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: ".")); return v.flatMap { $0 > 0 && $0.isFinite ? $0 : nil } }
        let list: [(Cat, Double)] = Cat.allCases.compactMap { c in num(caps[c] ?? "").map { (c, $0) } }
        raw = Allowance.encode(AllowanceSettings(dailyHome: num(daily) ?? 0, caps: list)); note = "Saved."
    }
}
