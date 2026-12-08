import Foundation
import Observation
import TravelMateCore

/// Exchange rates saved on the phone, so conversion works with no internet. The only request is a plain download of the public table.
@Observable
final class RateStore {
    private(set) var rates: [String: Double] = [:]
    private(set) var fetchedAt: Date?
    private(set) var nextUpdate: Date = .distantPast
    var message = ""
    var homeCurrency: String { didSet { UserDefaults.standard.set(homeCurrency, forKey: "tm_home") } }
    private let url: URL

    struct Saved: Codable { var rates: [String: Double]; var fetchedAt: Date; var nextUpdate: Date }

    init(directory: URL? = nil, home: String? = nil) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("rates.json")
        homeCurrency = home ?? UserDefaults.standard.string(forKey: "tm_home") ?? "USD"
        if let d = try? Data(contentsOf: url), let s = try? JSONDecoder().decode(Saved.self, from: d) { rates = s.rates; fetchedAt = s.fetchedAt; nextUpdate = s.nextUpdate }
    }

    func accept(_ body: Data, now: Date = Date()) -> Bool {
        guard let t = Rates.parse(body) else { message = "Rate data looked wrong, so it was not saved."; return false }
        rates = t.rates; fetchedAt = now
        // never ask again sooner than an hour from now, even if the source is running late
        nextUpdate = max(Date(timeIntervalSince1970: Double(t.nextUpdateMillis) / 1000), now.addingTimeInterval(3600))
        if let d = try? JSONEncoder().encode(Saved(rates: rates, fetchedAt: now, nextUpdate: nextUpdate)) { try? d.write(to: url, options: .atomic) }
        message = "Updated \(rates.count) currencies."; return true
    }

    /// `silent` is the automatic update when the Currency page opens: no message, errors ignored.
    func refresh(silent: Bool = false) async {
        func say(_ t: String) { if !silent { message = t } }
        if !rates.isEmpty && Date() < nextUpdate { say("Rates are already up to date (the source updates once a day)."); return }
        do {
            var req = URLRequest(url: Rates.url, timeoutInterval: 15); req.setValue("TravelMate/0.1 (iOS)", forHTTPHeaderField: "User-Agent")
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard (resp as? HTTPURLResponse)?.statusCode == 200 else { say("Rate service unavailable. Try later."); return }
            _ = accept(data)
        } catch { say("Could not download rates. Saved rates are kept.") }
    }
}

/// The expense headings you created (even while still empty) and the one you used last. Kept in a private file; they travel in the backup as the
/// `tm_ledgers` settings (keys `names` and `last`), the same as on Android. Group expenses are never filed under these headings.
@Observable
final class LedgerStore {
    struct Saved: Codable { var names: String?; var last: String?; var budgets: String? }
    private(set) var saved = Saved()
    private let file: JSONFile<Saved>

    init(directory: URL) { file = JSONFile(directory, "ledgers.json"); saved = file.load() ?? Saved() }

    /// The headings created by hand (at most 30).
    var created: [String] { Ledgers.decodeNames(saved.names) }
    /// The heading used last, or Personal.
    var last: String { Ledgers.clean(saved.last ?? "") ?? Ledgers.defaultName }

    /// Budgets per heading (text lines `heading TAB currency TAB amount`, the same as Android's tm_ledgers key `budgets`).
    var budgets: [Budgets.Budget] { Budgets.decode(saved.budgets) }
    var budgetsText: String? { saved.budgets }
    func budget(for heading: String?) -> Budgets.Budget? { Budgets.get(budgets, heading) }
    private func store(_ list: [Budgets.Budget]) { let t = Budgets.encode(list); saved.budgets = t.isEmpty ? nil : t; file.save(saved) }
    /// Sets (or, with a nil amount, removes) the budget of a heading.
    func setBudget(heading: String, currency: String, amount: Double?) { store(Budgets.with(budgets, name: heading, currency: currency, amount: amount)) }
    func renameBudget(from: String, to: String) { store(Budgets.renamed(budgets, from: from, to: to)) }
    func removeBudget(_ heading: String) { store(Budgets.removed(budgets, heading)) }

    func setLast(_ v: String) { saved.last = Ledgers.clean(v) ?? Ledgers.defaultName; file.save(saved) }

    /// Adds a heading (ignoring case duplicates) and returns its stored spelling, or nil if the text was blank.
    @discardableResult
    func create(_ name: String, known: [String]) -> String? {
        guard let n = Ledgers.canonical(name, known: known + created) else { return nil }
        if !created.contains(where: { $0.lowercased() == n.lowercased() }) { saved.names = Ledgers.encodeNames(created + [n]); file.save(saved) }
        return n
    }

    /// Puts back the values that came from a backup (a missing one leaves the current value alone, like Android).
    func restore(names: String?, last: String?, budgets: String? = nil) {
        if let b = budgets { saved.budgets = b }
        if let n = names { saved.names = n }
        if let l = last { saved.last = l }
        file.save(saved)
    }
}

/// The person's own expenses, saved in the app's private folder.
@Observable
final class ExpenseStore {
    private(set) var expenses: [Expense] = []
    private let url: URL
    private var nextId: Int64 = 1
    /// The headings created by hand and the last one used.
    let ledgers: LedgerStore
    /// Receipt photos kept privately next to the expenses (not in the backup; removed with the expense and with Erase all data).
    let receipts: ReceiptStore

    init(directory: URL? = nil) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        ledgers = LedgerStore(directory: dir)
        receipts = ReceiptStore(directory: dir.appendingPathComponent("receipts"))
        url = dir.appendingPathComponent("expenses.json")
        if let d = try? Data(contentsOf: url), let e = try? JSONDecoder().decode([Expense].self, from: d) { expenses = e; nextId = (e.map { $0.id }.max() ?? 0) + 1 }
    }

    private func save() { if let d = try? JSONEncoder().encode(expenses) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) } }

    /// Adds an expense. The home-currency amount is fixed now at today's rate, so later rate changes never alter old totals.
    @discardableResult
    func add(title: String, amountMinor: Int64, currency: String, category: String, paidBy: String, participants: String, business: Bool, payment: String, home: String, rates: [String: Double], at: Int64 = Int64(Date().timeIntervalSince1970 * 1000), heading: String = Ledgers.defaultName) -> Bool {
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty, amountMinor > 0, CurrencyLogic.isCode(currency.uppercased()) else { return false }
        let cur = currency.uppercased()
        var homeMinor: Int64? = nil
        if cur == home.uppercased() { homeMinor = amountMinor }
        else if let v = CurrencyLogic.convert(Double(amountMinor) / 100, from: cur, to: home, rates: rates) { homeMinor = Int64((v * 100).rounded()) }
        // the Business heading always means a business expense, like on Android
        let isBusiness = business || heading.lowercased() == Ledgers.business.lowercased()
        expenses.append(Expense(id: nextId, title: t, amountMinor: amountMinor, currency: cur, category: category, paidBy: paidBy, participants: participants, dateMillis: at, business: isBusiness, payment: payment, homeMinor: homeMinor, homeCurrency: home.uppercased(), ledger: Ledgers.stored(heading)))
        nextId += 1; save(); return true
    }

    /// Records that `from` paid `to` back, so the debt is cleared. It is not spending. It goes under `heading`, so it clears that heading's debts and no other.
    func addSettlement(from: String, to: String, amountMinor: Int64, currency: String, heading: String, at: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        expenses.append(Expense(id: nextId, title: "\(from) paid \(to) back", amountMinor: amountMinor, currency: currency, category: Insights.settlement, paidBy: from, participants: to, dateMillis: at, business: false, payment: "", homeMinor: nil, homeCurrency: "", ledger: Ledgers.stored(heading)))
        nextId += 1; save()
    }

    /// Adds an expense that is already built (a fee, for example) and returns its new id.
    @discardableResult
    func append(_ e: Expense) -> Int64 { var x = e; x.id = nextId; nextId += 1; expenses.append(x); save(); return x.id }

    /// The id the next saved expense will get, so a receipt photo can be filed right after saving.
    var upcomingId: Int64 { nextId }

    /// Replaces a saved expense (same id) after an edit. The date, the receipt photo and the group links stay.
    func replace(_ e: Expense) { if let i = expenses.firstIndex(where: { $0.id == e.id }) { expenses[i] = e; save() } }

    func delete(_ id: Int64) { expenses.removeAll { $0.id == id }; receipts.remove(id); save() }

    /// A restore replaces every expense (ids change), and receipt photos are not part of a backup, so the old photos go.
    func replaceAll(_ list: [Expense]) { receipts.removeAll(); expenses = list; nextId = (list.map { $0.id }.max() ?? 0) + 1; save() }
}
