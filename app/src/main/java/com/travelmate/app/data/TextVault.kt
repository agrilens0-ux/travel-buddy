package com.travelmate.app.data

import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Private text files (notes, saved conversations, trip plans, imported trips) kept encrypted: AES-256-GCM, the same strength as the document
 * photos, with a key held by the Android Keystore (see [DbKey]). A file starts with the marker "TBE1", then a random 12-byte nonce, then the
 * sealed text. A file WITHOUT the marker is an older plain file: it is read as it is and sealed the next time it is saved, so nothing is lost
 * on update. The pure functions here take the key as bytes, so they can be tested without a phone.
 */
object TextVault {
    /** The name of this key inside [DbKey]; "Erase all data" forgets it together with the files. */
    const val KEY_ENTRY = "text_key"

    private val MAGIC = byteArrayOf('T'.code.toByte(), 'B'.code.toByte(), 'E'.code.toByte(), '1'.code.toByte())
    private const val NONCE = 12
    private const val TAG_BITS = 128

    fun isSealed(bytes: ByteArray): Boolean = bytes.size >= MAGIC.size + NONCE + TAG_BITS / 8 && MAGIC.indices.all { bytes[it] == MAGIC[it] }

    fun seal(key: ByteArray, text: String): ByteArray {
        val nonce = ByteArray(NONCE).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce)) }
        return MAGIC + nonce + c.doFinal(text.toByteArray(Charsets.UTF_8))
    }

    /** The text of a sealed file, or null when it is damaged or the key is wrong. */
    fun open(key: ByteArray, bytes: ByteArray): String? = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, bytes.copyOfRange(MAGIC.size, MAGIC.size + NONCE)))
        String(c.doFinal(bytes, MAGIC.size + NONCE, bytes.size - MAGIC.size - NONCE), Charsets.UTF_8)
    }.getOrNull()

    /** What was read from a file: its text (null if damaged) and whether it was an older plain file that should be sealed on the next save. */
    data class Read(val text: String?, val wasPlain: Boolean)

    /** Reads a file. With no [key] (tests) it is read as plain text. */
    fun read(file: File, key: (() -> ByteArray)?): Read {
        val bytes = file.readBytes()
        if (key == null) return Read(String(bytes, Charsets.UTF_8), false)
        return if (isSealed(bytes)) Read(open(key(), bytes), false) else Read(String(bytes, Charsets.UTF_8), true)
    }

    /** The writer to give [SafeFile.writeTextAtomic]: seals the text, or writes plain text when there is no [key] (tests). */
    fun writer(key: (() -> ByteArray)?, plain: (File, String) -> Unit = { f, t -> f.writeText(t) }): (File, String) -> Unit =
        if (key == null) plain else { f, t ->
            // a Keystore that refuses must look like a failed save (the caller already handles that), never a crash
            val sealed = try { seal(key(), t) } catch (e: Exception) { throw java.io.IOException("could not encrypt", e) }
            f.writeBytes(sealed)
        }
}
