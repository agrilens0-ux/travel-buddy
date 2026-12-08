import SwiftUI
import CoreImage.CIFilterBuiltins
import UniformTypeIdentifiers
import TravelMateCore

func money(_ minor: Int64, _ currency: String) -> String {
    let zero = ["JPY", "VND", "KRW", "IDR", "CLP"].contains(currency)
    return zero ? "\(minor) \(currency)" : String(format: "%.2f %@", Double(minor) / 100, currency)
}

/// Turns what the person typed ("12.50", "12,5") into whole minor units. Nil if it is not a sensible amount.
func parseMinor(_ text: String, currency: String) -> Int64? {
    let t = text.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: ".")
    guard !t.isEmpty, t.count <= 14, t.allSatisfy({ $0.isNumber || $0 == "." }), t.filter({ $0 == "." }).count <= 1 else { return nil }
    let zero = ["JPY", "VND", "KRW", "IDR", "CLP"].contains(currency)
    let parts = t.split(separator: ".", omittingEmptySubsequences: false)
    let whole = Int64(parts[0].isEmpty ? "0" : String(parts[0])) ?? 0
    if zero { return parts.count > 1 && parts[1].contains(where: { $0 != "0" }) ? nil : whole }
    var frac = parts.count > 1 ? String(parts[1]) : ""
    if frac.count > 2 { return nil }
    while frac.count < 2 { frac += "0" }
    let v = whole * 100 + (Int64(frac) ?? 0)
    return v > 0 ? v : nil
}

struct GroupListView: View {
    @Environment(ProfileStore.self) private var profile
    @Environment(GroupStore.self) private var store
    @State private var showCreate = false
    @State private var showJoin = false

    var body: some View {
        List {
            // the first card: split one bill with people who do not have the app (nothing to set up, nothing saved, a plain message to share)
            Section { SplitBillCard() }
            if profile.profile.name.isEmpty {
                Section { Text("First add your name in My details, so friends can see who you are.").foregroundStyle(.orange) }
            }
            Section("Share with friends who have the app") {
                if store.groups.isEmpty { Text("No groups yet.").foregroundStyle(.secondary) }
                ForEach(store.groups, id: \.meta.groupId) { g in
                    NavigationLink { GroupDetailView(groupId: g.meta.groupId) } label: {
                        VStack(alignment: .leading) { Text(g.meta.name).font(.headline); Text("\(g.state.members.values.filter { !$0.removed }.count) of \(g.meta.maxMembers) people").font(.footnote).foregroundStyle(.secondary) }
                    }
                }
            }
            Section {
                Button("Create a group") { showCreate = true }.disabled(profile.profile.name.isEmpty)
                Button("Join with an invitation") { showJoin = true }.disabled(profile.profile.name.isEmpty)
            }
            if !store.lastMessage.isEmpty { Text(store.lastMessage).foregroundStyle(.red) }
        }
        .navigationTitle("Split")
        .sheet(isPresented: $showCreate) { CreateGroupSheet() }
        .sheet(isPresented: $showJoin) { JoinGroupSheet() }
    }
}

struct CreateGroupSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(ProfileStore.self) private var profile
    @Environment(GroupStore.self) private var store
    @State private var name = ""
    @State private var size = GroupMeta.small

    var body: some View {
        NavigationStack {
            Form {
                TextField("Group name (for example Vietnam trip)", text: $name)
                Picker("Size", selection: $size) { Text("Up to 12 people").tag(GroupMeta.small); Text("Up to 50 people").tag(GroupMeta.large) }
                if !store.lastMessage.isEmpty { Text(store.lastMessage).foregroundStyle(.red) }
            }
            .navigationTitle("New group")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Create") { if store.create(name: name, maxMembers: size, profile: profile.profile) != nil { dismiss() } } }
            }
        }
    }
}

struct JoinGroupSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(ProfileStore.self) private var profile
    @Environment(GroupStore.self) private var store
    @State private var text = ""
    @State private var scanning = false

    var body: some View {
        NavigationStack {
            Form {
                Text("Paste the invitation your leader sent (it starts with TMG1.).").font(.footnote)
                TextEditor(text: $text).frame(minHeight: 120).font(.system(.footnote, design: .monospaced))
                Button("Paste from clipboard") { text = UIPasteboard.general.string ?? text }
                Button("Scan the QR code") { scanning = true }
                if !store.lastMessage.isEmpty { Text(store.lastMessage).foregroundStyle(.red) }
            }
            .sheet(isPresented: $scanning) { ScanInviteSheet { text = $0 } }
            .navigationTitle("Join a group")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("Join") { if store.join(invite: text, profile: profile.profile) != nil { dismiss() } } }
            }
        }
    }
}

struct GroupDetailView: View {
    let groupId: String
    @Environment(GroupStore.self) private var store
    @State private var tab = 0
    @State private var showInvite = false
    @State private var showLan = false
    @State private var importing = false
    @State private var note = ""
    @State private var confirmLeave = false
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        if let g = store.group(groupId) {
            VStack(spacing: 0) {
                Picker("", selection: $tab) { Text("Expenses").tag(0); Text("People").tag(1); Text("Notices").tag(2) }.pickerStyle(.segmented).padding()
                if !note.isEmpty { Text(note).font(.footnote).padding(.horizontal) }
                switch tab {
                case 0: ExpensesTab(groupId: groupId)
                case 1: PeopleTab(groupId: groupId)
                default: NoticesTab(groupId: groupId)
                }
            }
            .navigationTitle(g.meta.name)
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Button("Invite friends") { showInvite = true }
                        if let file = try? exportURL(g) { ShareLink("Send my update", item: file) }
                        Button("Sync on Wi-Fi") { showLan = true }
                        Button("Open a friend's update") { importing = true }
                        Button("Leave this group", role: .destructive) { confirmLeave = true }
                    } label: { Image(systemName: "ellipsis.circle") }
                }
            }
            .sheet(isPresented: $showInvite) { InviteSheet(text: GroupEngine.invite(g), name: g.meta.name) }
            .sheet(isPresented: $showLan) { LanSyncView(groupId: groupId) }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.data]) { result in
                guard case .success(let url) = result else { return }
                let ok = url.startAccessingSecurityScopedResource(); defer { if ok { url.stopAccessingSecurityScopedResource() } }
                if let d = try? Data(contentsOf: url) { note = store.importFile(d) } else { note = "The file could not be read." }
            }
            .confirmationDialog("Leave this group? Its expenses and people are removed from this phone.", isPresented: $confirmLeave, titleVisibility: .visible) {
                Button("Leave", role: .destructive) { store.leave(groupId); dismiss() }
            }
        } else { Text("This group is no longer on this phone.") }
    }

    private func exportURL(_ g: StoredGroup) throws -> URL {
        let f = FileManager.default.temporaryDirectory.appendingPathComponent("\(GroupSanitize.text(g.meta.name, 30).replacingOccurrences(of: "/", with: "-")) update.tmgroup")
        try GroupEngine.export(g).write(to: f, options: .atomic)
        return f
    }
}

struct InviteSheet: View {
    let text: String; let name: String
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    if let img = qr(text) { Image(uiImage: img).interpolation(.none).resizable().scaledToFit().frame(maxWidth: 280) }
                    Text("Friends scan this code, or you send them the text below. Anyone with it can read the group's expenses, so share it only with your travel group.").font(.footnote).multilineTextAlignment(.center)
                    ShareLink("Send invitation", item: "Join my Travel Buddy group \"\(name)\":\n\(text)")
                    Text(text).font(.system(size: 10, design: .monospaced)).textSelection(.enabled)
                }.padding()
            }
            .navigationTitle("Invite friends")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
    }
    private func qr(_ s: String) -> UIImage? {
        let f = CIFilter.qrCodeGenerator(); f.message = Data(s.utf8); f.correctionLevel = "L"
        guard let out = f.outputImage?.transformed(by: CGAffineTransform(scaleX: 8, y: 8)), let cg = CIContext().createCGImage(out, from: out.extent) else { return nil }
        return UIImage(cgImage: cg)
    }
}

struct ExpensesTab: View {
    let groupId: String
    @Environment(GroupStore.self) private var store
    @State private var adding = false

    var body: some View {
        if let g = store.group(groupId) {
            List {
                let pays = GroupSplit.settle(g.state)
                Section("Who pays whom") {
                    Text(SettleText.groupShortList).font(.footnote).foregroundStyle(.secondary)
                    if pays.isEmpty { Text("Everyone is even.").foregroundStyle(.secondary) }
                    ForEach(Array(pays.enumerated()), id: \.offset) { _, t in Text("\(t.fromLabel) pays \(t.toLabel)  \(money(t.amountMinor, t.currency))") }
                    if !pays.isEmpty {
                        ShareLink(item: SettleMessage.build(heading: g.meta.name, lines: pays.map { SettleMessage.Line(from: $0.fromLabel, to: $0.toLabel, amountMinor: $0.amountMinor, currency: $0.currency) })) { Text("Send a reminder message") }
                    }
                }
                Section("Expenses") {
                    let list = g.state.expenses.values.filter { !$0.deleted }.sorted { $0.dateMillis != $1.dateMillis ? $0.dateMillis > $1.dateMillis : $0.id < $1.id }
                    if list.isEmpty { Text("No expenses yet.").foregroundStyle(.secondary) }
                    ForEach(list, id: \.id) { e in
                        VStack(alignment: .leading) {
                            HStack { Text(e.title).font(.headline); Spacer(); Text(money(e.amountMinor, e.currency)) }
                            Text("Paid by \(g.state.members[e.payerId]?.name ?? "?") · shared by \(e.sharedWith.count)").font(.footnote).foregroundStyle(.secondary)
                        }
                        .swipeActions { if e.ownerId == g.myId { Button("Delete", role: .destructive) { store.change(groupId) { try GroupEngine.deleteExpense(&$0, id: e.id) } } } }
                    }
                }
                if !store.lastMessage.isEmpty { Text(store.lastMessage).foregroundStyle(.red) }
            }
            .overlay(alignment: .bottomTrailing) { Button { adding = true } label: { Image(systemName: "plus.circle.fill").font(.system(size: 52)).padding() }.accessibilityLabel("Add expense") }
            .sheet(isPresented: $adding) { ExpenseForm(groupId: groupId) }
        }
    }
}

struct ExpenseForm: View {
    let groupId: String
    @Environment(\.dismiss) private var dismiss
    @Environment(GroupStore.self) private var store
    @State private var title = ""
    @State private var amount = ""
    @State private var currency = "USD"
    @State private var payer = ""
    @State private var shared: Set<String> = []
    @State private var error = ""

    var body: some View {
        NavigationStack {
            if let g = store.group(groupId) {
                let people = g.state.members.values.filter { !$0.removed }.sorted { $0.name.lowercased() < $1.name.lowercased() }
                Form {
                    TextField("What was it for?", text: $title)
                    TextField("Amount", text: $amount).keyboardType(.decimalPad)
                    TextField("Currency (3 letters)", text: $currency).textInputAutocapitalization(.characters)
                    Picker("Paid by", selection: $payer) { ForEach(people, id: \.userId) { Text($0.name).tag($0.userId) } }
                    Section("Shared by") {
                        ForEach(people, id: \.userId) { p in
                            Toggle(p.name, isOn: Binding(get: { shared.contains(p.userId) }, set: { if $0 { shared.insert(p.userId) } else { shared.remove(p.userId) } }))
                        }
                    }
                    if !error.isEmpty { Text(error).foregroundStyle(.red) }
                }
                .navigationTitle("Add expense")
                .onAppear { if payer.isEmpty { payer = g.myId }; if shared.isEmpty { shared = Set(people.map { $0.userId }) } }
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                    ToolbarItem(placement: .confirmationAction) { Button("Save") { save() } }
                }
            }
        }
    }

    private func save() {
        let cur = currency.uppercased()
        guard let minor = parseMinor(amount, currency: cur) else { error = "Enter the amount as a number, like 12.50."; return }
        let ok = store.change(groupId) { g in
            _ = try GroupEngine.addExpense(&g, title: title, amountMinor: minor, currency: cur, category: "", payerId: payer, sharedWith: Array(shared), dateMillis: GroupEngine.now())
        }
        if ok { dismiss() } else { error = store.lastMessage }
    }
}

struct PeopleTab: View {
    let groupId: String
    @Environment(GroupStore.self) private var store
    var body: some View {
        if let g = store.group(groupId) {
            List {
                ForEach(g.state.members.values.sorted { $0.name.lowercased() < $1.name.lowercased() }, id: \.userId) { m in
                    VStack(alignment: .leading) {
                        HStack { Text(m.name).font(.headline); if m.userId == g.meta.leaderId { Text("leader").font(.caption).foregroundStyle(.secondary) }; if m.removed { Text("removed").font(.caption).foregroundStyle(.red) } }
                        Text(m.userId).font(.system(.caption, design: .monospaced)).foregroundStyle(.secondary)
                        if !m.family.isEmpty { Text("Family/room: \(m.family)").font(.footnote) }
                        if let p = m.phone { Text(p).font(.footnote) }
                    }
                    .swipeActions { if g.myId == g.meta.leaderId && m.userId != g.myId && !m.removed { Button("Remove", role: .destructive) { store.change(groupId) { try GroupEngine.removeMember(&$0, userId: m.userId) } } } }
                }
            }
        }
    }
}

struct NoticesTab: View {
    let groupId: String
    @Environment(GroupStore.self) private var store
    @State private var text = ""
    var body: some View {
        if let g = store.group(groupId) {
            List {
                if g.myId == g.meta.leaderId {
                    Section("Post a notice (leader)") {
                        TextField("For example: Lobby at 8", text: $text)
                        Button("Post") { if store.change(groupId, { try GroupEngine.postNotice(&$0, kind: GNotice.notice, text: text) }) { text = "" } }
                    }
                }
                Section("Notices") {
                    let list = g.state.notices.values.filter { !$0.deleted }.sorted { $0.updatedAt > $1.updatedAt }
                    if list.isEmpty { Text("No notices.").foregroundStyle(.secondary) }
                    ForEach(list, id: \.id) { n in Text(n.text) }
                }
                if !store.lastMessage.isEmpty { Text(store.lastMessage).foregroundStyle(.red) }
            }
        }
    }
}


/// Split a bill: what for, the currency, a row per person (name and what they paid), equal shares of the total and who pays whom, with the plain message to share.
/// The rule is `SplitBill` in the Core (the same as Android); nothing is saved.
struct SplitBillCard: View {
    @Environment(RateStore.self) private var rates
    struct Row: Identifiable { let id = UUID(); var name: String; var paid: String }
    @State private var what = ""
    @State private var currency = ""
    @State private var rows: [Row] = SplitBill.defaultNames(3).map { Row(name: $0, paid: "") }

    private var people: [SplitBill.Person] { rows.map { SplitBill.Person($0.name, Splitter.parseMinor($0.paid.replacingOccurrences(of: ",", with: ".")) ?? 0) } }
    private var cur: String { currency.isEmpty ? rates.homeCurrency : currency }

    var body: some View {
        let p = people
        let t = SplitBill.transfers(p, currency: cur)
        VStack(alignment: .leading, spacing: Space.s) {
            Text("Split a bill").font(.headline).foregroundStyle(Brand.gold)
            Text("For friends who do not have the app. Nothing is saved.").font(.footnote).foregroundStyle(Brand.muted)
            TextField("What for (optional)", text: $what).moneyField()
            TextField("Currency", text: Binding(get: { cur }, set: { currency = String($0.uppercased().prefix(3)) })).textInputAutocapitalization(.characters).autocorrectionDisabled().moneyField()
            ForEach($rows) { $r in
                HStack(spacing: Space.s) {
                    TextField("Name", text: $r.name).moneyField()
                    TextField("Paid", text: $r.paid).keyboardType(.decimalPad).moneyField().frame(width: 96)
                }
            }
            HStack(spacing: Space.s) {
                Button("Add a person") { if rows.count < 12 { rows.append(Row(name: "Friend \(rows.count + 1)", paid: "")) } }.buttonStyle(SoftButtonStyle()).disabled(rows.count >= 12)
                if rows.count > 2 { Button("Remove last") { rows.removeLast() }.buttonStyle(SoftButtonStyle()) }
            }
            if SplitBill.total(p) > 0 {
                Text("Total \(Splitter.format(SplitBill.total(p))) \(cur), \(Splitter.format(SplitBill.share(p))) \(cur) each").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory)
                if t.isEmpty { Text("Everyone is even. Nothing to pay.").font(.footnote).foregroundStyle(Brand.ivory) }
                ForEach(Array(t.enumerated()), id: \.offset) { _, x in Text("\(x.from) pays \(x.to) \(Splitter.format(x.amountMinor)) \(x.currency)").font(.footnote).foregroundStyle(Brand.ivory) }
                ShareLink(item: SplitBill.message(title: what, people: p, currency: cur)) { Text("Share as a message").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ink).frame(maxWidth: .infinity, minHeight: Space.minTouch).background(Brand.goldGradient, in: Capsule()) }
                    .accessibilityIdentifier("split-share")
            } else { Text("Type what each person paid. Leave a box empty if they paid nothing.").font(.footnote).foregroundStyle(Brand.muted) }
        }.padding(.vertical, Space.xs)
    }
}
