import SwiftUI
import TravelMateCore

struct ExpensesView: View {
    @Environment(ExpenseStore.self) private var store
    @Environment(RateStore.self) private var rates
    @State private var adding = false
    @State private var businessOnly = false

    var body: some View {
        let report = ExpenseReport.build(store.expenses, from: .min, to: .max, businessOnly: businessOnly, home: rates.homeCurrency)
        List {
            Section("Total (\(rates.homeCurrency))") {
                Text(money(report.totalHomeMinor, report.homeCurrency)).font(.title2.bold())
                ForEach(report.byCategory, id: \.label) { c in HStack { Text(c.label); Spacer(); Text(money(c.minor, report.homeCurrency)) } }
                if !report.notConverted.isEmpty {
                    Text("Not in the total (no \(rates.homeCurrency) amount known): " + report.notConverted.sorted { $0.key < $1.key }.map { money($0.value, $0.key) }.joined(separator: ", ")).font(.footnote).foregroundStyle(.orange)
                }
                Toggle("Business only", isOn: $businessOnly)
            }
            let owes = Splitter.settle(store.expenses.filter { $0.category != Insights.settlement })
            if !owes.isEmpty {
                Section("Who owes whom") { ForEach(Array(owes.enumerated()), id: \.offset) { _, t in Text("\(t.from) pays \(t.to)  \(money(t.amountMinor, t.currency))") } }
            }
            Section("Expenses") {
                if report.lines.isEmpty { Text("No expenses yet.").foregroundStyle(.secondary) }
                ForEach(report.lines.reversed(), id: \.expense.id) { l in
                    VStack(alignment: .leading) {
                        HStack { Text(l.expense.title).font(.headline); Spacer(); Text(money(l.expense.amountMinor, l.expense.currency)) }
                        Text(Insights.categoryOf(l.expense).rawValue + (l.expense.business ? " · business" : "")).font(.footnote).foregroundStyle(.secondary)
                    }.swipeActions { Button("Delete", role: .destructive) { store.delete(l.expense.id) } }
                }
            }
            if !report.lines.isEmpty {
                Section { ShareLink("Share as spreadsheet (CSV)", item: csvFile(report)) }
            }
        }
        .navigationTitle("Expenses")
        .toolbar { Button { adding = true } label: { Image(systemName: "plus") }.accessibilityLabel("Add expense") }
        .sheet(isPresented: $adding) { AddExpenseSheet() }
        .task { await rates.refresh() }
    }

    private func csvFile(_ r: ExpenseReport.Report) -> URL {
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("TravelMate expenses.csv")
        try? ExpenseReport.csv(r).write(to: f, atomically: true, encoding: .utf8)
        return f
    }
}

struct AddExpenseSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(ExpenseStore.self) private var store
    @Environment(RateStore.self) private var rates
    @State private var title = ""
    @State private var amount = ""
    @State private var currency = ""
    @State private var business = false
    @State private var payment = ""
    @State private var friends = ""
    @State private var paidBy = ""
    @State private var error = ""

    var body: some View {
        NavigationStack {
            Form {
                TextField("What was it for?", text: $title)
                TextField("Amount", text: $amount).keyboardType(.decimalPad)
                TextField("Currency (3 letters)", text: $currency).textInputAutocapitalization(.characters)
                Picker("Paid with", selection: $payment) { Text("—").tag(""); Text("Cash").tag("Cash"); Text("Card").tag("Card") }
                Toggle("Business expense", isOn: $business)
                Section("Split with friends (optional)") {
                    TextField("Names, separated by commas", text: $friends)
                    TextField("Who paid (blank = me)", text: $paidBy)
                }
                if !error.isEmpty { Text(error).foregroundStyle(.red) }
            }
            .navigationTitle("Add expense")
            .onAppear { if currency.isEmpty { currency = rates.homeCurrency } }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Save") { save() } }
            }
        }
    }

    private func save() {
        guard let minor = Splitter.parseMinor(amount) else { error = "Enter the amount as a number, like 12.50."; return }
        guard CurrencyLogic.isCode(currency.uppercased()) else { error = "Currency is three letters, like USD."; return }
        let payer = paidBy.trimmingCharacters(in: .whitespaces).isEmpty ? "Me" : paidBy
        let people = friends.trimmingCharacters(in: .whitespaces).isEmpty ? "" : "Me, " + friends
        if store.add(title: title, amountMinor: minor, currency: currency, category: "", paidBy: payer, participants: people, business: business, payment: payment, home: rates.homeCurrency, rates: rates.rates) { dismiss() }
        else { error = "Add a short description." }
    }
}

struct CurrencyView: View {
    @Environment(RateStore.self) private var rates
    @State private var amount = "100"
    @State private var from = "USD"
    @State private var to = ""

    var body: some View {
        let target = to.isEmpty ? rates.homeCurrency : to
        Form {
            Section("Convert") {
                TextField("Amount", text: $amount).keyboardType(.decimalPad)
                TextField("From", text: $from).textInputAutocapitalization(.characters)
                TextField("To (blank = home)", text: $to).textInputAutocapitalization(.characters)
                if let a = Double(amount.replacingOccurrences(of: ",", with: ".")), let v = CurrencyLogic.convert(a, from: from, to: target, rates: rates.rates) {
                    Text("\(CurrencyLogic.format(a, code: from)) \(from.uppercased()) = \(CurrencyLogic.format(v, code: target)) \(target.uppercased())").font(.title3.bold())
                } else if rates.rates.isEmpty { Text("No rates yet. Connect to the internet once.").foregroundStyle(.orange) }
                else { Text("Check the amount and the currency codes.").foregroundStyle(.secondary) }
            }
            Section("Home currency") { TextField("Home currency", text: Binding(get: { rates.homeCurrency }, set: { if CurrencyLogic.isCode($0.uppercased()) { rates.homeCurrency = $0.uppercased() } })).textInputAutocapitalization(.characters) }
            Section { Text(rates.fetchedAt.map { "Rates saved \($0.formatted(date: .abbreviated, time: .shortened)). " } ?? "No rates saved yet. ").font(.footnote); Text(Rates.credit).font(.footnote).foregroundStyle(.secondary); if !rates.message.isEmpty { Text(rates.message).font(.footnote) } }
        }
        .navigationTitle("Currency").task { await rates.refresh() }
    }
}
