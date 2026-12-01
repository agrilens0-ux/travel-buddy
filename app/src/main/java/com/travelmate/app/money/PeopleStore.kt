package com.travelmate.app.money

import android.content.Context
import com.travelmate.app.logic.GroupBridge
import com.travelmate.app.logic.People

/** The saved names for "Paid by" / "Shared by", and which personal expenses were sent to which group. Settings that travel inside the backup. */
class PeopleStore(context: Context, decoy: Boolean = false) {
    private val prefs = context.applicationContext.getSharedPreferences(if (decoy) "tm_people_decoy" else "tm_people", Context.MODE_PRIVATE)
    private val linkPrefs = context.applicationContext.getSharedPreferences(if (decoy) "tm_gxlinks_decoy" else "tm_gxlinks", Context.MODE_PRIVATE)

    var names: List<String>
        get() = People.decode(prefs.getString("names", ""))
        set(v) { prefs.edit().putString("names", People.encode(v)).apply() }

    /** Saves a new name and returns its spelling (an existing spelling wins), or null if blank. */
    fun add(raw: String): String? {
        val n = People.canonical(raw, People.known(names)) ?: return null
        names = People.add(names, n)
        return n
    }

    var links: List<GroupBridge.Link>
        get() = GroupBridge.decode(linkPrefs.getString("links", ""))
        set(v) { linkPrefs.edit().putString("links", GroupBridge.encode(v)).apply() }
}
