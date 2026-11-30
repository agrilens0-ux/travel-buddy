package com.travelmate.app.logic

import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** The text lines of the Pickup name card. [welcomeT] and [subtitleT] are the same lines in the chosen language (empty when none). */
data class PickupText(
    val welcome: String = "Welcome", val name: String = "", val company: String = "", val subtitle: String = "",
    val welcomeT: String = "", val subtitleT: String = "",
)

enum class PickupSize(val label: String, val factor: Float) { SMALL("Small", 0.6f), MEDIUM("Medium", 0.8f), AUTO("Largest that fits", 1f) }

/** What the screen saves for a card: lines, size, colours, the language and whether a logo is set (the picture itself is a private file). */
data class PickupSettings(
    val text: PickupText = PickupText(), val size: PickupSize = PickupSize.AUTO, val white: Boolean = true,
    val langCode: String = "", val hasLogo: Boolean = false, val maxBrightness: Boolean = true,
) {
    companion object {
        fun toJson(s: PickupSettings): String = JSONObject()
            .put("welcome", s.text.welcome).put("name", s.text.name).put("company", s.text.company).put("subtitle", s.text.subtitle)
            .put("welcomeT", s.text.welcomeT).put("subtitleT", s.text.subtitleT).put("size", s.size.name).put("white", s.white)
            .put("lang", s.langCode).put("logo", s.hasLogo).put("bright", s.maxBrightness).toString()

        fun fromJson(json: String?): PickupSettings? = runCatching {
            val o = JSONObject(json ?: return null)
            PickupSettings(
                PickupText(o.optString("welcome", "Welcome").take(60), o.optString("name").take(120), o.optString("company").take(80), o.optString("subtitle").take(100), o.optString("welcomeT").take(120), o.optString("subtitleT").take(200)),
                PickupSize.entries.firstOrNull { it.name == o.optString("size") } ?: PickupSize.AUTO,
                o.optBoolean("white", true), o.optString("lang"), o.optBoolean("logo", false), o.optBoolean("bright", true),
            )
        }.getOrNull()
    }
}

/** Font sizes (sp) for each line, chosen so the text really fits the space. Pure, so it is tested. */
data class PickupSizes(val welcome: Int, val name: Int, val company: Int, val subtitle: Int, val logoDp: Int)

object PickupLayout {
    /** The default name for a card: the first traveller of the trip, else the saved profile name, else "". */
    fun defaultName(travellers: List<String>, profileName: String?): String =
        travellers.firstOrNull { it.isNotBlank() }?.trim() ?: profileName?.trim().orEmpty()

    /** Translation lines are only worth showing when they differ from the English line. */
    fun bilingual(t: PickupText): Boolean = t.welcomeT.isNotBlank() && !t.welcomeT.equals(t.welcome, true)

    /**
     * The largest size (sp, at most [maxSp], at least [minSp]) at which [text] fits in [widthDp] x [heightDp] when it wraps on spaces.
     * A letter is about 0.55 of the font size wide, a line 1.15 high (estimates, kept a little cautious).
     */
    fun fitSp(text: String, widthDp: Float, heightDp: Float, maxSp: Int, minSp: Int = 12): Int {
        val t = text.trim()
        if (t.isEmpty() || widthDp <= 0 || heightDp <= 0) return minSp
        var sp = maxSp
        while (sp > minSp) {
            if (linesNeeded(t, widthDp, sp) * sp * 1.15f <= heightDp) return sp
            sp--
        }
        return minSp
    }

    /** How many lines [text] takes at [sp] in [widthDp], wrapping on spaces (a word longer than a line is split). */
    fun linesNeeded(text: String, widthDp: Float, sp: Int): Int {
        val perLine = max(1, (widthDp / (sp * 0.55f)).toInt())
        var lines = 1; var cur = 0
        for (w in text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            if (w.length > perLine) {
                if (cur > 0) lines++
                val chunks = ceil(w.length / perLine.toDouble()).toInt()
                lines += chunks - 1
                cur = w.length - (chunks - 1) * perLine
            } else if (cur == 0) cur = w.length
            else if (cur + 1 + w.length <= perLine) cur += 1 + w.length
            else { lines++; cur = w.length }
        }
        return lines
    }

    /**
     * Sizes for every line in a card of [widthDp] x [heightDp]. The height is shared out by what is shown (the name gets the most, a logo
     * a band of its own). Each line gets the biggest size at which it fits; [size] can make it smaller, never bigger than fits.
     */
    fun sizes(t: PickupText, hasLogo: Boolean, size: PickupSize, widthDp: Float, heightDp: Float, landscape: Boolean = widthDp > heightDp): PickupSizes {
        val showT = bilingual(t)
        val parts = linkedMapOf<String, Float>()
        if (t.welcome.isNotBlank()) parts["welcome"] = if (showT) 1.6f else 1f
        parts["name"] = 3f
        if (t.company.isNotBlank()) parts["company"] = 1.3f
        if (t.subtitle.isNotBlank()) parts["subtitle"] = if (showT) 1.6f else 1f
        val logoDp = if (!hasLogo) 0 else (if (landscape) min(heightDp * 0.3f, widthDp * 0.2f) else heightDp * 0.18f).toInt()
        val room = (heightDp - (if (hasLogo && !landscape) logoDp else 0) - 24f).coerceAtLeast(40f)
        val total = parts.values.sum()
        val usableW = (widthDp - 32f - (if (hasLogo && landscape) logoDp else 0)).coerceAtLeast(40f)
        fun sized(k: String, text: String, maxSp: Int, extra: String = ""): Int {
            val weight = parts[k] ?: return 0
            val fit = fitSp((text + " " + extra).trim(), usableW, room * weight / total, maxSp)
            return max(12, (fit * size.factor).toInt())
        }
        return PickupSizes(
            welcome = sized("welcome", t.welcome, if (landscape) 40 else 56, if (showT) t.welcomeT else ""),
            name = sized("name", t.name.ifBlank { " " }, if (landscape) 80 else 110),
            company = sized("company", t.company, if (landscape) 32 else 44),
            subtitle = sized("subtitle", t.subtitle, if (landscape) 28 else 36, if (showT) t.subtitleT else ""),
            logoDp = logoDp,
        )
    }
}