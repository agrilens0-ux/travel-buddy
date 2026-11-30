package com.travelmate.app.logic

import java.time.Instant
import java.time.ZoneId

/**
 * The free, offline Country guide. Everything here ships inside the app: nothing is downloaded and no AI key is needed.
 * A section is returned only when there is real data for the country. Sections with no checked data are left out, never padded.
 * Sources for the written tips are listed in docs/factcheck/guide.md.
 */
object CountryGuide {
    const val CHECKED_ON = "2026-12-01"

    enum class Id(val title: String) {
        GLANCE("At a glance"), CUSTOMS("Local customs and etiquette"), TRANSPORT("Transport and getting around"),
        FOOD("Food and must try"), SAFETY("Safety and emergency numbers"), SCAMS("Common scams"),
        PHRASES("Useful phrases"), CONTACTS("Important contacts"), VISA("Visa and entry requirements"),
    }

    data class Section(val id: Id, val lines: List<String>, val source: String? = null, val links: List<Pair<String, String>> = emptyList())

    /** Written tips, from Wikivoyage (read on [CHECKED_ON]). Each list is only what that page says. */
    private class Tips(val customs: List<String> = emptyList(), val transport: List<String> = emptyList(), val food: List<String> = emptyList(),
                       val safety: List<String> = emptyList(), val scams: List<String> = emptyList(), val gov: String? = null)

    private val tips: Map<String, Tips> = mapOf(
        "jp" to Tips(
            customs = listOf("Take your shoes off before entering a private home, and often in traditional accommodation and temples.",
                "Never stand chopsticks upright in a bowl of rice, and do not pass food from chopsticks to chopsticks.",
                "Tipping is not customary. Pay at the counter when you leave.",
                "Do not criticise the chef or ask for changes, especially in fine dining."),
            transport = listOf("Trains are the most popular way to travel and are generally very punctual.",
                "Buy a transport IC card early in your trip: you tap on and off and the fare is worked out for you.",
                "The Japan Rail Pass covers JR services but now only pays off if you travel a lot. Check the maths first.",
                "On the Shinkansen (bullet train) you can reserve a seat."),
            food = listOf("Try fresh sashimi and crab in Hokkaido, and okonomiyaki and takoyaki in Osaka."),
            safety = listOf("Carry your passport at all times. Random checks happen.",
                "Drug laws are strict, and some common medicines (for example pseudoephedrine products) cannot be brought in.",
                "If you are by the sea and feel a strong earthquake, go to high ground at once without waiting for a warning."),
            scams = listOf("Fake monks may ask for money outside touristy temples. Donate only at the temple's own offering box or office.",
                "Some backstreet bars in areas such as Roppongi and Kabukicho have overcharged or drugged foreigners. Do not follow someone you just met into a bar."),
            gov = "japan",
        ),
        "th" to Tips(
            customs = listOf("Do not say or do anything that could seem disrespectful to the Royal Family.",
                "Women should not touch a monk.",
                "Dress neatly: personal appearance is a sign of respect.",
                "Tipping is not common, though it is now expected in many high-end hotels and tourist restaurants."),
            transport = listOf("Domestic flights can be cheap. Budget airline fares are best bought directly from the airline.",
                "Long-distance buses reach every sizeable city. Trains are slower and more often late, but described as safer."),
            food = listOf("Thai food is for sharing, with dishes in the middle of the table, eaten with a fork and spoon.",
                "Try green curry, som tam (papaya salad), larb (meat salad), sticky rice and pad Thai.",
                "Vegetarian: ask for no fish sauce (\"karunaa mai sai naam plaa\")."),
            safety = listOf("Tourist Police: 1155."),
            scams = listOf("A driver says a site is closed and offers to take you elsewhere. Check at the front gate yourself.",
                "Tuk-tuk drivers may demand far more than agreed. A metered taxi is usually cheaper for a foreigner.",
                "Well-dressed friendly strangers in tourist areas who steer you to a gem shop: the \"gem scam\".",
                "Do not buy sightseeing tours at the airport, and always get a receipt in airport duty-free shops.",
                "Vehicle rental: owners may keep the deposit by blaming you for old damage."),
            gov = "thailand",
        ),
        "in" to Tips(
            customs = listOf("Take your shoes off before entering temples, mosques and homes.",
                "Use your right hand to eat and to handle sacred objects. The left hand is seen as unclean.",
                "Avoid touching people's heads, and avoid touching people or objects with your feet.",
                "Outside the big cities avoid physical contact between unrelated men and women, and do not offer a handshake to the opposite sex first."),
            food = listOf("A thali is a full plate with dal, vegetables, raita and roti or rice.",
                "Southern meals are rice-based with sambar, rasam or avial, traditionally on a banana leaf.",
                "Hygiene can be an issue in some roadside dhabas. Try another if one does not look right."),
            safety = listOf("India is described as quite safe for foreigners apart from petty crime and theft. Women should take care alone at night.",
                "Check your government's advice before going to Jammu and Kashmir, Ladakh, north-eastern states or the Pakistan border area.",
                "Keep passport and cards in a money belt and only a few hours of cash in your wallet."),
            scams = listOf("Be ready to walk away from pressured \"donations\" at temples.",
                "A stranger who invites you to a relative's shop almost always means you pay far more.",
                "Agree the taxi fare before you get in, and count your change."),
            gov = "india",
        ),
        "fr" to Tips(
            customs = listOf("Say \"bonjour\" or \"bonsoir\" when you enter a shop or restaurant, before you ask for anything.",
                "Use \"Monsieur\" or \"Madame\", and \"vous\" unless you are invited to say \"tu\".",
                "Keep your voice down indoors, in museums and restaurants.",
                "Avoid politics, immigration and religion with people you do not know well."),
            transport = listOf("Most motorways are toll roads. Keep your entry ticket or you can be charged for the longest possible distance.",
                "Most cars are manual. Book an automatic early if you need one.",
                "Town centres are hard for cars. Public transport is often easier."),
            food = listOf("Regional classics: cassoulet (south-west), choucroute (Alsace), tartiflette (Savoie), boeuf bourguignon (Burgundy).",
                "A real bouillabaisse is expensive (at least 30 euros a head). Very cheap ones are likely poor.",
                "Eat where locals eat. Restaurants in tourist areas often serve ordinary food."),
            safety = listOf("Pickpocketing and bag snatching are common in busy places. Take the usual precautions.",
                "Carry an official ID. You may be asked for it, for example on public transport.",
                "Protests can turn violent. Avoid demonstration areas."),
            gov = "france",
        ),
        "it" to Tips(
            transport = listOf("Stamp most train tickets in the white validation box before boarding. Tickets with a set day and time do not need it.",
                "If you drive, watch for ZTL (limited traffic) zones: many tourists are fined about 100 euros for entering one by mistake.",
                "From 15 November to 15 April you must carry snow chains in your car by law.",
                "Buy local transport tickets before boarding."),
            gov = "italy",
        ),
        "es" to Tips(
            transport = listOf("Long-distance train tickets (mostly Renfe) must be bought ahead, and prices move like airline fares.",
                "Buses are the cheapest way to get around most of Spain. You can often take the next bus without booking.",
                "Autopistas have tolls. Autovias are generally free.",
                "Most taxi drivers do not speak English. Have your destination written in Spanish."),
            gov = "spain",
        ),
    )

    /** One time zone per country only. Countries with several zones are left out, so "time zone" is never a guess. */
    private val zone = mapOf(
        "in" to "Asia/Kolkata", "th" to "Asia/Bangkok", "jp" to "Asia/Tokyo", "vn" to "Asia/Ho_Chi_Minh", "sg" to "Asia/Singapore",
        "kr" to "Asia/Seoul", "my" to "Asia/Kuala_Lumpur", "ph" to "Asia/Manila", "hk" to "Asia/Hong_Kong", "tw" to "Asia/Taipei",
        "cn" to "Asia/Shanghai", "lk" to "Asia/Colombo", "pk" to "Asia/Karachi", "bd" to "Asia/Dhaka", "ae" to "Asia/Dubai",
        "sa" to "Asia/Riyadh", "tr" to "Europe/Istanbul", "gb" to "Europe/London", "ie" to "Europe/Dublin", "fr" to "Europe/Paris",
        "de" to "Europe/Berlin", "it" to "Europe/Rome", "nl" to "Europe/Amsterdam", "ch" to "Europe/Zurich", "gr" to "Europe/Athens",
        "eg" to "Africa/Cairo", "ke" to "Africa/Nairobi",
    )

    fun timeZoneText(iso: String, now: Instant = Instant.now()): String? {
        val id = zone[iso.lowercase()] ?: return null
        val z = ZoneId.of(id)
        val secs = z.rules.getOffset(now).totalSeconds
        val h = Math.abs(secs) / 3600; val m = Math.abs(secs) % 3600 / 60
        val off = "UTC" + (if (secs < 0) "-" else "+") + h + (if (m != 0) ":" + m.toString().padStart(2, '0') else "")
        return "$off (${id.substringAfter('/').replace('_', ' ')})"
    }

    /** The countries the picker offers: every country the app already carries essentials for. */
    fun countries(): List<String> = Essentials.byCountry.keys.toList()

    fun hasWrittenTips(iso: String) = tips.containsKey(iso.lowercase())

    private fun govLink(slug: String) = "https://www.gov.uk/foreign-travel-advice/$slug"

    fun sections(iso: String?, currency: String?, now: Instant = Instant.now()): List<Section> {
        val c = iso?.trim()?.lowercase().orEmpty()
        val e = Essentials.forCountry(c) ?: return emptyList()
        val t = tips[c]
        val wv = "Wikivoyage, read $CHECKED_ON (a community source, not an official one)"
        val out = ArrayList<Section>()

        val glance = ArrayList<String>()
        currency?.let { glance += "Currency: $it" }
        glance += "Plugs: type ${e.plugs}, ${e.volts}V, ${e.hz}Hz"
        glance += "Driving: on the ${e.drive.lowercase()}"
        glance += "Dialling code: ${e.dial}"
        timeZoneText(c, now)?.let { glance += "Time zone: $it" }
        out += Section(Id.GLANCE, glance, "Bundled in the app. Plug list may be incomplete.")

        val customs = ArrayList<String>()
        customs += "Tipping: ${e.tipping}"
        t?.customs?.let { customs += it }
        out += Section(Id.CUSTOMS, customs, if (t?.customs?.isNotEmpty() == true) wv else "Tipping: bundled in the app, ${if (c in Essentials.tippingChecked) "cross-checked ${Essentials.TIPPING_CHECKED_ON} against Wikipedia" else "not cross-checked"}")

        if (t?.transport?.isNotEmpty() == true) out += Section(Id.TRANSPORT, t.transport, wv)
        if (t?.food?.isNotEmpty() == true) out += Section(Id.FOOD, t.food, wv)

        val safety = ArrayList<String>()
        if (EmergencyData.isKnown(c)) EmergencyData.forCountry(c).forEach { safety += "${it.label}: ${it.number}" }
        t?.safety?.let { safety += it }
        if (safety.isNotEmpty()) out += Section(Id.SAFETY, safety, (if (t?.safety?.isNotEmpty() == true) "Tips: $wv. " else "") + "Numbers: bundled in the app. Confirm locally, numbers can change.")

        if (t?.scams?.isNotEmpty() == true) out += Section(Id.SCAMS, t.scams, wv)

        out += Section(Id.PHRASES, listOf("Ready-made phrases for food, getting around, hotel, shopping, health and emergencies. They work offline once the language pack is downloaded."))

        val links = ArrayList<Pair<String, String>>()
        t?.gov?.let { links += "UK government travel advice" to govLink(it) }
        links += Intel.officialLinks
        val contacts = ArrayList<String>()
        if (EmergencyData.isKnown(c)) contacts += "Emergency: ${EmergencyData.forCountry(c).first().number} (see Safety for all numbers)"
        contacts += "Your own embassy or consulate is the right contact for a lost passport. Save its number before you travel."
        out += Section(Id.CONTACTS, contacts, null, links)

        val visa = ArrayList<Pair<String, String>>()
        t?.gov?.let { visa += "Entry requirements (UK government)" to govLink(it) + "/entry-requirements" }
        out += Section(Id.VISA, listOf("Visa rules depend on your passport and change often, so this app does not list them. Check the official embassy or government site for the country before you travel."), null, visa)
        return out
    }
}
