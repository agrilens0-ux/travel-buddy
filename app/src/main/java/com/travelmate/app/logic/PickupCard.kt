package com.travelmate.app.logic

/** Pure helpers for the "Pickup name card": the big card you hold up at the airport. */
object PickupCard {
    fun title(guestName: String?): String {
        val g = guestName?.trim().orEmpty()
        return if (g.isEmpty()) "Welcome" else "Welcome $g"
    }

    /** Name size in sp for the big card. Long names get smaller so they still fit in two or three lines. */
    fun nameSizeSp(guestName: String?): Int {
        val n = guestName?.trim().orEmpty().length
        return when {
            n <= 10 -> 64
            n <= 18 -> 52
            n <= 28 -> 42
            n <= 40 -> 34
            else -> 28
        }
    }
}
