import Foundation
import Observation
import UserNotifications
import TravelMateCore

/// The trip plan: meetings, flights, dinners. Saved in the private folder. Everything extra about an item (type, end time, reminders, repeat, status, time zone...)
/// is a side record kept in the settings file `tm_plan` (the same as Android), so a plain old item still gets one reminder 15 minutes before.
@Observable
final class PlanStore {
    private(set) var events: [PlanEvent] = []
    /// The side records by event id (empty until `attach` is called, and always empty in decoy mode).
    private(set) var extras: [Int64: PlanExtra] = [:]
    private let url: URL
    private var nextId: Int64 = 1
    private let remind: Bool
    private var extraStore: PlanExtraStore?

    init(directory: URL? = nil, remind: Bool = true) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("plan.json"); self.remind = remind
        if let d = try? Data(contentsOf: url), let v = try? JSONDecoder().decode([PlanEvent].self, from: d) { events = v; nextId = (v.map { $0.id }.max() ?? 0) + 1 }
        if remind { Task { await PlanReminders.reschedule(events) } }
    }

    private func save() {
        if let d = try? JSONEncoder().encode(events) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) }
        rescheduleReminders()
    }

    private func rescheduleReminders() {
        guard remind else { return }
        let ev = events, ex = extras
        Task { await PlanReminders.reschedule(ev, extras: ex) }
    }

    /// Connects the `tm_plan` settings (nil in decoy mode) and sets the reminders from them.
    func attach(_ s: PlanExtraStore?) { extraStore = s; reloadExtras() }

    /// Reads the side records again (after a restore from a backup) and drops those whose item is gone.
    func reloadExtras() {
        extraStore?.prune(Set(events.map { $0.id }))
        extras = extraStore?.all() ?? [:]
        rescheduleReminders()
    }

    func extra(_ id: Int64) -> PlanExtra { extras[id] ?? PlanExtra() }

    func setExtra(_ id: Int64, _ x: PlanExtra) {
        extraStore?.put(id, x)
        if x.isPlain { extras.removeValue(forKey: id) } else { extras[id] = x }
        rescheduleReminders()
    }

    var sorted: [PlanEvent] { events.sorted { $0.timeMillis != $1.timeMillis ? $0.timeMillis < $1.timeMillis : $0.id < $1.id } }

    @discardableResult
    func add(title: String, timeMillis: Int64, notes: String = "", placeName: String? = nil, clientId: Int64? = nil) -> Bool {
        let t = GroupSanitize.text(title, 100); guard !t.isEmpty else { return false }
        events.append(PlanEvent(id: nextId, title: t, timeMillis: timeMillis, notes: notes, placeName: placeName.flatMap { $0.trimmingCharacters(in: .whitespaces).isEmpty ? nil : $0 }, clientId: clientId))
        nextId += 1; save(); return true
    }

    /// Adds a ready-made event (new id) and returns the id it got. Used by trips, which link the item to themselves.
    @discardableResult
    func insert(_ e: PlanEvent, extra x: PlanExtra? = nil) -> Int64 {
        var v = e; v.id = nextId; events.append(v); nextId += 1
        if let x = x, !x.isPlain { extraStore?.put(v.id, x); extras[v.id] = x }
        save(); return v.id
    }

    /// Changes an item's own fields (title, time, place, notes).
    func update(_ e: PlanEvent) {
        guard let i = events.firstIndex(where: { $0.id == e.id }) else { return }
        events[i] = e; save()
    }

    func delete(_ id: Int64) {
        events.removeAll { $0.id == id }
        extraStore?.remove(id); extras.removeValue(forKey: id)
        save()
    }

    func replaceAll(_ list: [PlanEvent]) {
        events = list; nextId = (list.map { $0.id }.max() ?? 0) + 1
        extraStore?.prune(Set(list.map { $0.id })); extras = extraStore?.all() ?? [:]
        save()
    }
}

enum PlanReminders {
    static let prefix = "tm.plan."

    /// One reminder time per lead of each upcoming start (a repeating item gives its next few starts), plus a "time to leave" alert when one was asked for.
    /// The soonest 60 are scheduled (iPhone allows 64 waiting). Each time is the start minus the lead in absolute time, so it is right in any zone.
    static func requests(_ events: [PlanEvent], extras: [Int64: PlanExtra], now: Int64) -> [(id: String, at: Int64, title: String, body: String)] {
        var out: [(id: String, at: Int64, title: String, body: String)] = []
        for e in events {
            let x = extras[e.id] ?? PlanExtra()
            if x.status == .cancelled || (x.status == .completed && !x.repeatRule.active) { continue }
            for s in PlanLogic.nextStarts(e.timeMillis, x, now: now) {
                for r in PlanLogic.reminderTimes(s, leads: x.effectiveLeads, now: now) {
                    let when = r.lead <= 0 ? "now" : PlanLogic.leadShort(r.lead).replacingOccurrences(of: " before", with: "").replacingOccurrences(of: "at start", with: "now")
                    out.append((id: "\(prefix)\(e.id).\(s).\(r.lead)", at: r.at, title: "Plan reminder", body: r.lead <= 0 ? "\(e.title) starts now" : "\(e.title) starts in \(when)"))
                }
                if x.leaveAlert, x.leaveAtMillis > now, x.leaveAtMillis < s, !x.repeatRule.active {
                    out.append((id: "\(prefix)\(e.id).leave", at: x.leaveAtMillis, title: "Time to leave (an estimate)", body: "\(e.title): about now is a good time to set off. No live traffic is included."))
                }
            }
        }
        return Array(out.sorted { $0.at < $1.at }.prefix(60))
    }

    /// Removes the old reminders and sets the new ones.
    static func reschedule(_ events: [PlanEvent], extras: [Int64: PlanExtra] = [:], now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) async {
        let c = UNUserNotificationCenter.current()
        c.setNotificationCategories([UNNotificationCategory(identifier: "plan", actions: [], intentIdentifiers: [], hiddenPreviewsBodyPlaceholder: "Open Travel Buddy to see it", options: [])])
        let old = await c.pendingNotificationRequests().map { $0.identifier }.filter { $0.hasPrefix(prefix) }
        c.removePendingNotificationRequests(withIdentifiers: old)
        let list = requests(events, extras: extras, now: now)
        guard !list.isEmpty, (try? await c.requestAuthorization(options: [.alert, .sound])) == true else { return }
        for r in list {
            let content = UNMutableNotificationContent()
            content.title = r.title; content.body = r.body; content.categoryIdentifier = "plan"
            let delay = max(Double(r.at - now) / 1000, 1)
            try? await c.add(UNNotificationRequest(identifier: r.id, content: content, trigger: UNTimeIntervalNotificationTrigger(timeInterval: delay, repeats: false)))
        }
    }
}
