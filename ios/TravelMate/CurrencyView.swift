import SwiftUI
import PhotosUI
import TravelMateCore

/// The Currency screen, built like the Android one: searchable From / To pickers, Save pair, saved pairs (rate, sparkline, change), quick prices.
struct CurrencyView: View {
    @Environment(RateStore.self) private var rates
    @Environment(RateWatch.self) private var watch
    @Environment(CountryService.self) private var country
    @State private var local = ""
    @State private var home = ""
    @State private var amount = "1000"
    @State private var started = false
    @State private var busy = false
    @State private var pairMsg = ""
    @State private var picking: Pick? = nil
    @State private var showCamera = false
    @State private var pickerItem: PhotosPickerItem? = nil
    @State private var priceMsg = ""
    @State private var tipPercent = 10.0
    @State private var tipPeople = 1
    @State private var tipRoundUp = false
    @State private var recentPairs: [RateTrend.Pair] = RateTrend.parseFavourites(UserDefaults.standard.string(forKey: "tm_recent_pairs"))

    enum Pick: String, Identifiable { case from = "From", to = "To"; var id: String { rawValue } }

    private static func today() -> Int64 { Int64(Date().timeIntervalSince1970 / 86_400) }

    private func ageDays() -> Int64? { rates.fetchedAt.map { max(Int64(Date().timeIntervalSince($0) / 86_400), 0) } }

    private func parseAmount(_ t: String) -> Double? {
        let s = t.trimmingCharacters(in: .whitespacesAndNewlines)
        if let v = Double(s), v >= 0, v.isFinite { return v }
        let v = Double(s.replacingOccurrences(of: ",", with: "."))
        return v.flatMap { $0 >= 0 && $0.isFinite ? $0 : nil }
    }

    var body: some View {
        let table = rates.rates
        let codes = CurrencyPairs.codes(table)
        let favs = watch.favourites
        let value = parseAmount(amount)
        let forward = value.flatMap { CurrencyLogic.convert($0, from: local, to: home, rates: table) }
        let back = value.flatMap { CurrencyLogic.convert($0, from: home, to: local, rates: table) }
        let age = ageDays()
        ScrollView {
            VStack(spacing: 12) {
                MoneyHeader(title: "Currency", subtitle: table.isEmpty ? "No rates saved yet" : RateTrend.badge(RateTrend.freshness(age, hasRates: true), age) + (age == 0 ? " (saved today)" : ""))
                BrandCard(title: "Rates") {
                    Text(RateAge.text(age) + (rates.fetchedAt.map { " (\(RateAge.dateLabel(Int64($0.timeIntervalSince1970 * 1000))))" } ?? "")).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).accessibilityIdentifier("rate-age")
                    if let w = RateAge.warning(age) { Text(w).font(.footnote).foregroundStyle(RateAge.level(age) == .stale ? Brand.danger : Brand.muted).accessibilityIdentifier("rate-warning") }
                    if table.isEmpty { Text("No exchange rates are saved on this phone yet. Tap Update rates once while online. After that it works offline.").font(.footnote).foregroundStyle(Brand.danger) }
                    Button(busy ? "Updating…" : ((age ?? 0) >= 3 ? "Update rates (needs internet)" : "Update rates")) { Task { await update() } }.buttonStyle(GoldButtonStyle()).disabled(busy)
                    if !rates.message.isEmpty { Text(rates.message).font(.footnote).foregroundStyle(Brand.muted) }
                }
                convertCard(codes: codes, table: table, favs: favs, value: value, forward: forward, back: back)
                savedPairsCard(table: table, favs: favs)
                tipCard(value: value, forward: forward)
                if local == home { MoneyHint("Both currencies are \(home), so nothing is converted. To see prices in your own money, save your home country on the Home screen (tap Set home), or change the To box above.") }
                if !table.isEmpty && CurrencyLogic.isCode(local) && CurrencyLogic.isCode(home) {
                    BrandCard(title: "Quick prices (\(local) to \(home))") {
                        ForEach([1.0, 10.0, 100.0, 1_000.0, 10_000.0, 100_000.0], id: \.self) { n in
                            if let v = CurrencyLogic.convert(n, from: local, to: home, rates: table) {
                                Text("\(CurrencyLogic.format(n, code: local)) \(local)  =  \(CurrencyLogic.format(v, code: home)) \(home)").foregroundStyle(Brand.ivory)
                            }
                        }
                    }
                }
                NavigationLink("Card, ATM or desk?") { PaymentCompareView() }.foregroundStyle(Brand.gold)
                MoneyHint(Rates.credit)
            }.padding(16)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(Brand.obsidian.ignoresSafeArea())
        .navigationTitle("Currency").navigationBarTitleDisplayMode(.inline)
        .onChange(of: local + ">" + home) { _, _ in
            guard CurrencyLogic.isCode(local), CurrencyLogic.isCode(home) else { return }
            recentPairs = RecentPairs.push(recentPairs, RateTrend.Pair(local, home))
            UserDefaults.standard.set(recentPairs.map { $0.key }.joined(separator: ","), forKey: "tm_recent_pairs")
        }
        .sheet(isPresented: $showCamera) { MoneyCameraPicker { img in showCamera = false; if let img { Task { await readPrice(img) } } }.ignoresSafeArea() }
        .onChange(of: pickerItem) { _, item in
            guard let item else { return }
            Task { if let d = try? await item.loadTransferable(type: Data.self), let img = UIImage(data: d) { await readPrice(img) }; pickerItem = nil }
        }
        .sheet(item: $picking) { p in
            CurrencyPickerSheet(label: p.rawValue, codes: codes, prefer: [local, home]) { c in
                if p == .from { local = c } else { home = c }          // the To currency does NOT change the home currency (a button below does)
            }
        }
        .task {
            if !started {
                started = true; home = rates.homeCurrency
                let trip = ActiveTripBridge.source.active(today: DocumentReminders.localToday())
                local = CurrencyLogic.currencyOf(trip?.countryIso) ?? CurrencyLogic.currencyOf(country.current) ?? "USD"
                if local == home { local = ["USD", "EUR", "GBP"].first { $0 != home } ?? "USD" }
            }
            // on opening: when online and the saved rates are missing or older than a day, update once, quietly
            let at = Int64((rates.fetchedAt?.timeIntervalSince1970 ?? 0) * 1000)
            if RateAge.shouldAutoUpdate(fetchedAtMillis: at, nowMillis: Int64(Date().timeIntervalSince1970 * 1000), online: NetState.shared.up) { await rates.refresh(silent: true) }
            record()
        }
    }

    /// Reads the first price in a picture on the phone (Vision). The picture is not saved; typing a price always works.
    private func readPrice(_ img: UIImage) async {
        priceMsg = "Reading the price on this phone…"
        let text = await PriceReader.text(from: img)
        if let p = PriceCheck.fromText(text) { amount = JFormat.fixed(p, 2).replacingOccurrences(of: "\\.00$", with: "", options: .regularExpression); priceMsg = "Read \(CurrencyLogic.format(p, code: local)) \(local). The picture was not saved." }
        else { priceMsg = "No price found in the picture. Type it with the number pad." }
    }

    @ViewBuilder private func tipCard(value: Double?, forward: Double?) -> some View {
        BrandCard(title: "Tip calculator") {
            MoneyHint("Uses the amount above as the bill, in \(local).")
            MoneyChipRow { ForEach([0.0, 5, 10, 15, 20], id: \.self) { p in MoneyChip(text: "\(Int(p))%", selected: tipPercent == p) { tipPercent = p } } }
            Stepper("People: \(tipPeople)", value: $tipPeople, in: 1...50).foregroundStyle(Brand.ivory).frame(minHeight: Space.minTouch)
            Toggle("Round the total up", isOn: $tipRoundUp).tint(Brand.gold).foregroundStyle(Brand.ivory)
            if let bill = value, let r = TipMath.compute(bill: bill, percent: tipPercent, people: tipPeople, roundUpTotal: tipRoundUp) {
                Text("Tip \(CurrencyLogic.format(r.tip, code: local)) \(local)").foregroundStyle(Brand.ivory)
                Text("Total \(CurrencyLogic.format(r.total, code: local)) \(local)").font(.headline).foregroundStyle(Brand.ivory)
                if tipPeople > 1 { Text("Each person \(CurrencyLogic.format(r.perPerson, code: local)) \(local)").foregroundStyle(Brand.ivory) }
                if local != home, let t = CurrencyLogic.convert(r.total, from: local, to: home, rates: rates.rates) { Text("Total at home: \(CurrencyLogic.format(t, code: home)) \(home)").font(.footnote).foregroundStyle(Brand.muted) }
            } else { Text("Enter the bill amount above.").font(.footnote).foregroundStyle(Brand.muted) }
        }
    }

    private func update() async {
        busy = true; await rates.refresh(); record(); busy = false
    }

    /// Today's values of home and the saved pairs go into the history (also after every download), so a pair can show how it moved.
    private func record() { watch.record(rates: rates.rates, today: Self.today(), extra: [rates.homeCurrency]) }

    @ViewBuilder private func convertCard(codes: [String], table: [String: Double], favs: [RateTrend.Pair], value: Double?, forward: Double?, back: Double?) -> some View {
        BrandCard(title: "Convert") {
            HStack(spacing: 8) {
                pickerButton("From", local) { picking = .from }
                Button("Swap") { let t = local; local = home; home = t }.foregroundStyle(Brand.gold)
                pickerButton("To", home) { picking = .to }
            }
            if !recentPairs.isEmpty {
                MoneyChipRow { ForEach(recentPairs, id: \.key) { p in MoneyChip(text: "\(p.from) to \(p.to)", selected: p.from == local && p.to == home) { local = p.from; home = p.to } } }
            }
            if home != rates.homeCurrency {
                Button("Make \(home) my home currency") { rates.homeCurrency = home }.font(.footnote.weight(.semibold)).foregroundStyle(Brand.gold).frame(minHeight: Space.minTouch).accessibilityIdentifier("make-home")
            }
            let already = favs.contains(RateTrend.Pair(local, home))
            HStack(spacing: 8) {
                Button(already ? "Pair saved" : "Save pair") {
                    let r = CurrencyPairs.save(favs, from: local, to: home)
                    if r.saved { watch.add(RateTrend.Pair(local.uppercased(), home.uppercased()), rates: table, today: Self.today()) }
                    pairMsg = r.message
                }.buttonStyle(GoldButtonStyle()).frame(maxWidth: 160).disabled(already).opacity(already ? 0.5 : 1)
                if !pairMsg.isEmpty { Text(pairMsg).font(.footnote).foregroundStyle(Brand.muted) }
            }
            Text("Amount in \(local)").font(.footnote.weight(.semibold)).foregroundStyle(Brand.muted)
            Text(amount.isEmpty ? "0" : amount).font(Brand.display(44, weight: .bold)).foregroundStyle(amount.isEmpty ? Brand.muted : Brand.ivory).lineLimit(1).minimumScaleFactor(0.4).accessibilityIdentifier("convert-amount")
            // the answers sit directly under the amount in a fixed-height area, so the keypad never moves
            VStack(alignment: .leading, spacing: 4) {
                if table.isEmpty { Text("No exchange rates are saved on this phone yet. Tap Update rates once while online. After that it works offline.").font(.footnote).foregroundStyle(Brand.muted) }
                else if value == nil { Text("Enter a number.").foregroundStyle(Brand.ivory) }
                else if forward == nil || back == nil { Text("Currency code not found. Use 3 letters like USD, INR, VND.").foregroundStyle(Brand.ivory) }
                else if let v = value, let f = forward, let b = back {
                    Text("\(CurrencyLogic.format(v, code: local)) \(local) = \(CurrencyLogic.format(f, code: home)) \(home)").font(.headline).foregroundStyle(Brand.ivory)
                    Text("\(CurrencyLogic.format(v, code: home)) \(home) = \(CurrencyLogic.format(b, code: local)) \(local)").font(.headline).foregroundStyle(Brand.ivory)
                    if let pc = PriceCheck.check(v, from: local, home: home, rates: table) {
                        let age = ageDays()
                        Text("Rate: 1 \(local) = \(CurrencyLogic.format(pc.rateOne, code: home)) \(home). \(RateAge.text(age))").font(.footnote).foregroundStyle(RateAge.level(age) == .stale || RateAge.level(age) == .old ? Brand.danger : Brand.muted)
                    }
                }
            }.frame(maxWidth: .infinity, minHeight: 92, alignment: .topLeading)
            NumberPad(text: $amount)
            HStack(spacing: Space.s) {
                Button { if MoneyCameraPicker.available { showCamera = true } else { priceMsg = "This phone has no camera here. Use From a photo." } } label: { Text("Read a price with the camera").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).multilineTextAlignment(.center).frame(maxWidth: .infinity, minHeight: Space.minTouch) }
                    .buttonStyle(.plain).accessibilityIdentifier("price-camera")
                PhotosPicker(selection: $pickerItem, matching: .images) { Text("From a photo").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold).frame(maxWidth: .infinity, minHeight: Space.minTouch) }
            }
            if !priceMsg.isEmpty { Text(priceMsg).font(.footnote).foregroundStyle(Brand.muted) }
        }
    }

    private func pickerButton(_ label: String, _ code: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 2) {
                Text(label).font(.caption).foregroundStyle(Brand.muted)
                Text(code).font(.title3.weight(.semibold)).foregroundStyle(Brand.ivory)
            }.padding(.horizontal, 14).padding(.vertical, 8).frame(maxWidth: .infinity, alignment: .leading)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Brand.gold.opacity(0.4), lineWidth: 1))
        }.buttonStyle(.plain).accessibilityLabel("\(label) currency \(code)")
    }

    @ViewBuilder private func savedPairsCard(table: [String: Double], favs: [RateTrend.Pair]) -> some View {
        BrandCard(title: "Saved pairs") {
            if favs.isEmpty { Text("No pairs saved yet. Choose From and To above, then tap Save pair.").font(.footnote).foregroundStyle(Brand.muted) }
            else { Text("Tap a pair to use it. Press and hold, or tap Remove, to delete it.").font(.footnote).foregroundStyle(Brand.muted) }
            if !favs.isEmpty && table.isEmpty { Text("No rates are saved on this phone yet, so there is no rate to show. Tap Update rates once while online.").font(.footnote).foregroundStyle(Brand.danger) }
            ForEach(favs, id: \.key) { p in
                let one = CurrencyLogic.convert(1.0, from: p.from, to: p.to, rates: table)
                // tiny values (like dong to dollars) are shown for 10, 100, 1,000... units so they stay readable
                let unit = RateTrend.unitFor(one)
                let series = RateTrend.series(watch.history, from: p.from, to: p.to)
                let change = RateTrend.changePercent(series)
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(one == nil ? "\(p.from) to \(p.to): no rate yet" : "\(CurrencyLogic.format(unit, code: p.from)) \(p.from) = \(CurrencyLogic.format((one ?? 0) * unit, code: p.to)) \(p.to)").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                        Text(RateTrend.describeChange(change)).font(.footnote).foregroundStyle(Brand.muted)
                    }
                    Spacer(minLength: 4)
                    if series.count >= 2 { MoneySparkline(values: series).frame(width: 56, height: 24) }
                    Button("Use") { local = p.from; home = p.to }.foregroundStyle(Brand.gold)
                    Button("Remove") { remove(p) }.foregroundStyle(Brand.gold)
                }
                .contentShape(Rectangle())
                .onTapGesture { local = p.from; home = p.to }
                .onLongPressGesture { remove(p) }
            }
        }
    }

    private func remove(_ p: RateTrend.Pair) { watch.remove(p); pairMsg = "Removed \(p.from) to \(p.to)." }
}

/// A small line of the saved rate over the saved days. Just a shape: no axis, the text beside it gives the percentage.
struct MoneySparkline: View {
    let values: [Double]
    var body: some View {
        GeometryReader { g in
            Path { path in
                guard values.count >= 2, let lo = values.min(), let hi = values.max() else { return }
                let span = hi - lo > 0 ? hi - lo : 1
                let step = g.size.width / CGFloat(values.count - 1)
                for (i, v) in values.enumerated() {
                    let pt = CGPoint(x: CGFloat(i) * step, y: g.size.height - CGFloat((v - lo) / span) * g.size.height)
                    if i == 0 { path.move(to: pt) } else { path.addLine(to: pt) }
                }
            }.stroke(Brand.gold, lineWidth: 1.5)
        }
    }
}

/// A list showing the chosen currency; a search box finds codes and names ("dong" finds VND).
struct CurrencyPickerSheet: View {
    let label: String
    let codes: [String]
    let prefer: [String]
    let onPick: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var q = ""

    var body: some View {
        let shown = CurrencyPairs.search(codes, q, prefer: prefer)
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 8) {
                    TextField("Search by code or name, e.g. dong", text: $q.limited(30)).textInputAutocapitalization(.never).autocorrectionDisabled().moneyField()
                    if shown.isEmpty { Text("No currency matches.").font(.footnote).foregroundStyle(Brand.muted) }
                    ForEach(shown, id: \.self) { c in
                        Button { onPick(c); dismiss() } label: {
                            Text("\(c)  \(CurrencyPairs.name(c))").foregroundStyle(Brand.ivory).frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 10)
                        }
                        Divider().overlay(Brand.gold.opacity(0.15))
                    }
                }.padding(16)
            }
            .background(Brand.obsidian.ignoresSafeArea())
            .navigationTitle("Choose \(label) currency").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Close") { dismiss() } } }
        }
        .presentationDetents([.large])
    }
}

private extension Binding where Value == String {
    /// The text, cut to `n` characters as it is typed.
    func limited(_ n: Int) -> Binding<String> { Binding(get: { wrappedValue }, set: { wrappedValue = String($0.prefix(n)) }) }
}
