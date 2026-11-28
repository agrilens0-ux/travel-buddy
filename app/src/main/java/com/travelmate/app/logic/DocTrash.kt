package com.travelmate.app.logic

/** Deleted documents wait in a trash for 30 days, so a mistaken delete can be undone. */
object DocTrash {
    const val KEEP_DAYS = 30
    private const val DAY = 86_400_000L

    /** Anything deleted before this moment is gone for good. */
    fun cutoff(now: Long): Long = now - KEEP_DAYS * DAY

    /** Whole days left before it is emptied (0 on the last day), never negative. */
    fun daysLeft(deletedAt: Long, now: Long): Int = (KEEP_DAYS - (now - deletedAt) / DAY).toInt().coerceIn(0, KEEP_DAYS)

    /** Visa documents, soonest expiry first; those with no expiry date go last. Expired ones stay visible so they are not forgotten. */
    fun visas(docs: List<com.travelmate.app.data.DocumentItem>): List<com.travelmate.app.data.DocumentItem> =
        docs.filter { it.type == "Visa" }.sortedWith(compareBy({ it.expiryDay == null }, { it.expiryDay ?: 0L }))
}
