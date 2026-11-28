package com.travelmate.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max

/**
 * Photos of passports, visas and tickets, stored encrypted (AES-256-GCM) in the app's private folder.
 * Photos are shrunk before saving (about 150-400 KB each) to keep storage low. The real and decoy
 * sessions use separate folders and separate keys.
 */
class DocStore(context: Context, decoy: Boolean) {
    private val app = context.applicationContext
    private val keyEntry = if (decoy) DECOY_KEY else REAL_KEY
    private val dir = File(app.filesDir, if (decoy) "docs_decoy" else "docs")

    private fun key() = SecretKeySpec(DbKey.get(app, keyEntry), "AES")

    /** Encrypts [jpeg] and returns the new file name to store in the database. */
    fun save(jpeg: ByteArray): String {
        dir.mkdirs()
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        val name = UUID.randomUUID().toString() + ".enc"
        File(dir, name).writeBytes(iv + c.doFinal(jpeg))
        return name
    }

    /** Returns the decrypted image bytes, or null if the file is missing or damaged. */
    fun load(name: String): ByteArray? {
        if (name.isEmpty() || name.contains('/') || name.contains('\\')) return null
        val f = File(dir, name)
        if (!f.exists()) return null
        return runCatching {
            val b = f.readBytes()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b.copyOfRange(0, 12)))
            c.doFinal(b, 12, b.size - 12)
        }.getOrNull()
    }

    fun delete(name: String) {
        if (name.isNotEmpty() && !name.contains('/') && !name.contains('\\')) File(dir, name).delete()
    }

    fun deleteAll() { dir.listFiles()?.forEach { it.delete() }; dir.delete() }

    fun files(): List<String> = dir.list()?.toList().orEmpty()

    companion object {
        const val REAL_KEY = "doc_key"
        const val DECOY_KEY = "doc_decoy_key"
        private const val MAX_SIDE = 1600
        private const val QUALITY = 70

        /** Reads a picked photo, shrinks it so the longest side is at most 1600 px, and returns JPEG bytes. */
        fun compress(context: Context, uri: Uri): ByteArray? {
            val cr = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // With inJustDecodeBounds the decoder returns no bitmap by design; only the size is filled in.
            val opened = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
            if (!opened || bounds.outWidth <= 0) return null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE * 2) sample *= 2
            val bmp = cr.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return null
            val scale = MAX_SIDE.toFloat() / max(bmp.width, bmp.height)
            val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
            return java.io.ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }.toByteArray()
        }
    }
}
