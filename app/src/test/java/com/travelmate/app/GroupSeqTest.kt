package com.travelmate.app

import com.travelmate.app.logic.GroupIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupSeqTest {
    private val me = "TM-AAAA-BBBB-CCCC"
    private val friend = "TM-DDDD-EEEE-FFFF"

    @Test fun readsTheCounterOutOfAnItemId() {
        assertEquals(17L, GroupIds.seqOf("$me/17"))
        assertEquals(0L, GroupIds.seqOf("nonsense"))
    }

    @Test fun nextCounterIsAboveEverythingOfMineAndNeverGoesDown() {
        val ids = listOf("$me/1", "$me/7", "$friend/50", "$me/3")
        assertEquals(8L, GroupIds.nextSeqAfter(ids, me, 1L))                // my highest is 7: next is 8; the friend's 50 does not count
        assertEquals(20L, GroupIds.nextSeqAfter(ids, me, 20L))              // an already higher counter is kept
        assertEquals(1L, GroupIds.nextSeqAfter(emptyList(), me, 1L))
    }

    @Test fun aFreshJoinSeedsFarAboveAnySmallCounterYetFitsTheFileFormat() {
        val now = 1_798_000_000_000L                                          // late December 2026
        val seed = GroupIds.seedSeq(now)
        assertTrue(seed > 1000L)                                              // above counters of someone who used the group before
        assertTrue(GroupIds.validItem(GroupIds.itemId(me, seed)))             // at most 9 digits, so a friend's phone accepts the id
        assertTrue(GroupIds.seedSeq(now + 60_000L) > seed)                    // a later rejoin starts higher still
        assertEquals(1L, GroupIds.seedSeq(0L))                                // never below 1
        assertTrue(GroupIds.validItem(GroupIds.itemId(me, GroupIds.seedSeq(4_000_000_000_000L))))   // the year 2096 still fits
    }
}
