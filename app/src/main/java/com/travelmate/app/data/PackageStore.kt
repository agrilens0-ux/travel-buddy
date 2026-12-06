package com.travelmate.app.data

import android.content.Context
import com.travelmate.app.logic.FreeUp
import com.travelmate.app.logic.TripPackage
import com.travelmate.app.logic.WayBack

/**
 * What each trip's "Get ready" downloaded (see [TripPackage]). Own small settings file; erased by Erase all data; NOT in the backup
 * (the downloads themselves are not in the backup either, so a restored phone starts with no record and nothing is ever offered for deletion by mistake).
 */
class PackageStore(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val lock = Any()

    fun all(): List<TripPackage> = synchronized(lock) { TripPackage.listFromJson(p.getString("list", null)) }
    fun get(tripId: String): TripPackage? = all().firstOrNull { it.tripId == tripId }

    /** Adds to the record of a trip (what was just downloaded), keeping what an earlier run recorded. */
    fun record(add: TripPackage) = synchronized(lock) {
        val l = all().toMutableList()
        val i = l.indexOfFirst { it.tripId == add.tripId }
        if (i >= 0) l[i] = l[i].merge(add) else l += add
        p.edit().putString("list", TripPackage.listToJson(l)).apply()
    }

    fun remove(tripId: String) = synchronized(lock) {
        p.edit().putString("list", TripPackage.listToJson(all().filter { it.tripId != tripId })).apply()
    }

    /** The world overview map is shared by every trip: this only says it was saved by Get ready (it is never offered for deletion). */
    var worldSaved: Boolean
        get() = p.getBoolean("world", false)
        set(v) { p.edit().putBoolean("world", v).apply() }

    companion object { const val FILE = "tm_packages" }
}

/** The free-up suggestion's memory per trip: "Later" (7 days), dismissed, and the one generic notification already sent. */
class FreeUpStore(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun state(tripId: String) = FreeUp.State(p.getLong("later_$tripId", 0L), p.getBoolean("done_$tripId", false), p.getBoolean("notified_$tripId", false))
    fun later(tripId: String, todayEpochDay: Long) { p.edit().putLong("later_$tripId", FreeUp.laterUntil(todayEpochDay)).apply() }
    fun dismiss(tripId: String) { p.edit().putBoolean("done_$tripId", true).apply() }
    fun notified(tripId: String) { p.edit().putBoolean("notified_$tripId", true).apply() }
    companion object { const val FILE = "tm_freeup" }
}

/** The one Way back choice: how far from the hotel (offline) before it offers the way back. 0 = off. */
object WayBackPrefs {
    const val FILE = "tm_wayback"
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    fun km(ctx: Context): Int = p(ctx).getInt("km", WayBack.DEFAULT_KM).let { if (WayBack.valid(it)) it else WayBack.DEFAULT_KM }
    fun setKm(ctx: Context, km: Int) { if (WayBack.valid(km)) p(ctx).edit().putInt("km", km).apply() }
}
