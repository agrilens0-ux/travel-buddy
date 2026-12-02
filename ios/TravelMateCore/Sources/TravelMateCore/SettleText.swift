import Foundation

/// Wording for the settle-up lists, the same sentences as Android's logic/SettleText.kt. The algorithm (the biggest debtor pays the biggest
/// creditor, repeated) gives a short list but is not proven to give the fewest possible payments, so the text never promises "the fewest".
public enum SettleText {
    public static let shortList = "A short list of payments that settles everything."
    public static let groupShortList = "This is a short list of payments that settles the group. People who gave the same family or room name settle up as one. Every phone shows the same answer once it has the same updates."
    public static let messageSuffix = "(a short list of payments)"
}
