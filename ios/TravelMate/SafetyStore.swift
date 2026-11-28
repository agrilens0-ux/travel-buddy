import Foundation
import Observation
import CoreLocation
import UserNotifications
import TravelMateCore

/// The safety check-in. Saved in the private folder so a restart does not forget it; notifications are scheduled with the system so they fire even if the app is closed.
@Observable
final class CheckInStore {
    struct State: Codable, Equatable {
        var enabled = true
        var minutes = 120
        var contactName = ""
        var contactPhone = ""
        var deadline: Int64? = nil
        var repeatAfter = false
    }

    private(set) var state = State()
    private let url: URL
    private let notify: Bool
    static let id = "tm.checkin"

    init(directory: URL? = nil, notify: Bool = true) {
        let dir = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        url = dir.appendingPathComponent("checkin.json"); self.notify = notify
        if let d = try? Data(contentsOf: url), let s = try? JSONDecoder().decode(State.self, from: d) { state = s }
    }

    private func save() { if let d = try? JSONEncoder().encode(state) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) } }
    private func now() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    func setMinutes(_ m: Int) { state.minutes = CheckInLogic.clamp(m); save() }
    func setContact(name: String, phone: String) { state.contactName = GroupSanitize.text(name, 40); state.contactPhone = GroupSanitize.text(phone, 24); save() }
    func setEnabled(_ on: Bool) { state.enabled = on; if !on { cancel() } else { save() } }

    var active: Bool { state.deadline != nil }

    func start(at: Int64? = nil) {
        guard state.enabled else { return }
        let t = at ?? now()
        state.deadline = t + Int64(state.minutes) * 60_000; save()
        schedule(deadline: state.deadline!, now: t)
    }

    /// "I'm okay": the check-in ends, or (if repeating) starts again for a full period.
    func imOkay() { if state.repeatAfter && state.enabled { cancel(); start() } else { cancel() } }
    func extend(minutes: Int) { if let d = state.deadline { state.deadline = CheckInLogic.extended(deadline: d, now: now(), addMinutes: minutes); save(); schedule(deadline: state.deadline!, now: now()) } }
    func setRepeat(_ r: Bool) { state.repeatAfter = r; save() }

    func cancel() {
        state.deadline = nil; save()
        if notify { UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [Self.id, Self.id + ".again"]) }
    }

    func isDue(now n: Int64? = nil) -> Bool { state.deadline.map { CheckInLogic.isDue(deadline: $0, now: n ?? now()) } ?? false }
    func remaining(now n: Int64? = nil) -> String { state.deadline.map { CheckInLogic.remainingText(deadline: $0, now: n ?? now()) } ?? "" }

    private func schedule(deadline: Int64, now: Int64) {
        guard notify else { return }
        let c = UNUserNotificationCenter.current()
        c.removePendingNotificationRequests(withIdentifiers: [Self.id, Self.id + ".again"])
        Task {
            guard (try? await c.requestAuthorization(options: [.alert, .sound])) == true else { return }
            for (suffix, delayMs, body) in [("", deadline - now, "Your safety check-in time is up. Tap \"I'm okay\", or prepare a message to your trusted contact."),
                                            (".again", deadline - now + CheckInLogic.followUpMin * 60_000, "Still no check-in. Open Travel Buddy to tell your contact you are okay or need help.")] {
                let content = UNMutableNotificationContent(); content.title = "Safety check-in"; content.body = body; content.sound = .default
                try? await c.add(UNNotificationRequest(identifier: Self.id + suffix, content: content, trigger: UNTimeIntervalNotificationTrigger(timeInterval: max(Double(delayMs) / 1000, 1), repeats: false)))
            }
        }
    }
}

/// One-shot "where am I", only when the person asks (SOS, check-in message). Nothing is tracked.
final class OneShotLocation: NSObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    private var done: ((CLLocation?) -> Void)?
    func request(_ done: @escaping (CLLocation?) -> Void) {
        self.done = done; manager.delegate = self; manager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .denied, .restricted: finish(manager.location)
        default: manager.requestLocation()
        }
    }
    func locationManagerDidChangeAuthorization(_ m: CLLocationManager) {
        switch m.authorizationStatus { case .authorizedAlways, .authorizedWhenInUse: m.requestLocation(); case .denied, .restricted: finish(m.location); default: break }
    }
    func locationManager(_ m: CLLocationManager, didUpdateLocations l: [CLLocation]) { finish(l.last) }
    func locationManager(_ m: CLLocationManager, didFailWithError e: Error) { finish(m.location) }
    private func finish(_ l: CLLocation?) { let d = done; done = nil; DispatchQueue.main.async { d?(l) } }
}
