import Foundation

/// The rules of the manual "Erase all data" button (the twin of Android's security/EraseAll.kt). What gets erased is WipeList.
public enum EraseAll {
    public static let word = "ERASE"

    /// The typed word counts when it is ERASE, ignoring capitals and spaces around it. Nothing else (no partial word) is accepted.
    public static func confirmed(_ typed: String) -> Bool {
        typed.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() == word
    }

    /// The button exists only in the real session. The decoy shows no such button, so it can never erase real data.
    public static func available(decoy: Bool) -> Bool { !decoy }
}
