package com.travelmate.app.logic

import com.travelmate.app.data.Place
import java.util.Locale

/**
 * The small pieces of logic behind the Home dashboard, kept free of Android so they can be tested:
 * the countdown to the next plan, the "Around you now" picks, the "Ready to go" checklist and short distance text.
 */
object HomePlan {
    /** "In 25 min", "In 3 h 10 min", "Today", "Tomorrow", "In 5 days"; "Now" within 30 minutes either side. */
    fun countdown(minutes: Long, daysAway: Long): String = when {
        minutes in -30..4 -> "Starting now"
        minutes < -30 -> "Started"
        minutes < 60 -> "In $minutes min"
        minutes < 24 * 60 && daysAway <= 0 -> "In ${minutes / 60} h ${minutes % 60} min"
        daysAway <= 0 -> "Today"
        daysAway == 1L -> "Tomorrow"
        else -> "In $daysAway days"
    }

    /** "80 m", "1.2 km". */
    fun distance(m: Double): String = when {
        m < 950 -> "${((m / 10).toInt() * 10).coerceAtLeast(10)} m"
        m < 10_000 -> String.format(Locale.US, "%.1f km", m / 1000.0)
        else -> "${(m / 1000).toInt()} km"
    }

    /** The categories "Around you now" tries, in the order they are most needed. */
    val aroundOrder = listOf("FOOD", "ATM", "PHARMACY", "TRANSPORT", "HOSPITAL", "POLICE")

    data class Near(val place: Place, val meters: Double)

    /**
     * 3 to 5 suggestions from places already saved on the phone: the nearest place of each useful kind, nearest first. [distanceOf]
     * measures from where you are (or your hotel). Nothing is fetched. Fewer than [min] kinds still gives what exists.
     */
    fun around(places: List<Place>, distanceOf: (Place) -> Double, max: Int = 5): List<Near> =
        aroundOrder.mapNotNull { c -> places.filter { it.category == c }.minByOrNull(distanceOf)?.let { Near(it, distanceOf(it)) } }
            .sortedBy { it.meters }.take(max.coerceIn(1, 5))

    /** One line of the checklist. [fixGroup]/[fixSub] open the page where the fix is; [fixLabel] is the button text. */
    data class ReadyItem(val key: String, val ok: Boolean, val text: String, val fixLabel: String? = null, val fixGroup: String? = null, val fixSub: String? = null, val fixArg: String? = null)

    data class ReadyInput(
        val mapAreas: Int, val hotelSaved: Boolean, val missingLanguageName: String?, val contacts: Int,
        val soonestDocTitle: String?, val soonestDocDaysLeft: Long?, val spentToday: Double, val dailyLimit: Double, val budget: Double, val spentTotal: Double, val home: String,
        val ratesAgeDays: Long? = null,
    )

    /** The actionable checklist: each problem comes with a one-tap fix. Items that are fine say so briefly. */
    fun ready(i: ReadyInput): List<ReadyItem> = buildList {
        add(if (i.mapAreas > 0) ReadyItem("maps", true, "Map saved for offline use")
            else ReadyItem("maps", false, "No offline map saved", "Save this area for offline", "Explore", "Maps"))
        add(if (i.missingLanguageName == null) ReadyItem("lang", true, "Language pack on the phone")
            else ReadyItem("lang", false, "${i.missingLanguageName} pack not downloaded", "Download ${i.missingLanguageName} pack", "More", "Languages"))
        add(if (i.hotelSaved) ReadyItem("hotel", true, "Hotel saved for Take me back")
            else ReadyItem("hotel", false, "Hotel not saved", "Save my hotel", "Trip", "Back"))
        add(if (i.contacts > 0) ReadyItem("contact", true, "Emergency contact set")
            else ReadyItem("contact", false, "No emergency contact", "Add a contact", "More", "Safety"))
        val d = i.soonestDocDaysLeft
        add(when {
            i.soonestDocTitle == null || d == null -> ReadyItem("docs", true, "No document is about to expire")
            d <= 0 -> ReadyItem("docs", false, "${i.soonestDocTitle} has expired", "Open documents", "Trip", "Docs")
            d <= 90 -> ReadyItem("docs", false, "${i.soonestDocTitle} expires in $d days", "Open documents", "Trip", "Docs")
            else -> ReadyItem("docs", true, "Documents are valid")
        })
        add(spending(i))
    }

    /** Today's spending against the daily allowance, else the trip total against the budget, else just today's total. */
    fun spending(i: ReadyInput): ReadyItem {
        fun m(v: Double) = CurrencyLogic.format(v, i.home) + " " + i.home
        return when {
            i.dailyLimit > 0 -> if (i.spentToday > i.dailyLimit)
                ReadyItem("spend", false, "Today ${m(i.spentToday)}, over your ${m(i.dailyLimit)} daily limit", "See expenses", "Money", "Expenses")
            else ReadyItem("spend", true, "Today ${m(i.spentToday)} of ${m(i.dailyLimit)}")
            i.budget > 0 -> if (i.spentTotal > i.budget)
                ReadyItem("spend", false, "Spent ${m(i.spentTotal)}, over your budget of ${m(i.budget)}", "See expenses", "Money", "Expenses")
            else ReadyItem("spend", true, "Spent ${m(i.spentTotal)} of ${m(i.budget)} budget; today ${m(i.spentToday)}")
            else -> ReadyItem("spend", true, if (i.spentToday > 0) "Spent today: ${m(i.spentToday)}" else "Nothing spent today")
        }
    }

    /** Problems first (so the one-tap fixes are on top), then the things that are fine. */
    fun sorted(items: List<ReadyItem>): List<ReadyItem> = items.sortedBy { it.ok }
}
