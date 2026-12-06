package com.travelmate.app.logic

/** When one position reading is good enough to stop listening (SOS and Nearby need one fix, not a stream). Pure, so it is unit-tested. */
object FixPolicy {
    const val GOOD_ENOUGH_M = 150f

    /** True for a reading with a known accuracy of 150 m or better. A reading with no accuracy, or a vague one, keeps the listener running. */
    fun settled(accuracyM: Float?): Boolean = accuracyM != null && accuracyM >= 0f && accuracyM <= GOOD_ENOUGH_M
}
