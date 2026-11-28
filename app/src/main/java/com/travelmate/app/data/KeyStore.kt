package com.travelmate.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Each database passphrase is a random 32-byte value. It is stored only in encrypted form;
 * the wrapping key lives in the phone's hardware-backed Android Keystore and never leaves it.
 * The real data and the decoy data each get their own independent passphrase.
 */
object DbKey {
    private const val ALIAS = "travelmate_db_wrap"
    private const val PREFS = "tm_keys"
    const val REAL = "db_key"
    const val DECOY = "decoy_key"

    fun get(context: Context, entry: String = REAL): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(entry, null)
        if (stored != null) return decrypt(Base64.decode(stored, Base64.NO_WRAP))

        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString(entry, Base64.encodeToString(encrypt(fresh), Base64.NO_WRAP)).apply()
        return fresh
    }

    /** Forgetting the key makes the matching database file permanently unreadable. */
    fun forget(context: Context, entry: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(entry).commit()
    }

    private fun wrapKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    /** Encrypts any small secret with the hardware-backed key (used for the AI API key). */
    fun seal(data: ByteArray): ByteArray = encrypt(data)
    fun open(blob: ByteArray): ByteArray = decrypt(blob)

    private fun encrypt(data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, wrapKey()) }
        return c.iv + c.doFinal(data)
    }

    private fun decrypt(blob: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, wrapKey(), GCMParameterSpec(128, blob.copyOfRange(0, 12)))
        return c.doFinal(blob, 12, blob.size - 12)
    }
}
