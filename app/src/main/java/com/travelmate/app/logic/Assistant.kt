package com.travelmate.app.logic

/** Where an assistant answer can send the user. The screen maps each one to a real screen or action. */
enum class Target {
    CAMERA, CHAT, PHRASES, LANGUAGES, HOTEL_DIRECTIONS, MAPS, NEARBY, CURRENCY, EXPENSES, SOS, SAFETY, PLAN, DOCS,
    READY, ESSENTIALS, TIME, SETTINGS, PLANNER, CALL_EMERGENCY, SEARCH, CLIENTS, MEETINGS, INTEL, BACKUP, TALK, PACKING, TAXI, TRAVELS,
}

enum class Intent {
    LOST_PASSPORT, THEFT, EMERGENCY, MEDICAL, NO_INTERNET, SIGN_OR_MENU, HOTEL, NEARBY, BUSINESS, CURRENCY, EXPENSE,
    NEXT_STEP, TIME, ESSENTIALS, TRANSLATE, BACKUP, CLIENT, MEETING, REMINDER, HOLIDAY, BATTERY, DOCUMENTS, TAXI, PACKING, TRAVELS, UNKNOWN,
}

data class Action(val label: String, val target: Target, val arg: String? = null)

/** What the assistant says, and what it offers to do. [local] means no AI and no internet were needed. */
data class Reply(val text: String, val actions: List<Action>, val local: Boolean = true)

/** What the phone knows right now. The assistant uses it to answer for THIS traveller, with nothing leaving the phone. */
data class AssistantContext(
    val online: Boolean = true,
    val country: String? = null,
    val hotelName: String? = null,
    val hotelKm: Double? = null,
    val nextPlanTitle: String? = null,
    val nextPlanWhen: String? = null,
    val languageName: String? = null,
    val languageReady: Boolean = false,
    val mapAreas: Int = 0,
    val savedAnswers: Int = 0,
    val ratesAgeDays: Long? = null,
    val embassyNote: String? = null,
    val emergencyNumber: String? = null,
    val convert: ((Double, String, String) -> Double?)? = null,
    val homeCurrency: String = "USD",
    val localCurrency: String? = null,
    val notificationsOn: Boolean = true,
    val backupDaysAgo: Long? = null,
    val batteryPercent: Int? = null,
)

/** Reads what the traveller typed or said and decides what they want. Works offline, in milliseconds, using no AI tokens. */
object Assistant {
    private fun has(t: String, vararg words: String) = words.any { t.contains(it) }

    /** Category word for "find ... nearby": FOOD, VEG, HOSPITAL, PHARMACY, ATM, TRANSPORT, POLICE or null for "anything". */
    fun nearbyCategory(t: String): String? = when {
        has(t, "vegetarian", "vegan", "veggie", " veg ") -> "VEG"
        has(t, "hospital", "doctor", "clinic", "emergency room") -> "HOSPITAL"
        has(t, "pharmacy", "chemist", "medicine", "drugstore") -> "PHARMACY"
        has(t, " atm ", " atms ", "cash machine", " bank ", " banks ", "withdraw") -> "ATM"
        // whole words for the short ones: "bus" must not match "business", nor "eat" match "great" or "seat"
        has(t, " bus ", " buses ", " train ", " trains ", "metro", "subway", "station", " taxi ", " taxis ", "transport", " tram ") -> "TRANSPORT"
        has(t, "police") -> "POLICE"
        has(t, "restaurant", "food", " eat ", "lunch", "dinner", "breakfast", " cafe ", "coffee", "hungry") -> "FOOD"
        else -> null
    }

    /** Lower case, punctuation turned into spaces, one space between words and a space at both ends, so whole-word checks like " atm " work at the edges. */
    fun norm(text: String): String = " " + text.lowercase().replace(Regex("""[^\p{L}\p{N}' ]"""), " ").replace(Regex("""\s+"""), " ").trim() + " "

    fun classify(text: String): Intent {
        val t = norm(text)
        return when {
            has(t, "lost my passport", "passport lost", "passport stolen", "stolen passport", "lost passport", "lost the passport", "passport is gone", "passport missing") -> Intent.LOST_PASSPORT
            has(t, "robbed", "stolen", " stole ", "theft", "pickpocket", "lost my wallet", "lost my phone", "scammed", "mugged", "snatched", "wallet is gone", "phone is gone", "bag is gone", "wallet was taken", "phone was taken", "bag was taken") -> Intent.THEFT
            (t.trim() in setOf("help", "help me", "help me please", "please help", "please help me", "help help") || has(t, "emergency", " sos ", "in danger", "being attacked", "accident", "on fire", "ambulance", "call the police", "following me", "being followed", "feel unsafe", "i am scared", "i'm scared", "threatening me", "someone is chasing")) -> Intent.EMERGENCY
            has(t, " sick ", "i feel ill", " fever", "food poisoning", "allergic reaction", "i am injured", "chest pain", "can't breathe", "medical") -> Intent.MEDICAL
            has(t, "no internet", "no signal", "no wifi", "no wi-fi", "no data", "no network", "offline", "can't connect", "cannot connect") -> Intent.NO_INTERNET
            has(t, "taxi card", "show the driver", "show my driver", "tell the driver", "tell my driver", "need a taxi", "get a taxi", "take a taxi", "taxi driver") -> Intent.TAXI
            has(t, "what should i pack", "what to pack", "packing list", "pack for", "what to bring", "before i leave", "before we leave", "checklist before", "before leaving") -> Intent.PACKING
            has(t, "days abroad", "schengen", "how many days have i", "countries i have", "countries i visited", "my travels", "days left in europe", "days in europe") -> Intent.TRAVELS
            has(t, "what does this sign", "this sign", "read this", "this menu", "what does this say", "scan this", "this label", "this board", "translate this photo") -> Intent.SIGN_OR_MENU
            has(t, "my hotel", "to the hotel", "back to hotel", "way back", "hotel direction", "reach my hotel", "take me home", "go back to my", "i am lost", "i'm lost", "im lost", "i got lost", "where am i") -> Intent.HOTEL
            has(t, "nearby", "near me", "around me", "closest", "nearest", "find a ", "find me", "where can i eat", "where is the nearest", "any ") && nearbyCategory(t) != null -> Intent.NEARBY
            // after "nearby", so "find a hospital near me" still finds hospitals; whole words so "pain" never matches "Spain"
            has(t, "need a doctor", "see a doctor", "headache", "stomach ache", "stomachache", " vomit", "diarrh", "feel dizzy", " bleeding", "i am hurt", "i'm hurt", " unwell ", " allergy ", " pain ", "i hurt my", "twisted my ankle", " sprained ") -> Intent.MEDICAL
            has(t, "schedule a meeting", "plan a meeting", "set up a meeting", "book a meeting", "new meeting", "add a meeting", "schedule a call", "meeting notes") -> Intent.MEETING
            has(t, "business card", "scan a card", "scan card", "add a client", "new client", "add a contact", "my clients", "client list") -> Intent.CLIENT
            has(t, "remind me", "set a reminder", "set reminder", "reminder for", "don't let me forget", "alarm for") -> Intent.REMINDER
            has(t, "public holiday", "bank holiday", "is it a holiday", "holiday tomorrow", "holidays here", "shops closed", "shops open") -> Intent.HOLIDAY
            has(t, "back up my", "backup", "back up", "export my data", "restore my data", "save my data", "check my backup") -> Intent.BACKUP
            has(t, "battery", "phone is dying", "phone dying", "charge my phone", "power bank", "running out of power") -> Intent.BATTERY
            has(t, "scan my ticket", "scan my booking", "scan a booking", "scan the booking", "my documents", "my tickets", "passport expire", "passport expiry", "visa expire", "my visa", "boarding pass") -> Intent.DOCUMENTS
            has(t, "supplier", "my meeting", "negotiat", "contract", "my client", "buyer", "business conversation", "business meeting", "business talk") -> Intent.BUSINESS
            has(t, "convert", "exchange rate", "currency", " worth in", " in usd", " in inr", " in eur", "how much is") && Regex("""\d""").containsMatchIn(t) || has(t, "exchange rate", "convert") -> Intent.CURRENCY
            has(t, "i spent", "add expense", "i paid", "expense", "split the", "split with") -> Intent.EXPENSE
            has(t, "what next", "what should i do next", "next step", "what now", "my itinerary", "my plan", "what's next", "what is next", "plan for today") -> Intent.NEXT_STEP
            has(t, "time difference", "jet lag", "jetlag", "call home", "time at home", "what time is it at home") -> Intent.TIME
            has(t, "adapter", "plug", "voltage", "tipping", "how much to tip", "should i tip", "do i tip", "need to tip", "drive on", "dial code", "calling code") -> Intent.ESSENTIALS
            has(t, "translate", "how do i say", "how to say", "say in", "how would i say") -> Intent.TRANSLATE
            else -> Intent.UNKNOWN
        }
    }

    // ---------------- reading a currency question: "50000 dong in usd" ----------------
    private val words = VoiceParser.currencyCodeFor

    data class CurrencyAsk(val amount: Double, val from: String, val to: String)

    /** Pulls "50000 dong in usd", "how much is 20 usd in vnd" or "100 euros to rupees" out of a sentence. */
    fun currencyAsk(text: String, defaultFrom: String?, defaultTo: String): CurrencyAsk? {
        val t = NumberWords.replace(text.lowercase())              // "twenty dollars in rupees" works like "20 dollars in rupees"
        val amt = Regex("""(\d[\d,]*(?:\.\d+)?)\s*(k|thousand|million)?""").find(t) ?: return null
        var amount = amt.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        when (amt.groupValues[2]) { "k", "thousand" -> amount *= 1_000; "million" -> amount *= 1_000_000 }
        val tokens = t.split(Regex("""[^\p{L}]+""")).filter { it.isNotEmpty() }
        val codes = tokens.mapNotNull { words(it) }
        val from = codes.firstOrNull() ?: defaultFrom ?: return null
        // only one currency named: convert it to the other one the traveller deals with (local <-> home)
        val to = codes.drop(1).firstOrNull { it != from } ?: (if (from == defaultTo) defaultFrom else defaultTo)
        if (to == null || to == from) return null
        return CurrencyAsk(amount, from, to)
    }

    // ---------------- building the reply ----------------
    private fun km(d: Double) = Geo.format(d)

    fun reply(intent: Intent, text: String, c: AssistantContext): Reply? = when (intent) {
        Intent.UNKNOWN -> null

        Intent.LOST_PASSPORT -> Reply(
            "Stay calm. Do this, in order:\n" +
                "1. Report it to the local police and ask for a written police report. You need it for everything after.\n" +
                "2. Contact your embassy or consulate" + (c.embassyNote?.let { " (you saved: $it)" } ?: " (save its details in Safety so you have them offline)") + " for an emergency travel document.\n" +
                "3. Bring passport photos and your passport copy or photo. Check Docs: if you saved a photo of your passport, it is there, offline.\n" +
                "4. Tell your hotel, and your airline if you fly soon.\n" +
                "5. If a visa was inside it, ask the embassy how to replace that too.",
            listOf(Action("Find police nearby", Target.NEARBY, "POLICE"), Action("Open my documents", Target.DOCS), Action("Emergency numbers", Target.SOS)),
        )

        Intent.THEFT -> Reply(
            "If you are in danger, get to a safe, public place first.\n" +
                "1. Report it to the police and get a report number (insurers need it).\n" +
                "2. Block stolen cards at once. Use your bank's emergency line.\n" +
                "3. If your phone is gone, lock or erase it from another device.\n" +
                "4. Tell your embassy if your passport was taken.\n" +
                "Your Travel Buddy data is encrypted, and a backup file can restore it on a new phone.",
            listOf(Action("Emergency numbers", Target.SOS), Action("Find police nearby", Target.NEARBY, "POLICE"), Action("Safety", Target.SAFETY)),
        )

        Intent.EMERGENCY -> Reply(
            "Call for help now" + (c.emergencyNumber?.let { ": the emergency number here is $it" } ?: "") + ". The SOS screen has the numbers, a one-tap way to send your location to a contact, and your medical information.",
            listOf(Action("Open SOS", Target.SOS)) + (c.emergencyNumber?.let { listOf(Action("Call $it", Target.CALL_EMERGENCY, it)) } ?: emptyList()),
        )

        Intent.MEDICAL -> Reply(
            "If it is serious, call the emergency number now" + (c.emergencyNumber?.let { " ($it)" } ?: "") + ". Otherwise I can find a hospital, clinic or pharmacy near you, and show your medical information and a help message in the local language.\nI cannot diagnose illness. A doctor should.",
            listOf(Action("Hospitals nearby", Target.NEARBY, "HOSPITAL"), Action("Pharmacies nearby", Target.NEARBY, "PHARMACY"), Action("Open SOS", Target.SOS)),
        )

        Intent.NO_INTERNET -> Reply(
            buildString {
                append(if (c.online) "You are online right now. If it drops, this still works offline:\n" else "No internet. Here is what still works:\n")
                append("• Translation: ").append(if (c.languageReady && c.languageName != null) "${c.languageName} is downloaded" else "no language downloaded yet, so only text you already saved").append("\n")
                append("• Maps: ").append(if (c.mapAreas > 0) "${c.mapAreas} saved area${if (c.mapAreas == 1) "" else "s"}" else "nothing saved yet, only places you looked at earlier").append("\n")
                append("• Currency: ").append(c.ratesAgeDays?.let { "saved rates from ${if (it == 0L) "today" else "$it day${if (it == 1L) "" else "s"} ago"}" } ?: "no rates saved yet").append("\n")
                append("• My Trip, documents, emergency information and your phrasebook: always available\n")
                append("• AI: ").append(if (c.savedAnswers > 0) "${c.savedAnswers} saved answers, but new questions need internet" else "new questions need internet")
            },
            listOf(Action("Check what is ready", Target.READY), Action("Translate", Target.CHAT), Action("Phrasebook", Target.PHRASES)),
        )

        Intent.SIGN_OR_MENU -> Reply("Point your camera at it. I will read the text on your phone and translate it to English, even with no internet.", listOf(Action("Open camera translate", Target.CAMERA)))

        Intent.HOTEL ->
            if (c.hotelName != null) Reply("Your hotel is ${c.hotelName}" + (c.hotelKm?.let { ", about ${km(it)} from you" } ?: "") + ". I will open directions in your maps app.",
                listOf(Action("Directions to ${c.hotelName}", Target.HOTEL_DIRECTIONS), Action("Show on my map", Target.MAPS)))
            else Reply("You have not pinned your hotel yet. Open the map, move it to your hotel, and tap \"Pin the centre of the map\". After that I can take you back in one tap, even with no signal.",
                listOf(Action("Open the map", Target.MAPS)))

        Intent.NEARBY -> {
            val cat = nearbyCategory(norm(text))
            val label = when (cat) { "VEG" -> "vegetarian places"; "HOSPITAL" -> "hospitals and clinics"; "PHARMACY" -> "pharmacies"; "ATM" -> "ATMs and banks"; "TRANSPORT" -> "transport"; "POLICE" -> "police stations"; "FOOD" -> "restaurants and cafes"; else -> "places" }
            Reply("I will show $label near ${if (c.hotelName != null) "your hotel" else "you"}. They are saved on the phone, so the list works offline once loaded." +
                (if (cat == "VEG" || cat == "FOOD") "\nI can also prepare phrases for the menu in ${c.languageName ?: "the local language"}." else ""),
                listOf(Action("Show $label", Target.NEARBY, cat ?: "FOOD")) + if (cat == "VEG" || cat == "FOOD") listOf(Action("Food phrases", Target.PHRASES, "Food")) else emptyList())
        }

        Intent.BUSINESS -> Reply("The Talk tab is a live two-way conversation: press They speak to translate what your supplier says, and I speak to answer in their language. It tells them you are using a translator. The Business phrases help with meetings.",
            listOf(Action("Start a live conversation", Target.TALK), Action("Business phrases", Target.PHRASES, "Business")))

        Intent.CURRENCY -> {
            val ask = currencyAsk(text, c.localCurrency, c.homeCurrency)
            val v = ask?.let { c.convert?.invoke(it.amount, it.from, it.to) }
            if (ask != null && v != null) Reply("${CurrencyLogic.format(ask.amount, ask.from)} ${ask.from} is about ${CurrencyLogic.format(v, ask.to)} ${ask.to}" +
                (c.ratesAgeDays?.let { " (rates saved ${if (it == 0L) "today" else "$it day${if (it == 1L) "" else "s"} ago"})" } ?: "") + ".\nI cannot know local prices or taxi fares offline, so compare with what you would pay at home.",
                listOf(Action("Open currency", Target.CURRENCY)))
            else Reply("I can convert money using the rates saved on your phone. Try \"50000 dong in USD\". If no rates are saved yet, update them once while online.", listOf(Action("Open currency", Target.CURRENCY)))
        }

        Intent.EXPENSE -> {
            val d = VoiceParser.parse(text, c.localCurrency ?: c.homeCurrency)
            Reply(if (d != null) "Got it: ${d.title}, ${Splitter.format(d.amountMinor)} ${d.currency}${if (d.people.size > 1) ", shared with ${d.people.filter { it != "Me" }.joinToString(", ")}" else ""}. Open Expenses and tap \"Speak it\" to save it."
            else "Tell me what you spent, for example \"lunch 500 dong split with Raj\", and I will add it.", listOf(Action("Open expenses", Target.EXPENSES)))
        }

        Intent.NEXT_STEP ->
            if (c.nextPlanTitle != null) Reply("Next: ${c.nextPlanTitle}${c.nextPlanWhen?.let { " ($it)" } ?: ""}." + (c.hotelKm?.let { " Your hotel is ${km(it)} away." } ?: ""),
                listOf(Action("Open my plan", Target.PLAN)) + if (c.hotelName != null) listOf(Action("Directions to hotel", Target.HOTEL_DIRECTIONS)) else emptyList())
            else Reply("Nothing is planned. I can suggest a full day for ${c.country ?: "where you are"}, or you can add something yourself.", listOf(Action("Plan my day", Target.PLANNER), Action("Open my plan", Target.PLAN)))

        Intent.TIME -> Reply("Open Time to see home versus local time, the hours when a call suits both of you, and a jet-lag guide.", listOf(Action("Open time and calls", Target.TIME)))

        Intent.ESSENTIALS -> Reply("The country guide has plug types, voltage, driving side, tipping and the dialling code, and says whether your plugs will fit. It works offline.", listOf(Action("Open country guide", Target.ESSENTIALS)))

        Intent.MEETING -> Reply("Meetings lets you plan one in two taps, keep notes against it, and set a follow-up reminder. Reminders work with no internet.", listOf(Action("Plan a meeting", Target.MEETINGS), Action("Business phrases", Target.PHRASES, "Business")))

        Intent.CLIENT -> Reply("Clients keeps the people you meet. Scan a business card with the camera (it is read on your phone and the photo is not kept), then add notes and a follow-up.", listOf(Action("Open clients", Target.CLIENTS)))

        Intent.TAXI -> Reply("Save your hotel's name and address once in the Taxi card. Then one tap shows the driver a big card with \"Please take me to this address\" in the local language, with no signal needed.", listOf(Action("Open the taxi card", Target.TAXI), Action("Take me back to my hotel", Target.HOTEL_DIRECTIONS)))
        Intent.PACKING -> Reply("Make a packing list for your kind of trip, tick things off as you pack, and use \"Before you leave\" for the home, money and phone jobs. If you have a saved forecast, it adds things like an umbrella.", listOf(Action("Open packing lists", Target.PACKING), Action("Check I am ready", Target.READY)))
        Intent.TRAVELS -> Reply("My travels keeps a private log of the countries you stay in, counts your days abroad this year and your days in the Schengen area (90 in any 180). It is a guide only, so check the official rules for anything that matters.", listOf(Action("Open my travels", Target.TRAVELS)))
        Intent.REMINDER -> Reply("Add it in Plan with a title and time. You will get a reminder 15 minutes before, even with no internet" + (if (!c.notificationsOn) ". Notifications are switched off right now, so turn them on first" else "") + ".", listOf(Action("Open my plan", Target.PLAN)) + if (!c.notificationsOn) listOf(Action("Check reminders", Target.BACKUP)) else emptyList())

        Intent.HOLIDAY -> Reply("Destination facts lists the next public holidays for ${c.country ?: "the country you are in"}, with where the list came from. Regional and religious holidays can differ, so confirm opening hours with your hotel.", listOf(Action("Open destination facts", Target.INTEL)))

        Intent.BACKUP -> Reply("Back up your data to a password-protected file in Safety, and use \"Check a backup\" there to prove it opens, before you need it." + (c.backupDaysAgo?.let { "\nYour last backup was ${if (it == 0L) "today" else "$it days ago"}." } ?: "\nYou have not made a backup yet."), listOf(Action("Open backup", Target.BACKUP)))

        Intent.BATTERY -> Reply((c.batteryPercent?.let { "Battery is at $it%. " } ?: "") + "To save power: Battery saver (on Home) stops animations; keep the screen off while walking and use Take me back only when needed. Your hotel is saved, so you can find it with GPS even if you cannot load a map. Save the hotel address and booking as a screenshot too.", listOf(Action("Take me back", Target.HOTEL_DIRECTIONS), Action("Open documents", Target.DOCS)))

        Intent.DOCUMENTS -> Reply("Documents keeps your passport, visa, tickets and bookings encrypted on the phone and reminds you before they expire. You can scan a booking or ticket from a photo or screenshot and I fill the form in for you to check.", listOf(Action("Open documents", Target.DOCS)))

        Intent.TRANSLATE -> Reply("Type or say it in Conversation and I will translate it and speak it aloud. The Phrasebook has the common ones ready.", listOf(Action("Open conversation", Target.CHAT), Action("Phrasebook", Target.PHRASES)))
    }
}
