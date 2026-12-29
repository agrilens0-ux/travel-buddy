package com.travelmate.app.backup

import android.content.Context
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.DbKey
import com.travelmate.app.data.DocStore
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom

/**
 * Automatic safety copies kept on the phone, so a wrong restore or an accidental wipe can be undone. Each file is an ordinary
 * encrypted backup whose random password is sealed with the phone's own key; the files cannot be read anywhere else.
 * They are not a substitute for a backup file kept off the phone: if the phone is lost, so are they.
 */
object Snapshots {
    const val KEEP = 4
    private const val WEEK = 7L * 24 * 3_600_000

    data class Item(val file: File, val at: Long)

    private fun dir(c: Context) = File(c.applicationContext.filesDir, "snapshots").apply { mkdirs() }

    fun list(c: Context): List<Item> = dir(c).listFiles { f -> f.name.startsWith("snap-") && f.name.endsWith(".tmb") }.orEmpty()
        .mapNotNull { f -> f.name.removePrefix("snap-").removeSuffix(".tmb").toLongOrNull()?.let { Item(f, it) } }.sortedByDescending { it.at }

    fun due(c: Context, now: Long = System.currentTimeMillis()): Boolean = list(c).firstOrNull()?.let { now - it.at >= WEEK } ?: true

    private fun password(): CharArray {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
        val r = SecureRandom()
        return CharArray(32) { chars[r.nextInt(chars.length)] }
    }

    /** Writes a new snapshot and removes the oldest beyond [KEEP]. Returns false if nothing was written (never throws). */
    suspend fun take(c: Context, db: AppDb, now: Long = System.currentTimeMillis()): Boolean = runCatching {
        val pw = password()
        val blob = Backup.export(db, pw, DocStore(c, decoy = false), c)
        val sealed = DbKey.seal(String(pw).toByteArray())
        val out = ByteBuffer.allocate(4 + sealed.size + blob.size).putInt(sealed.size).put(sealed).put(blob).array()
        val f = File(dir(c), "snap-$now.tmb")
        val tmp = File(dir(c), "snap-$now.tmp")
        tmp.writeBytes(out); if (!tmp.renameTo(f)) { tmp.delete(); return@runCatching false }
        list(c).drop(KEEP).forEach { it.file.delete() }
        true
    }.getOrDefault(false)

    /** Puts the snapshot back, replacing current data. A snapshot of the current data is taken first. */
    suspend fun restore(c: Context, db: AppDb, item: Item): Int {
        // read the chosen copy BEFORE taking the new one: taking it removes the oldest copy beyond KEEP, which could be this very file
        val bytes = item.file.readBytes()
        take(c, db)
        val b = ByteBuffer.wrap(bytes)
        val sealed = ByteArray(b.int).also { b.get(it) }
        val blob = ByteArray(b.remaining()).also { b.get(it) }
        val pw = String(DbKey.open(sealed)).toCharArray()
        return Backup.restore(db, blob, pw, DocStore(c, decoy = false), c)
    }

    fun deleteAll(c: Context) { dir(c).listFiles()?.forEach { it.delete() } }
}
