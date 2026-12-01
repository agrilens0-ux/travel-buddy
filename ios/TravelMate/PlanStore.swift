import Foundation
import Observation
import UserNotifications
import TravelMateCore

/// The trip plan: meetings, flights, dinners. Saved in the private folder; a reminder comes 15 minutes before each.
@Observable
final class PlanStore {
    private(set) var events: [PlanEvent] = []
    private let url: URL
    private var nextId: Int64 = 1
    private let remind: Bool

    init(directory: URL? = nil, remind: Bool = true) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("plan.json"); self.remind = remind
        if let d = try? Data(contentsOf: url), let v = try? JSONDecoder().decode([PlanEvent].self, from: d) { events = v; nextId = (v.map { $0.id }.max() ?? 0) + 1 }
        if remind { Task { await PlanReminders.reschedule(events) } }
    }

    private func save() {
        if let d = try? JSONEncoder().encode(events) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) }
        if remind { Task { await PlanReminders.reschedule(events) } }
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
    func insert(_ e: PlanEvent) -> Int64 {
        var x = e; x.id = nextId; events.append(x); nextId += 1; save(); return x.id
    }

    func delete(_ id: Int64) { events.removeAll { $0.id == id }; save() }

    func replaceAll(_ list: [PlanEvent]) { events = list; nextId = (list.map { $0.id }.max() ?? 0) + 1; save() }
}

enum PlanReminders {
    static let prefix = "tm.plan."

    /// Sets a reminder for each upcoming plan (soonest 60; iPhone allows 64 waiting). Removes the old ones first.
    static func reschedule(_ events: [PlanEvent], now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) async {
        let c = UNUserNotificationCenter.current()
        c.setNotificationCategories([UNNotificationCategory(identifier: "plan", actions: [], intentIdentifiers: [], hiddenPreviewsBodyPlaceholder: "Open Travel Buddy to see it", options: [])])
        let old = await c.pendingNotificationRequests().map { $0.identifier }.filter { $0.hasPrefix(prefix) }
        c.removePendingNotificationRequests(withIdentifiers: old)
        let upcoming = events.filter { $0.timeMillis > now }.sorted { $0.timeMillis < $1.timeMillis }.prefix(60)
        guard !upcoming.isEmpty, (try? await c.requestAuthorization(options: [.alert, .sound])) == true else { return }
        for e in upcoming {
            guard let delay = Reminders.delayMillis(event: e.timeMillis, now: now) else { continue }
            let content = UNMutableNotificationContent()
            content.title = "Plan reminder"; content.body = "\(e.title) \(Reminders.describeLead(event: e.timeMillis, now: e.timeMillis - Reminders.leadMinutes * 60_000))"; content.categoryIdentifier = "plan"
            try? await c.add(UNNotificationRequest(identifier: "\(prefix)\(e.id)", content: content, trigger: UNTimeIntervalNotificationTrigger(timeInterval: Double(delay) / 1000, repeats: false)))
        }
    }
}
