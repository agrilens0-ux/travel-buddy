package com.travelmate.app.logic

/** Pure helpers for showing a photo's text as ONE summary instead of one box per line. */
object CameraSummary {
    /** All the text of the photo, in reading order, as one text. */
    fun joinOriginal(blocks: List<String>): String =
        blocks.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    /**
     * Splits the blocks into a few big pieces (each up to [max] characters, never cutting a block in the middle
     * unless one block alone is longer), so a long sign can be translated together without overloading the translator.
     */
    fun chunks(blocks: List<String>, max: Int = 1500): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        fun flush() { if (cur.isNotEmpty()) { out += cur.toString(); cur.clear() } }
        for (b in blocks.map { it.trim() }.filter { it.isNotEmpty() }) {
            if (b.length > max) {
                flush()
                b.chunked(max).forEach { out += it }
                continue
            }
            if (cur.isNotEmpty() && cur.length + 1 + b.length > max) flush()
            if (cur.isNotEmpty()) cur.append('\n')
            cur.append(b)
        }
        flush()
        return out
    }

    /** Joins translated pieces back into the single translation text. */
    fun joinTranslated(parts: List<String>): String = parts.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
}
