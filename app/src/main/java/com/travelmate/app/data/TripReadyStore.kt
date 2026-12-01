package com.travelmate.app.data

import android.content.Context
import com.travelmate.app.logic.HotelBack
import com.travelmate.app.logic.HotelLocal
import com.travelmate.app.logic.PackMeta
import com.travelmate.app.logic.PackPlan
import com.travelmate.app.logic.PackTemplate
import com.travelmate.app.logic.PickupSettings
import com.travelmate.app.logic.ReadyGo
import org.json.JSONObject
import java.io.File

/**
 * Small per-trip facts of the Ready, Packing, Pickup and Hotel pages, kept in the settings file `tm_tready` (no database change):
 * manual ticks, packing quantity/weight/bag/reminder, packing templates, luggage limits, the pickup card, the local-language hotel address.
 * It travels in the encrypted backup (BackupSettings) and is erased with the real data. The decoy gets an in-memory copy.
 */
class TripReadyStore(private val kv: KeyValue) {
    constructor(ctx: Context, decoy: Boolean = false) : this(if (decoy) MemoryKeyValue() else PrefsKeyValue(ctx, PREFS))

    private val lock = Any()

    // ---- manual ticks of Ready to go ----
    fun manual(tripId: String): Set<String> = synchronized(lock) { ReadyGo.parseManual(kv.get(K_MANUAL))[tripId].orEmpty() }
    fun setTick(tripId: String, key: String, on: Boolean) = synchronized(lock) {
        kv.put(K_MANUAL, ReadyGo.encodeManual(ReadyGo.withTick(ReadyGo.parseManual(kv.get(K_MANUAL)), tripId, key, on)))
    }

    // ---- packing facts ----
    fun packMeta(): Map<String, PackMeta> = synchronized(lock) { PackPlan.decodeMeta(kv.get(K_META)) }
    fun putMeta(key: String, m: PackMeta?) = synchronized(lock) {
        val cur = PackPlan.decodeMeta(kv.get(K_META))
        kv.put(K_META, PackPlan.encodeMeta(if (m == null) cur - key else cur + (key to m)))
    }

    fun templates(): List<PackTemplate> = synchronized(lock) { PackPlan.decodeTemplates(kv.get(K_TEMPLATES)) }
    fun saveTemplates(l: List<PackTemplate>) = synchronized(lock) { kv.put(K_TEMPLATES, PackPlan.encodeTemplates(l)) }

    /** Luggage limits typed by the traveller, in kg: (cabin, checked). The app never assumes an allowance. */
    fun limits(tripId: String): Pair<Double?, Double?> = synchronized(lock) {
        val o = runCatching { JSONObject(kv.get(K_LIMITS) ?: "{}").optJSONObject(tripId) }.getOrNull()
        (o?.optDouble("c", 0.0)?.takeIf { it > 0 }) to (o?.optDouble("k", 0.0)?.takeIf { it > 0 })
    }
    fun setLimits(tripId: String, cabin: Double?, checked: Double?) = synchronized(lock) {
        val all = runCatching { JSONObject(kv.get(K_LIMITS) ?: "{}") }.getOrDefault(JSONObject())
        all.put(tripId, JSONObject().put("c", cabin ?: 0.0).put("k", checked ?: 0.0))
        kv.put(K_LIMITS, all.toString())
    }

    // ---- pickup card, one per trip ----
    fun pickup(tripId: String): PickupSettings? = synchronized(lock) {
        runCatching { JSONObject(kv.get(K_PICKUP) ?: "{}").optString(tripId) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { PickupSettings.fromJson(it) }
    }
    fun setPickup(tripId: String, s: PickupSettings) = synchronized(lock) {
        val all = runCatching { JSONObject(kv.get(K_PICKUP) ?: "{}") }.getOrDefault(JSONObject())
        all.put(tripId, PickupSettings.toJson(s))
        kv.put(K_PICKUP, all.toString())
    }

    // ---- local-language hotel address, one per trip ----
    fun hotelLocal(tripId: String): HotelLocal = synchronized(lock) { HotelBack.decodeLocal(kv.get(K_LOCAL))[tripId] ?: HotelLocal() }
    fun setHotelLocal(tripId: String, h: HotelLocal) = synchronized(lock) {
        kv.put(K_LOCAL, HotelBack.encodeLocal(HotelBack.decodeLocal(kv.get(K_LOCAL)) + (tripId to h)))
    }

    /** Removes everything this store keeps for one trip (ticks, limits, pickup card, local hotel address) and its pickup logo. Called when the trip is deleted. */
    fun forgetTrip(tripId: String) = synchronized(lock) {
        kv.put(K_MANUAL, ReadyGo.encodeManual(ReadyGo.parseManual(kv.get(K_MANUAL)) - tripId))
        for (k in listOf(K_LIMITS, K_PICKUP)) {
            val o = runCatching { JSONObject(kv.get(k) ?: return@runCatching null) }.getOrNull() ?: continue
            if (o.has(tripId)) { o.remove(tripId); kv.put(k, o.toString()) }
        }
        kv.put(K_LOCAL, HotelBack.encodeLocal(HotelBack.decodeLocal(kv.get(K_LOCAL)) - tripId))
        kv.put(K_META, PackPlan.encodeMeta(PackPlan.decodeMeta(kv.get(K_META)).filterKeys { !it.startsWith("$tripId|") }))
    }

    companion object {
        const val PREFS = "tm_tready"
        const val K_MANUAL = "manual"; const val K_META = "packmeta"; const val K_TEMPLATES = "templates"; const val K_LIMITS = "limits"
        const val K_PICKUP = "pickup"; const val K_LOCAL = "hotellocal"

        /** The company logo is a private file in the app's own storage, downscaled when saved. It is never uploaded and never in the share sheet. */
        fun logoFile(ctx: Context, tripId: String) = File(File(ctx.applicationContext.filesDir, "pickup").apply { mkdirs() }, "logo_${tripId.filter { it.isLetterOrDigit() }.take(20)}.png")
        fun deleteLogos(ctx: Context) { runCatching { File(ctx.applicationContext.filesDir, "pickup").deleteRecursively() } }
    }
}
