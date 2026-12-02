package com.travelmate.app.data

import android.content.Context
import com.travelmate.app.logic.compare.CompareData
import com.travelmate.app.logic.compare.CompareLinks
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareQuery
import com.travelmate.app.logic.compare.ComparePrefill
import com.travelmate.app.logic.compare.CompareSite

/**
 * The last 5 searches of the Flights and hotels page, newest first. Kept in the settings file `tm_compare` (key `recent`): in the encrypted
 * backup, erased with the real data. The decoy PIN gets an empty in-memory copy, so the decoy never shows or writes a real search.
 */
class CompareStore(private val kv: KeyValue) {
    constructor(ctx: Context, decoy: Boolean = false) : this(if (decoy) MemoryKeyValue() else PrefsKeyValue(ctx, PREFS))

    private val lock = Any()

    fun recent(): List<CompareQuery> = synchronized(lock) { CompareQuery.listFromJson(kv.get(K)).take(ComparePrefill.HISTORY_MAX) }

    /** Remembers a search that was opened (newest first, the same search is not listed twice, at most 5). */
    fun add(q: CompareQuery) = synchronized(lock) { kv.put(K, CompareQuery.listToJson(ComparePrefill.addHistory(CompareQuery.listFromJson(kv.get(K)), q))) }

    fun last(kind: CompareKind): CompareQuery? = recent().firstOrNull { it.kind == kind }

    fun clear() = synchronized(lock) { kv.put(K, null) }

    companion object {
        const val PREFS = "tm_compare"
        const val K = "recent"

        @Volatile private var cached: CompareData? = null
        @Volatile private var cachedSites: Map<CompareKind, List<CompareSite>>? = null

        /** The airport, city and place lists from assets/compare (read once, about 100 KB). Call off the main thread the first time. */
        fun data(ctx: Context): CompareData = cached ?: synchronized(this) {
            cached ?: ctx.applicationContext.assets.let { a ->
                fun t(n: String) = a.open("compare/$n").bufferedReader(Charsets.UTF_8).use { it.readText() }
                CompareData.fromJson(t("airports.json"), t("cities.json"), t("places.json"))
            }.also { cached = it }
        }

        /** The websites of assets/compare/sites.json. */
        fun sites(ctx: Context): Map<CompareKind, List<CompareSite>> = cachedSites ?: synchronized(this) {
            cachedSites ?: CompareLinks.parseSites(ctx.applicationContext.assets.open("compare/sites.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
                .also { cachedSites = it }
        }
    }
}
