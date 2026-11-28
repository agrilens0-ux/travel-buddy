package com.travelmate.app.ai

/**
 * Removes things that must never leave the phone from any text before it is sent to the AI:
 * card numbers, emails, phone numbers, passport/ID numbers, long digit strings, passwords/PINs
 * and API keys. Removal is automatic and the user sees what was removed in the preview.
 * This is a safety net for accidents; it cannot catch everything, which is why the preview exists.
 */
object Scrubber {
    data class Result(val text: String, val removed: List<String>)

    private val apiKey = Regex("""\bsk-[A-Za-z0-9_\-]{16,}""")
    private val email = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9\-]+(\.[A-Za-z0-9\-]+)+""")
    private val secretLabel = Regex("""(?i)\b(password|passcode|passwd|pwd|pin|cvv|cvc|otp)\b(\s*(?:is|:|=)\s*|\s+)(\S+)""")
    private val digitRun = Regex("""\d(?:[ \-]?\d){12,18}""")
    private val idNumber = Regex("""\b[A-Z]{1,2}\d{6,9}\b""")
    private val phone = Regex("""\+?\d[\d\s().\-]{7,}\d""")
    private val longDigits = Regex("""\d{9,}""")
    private val date = Regex("""^\d{4}-\d{1,2}-\d{1,2}$|^\d{1,2}[/.\-]\d{1,2}[/.\-]\d{2,4}$""")

    private fun luhn(digits: String): Boolean {
        var sum = 0
        var alt = false
        for (i in digits.indices.reversed()) {
            var n = digits[i] - '0'
            if (alt) { n *= 2; if (n > 9) n -= 9 }
            sum += n; alt = !alt
        }
        return sum % 10 == 0
    }

    fun scrub(input: String): Result {
        val removed = linkedMapOf<String, Int>()
        fun note(label: String) { removed[label] = (removed[label] ?: 0) + 1 }
        var t = input

        t = apiKey.replace(t) { note("API key"); "[key removed]" }
        t = email.replace(t) { note("email address"); "[email removed]" }
        t = secretLabel.replace(t) { m -> note("password or PIN"); "${m.groupValues[1]}${m.groupValues[2]}[removed]" }
        t = digitRun.replace(t) { m ->
            val digits = m.value.filter(Char::isDigit)
            if (digits.length in 13..19 && luhn(digits)) { note("card number"); "[card number removed]" } else m.value
        }
        t = idNumber.replace(t) { note("passport or ID number"); "[ID number removed]" }
        t = phone.replace(t) { m ->
            val digits = m.value.count(Char::isDigit)
            if (digits < 9 || date.matches(m.value.trim())) m.value else { note("phone number"); "[phone number removed]" }
        }
        t = longDigits.replace(t) { note("long number"); "[number removed]" }

        return Result(t, removed.map { (k, v) -> if (v > 1) "$k x$v" else k })
    }
}
