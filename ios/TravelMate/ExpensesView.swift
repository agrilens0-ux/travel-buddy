import SwiftUI
import UIKit
import PhotosUI
import TravelMateCore

// The Expenses screen, built like the Android one: heading chips with totals, three modes (Add and history, Summary, Build report),
// the add form with "Which folder?", who pays whom, and the report that is shared as PDF or CSV. Gold on obsidian (Brand).

/// A small round-cornered choice, like the Android filter chip.
struct MoneyChip: View {
    let text: String
    let selected: Bool
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(text).font(.subheadline.weight(.medium)).foregroundStyle(selected ? Brand.ink : Brand.ivory)
                .padding(.horizontal, 14).padding(.vertical, 8)
                .background(selected ? AnyShapeStyle(Brand.goldGradient) : AnyShapeStyle(Color.clear), in: Capsule())
                .overlay(Capsule().stroke(Brand.gold.opacity(selected ? 0 : 0.35), lineWidth: 1))
        }.buttonStyle(.plain)
    }
}

/// A row of chips that scrolls sideways.
struct MoneyChipRow<Content: View>: View {
    @ViewBuilder var content: () -> Content
    var body: some View { ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 8) { content() } } }
}

struct MoneyFieldStyle: ViewModifier {
    func body(content: Content) -> some View {
        content.padding(12).foregroundStyle(Brand.ivory).background(Brand.cardRaised, in: RoundedRectangle(cornerRadius: 12))
    }
}
extension View { func moneyField() -> some View { modifier(MoneyFieldStyle()) } }

struct MoneyHeader: View {
    let title: String, subtitle: String
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title).font(Brand.display(34)).foregroundStyle(Brand.gold)
            Text(subtitle).font(.subheadline).foregroundStyle(Brand.muted)
        }.frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct MoneyHint: View {
    let text: String
    init(_ t: String) { text = t }
    var body: some View { Text(text).font(.footnote).foregroundStyle(Brand.muted).frame(maxWidth: .infinity, alignment: .leading) }
}

/// The phone's share sheet for a file (Files, Mail, AirDrop...).
struct MoneyShareItem: Identifiable { let id = UUID(); let url: URL }
struct MoneyShareSheet: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> UIActivityViewController { UIActivityViewController(activityItems: [url], applicationActivities: nil) }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

/// The printable report as a PDF (A4 pages, plain text).
enum MoneyReportPdf {
    static func make(title: String, sections: [TripSheet.Section]) -> Data {
        let page = CGRect(x: 0, y: 0, width: 595, height: 842); let r = UIGraphicsPDFRenderer(bounds: page)
        return r.pdfData { ctx in
            var y: CGFloat = 50; ctx.beginPage()
            func draw(_ s: String, _ font: UIFont) { let h = font.lineHeight + 2; if y + h > page.height - 50 { ctx.beginPage(); y = 50 }; (s as NSString).draw(at: CGPoint(x: 50, y: y), withAttributes: [.font: font]); y += h }
            draw(title, .boldSystemFont(ofSize: 20)); y += 6
            for s in sections { y += 8; draw(s.title, .boldSystemFont(ofSize: 14)); for l in s.lines { for w in TripSheet.wrap(l, width: 85) { draw(w, .systemFont(ofSize: 11)) } } }
        }
    }
}

struct ExpensesView: View {
    enum Mode: String { case add = "Add", history = "History", pays = "Who pays", summary = "Summary", report = "Report" }
    struct ReceiptRef: Identifiable { let id: Int64 }
    /// Opened by the "Add expense" tile: the Add form with the cursor in the first box.
    var focusAdd = false
    @FocusState private var titleFocus: Bool

    @Environment(AppModel.self) private var model
    @Environment(AppNav.self) private var nav
    @Environment(ExpenseStore.self) private var store
    @Environment(RateStore.self) private var rates
    @AppStorage("tm_allowance") private var allowanceRaw = ""

    // which heading is shown (nil = all), which one a new expense goes under, and the mode
    @State private var selected: String? = nil
    @State private var formLedger = ""
    @State private var mode = Mode.add
    // the add form
    @State private var title = ""
    @State private var amount = ""
    @State private var currency = ""
    @State private var paidBy = "Me"
    @State private var people = "Me"
    @State private var business = false
    @State private var payment = ""
    @State private var catChoice: Cat? = nil
    @State private var feeText = ""
    @State private var keepPhoto = true
    @State private var pendingPhoto: UIImage? = nil
    @State private var scanMsg = ""
    @State private var showCamera = false
    @State private var pickerItem: PhotosPickerItem? = nil
    @State private var viewReceipt: Int64? = nil
    @State private var newHeading = ""
    @State private var didPickTrip = false
    @State private var moreOpen = false
    @State private var yesterday = false
    @State private var savedLine = ""
    @State private var editingId: Int64? = nil
    @State private var confirmDelete: Expense? = nil
    @State private var error = ""
    // the report
    @State private var period = ExpenseReport.Period.month
    @State private var repLedger: String? = nil
    @State private var businessOnly = true
    @State private var reportMsg = ""
    @State private var share: MoneyShareItem? = nil

    private func money(_ v: Double, _ home: String) -> String { CurrencyLogic.format(v, code: home) + " " + home }

    var body: some View {
        let home = rates.homeCurrency; let rateMap = rates.rates
        let all = store.expenses
        let created = store.ledgers.created
        let headings = Ledgers.names(all, extra: created)
        let items = Ledgers.filter(all, ledger: selected)
        ScrollView {
            VStack(spacing: 12) {
                if mode == .summary { MoneyOverviewCard(heading: selected) } else { MoneyStrip(heading: selected) }
                chips(all: all, created: created, home: home, rateMap: rateMap)
                switch mode {
                case .summary: summaryCard(items: items, home: home, rateMap: rateMap)
                case .add: addForm(headings: headings, items: items, home: home)
                case .history: historyCards(items: items, home: home, rateMap: rateMap)
                case .pays:
                    spendingCard(items: items, home: home, rateMap: rateMap)
                    payCard(items: items)
                case .report: reportCard(all: all, headings: headings, home: home)
                }
            }.padding(16)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(Brand.obsidian.ignoresSafeArea())
        .navigationTitle("Expenses").navigationBarTitleDisplayMode(.inline)
        .confirmationDialog("Delete this expense?", isPresented: Binding(get: { confirmDelete != nil }, set: { if !$0 { confirmDelete = nil } }), titleVisibility: .visible) {
            Button("Delete", role: .destructive) { if let e = confirmDelete { store.delete(e.id); if editingId == e.id { resetForm() } }; confirmDelete = nil }
            Button("Keep it", role: .cancel) { confirmDelete = nil }
        } message: { Text(confirmDelete.map { "\"\($0.title)\"? \(Splitter.format($0.amountMinor)) \($0.currency). This cannot be undone." } ?? "") }
        .sheet(item: $share) { MoneyShareSheet(url: $0.url) }
        .sheet(isPresented: $showCamera) { MoneyCameraPicker { img in showCamera = false; if let img { Task { await readReceipt(img) } } }.ignoresSafeArea() }
        .sheet(item: Binding(get: { viewReceipt.map { ReceiptRef(id: $0) } }, set: { viewReceipt = $0?.id })) { r in receiptSheet(r.id) }
        .onChange(of: pickerItem) { _, item in
            guard let item else { return }
            Task { if let d = try? await item.loadTransferable(type: Data.self), let img = UIImage(data: d) { await readReceipt(img) }; pickerItem = nil }
        }
        .task { await rates.refresh() }
        .onAppear { if selected == nil, let t = ActiveTripBridge.source.active(today: DocumentReminders.localToday()), !t.ledger.isEmpty, !didPickTrip { didPickTrip = true; selected = t.ledger; formLedger = t.ledger }
            if formLedger.isEmpty { formLedger = store.ledgers.last }; if currency.isEmpty { currency = startCurrency() }; if focusAdd { mode = .add; Task { try? await Task.sleep(nanoseconds: 400_000_000); titleFocus = true } } }
    }

    // MARK: heading chips and modes

    @ViewBuilder private func chips(all: [Expense], created: [String], home: String, rateMap: [String: Double]) -> some View {
        let sums = Ledgers.totals(all, home: home, rates: rateMap, extra: created)
        VStack(alignment: .leading, spacing: 8) {
            MoneyChipRow {
                MoneyChip(text: "All (\(CurrencyLogic.format(sums.reduce(0) { $0 + $1.total }, code: home)) \(home))", selected: selected == nil) { selected = nil }
                ForEach(sums, id: \.name) { l in
                    MoneyChip(text: "\(l.name) (\(CurrencyLogic.format(l.total, code: home)) \(home))", selected: selected?.lowercased() == l.name.lowercased()) { selected = l.name; formLedger = l.name }
                }
            }
            if let s = selected { MoneyHint("Showing only \"\(s)\". Totals, allowance and who pays whom use this folder only.") }
            SegmentedTabs(labels: [Mode.add, .history, .pays, .summary, .report].map { $0.rawValue }, selected: mode.rawValue) { l in
                let m = Mode(rawValue: l) ?? .add
                if m == .report && mode != .report { repLedger = selected }
                mode = m
            }
        }
    }

    // MARK: summary

    private func dayText(_ d: Int64) -> String {
        let c = ExpiryLogic.civil(fromEpochDay: d)
        return "\(c.day) \(["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"][c.month - 1]) \(c.year)"
    }

    @ViewBuilder private func summaryCard(items: [Expense], home: String, rateMap: [String: Double]) -> some View {
        let sm = ExpenseSummary.build(items, home: home, rates: rateMap)
        BrandCard(title: "Summary" + (selected.map { ": \($0)" } ?? ": all folders")) {
            MoneyHint("In \(home), at the rate saved with each expense (or today's saved rates for older ones). Paying a friend back is not counted.")
            if sm.count == 0 { Text("Nothing spent yet.").foregroundStyle(Brand.ivory) }
            else {
                Text("\(sm.count) expense\(sm.count == 1 ? "" : "s"), total \(money(sm.total, home))").font(.headline).foregroundStyle(Brand.ivory)
                if !sm.notConverted.isEmpty {
                    Text("Not added in (no \(home) rate known): " + sm.notConverted.sorted { $0.key < $1.key }.map { "\(Splitter.format($0.value)) \($0.key)" }.joined(separator: ", ")).font(.footnote).foregroundStyle(Brand.danger)
                }
                Text("Business \(money(sm.business, home))  |  Personal \(money(sm.personal, home))").foregroundStyle(Brand.ivory)
                group("By folder", sm.byLedger.map { "\($0.name): \(money($0.amount, home))" })
                group("By category", sm.byCategory.map { "\($0.name): \(money($0.amount, home))" })
                group("By payment method", sm.byPayment.map { "\($0.name): \(money($0.amount, home))" })
                group("By day", sm.byDay.prefix(14).map { "\(dayText($0.day)): \(money($0.amount, home))" })
                if sm.byDay.count > 14 { Text("Showing the latest 14 days.").font(.caption).foregroundStyle(Brand.muted) }
            }
        }
    }

    @ViewBuilder private func group(_ title: String, _ lines: [String]) -> some View {
        Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).padding(.top, 8)
        ForEach(Array(lines.enumerated()), id: \.offset) { _, l in Text(l).font(.footnote).foregroundStyle(Brand.ivory) }
    }

    // MARK: add form

    /// The currency a new expense starts in: the trip's currency, else the last one used, else the phone's country, else home, else USD.
    private func startCurrency() -> String {
        let trip = ActiveTripBridge.source.active(today: DocumentReminders.localToday())
        return CurrencyPick.initial(trip: CurrencyLogic.currencyOf(trip?.countryIso), lastUsed: UserDefaults.standard.string(forKey: "tm_last_currency"),
                                    phone: CurrencyLogic.currencyOf(Locale.current.region?.identifier), home: rates.homeCurrency)
    }

    /// One line for what is set in "More details" while it is closed.
    private func moreSummary(home: String) -> String {
        var p: [String] = []
        if yesterday { p.append("yesterday") }
        if let c = catChoice { p.append(c.rawValue.lowercased()) }
        if !payment.isEmpty { p.append(payment.lowercased()) }
        if !feeText.trimmingCharacters(in: .whitespaces).isEmpty { p.append("fee") }
        if paidBy.trimmingCharacters(in: .whitespaces).lowercased() != "me" && !paidBy.trimmingCharacters(in: .whitespaces).isEmpty { p.append("paid by \(paidBy)") }
        if people.trimmingCharacters(in: .whitespaces).lowercased() != "me" { p.append("shared") }
        if !formLedger.isEmpty && formLedger.lowercased() != Ledgers.defaultName.lowercased() { p.append("in \(formLedger)") }
        if business { p.append("business") }
        if pendingPhoto != nil { p.append("receipt") }
        return p.isEmpty ? "" : "Set: " + p.joined(separator: ", ")
    }

    private func resetForm() {
        editingId = nil; title = ""; amount = ""; feeText = ""; pendingPhoto = nil; scanMsg = ""; catChoice = nil; yesterday = false
        paidBy = "Me"; people = "Me"; payment = ""; business = false; error = ""; moreOpen = false
    }

    /// Opens a saved expense in the Add form for changing (the id, the date and the receipt photo stay).
    private func beginEdit(_ e: Expense) {
        editingId = e.id; title = e.title; amount = Splitter.format(e.amountMinor); currency = e.currency; catChoice = Cat.fromLabel(e.category); payment = e.payment
        paidBy = e.paidBy; people = e.participants; formLedger = Ledgers.of(e); business = e.business; error = ""; savedLine = ""; yesterday = false; moreOpen = true
        mode = .add
    }

    @ViewBuilder private func addForm(headings: [String], items: [Expense], home: String) -> some View {
        let decoy = model.mode == .decoy
        let recent = QuickAdd.recent(store.expenses)
        let typed = QuickAdd.matching(store.expenses, typed: title)
        let guess = Insights.categorize(title)
        let local = CurrencyLogic.currencyOf(Locale.current.region?.identifier)
        BrandCard(title: editingId == nil ? "Add expense" : "Changing a saved expense") {
            HStack(alignment: .bottom, spacing: Space.m) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Amount").font(.footnote.weight(.semibold)).foregroundStyle(Brand.muted)
                    Text(amount.isEmpty ? "0" : amount).font(Brand.display(40, weight: .bold)).foregroundStyle(amount.isEmpty ? Brand.muted : Brand.ivory).lineLimit(1).minimumScaleFactor(0.5).accessibilityIdentifier("amount-display")
                }
                Spacer(minLength: 0)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Currency").font(.footnote).foregroundStyle(Brand.muted)
                    TextField("Cur", text: $currency).textInputAutocapitalization(.characters).autocorrectionDisabled().moneyField().frame(width: 96)
                        .onChange(of: currency) { _, v in let u = String(v.uppercased().prefix(3)); if u != v { currency = u } }
                }
            }
            MoneyChipRow {
                ForEach(Array(Set([home, local ?? home, currency].filter { $0.count == 3 })).sorted(), id: \.self) { c in MoneyChip(text: c, selected: currency == c) { currency = c } }
            }
            NumberPad(text: $amount).onChange(of: amount) { _, _ in savedLine = "" }
            TextField("What for (optional)", text: $title).moneyField().focused($titleFocus).submitLabel(.done).onSubmit { save(headings: headings) }
                .onChange(of: title) { _, _ in savedLine = "" }
            if !typed.isEmpty {
                Text("Did you mean").font(.footnote).foregroundStyle(Brand.muted)
                MoneyChipRow { ForEach(typed, id: \.title) { s in MoneyChip(text: s.title, selected: false) { pick(s) } } }
            } else if title.trimmingCharacters(in: .whitespaces).isEmpty && !recent.isEmpty && editingId == nil {
                Text("Recent").font(.footnote).foregroundStyle(Brand.muted)
                MoneyChipRow { ForEach(recent, id: \.title) { s in MoneyChip(text: s.title, selected: false) { pick(s) } } }
            }
            if !savedLine.isEmpty && editingId == nil { Text(savedLine).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).accessibilityIdentifier("saved-line") }
            if !error.isEmpty { Text(error).foregroundStyle(Brand.danger) }
            Button(editingId == nil ? "Save expense" : "Save changes") { save(headings: headings) }.buttonStyle(GoldButtonStyle()).accessibilityIdentifier("save-expense")
            if let id = editingId, let e = store.expenses.first(where: { $0.id == id }) {
                HStack(spacing: Space.s) {
                    Button("Delete") { confirmDelete = e }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("edit-delete")
                    Button("Cancel") { resetForm() }.buttonStyle(SoftButtonStyle()).accessibilityIdentifier("edit-cancel")
                }
            }
            Button { moreOpen.toggle() } label: { Text(moreOpen ? "Hide details" : "More details: who paid, folder, receipt, date").frame(maxWidth: .infinity) }
                .buttonStyle(SoftButtonStyle()).accessibilityIdentifier("expense-more")
            if !moreOpen && !moreSummary(home: home).isEmpty { Text(moreSummary(home: home)).font(.footnote).foregroundStyle(Brand.muted) }
            if moreOpen { moreDetails(headings: headings, home: home, decoy: decoy, guess: guess) }
        }
    }

    @ViewBuilder private func moreDetails(headings: [String], home: String, decoy: Bool, guess: Cat) -> some View {
        HStack(spacing: 8) {
            Button { if MoneyCameraPicker.available { showCamera = true } else { scanMsg = "This phone has no camera here. Use From a photo." } } label: { Text("Scan receipt").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }.accessibilityIdentifier("receipt-scan")
            PhotosPicker(selection: $pickerItem, matching: .images) { Text("From a photo").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }.accessibilityIdentifier("receipt-from-photo")
        }
        if !decoy { Toggle("Keep a scanned receipt photo with the expense", isOn: $keepPhoto).tint(Brand.gold).foregroundStyle(Brand.ivory) }
        if !scanMsg.isEmpty { Text(scanMsg).font(.footnote).foregroundStyle(Brand.muted) }
        if pendingPhoto != nil { Text(keepPhoto && !decoy ? "A receipt photo will be kept on this phone only, privately." : "The photo is used to read the amount and then dropped.").font(.footnote).foregroundStyle(Brand.muted) }
        if editingId == nil {
            Text("When").font(.footnote).foregroundStyle(Brand.muted)
            MoneyChipRow { MoneyChip(text: "Today", selected: !yesterday) { yesterday = false }; MoneyChip(text: "Yesterday", selected: yesterday) { yesterday = true } }
        }
        Text("Category").font(.footnote).foregroundStyle(Brand.muted)
        MoneyChipRow {
            MoneyChip(text: title.trimmingCharacters(in: .whitespaces).isEmpty ? "Auto" : "Auto: \(guess.rawValue)", selected: catChoice == nil) { catChoice = nil }
            ForEach(Cat.allCases, id: \.self) { c in MoneyChip(text: c.rawValue, selected: catChoice == c) { catChoice = c } }
        }
        Text("Paid with").font(.footnote).foregroundStyle(Brand.muted)
        MoneyChipRow { ForEach(["Cash", "Card", "Other"], id: \.self) { p in MoneyChip(text: p, selected: payment == p) { payment = payment == p ? "" : p } } }
        if editingId == nil { TextField("ATM or exchange fee, in \(currency.isEmpty ? home : currency) (optional)", text: $feeText).keyboardType(.decimalPad).moneyField() }
        TextField("Paid by", text: $paidBy).moneyField()
        TextField("Shared by (comma separated)", text: $people).moneyField()
        Text("Which folder?").font(.footnote).foregroundStyle(Brand.muted)
        MoneyChipRow { ForEach(headings, id: \.self) { h in MoneyChip(text: h, selected: formLedger.lowercased() == h.lowercased()) { formLedger = h } } }
        HStack(spacing: 8) {
            TextField("New folder, e.g. Group: Goa trip", text: $newHeading).moneyField()
                .onChange(of: newHeading) { _, v in if v.count > Ledgers.maxLen { newHeading = String(v.prefix(Ledgers.maxLen)) } }
            Button("Add folder") {
                if let n = store.ledgers.create(newHeading, known: headings) { formLedger = n; selected = n }
                newHeading = ""
            }.disabled(newHeading.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty).foregroundStyle(Brand.gold)
        }
        Toggle("Business expense", isOn: $business).tint(Brand.gold).foregroundStyle(Brand.ivory)
    }

    private func pick(_ s: QuickAdd.Suggestion) {
        title = s.title; catChoice = Cat.fromLabel(s.category); if !s.payment.isEmpty { payment = s.payment }
    }

    /// Reads the amount and the shop from a receipt picture on the phone (Vision). The picture is kept only if the person chose to keep it.
    private func readReceipt(_ img: UIImage) async {
        scanMsg = "Reading the receipt on this phone…"
        let text = await PriceReader.text(from: img)
        let r = PriceReader.receipt(text)
        pendingPhoto = img
        if let t = r.total { amount = JFormat.fixed(t, 2); scanMsg = "Read \(JFormat.fixed(t, 2)). Check it, then save." } else { scanMsg = "No amount found in the picture. Type it with the number pad." }
        if title.trimmingCharacters(in: .whitespaces).isEmpty { title = r.shop }
    }

    @ViewBuilder private func receiptSheet(_ id: Int64) -> some View {
        NavigationStack {
            VStack(spacing: Space.m) {
                if let img = store.receipts.image(id) { Image(uiImage: img).resizable().scaledToFit().frame(maxHeight: .infinity) }
                else { Text("The photo is not on this phone.").foregroundStyle(Brand.ivory) }
                Button("Remove photo") { store.receipts.remove(id); viewReceipt = nil }.buttonStyle(SoftButtonStyle())
            }.padding(Space.l).background(Brand.obsidian.ignoresSafeArea())
                .navigationTitle("Receipt photo").navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Close") { viewReceipt = nil } } }
        }
    }

    private func save(headings: [String]) {
        let minor = Splitter.parseMinor(amount)
        guard let m = minor else { error = "Enter a valid amount, like 12.50"; return }
        if currency.count != 3 { error = "Currency is 3 letters, like USD"; return }
        if Splitter.names(people).isEmpty { error = "Add at least one person"; return }
        error = ""
        let what = title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Expense" : title
        // a typed new heading counts even if "Add folder" was not tapped; the Business heading always means a business expense
        let typed = newHeading.trimmingCharacters(in: .whitespacesAndNewlines)
        let heading = Ledgers.canonical(typed.isEmpty ? formLedger : newHeading, known: headings) ?? Ledgers.defaultName
        if !typed.isEmpty { store.ledgers.create(heading, known: headings); formLedger = heading; newHeading = "" }
        let who = paidBy.trimmingCharacters(in: .whitespacesAndNewlines)
        let cur = currency.uppercased()
        if let id = editingId, let old = store.expenses.first(where: { $0.id == id }) {
            // changing a saved expense: the saved home value stays when amount, currency and home are unchanged (ExpenseEdit.updated)
            let upd = ExpenseEdit.updated(old, title: what, amountMinor: m, currency: cur, categoryLabel: ExpenseEdit.keepCategory(old, picked: catChoice), paidBy: who, participants: people,
                                          business: business || heading.lowercased() == Ledgers.business.lowercased(), payment: payment, ledgerStored: Ledgers.stored(heading), home: rates.homeCurrency, rates: rates.rates)
            store.replace(upd)
            store.ledgers.setLast(heading); UserDefaults.standard.set(cur, forKey: "tm_last_currency")
            savedLine = "Changed: \(upd.title), \(Splitter.format(m)) \(cur)."
            resetForm(); mode = .history
            return
        }
        var feeMinor: Int64? = nil
        if !feeText.trimmingCharacters(in: .whitespaces).isEmpty {
            guard let f = Splitter.parseMinor(feeText.replacingOccurrences(of: ",", with: ".")) else { error = "Enter the fee like 2.50, or leave it empty"; return }
            feeMinor = f
        }
        let newId = store.upcomingId
        let at = Int64(Date().timeIntervalSince1970 * 1000) - (yesterday ? 86_400_000 : 0)
        if store.add(title: what, amountMinor: m, currency: cur, category: (catChoice ?? Insights.categorize(what)).rawValue, paidBy: who.isEmpty ? "Me" : who, participants: people, business: business, payment: payment, home: rates.homeCurrency, rates: rates.rates, at: at, heading: heading) {
            store.ledgers.setLast(heading); UserDefaults.standard.set(cur, forKey: "tm_last_currency")
            // the fee is a second expense under Fees: same heading, payment and currency, shared only by the payer
            if let f = feeMinor, let main = store.expenses.last(where: { $0.id == newId }) { store.append(Fees.expenseFor(main, feeMinor: f, home: rates.homeCurrency, rates: rates.rates)) }
            // the receipt photo stays private on this phone (never in the decoy, never in a backup)
            if keepPhoto, model.mode != .decoy, let img = pendingPhoto { store.receipts.save(img, for: newId) }
            let folder = heading.lowercased() == Ledgers.defaultName.lowercased() ? "" : " in \(heading)"
            savedLine = "Saved: \(what), \(Splitter.format(m)) \(cur)\(folder)\(yesterday ? " (yesterday)" : "")."
            title = ""; amount = ""; feeText = ""; pendingPhoto = nil; scanMsg = ""; catChoice = nil; yesterday = false
            // stay on Add so the next one is quick; the Today / This trip strip above shows the new total
        } else { error = "Enter what it was for" }
    }

    // MARK: spending, who pays whom, history

    @ViewBuilder private func spendingCard(items: [Expense], home: String, rateMap: [String: Double]) -> some View {
        let settings = Allowance.decode(allowanceRaw)
        let days = Array(Insights.byDay(items, home: home, rates: rateMap, zone: .current).prefix(7))
        let persons = Insights.perPerson(items, home: home, rates: rateMap)
        BrandCard(title: "Spending") {
            if settings.enabled {
                let st = Allowance.status(settings, items, day: DocumentReminders.localToday(), home: home, rates: rateMap, zone: .current)
                Text(settings.dailyHome > 0
                     ? (st.overDaily ? "Today: \(money(st.spent, home)), over the daily allowance by \(money(-st.left, home))" : "Today: \(money(st.spent, home)), \(money(st.left, home)) left of \(money(settings.dailyHome, home))")
                     : "Today: \(money(st.spent, home))").foregroundStyle(st.over ? Brand.danger : Brand.ivory)
                ForEach(Array(st.overCaps.enumerated()), id: \.offset) { _, c in Text("\(c.cat.rawValue) is over its limit: \(money(c.value, home)) of \(money(c.cap, home))").font(.footnote).foregroundStyle(Brand.danger) }
            }
            NavigationLink(settings.enabled ? "Change daily allowance" : "Set a daily allowance (per-diem)") { AllowanceView() }.foregroundStyle(Brand.gold)
            if !days.isEmpty { group("By day", days.map { "\(dayText($0.day).split(separator: " ").prefix(2).joined(separator: " ")): \(money($0.amount, home))" }) }
            if persons.count > 1 { group("Each person's share", persons.map { "\($0.name): \(money($0.amount, home))" }) }
        }
    }

    @ViewBuilder private func payCard(items: [Expense]) -> some View {
        let transfers = Splitter.settle(items)
        BrandCard(title: "Who pays whom") {
            MoneyHint(SettleText.shortList)
            Button("Friends without the app? Split a bill") { nav.open("Money", "Group") }.font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("who-pays-split")
            if transfers.isEmpty { Text("Everyone is even.").foregroundStyle(Brand.ivory) }
            ForEach(Array(transfers.enumerated()), id: \.offset) { _, t in
                HStack {
                    Text("\(t.from) pays \(t.to)  \(Splitter.format(t.amountMinor)) \(t.currency)").foregroundStyle(Brand.ivory)
                    Spacer()
                    // records the repayment, so the debt is cleared and the list stays accurate. It is not counted as spending.
                    Button("Mark paid") { store.addSettlement(from: t.from, to: t.to, amountMinor: t.amountMinor, currency: t.currency, heading: selected ?? formLedger) }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                }
            }
            if !transfers.isEmpty {
                ShareLink(item: SettleMessage.build(heading: selected ?? "All folders", lines: SettleMessage.lines(transfers))) { Text("Send a reminder message").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }.accessibilityIdentifier("send-reminder")
            }
        }
    }

    @ViewBuilder private func historyCards(items: [Expense], home: String, rateMap: [String: Double]) -> some View {
        Text("History").font(Brand.display(24)).foregroundStyle(Brand.gold).frame(maxWidth: .infinity, alignment: .leading).padding(.top, 4)
        MoneyHint("Tap an expense to change it. Expenses shared with a group are kept in that group, separate from these folders.")
        if items.isEmpty { MoneyHint(selected == nil ? "Nothing spent yet." : "Nothing under \"\(selected!)\" yet.") }
        ForEach(items.reversed()) { e in
            BrandCard {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text([e.title, e.business ? "business" : nil, e.payment.isEmpty ? nil : e.payment.lowercased(), selected == nil ? Ledgers.of(e) : nil].compactMap { $0 }.joined(separator: " \u{00B7} ")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                        Text("\(Splitter.format(e.amountMinor)) \(e.currency)\(approx(e, home, rateMap)), paid by \(e.paidBy)").font(.footnote).foregroundStyle(Brand.muted)
                    }
                    Spacer()
                    Button("Delete") { confirmDelete = e }.foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch)
                }
                .contentShape(Rectangle()).onTapGesture { beginEdit(e) }          // tapping a row opens it in the Add form for changing
                if store.receipts.has(e.id) { Button("View receipt photo") { viewReceipt = e.id }.font(.footnote.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch) }
            }
        }
    }

    private func approx(_ e: Expense, _ home: String, _ rateMap: [String: Double]) -> String {
        if e.currency == home { return "" }
        guard let v = Insights.homeValue(e, home: home, rates: rateMap) else { return "" }
        return "  (about \(CurrencyLogic.format(v, code: home)) \(home))"
    }

    // MARK: build report

    @ViewBuilder private func reportCard(all: [Expense], headings: [String], home: String) -> some View {
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let from = ExpenseReport.start(period, now: nowMs)
        let rep = ExpenseReport.build(all, from: from, to: nowMs + 86_400_000, businessOnly: businessOnly, home: home, ledger: repLedger)
        // how many expenses the period holds in all, so an empty "business only" report can say why it is empty
        let everyKind = ExpenseReport.build(all, from: from, to: nowMs + 86_400_000, businessOnly: false, home: home, ledger: repLedger).lines.count
        BrandCard(title: "Build report") {
            MoneyHint("Choose the folder and the period. The report below updates as you choose. Then save it as a PDF or a spreadsheet file, or send it to your employer or accountant. Totals are in \(home).")
            Text("Folder").font(.footnote.weight(.semibold)).foregroundStyle(Brand.muted)
            MoneyChipRow {
                MoneyChip(text: "All folders", selected: repLedger == nil) { repLedger = nil }
                ForEach(headings, id: \.self) { h in MoneyChip(text: h, selected: repLedger?.lowercased() == h.lowercased()) { repLedger = h } }
            }
            Text("Period").font(.footnote.weight(.semibold)).foregroundStyle(Brand.muted)
            MoneyChipRow { ForEach(ExpenseReport.Period.allCases, id: \.label) { p in MoneyChip(text: p.label, selected: period == p) { period = p } } }
            Toggle("Business expenses only", isOn: $businessOnly).tint(Brand.gold).foregroundStyle(Brand.ivory)
            Text("\(rep.lines.count) expense\(rep.lines.count == 1 ? "" : "s") · total \(Splitter.format(rep.totalHomeMinor)) \(home)" +
                 (rep.notConverted.isEmpty ? "" : " (plus \(rep.notConverted.sorted { $0.key < $1.key }.map { "\(Splitter.format($0.value)) \($0.key)" }.joined(separator: ", ")) not converted)")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
            if !rep.lines.isEmpty {
                if !businessOnly { Text("Business \(Splitter.format(rep.businessHomeMinor)) \(home)  |  Personal \(Splitter.format(rep.totalHomeMinor - rep.businessHomeMinor)) \(home)").foregroundStyle(Brand.ivory) }
                group("By category", rep.byCategory.map { "\($0.label): \(Splitter.format($0.minor)) \(home)" })
            }
            if rep.lines.isEmpty && businessOnly && everyKind > 0 {
                Text("No expense in this period is marked \"Business expense\". Untick \"Business expenses only\" to include the \(everyKind) other\(everyKind == 1 ? "" : "s"), or tick \"Business expense\" when you add one.").font(.footnote).foregroundStyle(Brand.danger)
            } else if rep.lines.isEmpty && everyKind == 0 { Text("Nothing was spent in this period.").font(.footnote).foregroundStyle(Brand.muted) }
            Button("Save / share PDF") { sharePdf(rep) }.buttonStyle(GoldButtonStyle()).disabled(rep.lines.isEmpty).opacity(rep.lines.isEmpty ? 0.4 : 1)
            Button("Save / share CSV") { shareCsv(rep) }.buttonStyle(GoldButtonStyle()).disabled(rep.lines.isEmpty).opacity(rep.lines.isEmpty ? 0.4 : 1)
            if !reportMsg.isEmpty { Text(reportMsg).font(.footnote).foregroundStyle(Brand.ivory) }
            MoneyHint("Saving opens your phone's share sheet: pick Files, iCloud Drive or an email app to keep the file.")
            MoneyHint("Reports do not include receipt photos (a photo you kept stays private on this phone). Keep the paper or original receipts.")
        }
    }

    private func sharePdf(_ rep: ExpenseReport.Report) {
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("travelmate-expense-report.pdf")
        do {
            try MoneyReportPdf.make(title: "Expense report", sections: ExpenseReport.sections(rep, periodText: period.label, businessOnly: businessOnly)).write(to: f, options: .atomic)
            model.expectExternal(); reportMsg = ""; share = MoneyShareItem(url: f)
        } catch { reportMsg = "Could not make the report: \(error.localizedDescription)" }
    }

    private func shareCsv(_ rep: ExpenseReport.Report) {
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("travelmate-expenses.csv")
        do {
            try ExpenseReport.csv(rep, withHeading: true).write(to: f, atomically: true, encoding: .utf8)
            model.expectExternal(); reportMsg = ""; share = MoneyShareItem(url: f)
        } catch { reportMsg = "Could not make the report: \(error.localizedDescription)" }
    }
}
