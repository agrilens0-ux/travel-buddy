import Foundation

/// What a notification says on the lock screen. Same idea as Android: the lock screen shows only a generic line, never a place, a document,
/// a name or a task. The real text is kept in `userInfo` for the app itself.
public enum NotificationKind: String, CaseIterable {
    case reminder, document, safety, backup, compare

    public static let title = "Travel Buddy"
    /// The generic line shown instead of the details.
    public var genericBody: String {
        switch self {
        case .reminder: return "A reminder"
        case .document: return "A document alert"
        case .safety: return "A safety check-in"
        case .backup: return "A backup reminder"
        case .compare: return "Prices are ready"
        }
    }
    /// The notification category id (one per kind, each with the same generic text as its hidden-preview placeholder).
    public var categoryId: String { "tm.cat." + rawValue }
}
