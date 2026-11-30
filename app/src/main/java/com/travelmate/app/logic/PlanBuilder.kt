package com.travelmate.app.logic

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Builds the editable trip plan shown by the Planner from the user's preferences, on top of the bundled [TripPlanner] data.
 * [TripPlanner] itself is not changed (the iPhone shares its golden file). Preferences only choose WHICH of the existing stops to show
 * and add notes. Costs stay the bundled mid-range ESTIMATES: nothing is invented, and nothing is scaled by a made-up factor.
 */
object PlanBuilder {
    enum class Pace(val label: String) { RELAXED("Relaxed"), BALANCED("Balanced"), PACKED("Packed") }
    enum class Transport(val label: String, val by: String) { PUBLIC("Public transport", "public transport"), TAXI("Taxi", "taxi"), CAR("Rental car", "rental car") }
    enum class Food(val label: String) { VEG("Vegetarian"), JAIN("Jain"), INDIAN("Indian"), LOCAL("Local") }
    enum class Interest(val label: String, val cats: Set<TripPlanner.Category>) {
        SIGHTSEEING("Sightseeing", setOf(TripPlanner.Category.SIGHTS, TripPlanner.Category.CULTURE)),
        SHOPPING("Shopping", setOf(TripPlanner.Category.SHOPPING)),
        FOOD("Food", setOf(TripPlanner.Category.FOOD)),
        NATURE("Nature", setOf(TripPlanner.Category.NATURE)),
        NIGHTLIFE("Nightlife", setOf(TripPlanner.Category.FUN)),
        MEETINGS("Meetings", emptySet()),
    }
    val PURPOSES = listOf("Leisure", "Business", "Family")
    val STAYS = listOf("Budget", "Mid-range", "Luxury")

    data class Prefs(
        val country: String, val cities: List<String> = emptyList(), val start: LocalDate? = null, val end: LocalDate? = null, val days: Int = 5,
        val adults: Int = 1, val children: Int = 0, val purpose: String = PURPOSES[0], val budgetUsd: Double? = null, val budgetPerPerson: Boolean = false,
        val stay: String = STAYS[1], val food: Set<Food> = emptySet(), val pace: Pace = Pace.BALANCED, val interests: Set<Interest> = emptySet(),
        val transport: Transport = Transport.PUBLIC,
    ) {
        val travellers get() = (adults + children).coerceIn(1, 20)
        /** Days from the dates when both are set, else [days]. Always within the planner's limits. */
        val tripDays get() = (if (start != null && end != null && !end.isBefore(start)) java.time.temporal.ChronoUnit.DAYS.between(start, end).toInt() + 1 else days)
            .coerceIn(TripPlanner.MIN_DAYS, TripPlanner.MAX_DAYS)
    }

    data class Stop(val time: String, val text: String, val note: String = "", val own: Boolean = false)
    data class PlanDay(val title: String, val date: LocalDate?, val stops: List<Stop>, val costPerPersonUsd: Double, val getAround: String)
    data class Built(val prefs: Prefs, val title: String, val bestFor: String, val days: List<PlanDay>, val foodNotes: List<String>, val extras: List<String>, val tips: List<String>, val source: String)

    /** Stops per day: Relaxed drops the afternoon, Balanced shows morning, afternoon and evening, Packed adds one more thing from the bundled list. */
    fun build(p: Prefs): Built? {
        val it = TripPlanner.forCountry(p.country, p.tripDays) ?: return null
        val wanted = p.interests.flatMap { i -> i.cats }.toSet()
        // things to do from the bundled list, the ones matching the interests first; never the same one twice
        val things = TripPlanner.thingsToDo(p.country).sortedByDescending { t -> if (t.category in wanted) 1 else 0 }
        val usedThings = ArrayDeque(things)
        val days = it.days.mapIndexed { i, d ->
            val stops = ArrayList<Stop>()
            stops += Stop("Morning", d.morning)
            if (p.pace != Pace.RELAXED) stops += Stop("Afternoon", d.afternoon)
            stops += Stop("Evening", d.evening)
            // an extra is never something the plan already visits (checked against the whole plan's text)
            val extra = if (p.pace == Pace.PACKED) usedThings.firstOrNull { t -> it.days.none { x -> listOf(x.morning, x.afternoon, x.evening).any { s -> s.contains(t.name, ignoreCase = true) } } } else null
            if (extra != null) {
                val t = extra; usedThings.remove(t)
                stops += Stop("Extra", "Also consider: ${t.name} (${t.category.label}${if (t.costUsd > 0) ", about $${t.costUsd.toInt()}" else ", free or very cheap"}). ${t.note}")
            }
            PlanDay(d.title, p.start?.plusDays(i.toLong()), stops, d.cost.total, "Getting around: by ${p.transport.by}")
        }
        val tips = ArrayList(it.tips)
        val extras = usedThings.map { t -> "${t.name}: ${t.category.label}, " + (if (t.costUsd <= 0) "free or very cheap" else "about $${t.costUsd.toInt()}") + ". ${t.note}" }
        return Built(p, it.title, it.bestFor, days, foodNotes(p), extras, tips, it.source + " Last checked ${it.lastChecked}.")
    }

    /** Short notes from the food choices. Only things that are generally true or come from the bundled lists. */
    fun foodNotes(p: Prefs): List<String> {
        val out = ArrayList<String>()
        if (Food.VEG in p.food) out += "Vegetarian: learn to say \"I am vegetarian\" (Translate > Phrases > Food). Ask what a dish is cooked with, stock and sauces may contain meat or fish."
        if (Food.JAIN in p.food) out += "Jain: ask for no onion, garlic or root vegetables and say so when you order. Few places outside India know the rules, so confirm every dish."
        if (Food.INDIAN in p.food) out += "Indian food: use Nearby > Indian food to find restaurants around you."
        if (Food.LOCAL in p.food) {
            val f = TripPlanner.thingsToDo(p.country).filter { it.category == TripPlanner.Category.FOOD }
            out += if (f.isEmpty()) "Local food: ask your hotel for a busy local place." else "Local food to try: " + f.joinToString("; ") { it.name }
        }
        return out
    }

    /** Estimated total for the whole group, built from the bundled costs. Children are counted like adults (the tables have no child prices). */
    fun estimate(b: Built): TripPlanner.Estimate? {
        val it = TripPlanner.forCountry(b.prefs.country, b.prefs.tripDays) ?: return null
        return TripPlanner.totalEstimate(it, b.prefs.travellers)
    }

    /** "within" / "above" the user's budget, or null when no budget was given. */
    fun budgetCheck(totalUsd: Double, p: Prefs): String? {
        val limit = p.budgetUsd ?: return null
        val cap = if (p.budgetPerPerson) limit * p.travellers else limit
        return if (totalUsd <= cap) "The estimate is within your budget of $${cap.toInt()}." else "The estimate is about $${(totalUsd - cap).toInt()} above your budget of $${cap.toInt()}."
    }

    // ---------------------------------------------------------------- editing (pure, so it is tested)
    fun removeStop(d: PlanDay, i: Int) = if (i in d.stops.indices) d.copy(stops = d.stops.filterIndexed { n, _ -> n != i }) else d
    fun moveStop(d: PlanDay, i: Int, by: Int): PlanDay {
        val j = i + by
        if (i !in d.stops.indices || j !in d.stops.indices) return d
        val l = d.stops.toMutableList(); val s = l.removeAt(i); l.add(j, s); return d.copy(stops = l)
    }
    fun setNote(d: PlanDay, i: Int, note: String) = if (i in d.stops.indices) d.copy(stops = d.stops.mapIndexed { n, s -> if (n == i) s.copy(note = note.trim()) else s }) else d
    fun addStop(d: PlanDay, text: String): PlanDay = if (text.isBlank()) d else d.copy(stops = d.stops + Stop("Added", text.trim(), own = true))

    // ---------------------------------------------------------------- output
    private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)

    /** The plan with the user's edits, as sections for the PDF and as text for "Save offline". */
    fun sections(b: Built, days: List<PlanDay>, countryName: String, usd: (Double) -> String): List<TripSheet.Section> {
        val p = b.prefs
        val out = ArrayList<TripSheet.Section>()
        val head = ArrayList<String>()
        head += "$countryName" + if (p.cities.isNotEmpty()) ": ${p.cities.joinToString(", ")}" else ""
        if (p.start != null && p.end != null) head += "${p.start.format(dateFmt)} to ${p.end.format(dateFmt)} (${days.size} days)" else head += "${days.size} days"
        head += "${p.adults} adult${if (p.adults != 1) "s" else ""}" + if (p.children > 0) ", ${p.children} child${if (p.children != 1) "ren" else ""}" else ""
        head += "Purpose: ${p.purpose}. Pace: ${p.pace.label}. Transport: ${p.transport.label}. Stay: ${p.stay}."
        head += "Built-in route: ${b.title}"
        out += TripSheet.Section("Trip", head)
        days.forEachIndexed { i, d ->
            val lines = ArrayList<String>()
            d.stops.forEach { s ->
                lines += "${s.time}: ${s.text}"
                if (s.note.isNotBlank()) lines += "   Note: ${s.note}"
            }
            lines += d.getAround
            lines += "Estimate: about ${usd(d.costPerPersonUsd)} per person"
            out += TripSheet.Section("Day ${i + 1}: ${d.title}" + (d.date?.let { " (${it.format(dateFmt)})" } ?: ""), lines)
        }
        estimate(b)?.let { e ->
            val l = arrayListOf("ESTIMATED total for ${p.travellers}: ${usd(e.totalUsd)}",
                "Stay ${usd(e.byGroup.stay)}, food ${usd(e.byGroup.food)}, transport ${usd(e.byGroup.transport)}, activities ${usd(e.byGroup.activities)}")
            budgetCheck(e.totalUsd, p)?.let { l += it }
            l += "These are rough mid-range estimates. Flights are not included. Confirm prices before you pay."
            out += TripSheet.Section("Estimated expenses", l)
        }
        if (b.foodNotes.isNotEmpty()) out += TripSheet.Section("Food", b.foodNotes)
        if (b.tips.isNotEmpty()) out += TripSheet.Section("Tips", b.tips)
        out += TripSheet.Section("Source", listOf(b.source))
        return out
    }

    fun text(b: Built, days: List<PlanDay>, countryName: String, usd: (Double) -> String): String =
        sections(b, days, countryName, usd).joinToString("\n\n") { s -> s.title + "\n" + s.lines.joinToString("\n") }
}
