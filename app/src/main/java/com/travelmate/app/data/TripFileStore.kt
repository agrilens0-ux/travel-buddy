package com.travelmate.app.data

import android.content.Context
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.logic.TripFile
import com.travelmate.app.logic.TripCheck
import com.travelmate.app.logic.SharedTrip
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate

/** A saved trip plus what the import created for it, so a re-import or delete removes exactly those. */
data class TripEntry(val trip: SharedTrip, val eventIds: List<Long>, val pinId: Long?, val importedAt: Long)

/**
 * Private file store for imported trips (one small file per trip in the app's own folder).
 * The trip file text is kept and read again every time, so a damaged file
 * simply stops showing.
 */
class TripFileStore(private val dir: File, private val key: (() -> ByteArray)? = null) {
    /** On the phone each trip file is kept encrypted ([TextVault]): it holds booking numbers and phone numbers. Older plain files are read and sealed on first read. */
    constructor(ctx: Context) : this(File(ctx.applicationContext.filesDir, "trips"), { DbKey.get(ctx.applicationContext, TextVault.KEY_ENTRY) })

    private fun fileFor(id: String): File {
        val h = MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }.take(24)
        return File(dir, "trip_$h.json")
    }

    private fun read(f: File): TripEntry? = try {
        val raw = TextVault.read(f, key)
        val o = JSONObject(raw.text ?: throw IllegalStateException("unreadable"))
        // A far-past "today" so a finished trip is still shown; only the shape matters here.
        val r = TripFile.read(o.getString("code"), LocalDate.of(2000, 1, 1))
        if (r !is TripCheck.Valid) null else {
            val ids = o.optJSONArray("events")?.let { a -> (0 until a.length()).map { a.getLong(it) } } ?: emptyList()
            if (raw.wasPlain) SafeFile.writeTextAtomic(f, o.toString(), TextVault.writer(key))          // an older plain file is sealed now
            TripEntry(r.trip, ids, if (o.has("pin") && !o.isNull("pin")) o.getLong("pin") else null, o.optLong("at"))
        }
    } catch (e: Exception) { null }

    /** All saved trips, soonest start first. Damaged or changed files are skipped. */
    fun list(): List<TripEntry> = (dir.listFiles { f -> f.name.startsWith("trip_") && f.name.endsWith(".json") } ?: emptyArray())
        .mapNotNull { read(it) }.sortedBy { it.trip.startDay }

    fun get(id: String): TripEntry? = fileFor(id).takeIf { it.exists() }?.let { read(it) }

    /** Saves the trip. A trip with the same id is replaced. */
    fun put(e: TripEntry): Boolean {
        dir.mkdirs()
        val o = JSONObject().put("code", e.trip.packageText).put("events", JSONArray(e.eventIds)).put("at", e.importedAt)
        if (e.pinId != null) o.put("pin", e.pinId)
        val f = fileFor(e.trip.id)
        return SafeFile.writeTextAtomic(f, o.toString(), TextVault.writer(key))            // false when the phone is full; the saved trip is then untouched
    }

    /** Removes the trip's file. Returns what was saved so the caller can clean up its Plan items. */
    fun remove(id: String): TripEntry? {
        val f = fileFor(id)
        val e = if (f.exists()) read(f) else null
        f.delete()
        return e
    }
}

data class ImportCounts(val events: Int, val hotelSaved: Boolean, val contacts: Int, val replaced: Boolean) {
    fun sentence(): String = buildString {
        append(if (replaced) "Trip updated. " else "Trip added. ")
        append("$events Plan items")
        if (hotelSaved) append(", hotel saved as a place")
        append(", $contacts contacts.")
    }
}

/** Puts a trip everywhere: the store, the Plan (with reminders), My places and the contact list. */
class TripImporter(
    private val events: EventDao, private val pins: PinDao, private val store: TripFileStore,
    private val remind: (id: Long, millis: Long) -> Unit, private val unremind: (id: Long) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun import(trip: SharedTrip): ImportCounts {
        val old = store.get(trip.id)
        if (old != null) clean(old)

        val ids = ArrayList<Long>()
        for (p in TripFile.planEvents(trip)) {
            val id = events.insert(Event(title = p.title, timeMillis = p.timeMillis, notes = p.notes, placeName = p.placeName, lat = p.lat, lon = p.lon))
            remind(id, p.timeMillis)
            ids += id
        }
        var pinId: Long? = null
        val h = trip.hotel
        if (h != null && h.lat != null && h.lon != null) {
            // "Back to my hotel" goes to the pin marked home, so the trip hotel becomes it.
            // A trip that ended long ago must not take the home pin over (Take me back would point to an old hotel): its hotel is then an ordinary place.
            val finished = trip.endDay.plusDays(1).isBefore(java.time.LocalDate.now(trip.zone))
            if (!finished) pins.clearHome()
            val before = pins.all().first().map { it.id }.toSet()
            pins.insert(Pin(name = h.name, lat = h.lat, lon = h.lon, note = listOf(h.address, h.phone, h.notes).filter { it.isNotEmpty() }.joinToString("\n"), home = !finished, kind = "hotel"))
            pinId = pins.all().first().firstOrNull { it.id !in before }?.id
        }
        val entry = TripEntry(trip, ids, pinId, now())
        if (!store.put(entry)) {
            clean(entry)                      // the phone is full: do not leave Plan items and a place that no trip owns
            throw java.io.IOException("could not save the trip")
        }
        return ImportCounts(ids.size, pinId != null, trip.contacts.count { it.phone.isNotEmpty() || it.name.isNotEmpty() }, old != null)
    }

    /** Deletes the trip and exactly the Plan items and place it made. */
    suspend fun delete(id: String) {
        val e = store.remove(id) ?: return
        clean(e)
    }

    private suspend fun clean(e: TripEntry) {
        for (id in e.eventIds) {
            unremind(id)
            events.byId(id)?.let { events.delete(it) }
        }
        e.pinId?.let { pid -> pins.all().first().firstOrNull { it.id == pid }?.let { pins.delete(it) } }
    }

    companion object {
        /** The real thing: the app's database and the existing reminder scheduler. */
        suspend fun import(ctx: Context, db: AppDb, trip: SharedTrip): ImportCounts = forApp(ctx, db).import(trip)
        suspend fun delete(ctx: Context, db: AppDb, id: String) = forApp(ctx, db).delete(id)
        fun forApp(ctx: Context, db: AppDb) = TripImporter(
            db.events(), db.pins(), TripFileStore(ctx),
            remind = { id, ms -> EventReminders.schedule(ctx, id, ms) }, unremind = { id -> EventReminders.cancel(ctx, id) },
        )
    }
}
