package com.travelmate.app.security

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Pure PIN maths (no Android), so it can be unit tested. */
object PinLogic {
    private const val ITERATIONS = 120_000

    fun isValid(pin: String) = pin.length in 4..12 && pin.all { it.isDigit() }

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)).encoded

    fun matches(pin: String, salt: ByteArray, expected: ByteArray): Boolean =
        MessageDigest.isEqual(hash(pin, salt), expected)
}

enum class PinResult { MAIN, DURESS, WRONG }

/**
 * Two PINs: the real one opens your data; the duress PIN opens a harmless decoy instead.
 * Only salted hashes are stored, never the PINs themselves.
 */
class PinStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tm_pin", Context.MODE_PRIVATE)

    fun hasMain() = prefs.contains("main_hash")
    fun hasDuress() = prefs.contains("duress_hash")

    private fun save(prefix: String, pin: String) {
        val salt = PinLogic.newSalt()
        prefs.edit()
            .putString("${prefix}_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("${prefix}_hash", Base64.encodeToString(PinLogic.hash(pin, salt), Base64.NO_WRAP))
            .commit()
    }

    private fun matches(prefix: String, pin: String): Boolean {
        val s = prefs.getString("${prefix}_salt", null) ?: return false
        val h = prefs.getString("${prefix}_hash", null) ?: return false
        return PinLogic.matches(pin, Base64.decode(s, Base64.NO_WRAP), Base64.decode(h, Base64.NO_WRAP))
    }

    fun setMain(pin: String): Boolean {
        if (!PinLogic.isValid(pin)) return false
        if (hasDuress() && matches("duress", pin)) return false   // the two PINs must differ
        save("main", pin); return true
    }

    fun setDuress(pin: String): Boolean {
        if (!PinLogic.isValid(pin) || !hasMain() || matches("main", pin)) return false
        save("duress", pin); return true
    }

    fun removeMain() { prefs.edit().clear().commit() }   // removing the main PIN also removes the duress PIN
    fun removeDuress() { prefs.edit().remove("duress_salt").remove("duress_hash").commit() }

    fun check(pin: String): PinResult {
        val main = matches("main", pin)
        val duress = matches("duress", pin)    // both always computed so timing does not reveal which exists
        return when { main -> PinResult.MAIN; duress -> PinResult.DURESS; else -> PinResult.WRONG }
    }

    /** 0 = never erase. Otherwise real data is erased after this many wrong PINs in a row. */
    var wipeLimit: Int
        get() = prefs.getInt("wipe_limit", 0)
        set(v) { prefs.edit().putInt("wipe_limit", v).commit() }

    var failures: Int
        get() = prefs.getInt("failures", 0)
        private set(v) { prefs.edit().putInt("failures", v).commit() }

    /** Returns true when the limit was reached and real data must now be erased. */
    fun recordFailure(): Boolean {
        failures += 1
        return wipeLimit > 0 && failures >= wipeLimit
    }

    fun resetFailures() { failures = 0; clearDelay() }

    // Brute-force delay (see PinDelay). Kept apart from the erase counter above.
    private fun delayState() = PinDelay.State(
        prefs.getInt("delay_attempts", 0), prefs.getLong("delay_ms", 0L), prefs.getLong("delay_wall", 0L), prefs.getLong("delay_elapsed", 0L),
    )

    /** Milliseconds PIN input stays locked (0 = open). */
    fun delayRemainingMs(): Long =
        PinDelay.remainingMs(delayState(), System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime())

    /** Call after every wrong PIN. Returns the wait that now starts (0 = none). */
    fun registerDelayFailure(): Long {
        val s = PinDelay.afterWrong(delayState(), System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime())
        prefs.edit().putInt("delay_attempts", s.attempts).putLong("delay_ms", s.durationMs)
            .putLong("delay_wall", s.wallAt).putLong("delay_elapsed", s.elapsedAt).commit()
        return s.durationMs
    }

    fun clearDelay() {
        prefs.edit().remove("delay_attempts").remove("delay_ms").remove("delay_wall").remove("delay_elapsed").commit()
    }
}
