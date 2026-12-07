import Foundation
import Observation
import UserNotifications
import TravelMateCore

/// Everything saved for one "side" of the app: the real data, or the empty decoy that the duress PIN opens.
final class Stores {
    let decoy: Bool
    let root: URL
    let notes: NotesStore, convs: ConversationStore, talk: TalkChat      // notes package: Notes, finished Speak/Talk conversations, live Talk lines (memory only)
    let profile: ProfileStore, groups: GroupStore, expenses: ExpenseStore, rates: RateStore, documents: DocumentStore
    let plan: PlanStore, checkIn: CheckInStore, packing: PackingStore, medical: MedicalStore, extras: BackupExtras, places: PlacesStore, chat: ChatStore, phrases: PhraseCacheBox, ai: AiSettingsStore, aiBox: AiGatewayBox, clients: ClientStore, stays: StayStore, facts: FactsStore, rateWatch: RateWatch, nearby: NearbyStore, country: CountryService

    let savedPlans: SavedPlansStore     // planner package: saved Trip Planner plans
    let trips: TripsModel                 // trip package: tm_trips (trips, active, links)
    let packages: PackageModel            // Get ready and Free up storage: tm_packages, tm_freeup (not in the backup)
    let kit: KitModel                     // Emergency kit: tm_ekit (not in the backup; in-memory for the decoy)
    let compare: CompareStores            // compare package: Flights and hotels (recent searches, live settings, unlocks, saved results)
    let planKV: FileKeyValue?, readyKV: FileKeyValue?   // trip package: tm_plan (extras) and tm_tready (Ready, Packing, Pickup, hotel facts); nil in decoy mode

    init(root: URL, decoy: Bool, keyService: String? = nil) {
        self.root = root; self.decoy = decoy
        try? FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        notes = NotesStore(directory: root); convs = ConversationStore(directory: root); talk = TalkChat()      // notes package
        let tag = decoy ? ".decoy" : ""
        profile = ProfileStore(directory: root); groups = GroupStore(directory: root); expenses = ExpenseStore(directory: root); rates = RateStore(directory: root)
        documents = DocumentStore(directory: root.appendingPathComponent("vault"), key: VaultKey.load(service: "com.travelbuddy.app.vault" + tag), remind: !decoy)
        plan = PlanStore(directory: root, remind: !decoy); checkIn = CheckInStore(directory: root, notify: !decoy); packing = PackingStore(directory: root)
        medical = MedicalStore(directory: root, key: VaultKey.load(service: "com.travelbuddy.app.medical" + tag)); extras = BackupExtras(directory: root); places = PlacesStore(directory: root); chat = ChatStore(directory: root); phrases = PhraseCacheBox(PhraseCache(directory: root))
        // the decoy never has an AI key or switch of its own: it is always off there
        ai = decoy ? AiSettingsStore(defaults: UserDefaults(suiteName: "tm_decoy_ai")!, secrets: MemorySecretStore()) : AiSettingsStore()
        aiBox = AiGatewayBox(AiGatewayService(settings: ai, cache: AiCache(directory: root)))
        aiBox.service.tidy()
        chat.onPurge = { [convs] before in convs.purgeOlderThan(before) }; chat.purge()      // notes package: finished conversations follow the same "keep for N days" rule
        clients = ClientStore(directory: root); stays = StayStore(directory: root); facts = FactsStore(directory: root); rateWatch = RateWatch(directory: root); nearby = NearbyStore(directory: root); country = CountryService()
        savedPlans = SavedPlansStore(directory: root)      // planner package
        trips = TripsModel(directory: root, decoy: decoy)
        packages = PackageModel(directory: root, decoy: decoy); kit = KitModel(directory: root, decoy: decoy)
        compare = CompareStores(root: root, decoy: decoy)
        planKV = decoy ? nil : FileKeyValue(url: root.appendingPathComponent("tm_plan.json")); readyKV = decoy ? nil : FileKeyValue(url: root.appendingPathComponent("tm_tready.json"))
        plan.attach(planKV.map { PlanExtraStore($0) })
        ActiveTripBridge.source = TripsModelSource(trips)      // Home, Money and Insights read the active trip through this
        ReadinessCache.value = [:]
    }
}

/// Which side is open, and when the app locks. The decoy is a separate empty folder, so nothing in it can touch real data.
@Observable
final class AppModel {
    enum Mode { case locked, real, decoy }
    private(set) var mode: Mode = .locked
    private(set) var generation = 0
    /// Goes up on every manual erase, so the app rebuilds anything it kept in memory (trip settings) from the now empty settings.
    private(set) var erasedGeneration = 0
    private(set) var stores: Stores?
    var message = ""
    let pins: PinService
    private let base: URL
    private var awaySince: Date?
    private var externalUntil = Date.distantPast

    init(pins: PinService = PinService(), base: URL? = nil) {
        self.pins = pins
        self.base = base ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        if pins.hasMain { mode = .locked } else { open(.real) }
    }

    private func open(_ m: Mode) {
        stores = Stores(root: base.appendingPathComponent(m == .decoy ? "decoy" : "real"), decoy: m == .decoy)
        mode = m; generation += 1; message = ""
    }

    func unlock(_ pin: String) {
        let wait = pins.delayRemainingMs()
        if wait > 0 { message = "Too many wrong tries. Wait \(PinDelay.describe(wait)) before trying again."; return }      // a delay never counts as a wrong try
        switch pins.check(pin) {
        case .main: pins.resetFailures(); open(.real)
        case .duress: pins.resetFailures(); open(.decoy)
        case .wrong:
            pins.noteWrongForDelay()
            if pins.recordFailure() { wipeReal(); message = "Too many wrong PINs. The data on this phone was erased." }
            else {
                let w = pins.delayRemainingMs()
                message = "Wrong PIN." + (pins.wipeLimit > 0 ? " \(max(pins.wipeLimit - pins.failures, 0)) tries left before the data is erased." : "")
                    + (w > 0 ? " Wait \(PinDelay.describe(w)) before trying again." : "")
            }
        }
    }

    func lockNow() { if pins.hasMain { MainActor.assumeIsolated { SearchManager.shared.detach() }; stores = nil; mode = .locked; generation += 1 } }

    /// Erases the real data and its keys. The decoy and the PINs stay.
    func wipeReal() {
        MainActor.assumeIsolated { SearchManager.shared.detach() }
        stores = nil
        for f in WipeList.folders { try? FileManager.default.removeItem(at: base.appendingPathComponent(f)) }      // notes, documents, receipts, places, plans, trips ... all live here
        AiSettingsStore().wipe()                                      // the AI keys and settings go too
        let d = UserDefaults.standard
        for k in WipeList.defaultsKeys { d.removeObject(forKey: k) }                                           // every settings key that can hold personal data (see Core WipeList)
        for k in d.dictionaryRepresentation().keys where WipeList.defaultsPrefixes.contains(where: { k.hasPrefix($0) }) { d.removeObject(forKey: k) }
        for s in WipeList.keychainServices {
            SecItemDelete([kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: s] as CFDictionary)
        }
        UNUserNotificationCenter.current().removeAllPendingNotificationRequests()                               // reminders, document alerts, check-in
        UNUserNotificationCenter.current().removeAllDeliveredNotifications()
        pins.resetFailures()
    }

    /// The manual "Erase all data" button. iOS cannot restart itself, so: erase everything on the Core WipeList, remove the PINs and the welcome flag,
    /// drop every store from memory and open a fresh real session, which shows the first-run welcome page.
    func eraseAll() {
        wipeReal()
        pins.removeMain()                                             // a fresh start: no PIN (the duress PIN goes with it)
        UserDefaults.standard.removeObject(forKey: Welcome.key)       // first-run onboarding shows again
        erasedGeneration += 1
        open(.real)
    }

    func expectExternal(now: Date = Date()) { externalUntil = now.addingTimeInterval(Double(LockGrace.externalMs) / 1000) }

    func didLeave(now: Date = Date()) { if mode != .locked { awaySince = now } }
    func didReturn(now: Date = Date()) {
        defer { awaySince = nil }
        guard mode != .locked, pins.hasMain, let t = awaySince else { return }
        if LockGrace.shouldLock(awayMs: Int64(now.timeIntervalSince(t) * 1000), externalActive: now < externalUntil) { lockNow() }
    }
}

/// Backup sections the iPhone app does not have screens for yet (places, passwords, contacts, clients, stays, settings), kept exactly as restored so the next backup still has them.
final class BackupExtras {
    private let url: URL
    private(set) var sections: [String: Any] = [:]
    init(directory: URL) {
        url = directory.appendingPathComponent("extras.json")
        if let d = try? Data(contentsOf: url), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] { sections = o }
    }
    func set(_ s: [String: Any]) {
        sections = s
        if let d = try? JSONSerialization.data(withJSONObject: s, options: [.sortedKeys]) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) }
    }
}
