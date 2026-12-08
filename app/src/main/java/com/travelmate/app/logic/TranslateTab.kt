package com.travelmate.app.logic

/** Small plain-language rules of the Translate tab (kept out of the screens so they can be tested). */
object ChatRules {
    /** What Send says when a language pack is missing, instead of doing nothing. */
    fun needPackMessage(names: List<String>): String {
        val list = names.joinToString(" and ")
        return if (names.isEmpty()) "" else "Download $list first (tap Download), then send again. After that it works with no internet."
    }
}

/** Which language the phone offers first: the ones you used lately, then English, then the ones already on the phone. */
object LangPick {
    const val MAX_RECENT = 4

    /** The languages the saved pairs of Speak, Talk and Chat use that are not on the phone yet (English never needs a pack). */
    fun neededCodes(pairValues: Collection<String>, have: Set<String>, base: String = "en"): List<String> =
        pairValues.filter { it.isNotBlank() && it != base && it !in have }.distinct().sorted()

    fun rememberUse(recent: List<String>, code: String): List<String> = (listOf(code) + recent.filter { it != code }).take(MAX_RECENT)
    fun encode(list: List<String>) = list.joinToString(",")
    fun decode(raw: String?): List<String> = raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_RECENT)

    /**
     * The list shown in the language picker. With no search: recent ones first, then English, then the ones with a pack on the phone,
     * then the rest by name. With a search: names that start with the text, then names that contain it.
     */
    fun order(all: List<String>, recent: List<String>, packs: Set<String>, query: String, base: String, name: (String) -> String): List<String> {
        val q = query.trim()
        if (q.isNotEmpty()) {
            val hits = all.filter { name(it).contains(q, ignoreCase = true) }
            return hits.sortedWith(compareBy({ !name(it).startsWith(q, ignoreCase = true) }, { name(it) }))
        }
        val rec = recent.filter { it in all }
        val rest = all.filter { it !in rec }
        val english = rest.filter { it == base }
        val have = rest.filter { it != base && it in packs }.sortedBy(name)
        val other = rest.filter { it != base && it !in packs }.sortedBy(name)
        return rec + english + have + other
    }
}

/** Which tab of the phrasebook opens first. */
object PhrasebookStart {
    /** The Saved tab is only worth opening when something is saved; otherwise open the first ready-made group so the page is never empty. */
    fun category(requested: String?, savedCount: Int, ownCount: Int, first: String): String = when {
        requested == null -> first
        requested == PhrasebookData.FAVOURITES && savedCount == 0 -> first
        requested == PhrasebookData.OWN && ownCount == 0 -> first
        else -> requested
    }
}

/** The one line that says how far a language pack download is. */
/** The Language packs page, top to bottom: what is on the phone, then what Speak/Talk/Type need, then Prepare; listening cards fold away. */
object LangPackLayout {
    /** The sections in the order shown. [installed] and [needed] only appear when they have something to list. */
    fun sections(installed: Collection<String>, needed: Collection<String>, suggestedToDownload: Collection<String>): List<String> = buildList {
        if (installed.isNotEmpty()) add("installed")
        add("downloads")
        if (needed.isNotEmpty()) add("needed")
        if (suggestedToDownload.isNotEmpty()) add("suggested")
        add("prepare"); add("listening"); add("translate")
    }

    /** One line per installed pack, in name order: the pack, its size and, when this country does not need it, a plain note. */
    data class Row(val code: String, val note: String)
    fun installedRows(installed: Collection<String>, unused: Collection<String>, name: (String) -> String): List<Row> =
        installed.sortedBy(name).map { Row(it, if (it in unused) "Not needed in this country. Keep it for your trip, or delete to free space." else "") }
}

object PackProgress {
    /** About 30 MB is what the page promises; the real total is used when the phone tells it. Never shows 100 before it is done. */
    fun percent(soFarBytes: Long, totalBytes: Long, guessBytes: Long = 30L * 1024 * 1024): Int? {
        if (soFarBytes <= 0L) return null
        val total = if (totalBytes > 0L) totalBytes else guessBytes
        return (soFarBytes * 100 / total).toInt().coerceIn(1, 99)
    }

    fun label(name: String, percent: Int?, online: Boolean): String = when {
        !online -> "Waiting for internet… tap to cancel"
        percent == null -> "Downloading $name… tap to cancel"
        else -> "Downloading $name $percent%… tap to cancel"
    }
}
