package com.travelmate.app.logic

import android.content.Context

/** A problem already worded for the traveller (no space, no connection, ...). */
class DownloadException(message: String) : Exception(message)

/** Refuses a download that cannot fit, instead of failing half-way and leaving junk behind. */
object FreeSpace {
    /** True when [freeBytes] covers [neededBytes] plus a safety margin (the phone needs room to work). */
    fun enough(freeBytes: Long, neededBytes: Long, marginBytes: Long = 50L * 1024 * 1024): Boolean = freeBytes >= neededBytes + marginBytes

    fun mb(bytes: Long) = (bytes / (1024 * 1024)).coerceAtLeast(0)

    /** Throws [DownloadException] naming the shortfall if the phone does not have room for [what] of [neededBytes]. */
    fun require(ctx: Context, neededBytes: Long, what: String) {
        val free = ctx.filesDir.usableSpace
        if (!enough(free, neededBytes)) throw DownloadException("Not enough free storage for $what. It needs about ${mb(neededBytes)} MB plus some room to work, and only ${mb(free)} MB is free. Delete something and try again.")
    }
}
