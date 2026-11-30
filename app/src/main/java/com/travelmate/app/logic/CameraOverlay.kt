package com.travelmate.app.logic

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** One piece of text the reader found in a frame: its centre, size and tilt in the upright picture (pixels). Pure maths, no Android. */
data class Det(val text: String, val cx: Float, val cy: Float, val w: Float, val h: Float, val angle: Float = 0f, val bg: Int? = null)

/** A text block followed from frame to frame. [box] values are smoothed so the overlay does not jitter. */
data class Track(
    val id: Long, val text: String, val cx: Float, val cy: Float, val w: Float, val h: Float, val angle: Float,
    val bg: Int?, val translated: String?, val lastSeen: Long, val visible: Boolean,
)

object CameraOverlay {
    /** How long a block stays on screen after the reader stops seeing it (so a missed frame does not flicker). */
    const val GRACE_MS = 700L      // about two readings (they come ~2.8 times a second), so one missed reading does not flicker

    fun normalize(text: String): String = text.trim().replace(Regex("\\s+"), " ")

    /** The cache key for a translation: same text and same language pair always give the same key. */
    fun cacheKey(text: String, from: String, to: String): String = "$from>$to\u0000${normalize(text)}"

    /** Edit distance between two short strings (case-sensitive). */
    fun distance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /** True when two readings are the same text apart from a letter or two the reader got wrong this frame (no new translation needed). */
    fun sameText(a: String, b: String): Boolean {
        val x = normalize(a); val y = normalize(b)
        if (x == y) return true
        val longest = max(x.length, y.length)
        if (longest == 0) return true
        return distance(x, y).toFloat() / longest <= 0.15f
    }

    /** Overlap of two boxes (axis-aligned, from centre and size), 0..1. */
    fun overlap(a: Track, b: Det): Float {
        val aw = a.w; val ah = a.h
        val ix = max(0f, min(a.cx + aw / 2, b.cx + b.w / 2) - max(a.cx - aw / 2, b.cx - b.w / 2))
        val iy = max(0f, min(a.cy + ah / 2, b.cy + b.h / 2) - max(a.cy - ah / 2, b.cy - b.h / 2))
        val inter = ix * iy
        val union = aw * ah + b.w * b.h - inter
        return if (union <= 0f) 0f else inter / union
    }

    /** Smooths [old] towards [new]: 0 keeps the old value, 1 jumps to the new one. */
    fun lerp(old: Float, new: Float, k: Float) = old + (new - old) * k

    fun lerpAngle(old: Float, new: Float, k: Float): Float {
        var d = (new - old) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return old + d * k
    }

    fun lerpColor(old: Int?, new: Int?, k: Float): Int? {
        if (old == null) return new
        if (new == null) return old
        fun ch(shift: Int) = lerp(((old shr shift) and 0xFF).toFloat(), ((new shr shift) and 0xFF).toFloat(), k).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Angle in degrees of the text baseline from the four corner points (top-left, top-right, bottom-right, bottom-left). */
    fun angleOf(x0: Float, y0: Float, x1: Float, y1: Float): Float {
        val a = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())).toFloat()
        return if (abs(a) < 1.5f) 0f else a      // ignore tiny tilts: they only make text look wobbly
    }

    /** Builds a [Det] from four corner points (x,y pairs: top-left, top-right, bottom-right, bottom-left), or null if they are not 8 numbers. */
    fun detFromCorners(text: String, c: FloatArray, bg: Int? = null): Det? {
        if (c.size < 8) return null
        val w = hypot(c[2] - c[0], c[3] - c[1]); val h = hypot(c[6] - c[0], c[7] - c[1])
        if (w <= 0f || h <= 0f) return null
        val cx = (c[0] + c[2] + c[4] + c[6]) / 4; val cy = (c[1] + c[3] + c[5] + c[7]) / 4
        return Det(text, cx, cy, w, h, angleOf(c[0], c[1], c[2], c[3]), bg)
    }

    /** Where the upright picture (pw x ph) lands in a view (vw x vh) when it is scaled to fill and centred (what the preview does). */
    data class Fit(val scale: Float, val dx: Float, val dy: Float)
    fun fillCenter(pw: Float, ph: Float, vw: Float, vh: Float, contain: Boolean = false): Fit {
        if (pw <= 0f || ph <= 0f) return Fit(1f, 0f, 0f)
        val s = if (contain) min(vw / pw, vh / ph) else max(vw / pw, vh / ph)
        return Fit(s, (vw - pw * s) / 2f, (vh - ph * s) / 2f)
    }

    /** Biggest text size (in the same unit as the box) that lets [chars] letters fit in a w x h box, wrapping onto lines; at least [minSize]. */
    fun fitSize(chars: Int, w: Float, h: Float, minSize: Float = 6f, maxSize: Float = 64f, charWidth: Float = 0.55f, lineHeight: Float = 1.2f): Float {
        if (chars <= 0 || w <= 0f || h <= 0f) return minSize
        var s = maxSize
        while (s > minSize) {
            val perLine = max(1, (w / (s * charWidth)).toInt())
            val lines = ceil(chars.toDouble() / perLine).toInt()
            if (lines * s * lineHeight <= h) return s
            s -= 0.5f
        }
        return minSize
    }

    /** Black or white text, whichever reads better on this background (ARGB). */
    fun textColorFor(bg: Int): Int {
        val r = (bg shr 16) and 0xFF; val g = (bg shr 8) and 0xFF; val b = bg and 0xFF
        val lum = 0.299 * r + 0.587 * g + 0.114 * b
        return if (lum > 150) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
    }

    /** Median colour of the pixels sampled in a ring just outside a box: where the text sits on its background. [pixel] returns ARGB or null if outside the picture. */
    fun sampleBackground(d: Det, pw: Int, ph: Int, pixel: (Int, Int) -> Int?): Int? {
        val m = max(2f, d.h * 0.2f)
        val hw = d.w / 2 + m; val hh = d.h / 2 + m
        val pts = listOf(-1f to -1f, 0f to -1f, 1f to -1f, -1f to 0f, 1f to 0f, -1f to 1f, 0f to 1f, 1f to 1f)
        val rad = Math.toRadians(d.angle.toDouble()); val cs = Math.cos(rad).toFloat(); val sn = Math.sin(rad).toFloat()
        val rs = ArrayList<Int>(); val gs = ArrayList<Int>(); val bs = ArrayList<Int>()
        for ((ux, uy) in pts) {
            val lx = ux * hw; val ly = uy * hh
            val x = (d.cx + lx * cs - ly * sn).toInt(); val y = (d.cy + lx * sn + ly * cs).toInt()
            if (x < 0 || y < 0 || x >= pw || y >= ph) continue
            val c = pixel(x, y) ?: continue
            rs += (c shr 16) and 0xFF; gs += (c shr 8) and 0xFF; bs += c and 0xFF
        }
        if (rs.size < 3) return null
        fun med(l: MutableList<Int>): Int { l.sort(); return l[l.size / 2] }
        return (0xFF shl 24) or (med(rs) shl 16) or (med(gs) shl 8) or med(bs)
    }

    /** Where a point of the upright picture sits in the raw sensor image, for reading pixels out of the camera's YUV frame (rotation 0, 90, 180 or 270). */
    fun uprightToRaw(x: Int, y: Int, uprightW: Int, uprightH: Int, rotation: Int): Pair<Int, Int> = when (((rotation % 360) + 360) % 360) {
        90 -> y to (uprightW - 1 - x)
        180 -> (uprightW - 1 - x) to (uprightH - 1 - y)
        270 -> (uprightH - 1 - y) to x
        else -> x to y
    }

    /** One YUV pixel (BT.601, full range) as ARGB. */
    fun yuvToArgb(y: Int, u: Int, v: Int): Int {
        val yy = y.toFloat(); val uu = u - 128f; val vv = v - 128f
        val r = (yy + 1.402f * vv).toInt().coerceIn(0, 255)
        val g = (yy - 0.344f * uu - 0.714f * vv).toInt().coerceIn(0, 255)
        val b = (yy + 1.772f * uu).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}

/**
 * Follows text blocks from frame to frame. A new reading is matched to an existing block by position (or by equal text nearby),
 * the block moves smoothly, the translation is kept while the text is unchanged, and a block that is no longer seen stays for
 * [CameraOverlay.GRACE_MS] before it goes. Not thread-safe: use it from one thread (the main thread).
 */
class BlockTracker(private val smooth: Float = 0.5f) {
    private var nextId = 1L
    private val tracks = ArrayList<Track>()

    fun current(): List<Track> = tracks.toList()

    fun clear() { tracks.clear() }

    /** Feeds the blocks read in one frame at time [now] (ms). Returns the blocks to draw. */
    fun update(now: Long, dets: List<Det>, translations: (String) -> String?): List<Track> {
        val used = BooleanArray(tracks.size)
        val fresh = ArrayList<Track>()
        for (d in dets) {
            if (CameraOverlay.normalize(d.text).isEmpty()) continue
            // best old block by overlap; fall back to the closest block with the same text
            var best = -1; var bestScore = 0f
            for (i in tracks.indices) {
                if (used[i]) continue
                var s = CameraOverlay.overlap(tracks[i], d)
                if (s < 0.3f && CameraOverlay.sameText(tracks[i].text, d.text)) {
                    val dist = hypot(tracks[i].cx - d.cx, tracks[i].cy - d.cy)
                    if (dist < max(tracks[i].h, d.h) * 3f) s = 0.3f
                }
                if (s >= 0.3f && s > bestScore) { best = i; bestScore = s }
            }
            if (best >= 0) {
                used[best] = true
                val o = tracks[best]
                val same = CameraOverlay.sameText(o.text, d.text)
                val text = if (same) o.text else d.text
                val tr = if (same) o.translated ?: translations(text) else translations(text)
                tracks[best] = o.copy(
                    text = text,
                    cx = CameraOverlay.lerp(o.cx, d.cx, smooth), cy = CameraOverlay.lerp(o.cy, d.cy, smooth),
                    w = CameraOverlay.lerp(o.w, d.w, smooth), h = CameraOverlay.lerp(o.h, d.h, smooth),
                    angle = CameraOverlay.lerpAngle(o.angle, d.angle, smooth),
                    bg = CameraOverlay.lerpColor(o.bg, d.bg, smooth),
                    translated = tr, lastSeen = now, visible = true,
                )
            } else {
                fresh += Track(nextId++, d.text, d.cx, d.cy, d.w, d.h, d.angle, d.bg, translations(d.text), now, true)
            }
        }
        // blocks not seen this frame: keep them for the grace time, then drop
        val kept = ArrayList<Track>()
        for (i in tracks.indices) {
            val t = tracks[i]
            if (i < used.size && used[i]) kept += t
            else if (now - t.lastSeen <= CameraOverlay.GRACE_MS) kept += t.copy(visible = false)
        }
        tracks.clear(); tracks.addAll(kept); tracks.addAll(fresh)
        return current()
    }

    /** A translation arrived: give it to every block whose text is the same. */
    fun setTranslation(text: String, translated: String) {
        for (i in tracks.indices) if (CameraOverlay.sameText(tracks[i].text, text)) tracks[i] = tracks[i].copy(translated = translated)
    }

    /** Drops blocks that have been gone longer than the grace time even if no new frame arrives (e.g. the reader found nothing). */
    fun expire(now: Long): List<Track> {
        tracks.removeAll { now - it.lastSeen > CameraOverlay.GRACE_MS }
        return current()
    }
}

/** What to do about a language that was detected (or chosen) for the text on the camera. */
sealed class LangPlan {
    /** Nothing detected yet. */
    object Unknown : LangPlan()
    /** The text is already in the target language. */
    data class SameAsTarget(val code: String) : LangPlan()
    /** The phone cannot translate this language at all. */
    data class Unsupported(val code: String) : LangPlan()
    /** Ready to translate offline. */
    data class Ready(val code: String) : LangPlan()
    /** A language pack must be downloaded first (one tap). */
    data class NeedPack(val code: String, val missing: List<String>) : LangPlan()
}

object CameraLang {
    const val AUTO = "auto"

    /**
     * Decides what can be done for text in [source] translated to [target]. [downloaded] are the packs on the phone (English is always there),
     * [supported] says whether the translator knows a language code at all.
     */
    fun plan(source: String?, target: String, downloaded: Set<String>, supported: (String) -> Boolean): LangPlan {
        if (source.isNullOrBlank() || source == "und" || source == AUTO) return LangPlan.Unknown
        if (source == target) return LangPlan.SameAsTarget(source)
        if (!supported(source) || !supported(target)) return LangPlan.Unsupported(if (!supported(source)) source else target)
        val missing = listOf(source, target).filter { it != "en" && it !in downloaded }.distinct()
        return if (missing.isEmpty()) LangPlan.Ready(source) else LangPlan.NeedPack(source, missing)
    }

    /** Language Identification speaks "zh"; some codes need mapping to the translator's own ("no" stays "no", "iw" is old Hebrew). */
    fun fromIdentified(code: String?): String? = when {
        code.isNullOrBlank() || code == "und" -> null
        code == "iw" -> "he"
        code == "zh-Latn" || code.endsWith("-Latn") -> code.substringBefore('-')
        code.contains('-') -> code.substringBefore('-')
        else -> code
    }
}

/** Keeps the language that won most of the last few frames, so one wrong guess does not flip the page. */
class LangVote(private val window: Int = 4, private val needed: Int = 2) {
    private val last = ArrayDeque<String?>()
    fun add(code: String?): String? {
        last.addLast(code); while (last.size > window) last.removeFirst()
        val counts = last.filterNotNull().groupingBy { it }.eachCount()
        val top = counts.maxByOrNull { it.value } ?: return null
        return if (top.value >= needed) top.key else null
    }
    fun reset() = last.clear()
}

/**
 * When the source language is "Auto", the text reader must pick a script before it knows the language. This steps through the scripts
 * (Latin first) when a frame gives no usable language, and stays on a script once a language was found.
 */
class AutoScript<T>(private val order: List<T>, private val patience: Int = 2) {
    private var idx = 0
    private var misses = 0
    private val off = HashSet<T>()
    val current: T get() = order[idx]
    /** Call after each analysed frame. [found] = text was read from this frame. */
    fun report(found: Boolean) {
        if (found) { misses = 0; return }
        misses++
        if (misses >= patience) { misses = 0; step() }
    }
    private fun step() {
        for (i in 1..order.size) { val n = (idx + i) % order.size; if (order[n] !in off) { idx = n; return } }
    }
    fun lock(item: T) { if (item !in off) idx = order.indexOf(item).coerceAtLeast(0); misses = 0 }
    /** A script that cannot be used now (its reader is not downloaded): leave it out of the rotation. */
    fun disable(item: T) { if (order.size - off.size > 1) off += item; if (current in off) step() }
    fun enabled(item: T) = item !in off
}
