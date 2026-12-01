package com.travelmate.app.logic

import com.travelmate.app.lang.LangData
import java.util.Locale

/**
 * Pure rules behind the Offline Center, Settings and Help pages (no Android classes, so they are unit-tested).
 * Nothing here reads a file or the network: the screens pass the numbers in.
 */
object OfflineLogic {
    enum class Kind { MAP, LANGUAGE, SPEECH, WHISPER_ENGINE, WHISPER_MODEL, PLACES, TRIP_FILES, LOGOS }

    /** One thing stored on the phone for offline use. [bytes] is what it really takes on disk. */
    data class Item(val kind: Kind, val key: String, val title: String, val detail: String, val bytes: Long, val deletable: Boolean = true)

    /** "0 KB", "812 KB", "3.4 MB", "1.25 GB". Always the same on every phone (dot as decimal mark). */
    fun size(bytes: Long): String {
        val b = bytes.coerceAtLeast(0)
        return when {
            b < 1024L * 1024 -> "${b / 1024} KB"
            b < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", b / 1048576.0)
            else -> String.format(Locale.US, "%.2f GB", b / 1073741824.0)
        }
    }

    fun total(items: List<Item>): Long = items.sumOf { it.bytes.coerceAtLeast(0) }

    /** The fixed order of the groups on the page, so it does not jump around. */
    fun order(kind: Kind): Int = Kind.entries.indexOf(kind)

    /** Splits a total over [n] equal parts; the pack sizes of ML Kit are not exposed per language, so each pack shows "about" its share. */
    fun share(total: Long, n: Int): Long = if (n <= 0) 0 else total.coerceAtLeast(0) / n

    /** "x MB used, y MB free" sentence for the top of the page. */
    fun summary(usedBytes: Long, freeBytes: Long): String = "${size(usedBytes)} used for offline use. ${size(freeBytes)} free on this phone."

    /** Share of the app's own storage plus free space that the offline files take, 0..1, for a simple bar. */
    fun usedFraction(usedBytes: Long, freeBytes: Long): Float {
        val u = usedBytes.coerceAtLeast(0); val f = freeBytes.coerceAtLeast(0)
        return if (u + f == 0L) 0f else (u.toDouble() / (u + f)).toFloat().coerceIn(0f, 1f)
    }

    /** Why a download must not start now, or null when it may. Wi-Fi only means a metered (mobile data) connection is refused. */
    fun blockedReason(wifiOnly: Boolean, online: Boolean, unmetered: Boolean): String? = when {
        !online -> "No internet connection right now."
        wifiOnly && !unmetered -> "Wi-Fi only is on and this phone is not on Wi-Fi. Connect to Wi-Fi, or turn Wi-Fi only off."
        else -> null
    }

    enum class Action { DOWNLOAD_LANGUAGE, DOWNLOAD_WHISPER, OPEN_MAPS }

    /** A suggestion for the active trip. It is only ever shown; a person has to tap the button. */
    data class Suggestion(val id: String, val title: String, val detail: String, val approxMb: Int, val action: Action, val code: String = "")

    /**
     * What would help the active trip work offline, given what is already there.
     * [countryIso] is the trip's country (two letters), [haveLanguages] the packs on the phone, [areaCountries] the country text saved with each offline map
     * area, [whisperReady] whether any clearer-listening model is installed, [whisperMb] its download size (0 when the phone cannot run it).
     */
    fun suggestions(countryIso: String, haveLanguages: Set<String>, areaCountries: Collection<String>, whisperReady: Boolean, whisperMb: Int): List<Suggestion> {
        val iso = countryIso.trim().lowercase()
        if (iso.isEmpty()) return emptyList()
        val place = LangData.countryName(iso)
        val out = mutableListOf<Suggestion>()
        LangData.suggest(iso).filter { it !in haveLanguages }.forEach { code ->
            out += Suggestion("lang-$code", "${LangData.name(code)} language pack", "So translation works offline in $place.", 30, Action.DOWNLOAD_LANGUAGE, code)
        }
        val areas = areaCountries.map { it.trim().lowercase() }
        if (areas.none { it == iso || it == place.lowercase() })
            out += Suggestion("map-$iso", "A map of $place", "Open Maps, choose the area you will be in and save it. You pick the area.", 50, Action.OPEN_MAPS)
        if (!whisperReady && whisperMb > 0)
            out += Suggestion("whisper", "Clearer listening", "Better speech recognition without internet. Best on Wi-Fi.", whisperMb, Action.DOWNLOAD_WHISPER, "base")
        return out
    }

    /** The warning before deleting, saying plainly what stops working. */
    fun deleteWarning(kind: Kind, name: String): String = when (kind) {
        Kind.MAP -> "Delete the saved map \"$name\"? The map of that area will not show without internet until you save it again."
        Kind.LANGUAGE -> "Delete the $name language pack? Translation to and from $name will not work offline until you download it again."
        Kind.SPEECH -> "Delete the offline speech model for $name? Listening to $name will need internet (or the phone's own recogniser) until you download it again."
        Kind.WHISPER_MODEL -> "Delete the clearer-listening model \"$name\"? The normal listening is used instead until you download it again."
        Kind.WHISPER_ENGINE -> "Delete the clearer-listening engine? Clearer listening stops working until it is downloaded again."
        Kind.PLACES -> "Delete the saved places list for \"$name\"? Nearby places in that area will need internet until you update them again."
        Kind.TRIP_FILES -> "Delete the imported trip files? Trips stay, but the original files you imported are removed from this phone."
        Kind.LOGOS -> "Delete the pickup card logos? The pickup cards stay, without the logo."
    }
}

/** Builds the text of "Report a problem". Only technical numbers go in: no names, no trip, document or expense contents. */
object Diagnostics {
    fun build(
        appVersion: String, versionCode: Long, phoneModel: String, androidVersion: String, sdk: Int,
        usedBytes: Long, freeBytes: Long, parts: List<Pair<String, Long>>, exitReport: String, crashFirstLine: String?,
    ): String = buildString {
        appendLine("Travel Buddy problem report")
        appendLine("App: $appVersion (code $versionCode)")
        appendLine("Phone: $phoneModel")
        appendLine("Android: $androidVersion (API $sdk)")
        appendLine("Offline files: ${OfflineLogic.size(usedBytes)}, free space: ${OfflineLogic.size(freeBytes)}")
        parts.filter { it.second > 0 }.forEach { appendLine("  ${it.first}: ${OfflineLogic.size(it.second)}") }
        if (!crashFirstLine.isNullOrBlank()) appendLine("Last error: ${crashFirstLine.trim().take(200)}")
        appendLine(if (exitReport.isBlank()) "Why the app last stopped: nothing unusual recorded." else exitReport.trim())
        append("No personal data, trips, documents or expenses are included.")
    }
}

/** A tiny reader for the bundled help and legal texts (headings, bullets, paragraphs), shown with plain Compose Text. */
object HelpDoc {
    sealed interface Block {
        data class H1(val text: String) : Block
        data class H2(val text: String) : Block
        data class Bullet(val text: String) : Block
        data class Para(val text: String) : Block
    }

    const val OWNER_PLACEHOLDER = "[OWNER NAME]"
    const val EMAIL_PLACEHOLDER = "[CONTACT EMAIL]"

    /** Placeholders the owner has not filled in yet are shown honestly, not as brackets that look like a mistake. */
    fun fillPlaceholders(text: String): String =
        text.replace(OWNER_PLACEHOLDER, "(owner name: to be added before public release)").replace(EMAIL_PLACEHOLDER, "(contact email: to be added before public release)")
            .replace("[PLACEHOLDER]", "owner detail")

    fun hasPlaceholders(text: String) = OWNER_PLACEHOLDER in text || EMAIL_PLACEHOLDER in text || "[PLACEHOLDER]" in text

    private fun clean(s: String) = s.replace("**", "").replace("__", "").replace("`", "").replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "$1 ($2)").trim()

    fun parse(text: String): List<Block> {
        val out = mutableListOf<Block>()
        val para = StringBuilder()
        fun flush() { if (para.isNotBlank()) out += Block.Para(clean(para.toString())); para.clear() }
        for (raw in text.lines()) {
            val line = raw.trimEnd()
            when {
                line.isBlank() -> flush()
                line.startsWith("## ") || line.startsWith("### ") -> { flush(); out += Block.H2(clean(line.trimStart('#'))) }
                line.startsWith("# ") -> { flush(); out += Block.H1(clean(line.trimStart('#'))) }
                line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> { flush(); out += Block.Bullet(clean(line.trimStart().drop(2))) }
                Regex("^\\d+[.)] .*").matches(line.trimStart()) -> { flush(); out += Block.Bullet(clean(line.trimStart())) }
                line.trim() == "---" -> flush()
                line.trimStart().startsWith("|") -> {
                    flush()
                    val cells = line.trim().trim('|').split('|').map { clean(it) }
                    if (!cells.all { c -> c.isEmpty() || c.all { it == '-' || it == ':' } }) out += Block.Bullet(cells.filter { it.isNotEmpty() }.joinToString("  ·  "))
                }
                line.startsWith(">") -> { if (para.isNotEmpty()) para.append(' '); para.append(line.trimStart('>').trim()) }
                else -> { if (para.isNotEmpty()) para.append(' '); para.append(line.trim()) }
            }
        }
        flush()
        return out
    }
}
