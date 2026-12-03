package com.travelmate.app.compare.parsers

import com.travelmate.app.compare.parsers.Txt.num
import com.travelmate.app.compare.parsers.Txt.rupees

/** Hotel page text (lines) -> rows (price per night, taxes included where the page shows them). Ports of the COMPARE project's hotel source files, checked on real page text. */
object HotelParsers {
    const val OYO = "OYO"
    const val OYO_MEMBER = "OYO (member price)"
    const val FAB = "FabHotels"
    const val TREEBO = "Treebo"
    const val BOOKING = "Booking.com"
    const val AIRBNB = "Airbnb"
    const val GOOGLE_HOTELS = "Google Hotels"

    private val RUPEE_NUM = Regex("^₹\\s?\\d[\\d,]*$")

    /**
     * OYO. A card ends at its `Book Now` line: `OYO-Serviced | name | area | 4.6 | (239 Ratings) | · | Excellent | ... | WIZARD MEMBER | ₹1998 | ₹11671 | 80% off | + ₹290 taxes & fees · per room per night | View Details | Book Now`.
     * The name is the line after the `OYO-Serviced` tag. Per night = price + taxes. Ratings are out of 5.
     */
    fun oyo(lines: List<String>): List<HotelRow> {
        val out = ArrayList<HotelRow>()
        var prev = -1
        lines.forEachIndexed { e, l ->
            if (l != "Book Now") return@forEachIndexed
            val block = lines.subList(prev + 1, e)
            prev = e
            val rated = block.indexOfFirst { Regex("^\\d(\\.\\d)?$").matches(it) }
            val tag = block.indexOfFirst { Regex("^(OYO-Serviced|Partner|OYO Partner)$", RegexOption.IGNORE_CASE).matches(it) }
            val name = if (tag >= 0) block.getOrElse(tag + 1) { "" } else if (rated >= 2) block[rated - 2] else ""
            // the first card's block also holds the page's price slider (₹1258 ... ₹107344): only amounts after the card's own tag count
            val priceIdx = block.withIndex().indexOfFirst { (i, x) -> i > maxOf(tag, -1) && RUPEE_NUM.matches(x) }
            if (name.isBlank() || priceIdx < 0) return@forEachIndexed
            val price = num(block[priceIdx])
            val tax = block.mapNotNull { Regex("^\\+\\s?₹\\s?([\\d,]+)\\s+taxes", RegexOption.IGNORE_CASE).find(it) }.firstOrNull()
            val perNight = price + (tax?.let { num(it.groupValues[1]) } ?: 0)
            val area = if (tag >= 0) block.getOrElse(tag + 2) { "" } else ""
            out += HotelRow(if ("WIZARD MEMBER" in block) OYO_MEMBER else OYO, name.trim(), if (rated >= 0) block[rated] else "", 5, rupees(perNight), perNight,
                area = area.takeIf { !Regex("^\\d").containsMatchIn(it) } ?: "")
        }
        return out
    }

    /**
     * FabHotels. A card ends at `Select rooms`: `name | area | •97.6 km from city center | ... | 3.9 | /5 | 1949 ratings | ... | 40% off | 1 night, 2 guests | ₹4,417 | ₹2,518 | + | ₹302 | Taxes and fees | Select rooms`.
     * First amount struck through (when discounted), the last one before `+` is charged, taxes follow `+`. A `Sold out!` card has no button and is not read.
     */
    fun fabHotels(lines: List<String>): List<HotelRow> {
        val out = ArrayList<HotelRow>()
        var prev = -1
        lines.forEachIndexed { e, l ->
            if (l != "Select rooms") return@forEachIndexed
            val block = lines.subList(prev + 1, e)
            prev = e
            val night = block.indexOfFirst { Regex("^\\d+ nights?, \\d+ guests?$", RegexOption.IGNORE_CASE).matches(it) }
            if (night < 0) return@forEachIndexed
            // the card of this button is the LAST distance line before the price (a sold-out card above it has no button of its own)
            val dist = block.subList(0, night).indexOfLast { Regex("^•\\s?[\\d.]+\\s?km from", RegexOption.IGNORE_CASE).containsMatchIn(it) }
            if (dist < 2) return@forEachIndexed
            val plus = block.subList(night, block.size).indexOf("+").let { if (it < 0) -1 else it + night }
            val upTo = if (plus > 0) plus else block.size
            val amounts = block.subList(night + 1, upTo).filter { RUPEE_NUM.matches(it) }.map { num(it) }
            if (amounts.isEmpty()) return@forEachIndexed
            val price = amounts.last()
            val taxes = if (plus > 0 && RUPEE_NUM.matches(block.getOrElse(plus + 1) { "" })) num(block[plus + 1]) else 0
            val slash = block.subList(0, night).lastIndexOf("/5")
            val perNight = price + taxes
            out += HotelRow(FAB, block[dist - 2].trim(), if (slash > 0) block[slash - 1] else "", 5, rupees(perNight), perNight, area = block[dist - 1].trim())
        }
        return out
    }

    /**
     * Treebo. A card (the `Incl. tax for 3 nights` line marks it): `name | area | 4.7 ✭ | 428 Ratings | COUPLE FRIENDLY | ₹10,938 | 68% off ₹34,681 | Incl. tax for 3 nights`.
     * The price is the TOTAL for the stay, so it is divided by the nights. The list stops at the "Hotels in X:" text block (the cards after it are other places).
     */
    fun treebo(allLines: List<String>): List<HotelRow> {
        var lines = allLines
        val stop = lines.withIndex().indexOfFirst { (i, x) -> i > 15 && Regex("^(Hotels in .+: |Nearby Getaways$|NEARBY CITIES$|POPULAR CITIES$)", RegexOption.IGNORE_CASE).containsMatchIn(x) }
        if (stop > 0) lines = lines.subList(0, stop)
        val out = ArrayList<HotelRow>()
        lines.forEachIndexed { e, l ->
            val m = Regex("^Incl\\. tax for (\\d+) nights?$", RegexOption.IGNORE_CASE).find(l) ?: return@forEachIndexed
            val nights = m.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: 1
            val back = lines.subList(maxOf(0, e - 9), e)
            var priceIdx = -1; var ratedIdx = -1
            back.forEachIndexed { i, x ->
                if (RUPEE_NUM.matches(x)) priceIdx = i
                if (Regex("^\\d(\\.\\d)?\\s?✭$").matches(x)) ratedIdx = i
            }
            if (priceIdx < 0 || ratedIdx < 2) return@forEachIndexed
            val total = num(back[priceIdx])
            val perNight = Math.round(total.toDouble() / nights).toInt()
            out += HotelRow(TREEBO, back[ratedIdx - 2].trim(), back[ratedIdx].replace(Regex("\\s?✭"), ""), 5, rupees(perNight), perNight, total, nights, area = back[ratedIdx - 1].trim())
        }
        return out
    }

    /**
     * Booking.com. A card ends at `See availability`: `Hotel name | Opens in new window | CalanguteShow on map | Scored 8.6 | 8.6 | ... | 3 nights, 2 adults | ₹ 24,480 | Price ₹ 24,480 | +₹ 4,406 taxes and charges`.
     * A discounted card has `Original price ₹ 608. Current price ₹ 535.`. The price is for the whole stay: per night = (price + taxes) / nights.
     */
    fun bookingHotels(lines: List<String>): List<HotelRow> {
        val out = ArrayList<HotelRow>()
        var prev = -1
        lines.forEachIndexed { e, l ->
            if (l != "See availability") return@forEachIndexed
            val block = lines.subList(prev + 1, e)
            prev = e
            val o = block.indexOfLast { it == "Opens in new window" }
            if (o < 1) return@forEachIndexed
            fun find(re: String) = block.mapNotNull { Regex(re).find(it) }.firstOrNull()
            val scored = find("^Scored ([\\d.]+)$")
            val nightsM = find("^(\\d+) nights?, (\\d+) adults?")
            val cur = find("Current price ₹\\s?([\\d,]+)") ?: find("^Price ₹\\s?([\\d,]+)")
            val tax = find("^\\+₹\\s?([\\d,]+) taxes")
            if (cur == null || nightsM == null) return@forEachIndexed
            val nights = nightsM.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: 1
            val total = num(cur.groupValues[1]) + (tax?.let { num(it.groupValues[1]) } ?: 0)
            val perNight = Math.round(total.toDouble() / nights).toInt()
            val area = block.getOrElse(o + 1) { "" }.substringBefore("Show on map").trim().takeIf { !Regex("^(Scored|New to)").containsMatchIn(it) } ?: ""
            out += HotelRow(BOOKING, block[o - 1].trim(), scored?.groupValues?.get(1) ?: "", 10, rupees(perNight), perNight, total, nights, area = area)
        }
        return out
    }

    /**
     * Airbnb: homes, not hotels (type "home"). A card holds `Flat in Calangute | 4.92 out of 5 average rating, 50 reviews | ... | ₹9,600 for 3 nights, originally ... | for 3 nights`.
     * The page puts a `Photo 1 of N` line at the start (or the end) of every card, so the text between two of them is one card. Per night = total / nights.
     * When no card text was loaded yet, the summary lines `Flat in Calangute, ₹9,600` are read instead (no rating then).
     */
    fun airbnb(lines: List<String>, nights: Int = 0): List<HotelRow> {
        val photo = Regex("^Photo 1 of \\d+$")
        val out = ArrayList<HotelRow>()
        val marks = lines.indices.filter { photo.matches(lines[it]) }
        val bounds = (listOf(-1) + marks + listOf(lines.size)).distinct()
        for (b in 0 until bounds.size - 1) {
            val block = lines.subList(bounds[b] + 1, bounds[b + 1])
            fun find(re: String) = block.mapNotNull { Regex(re).find(it) }.firstOrNull()
            val total = find("^₹\\s?([\\d,]+) for (\\d+) nights?") ?: continue
            val rated = block.indexOfFirst { it.contains("out of 5 average rating") }
            val typeLine = block.firstOrNull { Regex("^.+ in .+$").matches(it) && !Regex("rating|bedroom|bed\\b|bath").containsMatchIn(it) && !it.contains("₹") }
            val title = if (rated >= 0) block.getOrElse(rated + 2) { "" } else ""
            val name = (if (title.isNotBlank() && !Regex("^\\d").containsMatchIn(title)) title else (typeLine ?: "")).trim()
            if (name.isBlank()) continue
            val n = total.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: 1
            val perNight = Math.round(num(total.groupValues[1]).toDouble() / n).toInt()
            val rating = find("^([\\d.]+) out of 5 average rating")
            out += HotelRow(AIRBNB, if (typeLine != null && title.isNotBlank() && typeLine != name) "$name ($typeLine)" else name, rating?.groupValues?.get(1) ?: "", 5, rupees(perNight), perNight,
                num(total.groupValues[1]), n, type = "home", area = typeLine?.substringAfter(" in ", "") ?: "")
        }
        if (out.isEmpty() && nights > 0) {
            for (l in lines) {
                val m = Regex("^(.+ in .+), ₹\\s?([\\d,]+)$").find(l) ?: continue
                val total = num(m.groupValues[2])
                val perNight = Math.round(total.toDouble() / nights).toInt()
                out += HotelRow(AIRBNB, m.groupValues[1].trim(), "", 5, rupees(perNight), perNight, total, nights, type = "home", area = m.groupValues[1].substringAfter(" in ", ""))
            }
        }
        return Txt.uniqueBy(out) { "${it.name}|${it.priceNum}" }
    }

    private val GH_RATING = Regex("^\\d(\\.\\d)?$")
    private val GH_COUNT = Regex("^\\(\\d[\\d.,]*K?\\)$")
    private val GH_STARS = Regex("(\\d)-star hotel")

    /**
     * Google Hotels (best effort). Main list card: `Falcon Resorts Goa by Dia Hotels | GREAT DEAL | ₹2,560 | 4.1 | (896) | ... | 3-star hotel | ... | View prices`: name, optional
     * GREAT DEAL tag, a rupee amount (the nightly price Google shows; taxes not stated), rating out of 5, review count. The sponsored block at the top (`4.1/5` with a booking-site
     * line) is advertising and is not read. Only rupee amounts are ever read: a page in dollars gives no rows.
     */
    fun googleHotels(lines: List<String>): List<HotelRow> {
        val out = ArrayList<HotelRow>()
        for (i in 1 until lines.size - 2) {
            if (!RUPEE_NUM.matches(lines[i]) || !GH_RATING.matches(lines[i + 1]) || !GH_COUNT.matches(lines[i + 2])) continue
            var n = i - 1
            if (lines[n] == "GREAT DEAL" && n > 0) n--
            val name = lines[n].trim()
            if (name.isBlank() || name == "GREAT DEAL" || name.startsWith("₹")) continue
            val end = minOf(lines.size, i + 40)
            var j = i + 3; var view = -1
            while (j < end) { if (lines[j] == "View prices") { view = j; break }; if (RUPEE_NUM.matches(lines[j]) && j + 1 < lines.size && GH_RATING.matches(lines[j + 1])) break; j++ }
            if (view < 0) continue
            val price = num(lines[i])
            val stars = lines.subList(i + 3, view).firstNotNullOfOrNull { GH_STARS.find(it)?.groupValues?.get(1)?.toInt() } ?: 0
            out += HotelRow(GOOGLE_HOTELS, name, lines[i + 1], 5, rupees(price), price, stars = stars)
        }
        return Txt.uniqueBy(out) { "${it.name}|${it.priceNum}" }
    }
}
