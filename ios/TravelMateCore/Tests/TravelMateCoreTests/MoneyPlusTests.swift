import XCTest
@testable import TravelMateCore

/// Mirrors the Android MoneyPlusTest.
final class MoneyPlusTests: XCTestCase {
    let utc = TimeZone(identifier: "UTC")!
    let today: Int64 = 20788   // 2026-12-01
    let rates: [String: Double] = ["USD": 1.0, "VND": 25000.0, "EUR": 0.9]
    func ms(_ day: Int64) -> Int64 { (day * 86400 + 43200) * 1000 }
    func e(_ title: String, _ minor: Int64, cur: String = "USD", day: Int64? = nil, pay: String = "", cat: String = "", ledger: String = "") -> Expense {
        Expense(title: title, amountMinor: minor, currency: cur, category: cat, paidBy: "Me", participants: "Me", dateMillis: ms(day ?? today), business: false, payment: pay, ledger: ledger)
    }

    func testBudgetAlertsAt80And100() {
        XCTAssertEqual(Budgets.level(spent: 50, budget: 0), .noBudget)
        XCTAssertEqual(Budgets.level(spent: 79.99, budget: 100), .ok)
        XCTAssertEqual(Budgets.level(spent: 80, budget: 100), .warn)
        XCTAssertEqual(Budgets.level(spent: 99.99, budget: 100), .warn)
        XCTAssertEqual(Budgets.level(spent: 100, budget: 100), .over)
        XCTAssertEqual(Budgets.level(spent: 130, budget: 100), .over)
        XCTAssertNil(Budgets.message(.ok, spent: 10, budget: 100, home: "USD"))
        XCTAssertTrue(Budgets.message(.warn, spent: 85, budget: 100, home: "USD")!.contains("85%"))
        XCTAssertTrue(Budgets.message(.over, spent: 130, budget: 100, home: "USD")!.contains("30.00"))
    }

    func testBudgetsRoundTripAndFollowRenames() {
        var m = Budgets.with([], name: "Vietnam", currency: "usd", amount: 500)
        m = Budgets.with(m, name: "Goa", currency: "INR", amount: 20000)
        XCTAssertEqual(Budgets.encode(m), "Vietnam\tUSD\t500.00\nGoa\tINR\t20000.00")
        let back = Budgets.decode(Budgets.encode(m))
        XCTAssertEqual(Budgets.get(back, "vietnam")!.amount, 500)
        XCTAssertEqual(Budgets.get(back, "Goa")!.currency, "INR")
        XCTAssertEqual(Budgets.get(Budgets.renamed(back, from: "Vietnam", to: "Hanoi"), "Hanoi")!.amount, 500)
        XCTAssertNil(Budgets.get(Budgets.renamed(back, from: "Vietnam", to: "Hanoi"), "Vietnam"))
        XCTAssertNil(Budgets.get(Budgets.removed(back, "goa"), "Goa"))
        XCTAssertNil(Budgets.get(Budgets.with(back, name: "Vietnam", currency: "USD", amount: nil), "Vietnam"))
        XCTAssertTrue(Budgets.decode("garbage\nx\ty\tz\nA\tUSD\t-5").isEmpty)
    }

    func testBudgetConvertsToHomeOnlyWithARate() {
        let b = Budgets.Budget(name: "Trip", currency: "VND", amount: 2_500_000)
        XCTAssertEqual(Budgets.inHome(b, home: "USD", rates: rates)!, 100, accuracy: 0.001)
        XCTAssertNil(Budgets.inHome(Budgets.Budget(name: "Trip", currency: "XYZ", amount: 5), home: "USD", rates: rates))
        XCTAssertEqual(Budgets.inHome(b, home: "VND", rates: rates)!, 2_500_000)
    }

    func testOverviewCashCardFeesAndToday() {
        var list: [Expense] = []
        list.append(e("Lunch", 1000, pay: "Cash")); list.append(e("Hotel", 5000, day: today - 1, pay: "Card")); list.append(e("ATM fee", 300, pay: "Cash", cat: "Fees"))
        list.append(e("Souvenir", 2000)); list.append(e("Paid back", 9999, cat: "Settlement")); list.append(e("Other trip", 7000, ledger: "Goa"))
        let o = MoneyOverview.build(list, heading: nil, home: "USD", rates: rates, budgetHome: 180, today: today, zone: utc)
        XCTAssertEqual(o.count, 5)
        XCTAssertEqual(o.spent, 153.0, accuracy: 0.001)
        XCTAssertEqual(o.today, 103.0, accuracy: 0.001)
        XCTAssertEqual(o.cash, 13, accuracy: 0.001); XCTAssertEqual(o.card, 50, accuracy: 0.001); XCTAssertEqual(o.other, 90, accuracy: 0.001)
        XCTAssertEqual(o.fees, 3, accuracy: 0.001)
        XCTAssertEqual(o.spent, o.cash + o.card + o.other, accuracy: 0.001)
        XCTAssertEqual(o.level, .warn)
        let goa = MoneyOverview.build(list, heading: "Goa", home: "USD", rates: rates, budgetHome: nil, today: today, zone: utc)
        XCTAssertEqual(goa.spent, 70, accuracy: 0.001); XCTAssertEqual(goa.level, .noBudget)
    }

    func testOverviewListsUnconvertedSeparately() {
        let o = MoneyOverview.build([e("Tea", 1000), e("Mystery", 5000, cur: "XYZ")], heading: nil, home: "USD", rates: rates, budgetHome: nil, today: today, zone: utc)
        XCTAssertEqual(o.spent, 10, accuracy: 0.001)
        XCTAssertEqual(o.unconverted.first?.code, "XYZ"); XCTAssertEqual(o.unconverted.first?.minor, 5000)
    }

    func testSavedRateAtEntryTimeWinsInOverview() {
        var frozen = e("Dinner", 2_500_000, cur: "VND"); frozen.homeMinor = 5000; frozen.homeCurrency = "USD"
        let o = MoneyOverview.build([frozen], heading: nil, home: "USD", rates: ["USD": 1.0, "VND": 50000.0], budgetHome: nil, today: today, zone: utc)
        XCTAssertEqual(o.spent, 50, accuracy: 0.001)
    }

    func testTripLineMatchesOverviewTotal() {
        let list = [e("a", 1234, ledger: "Vietnam"), e("b", 5000)]
        XCTAssertEqual(MoneyOverview.tripLine(list, ledger: "Vietnam", home: "USD", rates: rates), "12.34 USD spent")
        XCTAssertEqual(MoneyOverview.tripLine(list, ledger: "Nowhere", home: "USD", rates: rates), "Nothing spent yet")
    }

    func testFeeIsItsOwnExpenseUnderFees() {
        let main = e("Cash out", 100_000, cur: "VND", pay: "Cash", ledger: "Vietnam")
        let fee = Fees.expenseFor(main, feeMinor: 500_000, home: "USD", rates: rates)
        XCTAssertEqual(fee.category, "Fees"); XCTAssertEqual(fee.amountMinor, 500_000); XCTAssertEqual(fee.ledger, "Vietnam")
        XCTAssertEqual(fee.payment, "Cash"); XCTAssertEqual(fee.id, 0)
        XCTAssertEqual(Insights.categoryOf(fee), .fees)
        XCTAssertEqual(fee.homeMinor, 20)
    }

    func testRateAgeWords() {
        XCTAssertEqual(RateAge.text(nil), "No rates saved yet")
        XCTAssertEqual(RateAge.text(0), "Rates updated today")
        XCTAssertEqual(RateAge.text(1), "Rates updated 1 day ago")
        XCTAssertEqual(RateAge.text(5), "Rates updated 5 days ago")
        XCTAssertEqual(RateAge.level(2), .fresh); XCTAssertEqual(RateAge.level(3), .old); XCTAssertEqual(RateAge.level(7), .stale)
        XCTAssertNil(RateAge.warning(1)); XCTAssertTrue(RateAge.warning(10)!.contains("far off")); XCTAssertTrue(RateAge.warning(nil)!.contains("Update rates"))
        XCTAssertEqual(RateAge.dateLabel(ms(20785), zone: utc), "28 Nov 2026")
    }

    func testKeypad() {
        var s = ""
        for c in "12.50" { s = Keypad.press(s, String(c)) }
        XCTAssertEqual(s, "12.50")
        XCTAssertEqual(Keypad.press(s, "7"), "12.50")
        XCTAssertEqual(Keypad.press(s, "."), "12.50")
        XCTAssertEqual(Keypad.press(s, "<"), "12.5")
        XCTAssertEqual(Keypad.press("", "."), "0.")
        XCTAssertEqual(Keypad.press("0", "5"), "5")
        XCTAssertEqual(Keypad.press("", "<"), "")
        XCTAssertEqual(Keypad.press("123456789012", "3"), "123456789012")
        XCTAssertEqual(Keypad.press("", "1", maxDecimals: 0), "1")
        XCTAssertEqual(Keypad.press("1", ".", maxDecimals: 0), "1")
    }

    func testTipMaths() {
        let r = TipMath.compute(bill: 86.40, percent: 10, people: 3)!
        XCTAssertEqual(r.tip, 8.64, accuracy: 0.001); XCTAssertEqual(r.total, 95.04, accuracy: 0.001); XCTAssertEqual(r.perPerson, 31.68, accuracy: 0.001); XCTAssertEqual(r.tipPerPerson, 2.88, accuracy: 0.001)
        let up = TipMath.compute(bill: 86.40, percent: 10, people: 1, roundUpTotal: true)!
        XCTAssertEqual(up.total, 96.0); XCTAssertEqual(up.tip, 9.6, accuracy: 0.001)
        XCTAssertNil(TipMath.compute(bill: 0, percent: 10, people: 2)); XCTAssertNil(TipMath.compute(bill: 10, percent: -1, people: 2)); XCTAssertNil(TipMath.compute(bill: 10, percent: 10, people: 0))
        XCTAssertEqual(TipMath.compute(bill: 10, percent: 0, people: 1)!.tip, 0)
    }

    func testPriceCheck() {
        let r = PriceCheck.check(150_000, from: "VND", home: "USD", rates: rates)!
        XCTAssertEqual(r.inHome, 6, accuracy: 0.001)
        XCTAssertNil(PriceCheck.check(10, from: "XYZ", home: "USD", rates: rates)); XCTAssertNil(PriceCheck.check(nil, from: "VND", home: "USD", rates: rates))
        XCTAssertEqual(PriceCheck.fromText("Pho bo  150,000 d")!, 150000)
        XCTAssertNil(PriceCheck.fromText("hello"))
    }

    func testChartDataFillsEmptyDays() {
        let list = [e("a", 1000), e("b", 500, day: today - 2), e("settle", 9000, cat: "Settlement")]
        let d = ChartData.perDay(list, home: "USD", rates: rates, days: 7, today: today, zone: utc)
        XCTAssertEqual(d.count, 7); XCTAssertEqual(d.first!.day, today - 6); XCTAssertEqual(d.last!.day, today)
        XCTAssertEqual(d.last!.amount, 10, accuracy: 0.001); XCTAssertEqual(d[4].amount, 5, accuracy: 0.001); XCTAssertEqual(d[3].amount, 0)
    }

    func testSharesAddUpTo100() {
        XCTAssertEqual(ChartData.shares([("a", 1), ("b", 1), ("c", 1)]).reduce(0) { $0 + $1.percent }, 100)
        XCTAssertEqual(ChartData.shares([("a", 33.3), ("b", 33.3), ("c", 33.4), ("d", 0)]).reduce(0) { $0 + $1.percent }, 100)
        XCTAssertEqual(ChartData.shares([]).count, 0)
        let cats = ChartData.byCategory([e("Lunch", 3000), e("Taxi", 1000)], home: "USD", rates: rates)
        XCTAssertEqual(cats[0].label, "Food"); XCTAssertEqual(cats[0].percent, 75); XCTAssertEqual(cats[1].percent, 25)
    }

    func testPerPerson() {
        var a = e("Villa", 9000); a.participants = "A, B, C"; a.paidBy = "A"
        let p = ChartData.perPerson([a, e("Paid back", 500, cat: "Settlement")], home: "USD", rates: rates)
        XCTAssertEqual(p.count, 3); XCTAssertEqual(p[0].amount, 30, accuracy: 0.001)
    }

    func testNiceMax() {
        XCTAssertEqual(ChartData.niceMax(0), 1)
        XCTAssertEqual(ChartData.niceMax(37), 50)
        XCTAssertEqual(ChartData.niceMax(120), 200)
        XCTAssertEqual(ChartData.niceMax(100), 100)
        XCTAssertEqual(ChartData.niceMax(0.3), 0.5, accuracy: 1e-9)
    }

    func testQuickAddSuggestions() {
        let list = [e("Coffee", 300, day: today - 3, pay: "Cash"), e("Pho", 900, day: today - 1), e("coffee", 350), e("Fee: Cash out", 100, cat: "Fees"), e("x paid y back", 10, cat: "Settlement")]
        let r = QuickAdd.recent(list)
        XCTAssertEqual(r.map { $0.title }, ["coffee", "Pho"])
        XCTAssertEqual(r[0].category, "Food")
        XCTAssertEqual(QuickAdd.matching([e("Coffee", 300)], typed: "cof").map { $0.title }, ["Coffee"])
        XCTAssertTrue(QuickAdd.matching(list, typed: "c").isEmpty)
        XCTAssertTrue(QuickAdd.matching([e("Coffee", 300)], typed: "coffee").isEmpty)
    }

    func testSettleMessageAndReminder() {
        let lines = [SettleMessage.Line(from: "Raj", to: "Me", amountMinor: 1250, currency: "USD"), SettleMessage.Line(from: "Ann", to: "Me", amountMinor: 500, currency: "USD")]
        let m = SettleMessage.build(heading: "Goa trip", lines: lines)
        XCTAssertTrue(m.contains("Raj pays Me 12.50 USD")); XCTAssertTrue(m.contains("Ann pays Me 5.00 USD")); XCTAssertTrue(m.contains("Goa trip"))
        XCTAssertTrue(SettleMessage.build(heading: "Goa", lines: []).contains("even"))
        XCTAssertTrue(SettleMessage.reminder(heading: "Goa", line: lines[0]).hasPrefix("Hi Raj"))
    }

    func testSettleUsesShortList() {
        let ex = [Expense(title: "Villa", amountMinor: 9000, currency: "USD", category: "Stay", paidBy: "A", participants: "A, B, C", dateMillis: 0)]
        let t = Splitter.settle(ex)
        XCTAssertEqual(t.count, 2); XCTAssertTrue(t.allSatisfy { $0.to == "A" && $0.amountMinor == 3000 })
        XCTAssertEqual(SettleMessage.lines(t).count, 2)
        XCTAssertEqual(SettleText.shortList, "A short list of payments that settles everything.")
        XCTAssertEqual(SettleText.messageSuffix, "(a short list of payments)")
        XCTAssertTrue(SettleMessage.build(heading: "Goa", lines: SettleMessage.lines(t)).contains("(a short list of payments)"))
        XCTAssertFalse(SettleText.groupShortList.lowercased().contains("fewest"))
    }

    func testReportNoteMentionsReceiptPhotos() {
        let r = ExpenseReport.build([e("Lunch", 1000)], from: .min, to: .max, businessOnly: false, home: "USD")
        let note = ExpenseReport.sections(r, periodText: "Everything", businessOnly: false).last!
        XCTAssertTrue(note.lines.last!.contains("stays private on the phone"))
    }
}
