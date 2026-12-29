package com.travelmate.app.logic

import org.json.JSONArray
import org.json.JSONObject

/** A plan the user saved: either the bundled one (a text copy) or an AI answer. Kept in a private file on the phone. */
data class SavedPlan(
    val id: Long, val country: String, val title: String, val days: Int, val travellers: Int,
    val ai: Boolean, val text: String, val savedAt: Long,
)

/** Pure list logic plus JSON, so it is unit-tested. [PlannerFile] below does the disk part. */
object PlannerStore {
    const val MAX = 50

    fun encode(list: List<SavedPlan>): String = JSONArray().also { a ->
        list.forEach { p ->
            a.put(JSONObject().put("id", p.id).put("c", p.country).put("t", p.title).put("d", p.days).put("n", p.travellers)
                .put("ai", p.ai).put("x", p.text).put("at", p.savedAt))
        }
    }.toString()

    /** Never throws: damaged or empty text gives an empty list, and bad entries are skipped. */
    fun decode(s: String?): List<SavedPlan> {
        if (s.isNullOrBlank()) return emptyList()
        return runCatching {
            val a = JSONArray(s)
            (0 until a.length()).mapNotNull { i ->
                runCatching {
                    val o = a.getJSONObject(i)
                    SavedPlan(o.getLong("id"), o.getString("c"), o.getString("t"), o.getInt("d"), o.getInt("n"), o.optBoolean("ai"), o.getString("x"), o.optLong("at"))
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    /** Adds a plan, newest first, and keeps at most [MAX]. The id is made unique here. */
    fun add(list: List<SavedPlan>, p: SavedPlan): List<SavedPlan> {
        val id = maxOf(p.id, (list.maxOfOrNull { it.id } ?: 0L) + 1)
        return (listOf(p.copy(id = id)) + list).take(MAX)
    }

    fun delete(list: List<SavedPlan>, id: Long): List<SavedPlan> = list.filterNot { it.id == id }
}

/** Reads and writes the saved plans in the app's private folder. */
class PlannerFile(private val file: java.io.File, private val key: (() -> ByteArray)? = null) {
    /** With a [key] (on the phone) the file is kept encrypted; an older plain file is read once and sealed on the next load. */
    fun load(): List<SavedPlan> = runCatching {
        if (!file.exists()) return@runCatching emptyList<SavedPlan>()
        val r = com.travelmate.app.data.TextVault.read(file, key)
        val list = PlannerStore.decode(r.text ?: return@runCatching emptyList())
        if (r.wasPlain && list.isNotEmpty()) runCatching { save(list) }
        list
    }.getOrDefault(emptyList())
    fun save(list: List<SavedPlan>) {
        // temporary file then rename: a full phone never damages the plans already saved (the caller shows the message)
        if (!com.travelmate.app.data.SafeFile.writeTextAtomic(file, PlannerStore.encode(list), com.travelmate.app.data.TextVault.writer(key))) throw java.io.IOException("not saved")
    }
}

/** Plain text copy of a plan, so a saved plan can be reopened offline exactly as it was. */
object PlanText {
    fun render(p: TripPlanner.Itinerary, travellers: Int, usd: (Double) -> String): String = buildString {
        appendLine(p.title); appendLine("Best for: ${p.bestFor}"); appendLine()
        p.days.forEachIndexed { i, d ->
            appendLine("Day ${i + 1}: ${d.title}")
            appendLine("Morning: ${d.morning}"); appendLine("Afternoon: ${d.afternoon}"); appendLine("Evening: ${d.evening}")
            appendLine("About ${usd(d.cost.total)} per person"); appendLine()
        }
        val e = TripPlanner.totalEstimate(p, travellers)
        appendLine("Estimated total for $travellers: ${usd(e.totalUsd)}")
        if (p.tips.isNotEmpty()) { appendLine(); appendLine("Tips"); p.tips.forEach { appendLine("- $it") } }
        appendLine(); append(p.source)
    }
}
