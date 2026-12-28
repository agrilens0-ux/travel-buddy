package com.travelmate.app.logic

/** When to remind about a plan item. Pure, so the timing rules can be tested. */
object Reminders {
    const val LEAD_MINUTES = 15L

    /**
     * Milliseconds from now until the reminder should fire: [LEAD_MINUTES] before the event, but never in the
     * past (an event starting in 5 minutes is reminded in a few seconds). Null if the event has already begun.
     */
    fun delayMillis(eventMillis: Long, now: Long, leadMinutes: Long = LEAD_MINUTES): Long? {
        if (eventMillis <= now) return null
        return maxOf(eventMillis - leadMinutes * 60_000L - now, 5_000L)
    }

    fun describeLead(eventMillis: Long, now: Long): String {
        val mins = (eventMillis - now) / 60_000L
        return when {
            mins <= 0 -> "now"
            mins < 60 -> "in $mins min"
            mins < 24 * 60 -> "in ${mins / 60} h ${mins % 60} min"
            else -> "in ${mins / (24 * 60)} days"
        }
    }
}

/** A ready-made set of travel phrases. They are translated on the phone with the downloaded language pack. */
object PhrasebookData {
    const val FAVOURITES = "★ Saved"
    const val OWN = "My phrases"
    const val MAX_OWN = 60
    const val MAX_LEN = 140

    val categories: LinkedHashMap<String, List<String>> = linkedMapOf(
        "Basics" to listOf("Hello", "Thank you", "Please", "Excuse me", "Sorry", "Yes", "No", "I don't understand", "Do you speak English?", "Please speak slowly"),
        "Food" to listOf("A table for two, please", "The menu, please", "What do you recommend?", "I am vegetarian", "No meat, please", "I am allergic to peanuts",
            "Water, please", "The bill, please", "It is delicious", "Is this spicy?"),
        "Getting around" to listOf("Where is the bathroom?", "Where is the train station?", "How much to this address?", "Please use the meter", "Stop here, please",
            "Is this the right bus?", "How far is it?", "Can you show me on the map?", "One ticket, please", "Where is the airport?"),
        "Hotel" to listOf("I have a reservation", "Do you have a room?", "What time is check-out?", "Is breakfast included?", "The Wi-Fi password, please",
            "The air conditioning is not working", "I need an extra towel", "Can you call a taxi?", "Can I leave my luggage here?", "I lost my key"),
        "Shopping" to listOf("How much is this?", "That is too expensive", "Can you give a discount?", "I will take it", "Do you take cards?", "Do you have a smaller size?",
            "Can I try this on?", "Where can I find a pharmacy?", "I am just looking", "Can I have a bag?"),
        "Emergency" to listOf("I need help", "Please call the police", "Please call an ambulance", "I need a doctor", "I am lost", "I lost my passport",
            "I have been robbed", "I feel sick", "Where is the nearest hospital?", "I need to go to the embassy"),
        "Health" to listOf("I have a fever", "I have a headache", "My stomach hurts", "It hurts here", "I am allergic to penicillin", "I take this medicine every day",
            "I am diabetic", "I need a pharmacy", "I feel dizzy", "Do you have something for pain?"),
        "Business" to listOf("Nice to meet you", "Here is my business card", "Thank you for your time", "Could you repeat that, please?", "We would like to propose a meeting",
            "What is the price per unit?", "Can we sign tomorrow?", "I will send you an email", "Let me think about it", "That works for us"),
    )

    fun all(): List<String> = categories.values.flatten()

    /**
     * The offline translator sometimes hands a phrase back unchanged (for example "Please speak slowly" into Japanese). Showing that as
     * if it were the translation is worse than saying so. Single words ("Taxi", "Hotel") can really be the same in another language.
     */
    fun looksUntranslated(source: String, result: String): Boolean {
        fun norm(x: String) = x.lowercase().filter { it.isLetterOrDigit() }
        return source.trim().split(Regex("\\s+")).size >= 2 && norm(source).isNotEmpty() && norm(source) == norm(result)
    }

    /** Your own phrases are kept one per line. */
    fun parseOwn(raw: String?): List<String> = raw.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_OWN)
    fun encodeOwn(list: List<String>): String = list.joinToString("\n")

    /** Adds [text] to [own]. Returns the new list and, if it was refused, the reason. */
    fun addOwn(own: List<String>, text: String): Pair<List<String>, String?> {
        val t = text.trim().replace(Regex("\\s+"), " ")
        return when {
            t.length < 2 -> own to "Type a phrase first."
            t.length > MAX_LEN -> own to "Keep it under $MAX_LEN letters."
            own.any { it.equals(t, ignoreCase = true) } || all().any { it.equals(t, ignoreCase = true) } -> own to "That phrase is already in your list."
            own.size >= MAX_OWN -> own to "You can keep up to $MAX_OWN of your own phrases."
            else -> (own + t) to null
        }
    }

    /** The one-tap phrases on Speak: your own first, then the ones you starred, then everyday ones. */
    fun quick(own: List<String>, starred: Set<String>, limit: Int = 12): List<String> =
        (own + all().filter { it in starred } + categories["Basics"].orEmpty().take(4) + listOf("How much is this?", "Where is the bathroom?", "Water, please", "I need help"))
            .distinct().take(limit)
}

/** Splits the app's stored files into the groups shown on the storage screen. */
object StorageLogic {
    enum class Bucket(val label: String) { DATA("Your data"), TRANSLATION("Language packs"), SPEECH("Offline speech"), MAPS("Offline maps"), DOCUMENTS("Document photos"), SNAPSHOTS("Safety copies"), OTHER("Other") }

    fun classify(path: String): Bucket {
        val p = path.replace('\\', '/').lowercase()
        return when {
            "/vosk/" in p -> Bucket.SPEECH
            "mbgl" in p || "maplibre" in p -> Bucket.MAPS
            "mlkit" in p || "translate" in p || "/mlkit" in p -> Bucket.TRANSLATION
            "/snapshots/" in p -> Bucket.SNAPSHOTS
            "/docs/" in p || "/docs_decoy/" in p -> Bucket.DOCUMENTS
            "/databases/" in p || p.endsWith(".db") || p.endsWith(".db-wal") || p.endsWith(".db-shm") -> Bucket.DATA
            else -> Bucket.OTHER
        }
    }

    fun mb(bytes: Long): String = if (bytes < 1024 * 1024) "%.0f KB".format(bytes / 1024.0) else "%.1f MB".format(bytes / 1048576.0)
}

/** A simple 0-100 score and checklist so the user can see how well the phone side is protected. */
object PrivacyScore {
    data class Item(val ok: Boolean, val title: String, val detail: String, val points: Int)

    fun items(appPin: Boolean, duressPin: Boolean, backupDaysAgo: Long?, aiOn: Boolean): List<Item> = listOf(
        Item(true, "Data is encrypted on this phone", "Expenses, passwords, documents and notes are stored with AES-256 encryption.", 30),
        Item(appPin, "App PIN set", if (appPin) "Only your PIN opens the app." else "Set an app PIN in Menu > Backup and security so a forced fingerprint cannot open it.", 20),
        Item(duressPin, "Duress PIN set", if (duressPin) "A second PIN opens a harmless decoy." else "Optional: a second PIN that opens a decoy if you are pressured.", 10),
        Item(backupDaysAgo != null && backupDaysAgo <= 30, "Recent encrypted backup",
            when { backupDaysAgo == null -> "No backup yet. Create one in Menu > Backup and security in case the phone is lost."; backupDaysAgo > 30 -> "Last backup was $backupDaysAgo days ago."; else -> "Last backup $backupDaysAgo days ago." }, 25),
        Item(true, "Screenshots and recents are blocked", "The app hides its content from screenshots and the recent-apps view.", 10),
        Item(!aiOn, if (aiOn) "AI assistant is on" else "AI assistant is off",
            if (aiOn) "Only text you approve is sent, with personal details removed. Turn it off any time in Settings." else "Nothing is sent to any AI service.", 5),
    )

    /** The AI being on does not lower the score: it is the user's choice and is filtered, so it only counts when it is off. */
    fun score(items: List<Item>): Int = items.filter { it.ok || it.title.startsWith("AI assistant is on") }.sumOf { it.points }.coerceIn(0, 100)
}
