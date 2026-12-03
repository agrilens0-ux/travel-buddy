package com.travelmate.app.compare

import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareLink
import com.travelmate.app.logic.compare.CompareQuery

/**
 * Sites that a person can unlock once (see [UnlockStore]) and that the hidden reader can then read: their [LiveSource] entries, search addresses
 * and the address the visible unlock browser opens. Kept apart from [LiveSources] so the two lists change independently. A site only gets a
 * source here after its page text was really read in a test (see docs/COMPARE-LIVE.md, "One-time unlock"); the others can still be unlocked
 * and opened but are not read.
 */
object UnlockSources {
    /** Sources that are read after an unlock. Off by default: a site nobody unlocked is never asked (it would only show a robot check). */
    val KAYAK = LiveSource("kayak", com.travelmate.app.compare.parsers.UnlockParsers.KAYAK, CompareKind.FLIGHTS, true, "Kayak", 3, mb = 7.1, about = "Many airlines. Needs a one-time unlock when it shows a robot check")
    val MOMONDO = LiveSource("momondo", com.travelmate.app.compare.parsers.UnlockParsers.MOMONDO, CompareKind.FLIGHTS, false, "Momondo", 3, mb = 6.7, about = "Same company as Kayak, so off unless you switch it on. Needs a one-time unlock when it shows a robot check")
    val ALL: List<LiveSource> = listOf(KAYAK, MOMONDO)

    fun byId(id: String): LiveSource? = ALL.firstOrNull { it.id == id }

    /** The search address of [src] for [q] (same style as [LiveSources.url]). */
    fun url(src: LiveSource, q: CompareQuery): String = when (src.id) {
        "kayak" -> "https://www.kayak.co.in/flights/${q.from}-${q.to}/${q.depart}?sort=price_a"
        "momondo" -> "https://www.momondo.in/flight-search/${q.from}-${q.to}/${q.depart}/1adults?sort=price_a"
        else -> error("unknown source ${src.id}")
    }

    /** What the visible browser opens: the reader's address, else the page's own link for the site, else the site's home page. */
    fun unlockUrl(site: UnlockSite, q: CompareQuery, links: List<CompareLink>): String {
        val src = LiveSources.byId(site.id)
        if (src != null && src.kind == q.kind) runCatching { return LiveSources.url(src, q) }
        val names = if (q.kind == CompareKind.HOTELS) listOf("${site.name} Hotels", site.name) else listOf(site.name)
        for (n in names) links.firstOrNull { it.name == n }?.let { return it.url }
        return site.home
    }
}
