package com.travelmate.app.data

import android.content.Context
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.logic.LinkKind
import com.travelmate.app.logic.Ledgers
import com.travelmate.app.logic.Trip
import com.travelmate.app.logic.TripLinks
import com.travelmate.app.logic.TripMath
import com.travelmate.app.money.LedgerStore
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/** Where the store keeps its three texts. The app uses settings ([PrefsKeyValue]); tests use [MemoryKeyValue]. */
interface KeyValue {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

class MemoryKeyValue : KeyValue {
    private val m = HashMap<String, String>()
    override fun get(key: String): String? = m[key]
    override fun put(key: String, value: String?) { if (value == null) m.remove(key) else m[key] = value }
}

class PrefsKeyValue(ctx: Context, file: String = TripStore.PREFS) : KeyValue {
    private val p = ctx.applicationContext.getSharedPreferences(file, Context.MODE_PRIVATE)
    override fun get(key: String): String? = p.getString(key, null)
    override fun put(key: String, value: String?) { p.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply() }
}

/**
 * All trips, the active trip id and the links from existing data to trips. Kept in the app's settings file `tm_trips` (three texts: `trips`,
 * `active`, `links`), which travels in the encrypted backup (see BackupSettings) and is erased with the real data. No database change.
 * The decoy PIN gets an empty in-memory store, so decoy mode never shows or writes a real trip.
 */
class TripStore(private val kv: KeyValue) {
    constructor(ctx: Context, decoy: Boolean = false) : this(if (decoy) MemoryKeyValue() else PrefsKeyValue(ctx))

    private val lock = Any()

    fun list(): List<Trip> = synchronized(lock) { TripMath.listFromJson(kv.get(K_TRIPS)) }
    fun get(id: String): Trip? = list().firstOrNull { it.id == id }

    /** Saves (adds or replaces by id). The caller sets [Trip.updatedAt]. */
    fun put(t: Trip) = synchronized(lock) {
        val l = list()
        kv.put(K_TRIPS, TripMath.listToJson(if (l.any { it.id == t.id }) l.map { if (it.id == t.id) t else it } else l + t))
    }

    /** Removes the trip, every link to it, and the "active" mark if it had it. It does NOT touch Plan items, documents or expenses (see [TripActions.delete]). */
    fun delete(id: String) = synchronized(lock) {
        kv.put(K_TRIPS, TripMath.listToJson(list().filter { it.id != id }))
        kv.put(K_LINKS, links().withoutTrip(id).toJson().toString())
        if (activeId == id) kv.put(K_ACTIVE, null)
    }

    /** The id the traveller chose, which may be stale. Use [active] for the trip to show. */
    var activeId: String?
        get() = kv.get(K_ACTIVE)?.ifEmpty { null }
        set(v) { kv.put(K_ACTIVE, v) }

    /** The trip every tool follows: the chosen one, else the one running now or the soonest upcoming. Null when there is none. */
    fun active(today: LocalDate = LocalDate.now()): Trip? = TripMath.effectiveActive(list(), activeId, today)

    fun links(): TripLinks = synchronized(lock) { TripLinks.fromJson(kv.get(K_LINKS)?.let { runCatching { JSONObject(it) }.getOrNull() }) }
    fun link(kind: LinkKind, id: Long, tripId: String) = synchronized(lock) { kv.put(K_LINKS, links().with(kind, id, tripId).toJson().toString()) }
    fun unlink(kind: LinkKind, id: Long) = synchronized(lock) { kv.put(K_LINKS, links().without(kind, id).toJson().toString()) }

    fun newId(): String = "t" + UUID.randomUUID().toString().replace("-", "").take(12)

    companion object {
        const val PREFS = "tm_trips"
        const val K_TRIPS = "trips"
        const val K_ACTIVE = "active"
        const val K_LINKS = "links"
    }
}

/** Things that must change several places at once, so a trip stays one connected thing. */
object TripActions {
    /** Gives the trip its expense heading in Money (the existing ledgers) when it has none. The heading is created empty. No expense system of its own. */
    fun ensureLedger(ctx: Context, store: TripStore, t: Trip): Trip {
        if (t.ledger.isNotBlank()) return t
        val name = TripMath.ledgerName(t, store.list().filter { it.id != t.id }.map { it.ledger })
        val ls = LedgerStore(ctx)
        val spelled = ls.create(name, Ledgers.names(emptyList(), ls.created)) ?: name
        return t.copy(ledger = spelled)
    }

    /**
     * Saves a trip, creates its expense heading, adds [newEvents] to the Plan (with reminders) and links them to it. The first trip, or
     * [makeActive], becomes the active one. Returns the saved trip.
     */
    suspend fun save(ctx: Context, db: AppDb, store: TripStore, trip: Trip, newEvents: List<Event> = emptyList(), makeActive: Boolean = false, now: Long = System.currentTimeMillis()): Trip {
        var t = ensureLedger(ctx, store, trip).copy(updatedAt = now, createdAt = if (trip.createdAt == 0L) now else trip.createdAt)
        val ids = newEvents.map { EventReminders.add(ctx, db.events(), it) }
        if (ids.isNotEmpty()) t = t.copy(ownedEvents = t.ownedEvents + ids)
        store.put(t)
        ids.forEach { store.link(LinkKind.EVENT, it, t.id) }
        if (makeActive || store.list().count { !it.archived } == 1 || store.active() == null) store.activeId = t.id
        return t
    }

    /** Deletes a trip and exactly what it added itself (its own Plan items, an imported trip's hotel place). Expenses, documents and packing stay. */
    suspend fun delete(ctx: Context, db: AppDb, store: TripStore, id: String) {
        val t = store.get(id) ?: return
        if (t.fileId != null) runCatching { TripImporter.delete(ctx, db, t.fileId) }
        for (eid in t.ownedEvents) db.events().byId(eid)?.let { EventReminders.delete(ctx, db.events(), it) }
        store.delete(id)
        // the trip's own small facts (pickup card, luggage limits, ticks) and its pickup logo go with it
        runCatching { TripReadyStore(ctx).forgetTrip(id); TripReadyStore.logoFile(ctx, id).delete() }
    }

    fun archive(store: TripStore, id: String, archived: Boolean, now: Long = System.currentTimeMillis()) {
        val t = store.get(id) ?: return
        store.put(t.copy(archived = archived, updatedAt = now))
        if (archived && store.activeId == id) store.activeId = null
    }

    /** A trip from the imported-trip files that has no Trip yet (older imports, or an import done by a link). Safe to call often. */
    fun adoptImports(ctx: Context, store: TripStore, files: TripFileStore = TripFileStore(ctx)) {
        val have = store.list().mapNotNull { it.fileId }.toSet()
        files.list().filter { it.trip.id !in have }.forEach { adopt(ctx, store, it) }
    }

    /** Makes (or updates) the Trip for an imported trip file entry and links its Plan items. Called after every import. */
    fun adopt(ctx: Context, store: TripStore, e: TripEntry, now: Long = System.currentTimeMillis()): Trip {
        val existing = store.list().firstOrNull { it.fileId == e.trip.id }
        var t = TripMath.fromShared(e.trip, e.pinId, e.eventIds, existing, store.newId(), if (e.importedAt > 0) e.importedAt else now)
        if (existing != null) t = t.copy(updatedAt = now)
        t = ensureLedger(ctx, store, t)
        store.put(t)
        e.eventIds.forEach { store.link(LinkKind.EVENT, it, t.id) }
        if (store.active() == null) store.activeId = t.id
        return t
    }

    /** Makes the trip's hotel place "my hotel", so Take me back goes there. Does nothing when the trip has no hotel or it is already the one. */
    suspend fun applyHotel(db: AppDb, t: Trip) {
        val id = t.hotelPinId ?: return
        val pins = db.pins().all().first()
        val pin = pins.firstOrNull { it.id == id } ?: return
        if (pin.home) return
        db.pins().clearHome(); db.pins().markHome(id)
    }
}
