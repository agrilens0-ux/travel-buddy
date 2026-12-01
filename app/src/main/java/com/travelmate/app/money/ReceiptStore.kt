package com.travelmate.app.money

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * Receipt photos kept with an expense. They live in the app's private folder (`files/receipts`), named by the expense id, so nothing else can
 * read them, they never go to the gallery, and no database change is needed. They are NOT part of the backup file (size and privacy), are
 * deleted with their expense, and are erased with all data (AppDb.wipeReal). The decoy never keeps one.
 */
object ReceiptStore {
    private const val PENDING = "pending.jpg"
    private const val MAX_SIDE = 1600

    private fun dir(ctx: Context) = File(ctx.applicationContext.filesDir, "receipts").apply { mkdirs() }

    /** Saves a small copy of the photo as the one waiting for its expense. Returns false if it could not be read. */
    fun stashPending(ctx: Context, uri: Uri): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE * 2) sample *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return false
        val scaled = scale(bmp)
        File(dir(ctx), PENDING).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        true
    }.getOrDefault(false)

    private fun scale(b: Bitmap): Bitmap {
        val m = maxOf(b.width, b.height)
        if (m <= MAX_SIDE) return b
        val f = MAX_SIDE.toFloat() / m
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
    }

    fun hasPending(ctx: Context) = File(dir(ctx), PENDING).exists()
    fun discardPending(ctx: Context) { File(dir(ctx), PENDING).delete() }

    /** Links the waiting photo to the expense that was just saved. */
    fun attach(ctx: Context, expenseId: Long): Boolean {
        val p = File(dir(ctx), PENDING)
        if (!p.exists()) return false
        val t = file(ctx, expenseId); t.delete()
        return p.renameTo(t)
    }

    fun file(ctx: Context, expenseId: Long) = File(dir(ctx), "e$expenseId.jpg")
    fun exists(ctx: Context, expenseId: Long) = file(ctx, expenseId).exists()
    fun delete(ctx: Context, expenseId: Long) { file(ctx, expenseId).delete() }
    fun load(ctx: Context, expenseId: Long): Bitmap? = file(ctx, expenseId).takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }

    fun deleteAll(ctx: Context) { File(ctx.applicationContext.filesDir, "receipts").deleteRecursively() }
}
