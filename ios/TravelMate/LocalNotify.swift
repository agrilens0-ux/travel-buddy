import Foundation
import UserNotifications
import TravelMateCore

/// The ONE place that builds and schedules local notifications. The lock screen only ever shows the generic title "Travel Buddy" and a generic line
/// ("A reminder", "A document alert", "A safety check-in", "A backup reminder"), also as the hidden-previews placeholder of each category. The real
/// text goes into `userInfo["text"]` for the app itself (iOS cannot show different text when unlocked for a local notification).
enum LocalNotify {
    /// Registers all categories at once (setNotificationCategories replaces the whole set, so it must never be called per kind).
    static func registerCategories(_ c: UNUserNotificationCenter = .current()) {
        c.setNotificationCategories(Set(NotificationKind.allCases.map {
            UNNotificationCategory(identifier: $0.categoryId, actions: [], intentIdentifiers: [], hiddenPreviewsBodyPlaceholder: $0.genericBody, options: [])
        }))
    }

    static func content(_ kind: NotificationKind, realText: String, sound: Bool = false) -> UNMutableNotificationContent {
        let content = UNMutableNotificationContent()
        content.title = NotificationKind.title
        content.body = kind.genericBody
        content.categoryIdentifier = kind.categoryId
        content.userInfo = ["kind": kind.rawValue, "text": realText]
        if sound { content.sound = .default }
        return content
    }

    static func authorized(_ c: UNUserNotificationCenter = .current()) async -> Bool {
        (try? await c.requestAuthorization(options: [.alert, .sound])) == true
    }

    /// Schedules one notification. The categories are registered first, so the hidden-preview placeholder is always in place.
    static func add(id: String, kind: NotificationKind, realText: String, trigger: UNNotificationTrigger, sound: Bool = false, center c: UNUserNotificationCenter = .current()) async {
        registerCategories(c)
        try? await c.add(UNNotificationRequest(identifier: id, content: content(kind, realText: realText, sound: sound), trigger: trigger))
    }

    static func after(seconds: Double) -> UNTimeIntervalNotificationTrigger { UNTimeIntervalNotificationTrigger(timeInterval: max(seconds, 1), repeats: false) }
}
