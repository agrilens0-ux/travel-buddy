package com.travelmate.app.logic

/**
 * The link between the personal Expenses tab (people are typed names) and the Group tab (people are members with an ID).
 * Everything here is plain logic with no screens, so it can be tested.
 */
object GroupBridge {
    private val meWords = setOf("me", "i", "myself")

    /** The member a typed name means: "Me" is you, a full name (any case) matches, and a first name matches only when it is unambiguous. Null if none. */
    fun matchMember(name: String, members: List<GMember>, meId: String): String? {
        val n = name.trim().lowercase()
        if (n.isEmpty()) return null
        if (n in meWords) return meId
        val live = members.filter { !it.removed }
        val exact = live.filter { it.name.trim().lowercase() == n }
        if (exact.size == 1) return exact[0].userId
        if (exact.size > 1) return null
        val byFirst = live.filter { it.name.trim().lowercase().startsWith("$n ") }
        return byFirst.singleOrNull()?.userId
    }

    /** The result of turning typed names into group members. [payerId] is null when the payer could not be matched. */
    data class Resolved(val payerId: String?, val sharedIds: List<String>, val unmatched: List<String>)

    /**
     * [overrides] holds the user's own choices for names that did not match: name (lower case) to a member ID, or to null for "leave this person out".
     */
    fun resolve(payerName: String, participantNames: List<String>, members: List<GMember>, meId: String, overrides: Map<String, String?> = emptyMap()): Resolved {
        val missing = LinkedHashSet<String>()
        fun idOf(name: String): String? {
            val key = name.trim().lowercase()
            if (overrides.containsKey(key)) return overrides[key]
            return matchMember(name, members, meId).also { if (it == null) missing += name.trim() }
        }
        val payer = idOf(payerName.ifBlank { People.ME })
        val shared = participantNames.mapNotNull { idOf(it) }.distinct()
        return Resolved(payer, shared, missing.toList())
    }

    // ---- which personal expense went to which group expense (kept in the settings, no database change) ----
    data class Link(val expenseId: Long, val groupId: String, val groupExpenseId: String)

    private const val MAX_CHARS = 3900

    fun encode(list: List<Link>): String {
        // keep the newest ones when the settings value would be too long
        var total = 0
        val keep = ArrayList<String>()
        for (l in list.asReversed()) {
            val line = "${l.expenseId}|${l.groupId}|${l.groupExpenseId}"
            if (total + line.length + 1 > MAX_CHARS) break
            total += line.length + 1; keep += line
        }
        return keep.asReversed().joinToString("\n")
    }

    fun decode(raw: String?): List<Link> = raw.orEmpty().split('\n').mapNotNull { line ->
        val p = line.split('|')
        if (p.size != 3) return@mapNotNull null
        val id = p[0].toLongOrNull() ?: return@mapNotNull null
        if (!GroupIds.validGroup(p[1]) || !GroupIds.validItem(p[2])) return@mapNotNull null
        Link(id, p[1], p[2])
    }

    fun alreadySent(links: List<Link>, expenseId: Long, groupId: String) = links.any { it.expenseId == expenseId && it.groupId == groupId }
    fun forExpense(links: List<Link>, expenseId: Long) = links.filter { it.expenseId == expenseId }
    fun forGroup(links: List<Link>, groupId: String) = links.filter { it.groupId == groupId }
    fun add(links: List<Link>, link: Link): List<Link> = links.filterNot { it.expenseId == link.expenseId && it.groupId == link.groupId } + link
    fun forget(links: List<Link>, expenseId: Long) = links.filterNot { it.expenseId == expenseId }
    /** A group was left or got a new code: its links no longer point anywhere. */
    fun forgetGroup(links: List<Link>, groupId: String) = links.filterNot { it.groupId == groupId }

    /** Fills the group form from a spoken sentence. Empty shared list means everyone; names that did not match are listed. */
    fun fromVoice(d: ExpenseDraft, members: List<GMember>, meId: String): Resolved {
        val r = resolve(d.paidBy, d.people, members, meId)
        // only "Me" in the sentence means nobody was named: leave it as "everyone"
        val named = d.people.any { !it.equals(People.ME, true) }
        return r.copy(sharedIds = if (named) r.sharedIds else emptyList())
    }
}
