package com.travelmate.app.data

import android.content.Context
import com.travelmate.app.logic.PlanExtra
import com.travelmate.app.logic.PlanLogic

/**
 * The extra facts about Plan items (type, end time, reminders, booking, attachments, status, repeat, time zone), keyed by the event id.
 * Kept in the settings file `tm_plan` (one text, `extras`): in the encrypted backup, erased with the real data, and the decoy gets an empty
 * in-memory copy. The event table did not change. Attachments are only links: a Documents entry id or a file address, never a copy.
 */
class PlanExtraStore(private val kv: KeyValue) {
    constructor(ctx: Context, decoy: Boolean = false) : this(if (decoy) MemoryKeyValue() else PrefsKeyValue(ctx, PREFS))

    private val lock = Any()

    fun all(): Map<Long, PlanExtra> = synchronized(lock) { PlanLogic.mapFromJson(kv.get(K)) }
    fun get(id: Long): PlanExtra = all()[id] ?: PlanExtra()

    fun put(id: Long, x: PlanExtra) = synchronized(lock) {
        val m = all().toMutableMap()
        if (x.isPlain) m.remove(id) else m[id] = x
        kv.put(K, PlanLogic.mapToJson(m))
    }

    fun remove(id: Long) = synchronized(lock) { val m = all().toMutableMap(); if (m.remove(id) != null) kv.put(K, PlanLogic.mapToJson(m)) }

    /** Drops records whose event no longer exists (deleted elsewhere, or erased). */
    fun prune(liveIds: Set<Long>) = synchronized(lock) {
        val m = all(); val keep = m.filterKeys { it in liveIds }
        if (keep.size != m.size) kv.put(K, PlanLogic.mapToJson(keep))
    }

    companion object {
        const val PREFS = "tm_plan"
        const val K = "extras"
    }
}
