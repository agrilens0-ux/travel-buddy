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
        val target = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        try { tmp.writeBytes(iv + c.doFinal(jpeg)); if (!tmp.renameTo(target)) throw java.io.IOException("rename failed") }
        catch (e: java.io.IOException) { runCatching { tmp.delete() }; throw e }          // a full phone leaves no half file behind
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
        /** A PDF attachment bigger than this is refused, to keep the encrypted folder (and the backup) small. */
        const val MAX_PDF_BYTES = 8 * 1024 * 1024

        fun isPdf(b: ByteArray) = b.size >= 4 && b[0] == '%'.code.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'D'.code.toByte() && b[3] == 'F'.code.toByte()

        /** The picked file's bytes when it is a PDF no bigger than [MAX_PDF_BYTES]; null otherwise (a photo, or too big). */
        fun readPdf(context: Context, uri: Uri): ByteArray? = runCatching {
            context.contentResolver.openInputStream(uri)?.use { s ->
                val head = ByteArray(4); val n = s.read(head)
                if (n < 4 || !isPdf(head)) return@use null
                val out = java.io.ByteArrayOutputStream().apply { write(head) }
                val buf = ByteArray(16 * 1024)
                while (true) { val r = s.read(buf); if (r < 0) break; out.write(buf, 0, r); if (out.size() > MAX_PDF_BYTES) return@use null }
                out.toByteArray()
            }
        }.getOrNull()

        /** Renders up to [maxPages] pages of a PDF (already decrypted) to bitmaps, using a short-lived private temp file. */
        fun renderPdf(context: Context, pdf: ByteArray, maxPages: Int = 6): List<Bitmap> {
            val tmp = File(context.cacheDir, "pdfview_" + UUID.randomUUID() + ".pdf")
            return try {
                tmp.writeBytes(pdf)
                android.os.ParcelFileDescriptor.open(tmp, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    android.graphics.pdf.PdfRenderer(fd).use { r ->
                        (0 until minOf(r.pageCount, maxPages)).map { i ->
                            r.openPage(i).use { p ->
                                val w = 1100; val h = (w.toFloat() * p.height / p.width).toInt()
                                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE); p.render(it, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                            }
                        }
                    }
                }
            } catch (e: Exception) { emptyList() } finally { tmp.delete() }
        }

        /** Reads a picked photo, shrinks it so the longest side is at most 1600 px, and returns JPEG bytes. */
        fun compress(context: Context, uri: Uri): ByteArray? =
            try { compressOnce(context, uri) } catch (e: OutOfMemoryError) { null }          // a huge photo must never crash the app

        private fun compressOnce(context: Context, uri: Uri): ByteArray? {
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
