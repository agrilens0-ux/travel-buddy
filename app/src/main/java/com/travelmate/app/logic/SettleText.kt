package com.travelmate.app.logic

/**
 * Wording for the settle-up lists, in one place so Android and iPhone say the same thing. The algorithm (the biggest debtor pays the biggest
 * creditor, repeated) gives a short list but is not proven to give the fewest possible payments, so the text never promises "the fewest".
 * iPhone team: use these exact sentences (docs/PARITY.md, docs/KNOWN-LIMITS.md).
 */
object SettleText {
    const val SHORT_LIST = "A short list of payments that settles everything."
    const val GROUP_SHORT_LIST = "This is a short list of payments that settles the group. People who gave the same family or room name settle up as one. Every phone shows the same answer once it has the same updates."
    const val MESSAGE_SUFFIX = "(a short list of payments)"
}
