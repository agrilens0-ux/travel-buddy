package com.travelmate.app.compare

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.logic.compare.CompareQuery
import java.time.LocalDate

/**
 * DEBUG BUILDS ONLY (src/debug): starts a live search from adb so a parser can be checked on the emulator without driving the screens.
 * adb shell am broadcast -n <id>/com.travelmate.app.compare.DebugCompareReceiver -a com.travelmate.app.DEBUG_COMPARE --es kind flights --es from BOM --es to DEL --es dep 2026-12-23 [--es only ed,ct]
 * Hotels: --es kind hotels --es dest Goa --es destFull "Goa, India" --es in 2026-12-23 --es out 2026-12-26
 * The page text of every read is saved by SearchManager as files/compare_live/debug_<id>.txt; progress goes to logcat tag CompareLive.
 */
class DebugCompareReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val sm = SearchManager.ensure(ctx)
        sm.settings.setConsented(true); sm.settings.setMobileDataAllowed(true)
        val only = i.getStringExtra("only")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        LiveSources.ALL.forEach { sm.settings.setEnabled(it, only == null || it.id in only) }
        val hotels = i.getStringExtra("kind") == "hotels"
        val q = if (hotels) CompareQuery(CompareKind.HOTELS, adults = 2, destination = i.getStringExtra("dest") ?: "Goa", destinationFull = i.getStringExtra("destFull") ?: "",
            checkIn = LocalDate.parse(i.getStringExtra("in")), checkOut = LocalDate.parse(i.getStringExtra("out")))
        else CompareQuery(CompareKind.FLIGHTS, i.getStringExtra("from") ?: "BOM", i.getStringExtra("to") ?: "DEL", "IN", i.getStringExtra("tcc") ?: "IN", LocalDate.parse(i.getStringExtra("dep")))
        val r = sm.start(ctx, q, decoy = false, force = true)
        Log.i("CompareLive", "DEBUG start -> $r")
    }
}
