package com.travelmate.app.logic

/**
 * Turns English number words into digits, so a spoken "twenty five thousand dong" or "a hundred baht" is read like "25000 dong" or "100 baht".
 * Understands one to nineteen, the tens, "hundred", "thousand", "million", "billion", "and" inside a number ("one hundred and five"), a hyphen
 * ("twenty-five") and "a" before a big word ("a thousand"). A word only continues a number when that is how numbers are spoken, so "five five"
 * stays two numbers and "five and ten" stays two numbers. Everything else is left untouched; a lone "a" or "and" is never a number.
 */
object NumberWords {
    private val small = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
    )
    private val tens = mapOf("twenty" to 20, "thirty" to 30, "forty" to 40, "fourty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90)
    private val scales = mapOf("thousand" to 1_000L, "million" to 1_000_000L, "billion" to 1_000_000_000L)

    private fun isNumberWord(w: String) = w in small || w in tens || w == "hundred" || w in scales
    private val token = Regex("""[A-Za-z']+|[^A-Za-z']+""")

    /** A space or a hyphen can sit inside one number; a comma cannot ("five, ten" is two numbers). */
    private fun joins(sep: String) = sep.isNotEmpty() && sep.all { it == ' ' || it == '-' }

    /** Whether [w] may follow what has been read so far ([cur] is the part below the next thousand). */
    private fun fits(w: String, cur: Long, first: Boolean): Boolean {
        val low = cur % 100
        return when {
            w in scales -> first || cur > 0
            w == "hundred" -> first || cur in 1..99
            w in tens || (w in small && small[w]!! >= 10) -> low == 0L
            else -> low == 0L || (low >= 20 && low % 10 == 0L)             // one to nine: after nothing, after "hundred", or after twenty..ninety
        }
    }

    fun replace(text: String): String {
        val parts = token.findAll(text).map { it.value }.toList()
        val out = StringBuilder()
        var i = 0
        while (i < parts.size) {
            val r = readRun(parts, i)
            if (r == null) { out.append(parts[i]); i++ } else { out.append(r.first); i = r.second }
        }
        return out.toString()
    }

    /** The number starting at [start] and the index just after its last word, or null if no number starts there. */
    private fun readRun(parts: List<String>, start: Int): Pair<Long, Int>? {
        // "2 million" and "1.5 thousand" already have their digits: the big word after them is not a number of its own
        val firstWord = parts[start].lowercase()
        if ((firstWord == "hundred" || firstWord in scales) && parts.getOrNull(start - 1)?.trimEnd(' ', '-')?.lastOrNull()?.isDigit() == true) return null
        var j = start
        var total = 0L; var cur = 0L; var any = false; var end = start
        if (parts[j].lowercase() == "a") {                                       // "a hundred", "a thousand"
            val sep = parts.getOrNull(j + 1); val nxt = parts.getOrNull(j + 2)?.lowercase()
            if (sep == null || nxt == null || !joins(sep) || !(nxt == "hundred" || nxt in scales)) return null
            cur = 1; j += 2
        }
        var first = cur == 0L
        while (j < parts.size) {
            val w = parts[j].lowercase()
            if (!isNumberWord(w) || !fits(w, cur, first)) break
            when {
                w in small -> cur += small[w]!!
                w in tens -> cur += tens[w]!!
                w == "hundred" -> cur = (if (cur == 0L) 1 else cur) * 100
                else -> { total += (if (cur == 0L) 1 else cur) * scales[w]!!; cur = 0 }
            }
            any = true; first = false; end = j + 1
            // does the number go on? the next word, or "and" then a word, after a space or hyphen
            val sep = parts.getOrNull(j + 1) ?: break
            if (!joins(sep)) break
            val nxt = parts.getOrNull(j + 2)?.lowercase() ?: break
            if (isNumberWord(nxt)) { j += 2; continue }
            if (nxt == "and" && joins(parts.getOrNull(j + 3) ?: "") && isNumberWord(parts.getOrNull(j + 4)?.lowercase() ?: "")) { j += 4; continue }
            break
        }
        val value = total + cur
        return if (any && value > 0) value to end else null
    }
}
