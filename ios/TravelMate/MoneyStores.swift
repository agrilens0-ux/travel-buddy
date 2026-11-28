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

    func refresh() async {
        if !rates.isEmpty && Date() < nextUpdate { message = "Rates are already up to date (the source updates once a day)."; return }
        do {
            var req = URLRequest(url: Rates.url, timeoutInterval: 15); req.setValue("TravelMate/0.1 (iOS)", forHTTPHeaderField: "User-Agent")
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard (resp as? HTTPURLResponse)?.statusCode == 200 else { message = "Rate service unavailable. Try later."; return }
            _ = accept(data)
        } catch { message = "Could not download rates. Saved rates are kept." }
    }
}

/// The person's own expenses, saved in the app's private folder.
@Observable
final class ExpenseStore {
    private(set) var expenses: [Expense] = []
    private let url: URL
    private var nextId: Int64 = 1

    init(directory: URL? = nil) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("expenses.json")
        if let d = try? Data(contentsOf: url), let e = try? JSONDecoder().decode([Expense].self, from: d) { expenses = e; nextId = (e.map { $0.id }.max() ?? 0) + 1 }
    }

    private func save() { if let d = try? JSONEncoder().encode(expenses) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) } }

    /// Adds an expense. The home-currency amount is fixed now at today's rate, so later rate changes never alter old totals.
    @discardableResult
    func add(title: String, amountMinor: Int64, currency: String, category: String, paidBy: String, participants: String, business: Bool, payment: String, home: String, rates: [String: Double], at: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> Bool {
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty, amountMinor > 0, CurrencyLogic.isCode(currency.uppercased()) else { return false }
        let cur = currency.uppercased()
        var homeMinor: Int64? = nil
        if cur == home.uppercased() { homeMinor = amountMinor }
        else if let v = CurrencyLogic.convert(Double(amountMinor) / 100, from: cur, to: home, rates: rates) { homeMinor = Int64((v * 100).rounded()) }
        expenses.append(Expense(id: nextId, title: t, amountMinor: amountMinor, currency: cur, category: category, paidBy: paidBy, participants: participants, dateMillis: at, business: business, payment: payment, homeMinor: homeMinor, homeCurrency: home.uppercased()))
        nextId += 1; save(); return true
    }

    func delete(_ id: Int64) { expenses.removeAll { $0.id == id }; save() }

    func replaceAll(_ list: [Expense]) { expenses = list; nextId = (list.map { $0.id }.max() ?? 0) + 1; save() }
}
