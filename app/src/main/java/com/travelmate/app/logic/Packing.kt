package com.travelmate.app.logic

/** Ready-made packing lists and the "before you leave" checklist, chosen by the kind of trip. */
object Packing {
    const val PACK = "pack"
    const val HOME = "home"

    /** category to items */
    fun packingTemplate(mode: TravelMode): LinkedHashMap<String, List<String>> {
        val m = linkedMapOf(
            "Documents and money" to listOf("Passport", "Visa or entry permit, if needed", "Tickets and booking confirmations", "Travel insurance details", "Bank cards", "Some cash in local currency"),
            "Phone and power" to listOf("Phone and charger", "Power bank", "Travel plug adapter", "Headphones"),
            "Health" to listOf("Regular medicines, in their original box", "Pain relief and stomach tablets", "Hand sanitiser", "Glasses or contact lenses"),
            "Clothes and washing" to listOf("Underwear and socks", "Comfortable shoes", "Toothbrush and toothpaste", "Soap and shampoo", "Light towel"),
        )
        when (mode) {
            TravelMode.BUSINESS -> m["Work"] = listOf("Business cards", "Laptop and charger", "Formal clothes", "Presentation files, saved offline", "Notebook and pen", "Company ID or invitation letter")
            TravelMode.HOLIDAY -> m["Holiday"] = listOf("Sunglasses", "Day bag", "Camera", "Swimwear", "Reusable water bottle")
            TravelMode.FAMILY -> m["Family"] = listOf("Copies of every family member's passport", "Children's medicines", "Snacks and games for the journey", "Spare clothes for the children", "Wet wipes")
            TravelMode.SOLO -> m["Solo and safety"] = listOf("Paper and phone copies of your documents", "Small padlock", "Whistle or personal alarm", "Offline maps downloaded", "Itinerary shared with someone you trust")
            TravelMode.SENIOR -> m["Comfort and care"] = listOf("Prescriptions and a doctor's letter", "Spare glasses", "Pill organiser", "Comfortable walking shoes", "Walking stick, if you use one")
        }
        return m
    }

    /** category to items */
    fun homeTemplate(mode: TravelMode): LinkedHashMap<String, List<String>> {
        val m = linkedMapOf(
            "Documents" to listOf("Check your passport is valid for at least 6 months", "Check visa and entry rules", "Buy travel insurance", "Print or save copies of tickets and bookings"),
            "Money" to listOf("Tell your bank you are travelling", "Get some local cash", "Check your cards work abroad"),
            "Phone" to listOf("Download the language pack", "Save an offline map of your hotel area", "Back up your phone", "Charge phone and power bank"),
            "Home" to listOf("Lock windows and doors", "Switch off water and gas, unplug appliances", "Ask a neighbour to look after post and plants", "Take out the rubbish"),
            "People" to listOf("Share your itinerary with someone you trust", "Save an emergency contact in the app"),
        )
        if (mode == TravelMode.BUSINESS) m["Work"] = listOf("Set an out-of-office reply", "Hand over urgent work", "Confirm meeting times and addresses", "Load documents for the meetings")
        return m
    }

    /** The template as ready-to-save items. Items whose text is already in [existing] are left out, so adding twice never duplicates. */
    fun items(kind: String, template: Map<String, List<String>>, existing: Collection<String> = emptySet()): List<com.travelmate.app.data.PackingItem> {
        val have = existing.map { it.trim().lowercase() }.toSet()
        return template.flatMap { (cat, list) -> list.filter { it.trim().lowercase() !in have }.map { com.travelmate.app.data.PackingItem(kind = kind, category = cat, text = it) } }
    }

    /** What is ticked: "12 of 20". */
    fun progress(items: List<com.travelmate.app.data.PackingItem>): Pair<Int, Int> = items.count { it.done } to items.size
}
