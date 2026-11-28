package com.travelmate.app

import com.travelmate.app.logic.GroupIds
import com.travelmate.app.logic.GroupNearby
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupNearbyTest {
    @Test fun theTagIsStableShortAndDifferentPerGroup() {
        val a = GroupIds.newGroupId(); val b = GroupIds.newGroupId()
        assertEquals(GroupNearby.tag(a), GroupNearby.tag(a)); assertEquals(8, GroupNearby.tag(a).length); assertNotEquals(GroupNearby.tag(a), GroupNearby.tag(b))
        assertTrue("the tag is plain hexadecimal", Regex("[0-9a-f]{8}").matches(GroupNearby.tag(a)))
    }

    @Test fun aPhoneNameRoundTripsAndIsMatchedToItsGroup() {
        val g = GroupIds.newGroupId(); val u = GroupIds.newUserId()
        val p = GroupNearby.parse(GroupNearby.endpointName(g, u))!!
        assertEquals(u, p.userId); assertTrue(GroupNearby.sameGroup(g, p)); assertFalse(GroupNearby.sameGroup(GroupIds.newGroupId(), p))
    }

    @Test fun strangeNamesAreIgnored() {
        val u = GroupIds.newUserId()
        for (bad in listOf("", "hello", "abc|def", "zzzzzzzz|$u", "12345678|nobody", "12345678|$u|extra", "|", "12345678|")) assertNull("'$bad'", GroupNearby.parse(bad))
        assertNotNull(GroupNearby.parse("0a1b2c3d|$u"))
    }

    @Test fun exactlyOneOfTwoPhonesStartsTheConnection() {
        repeat(200) {
            val a = GroupIds.newUserId(); val b = GroupIds.newUserId()
            if (a != b) assertTrue("$a $b", GroupNearby.shouldInitiate(a, b) != GroupNearby.shouldInitiate(b, a))
        }
        val x = GroupIds.newUserId(); assertFalse("a phone never connects to itself", GroupNearby.shouldInitiate(x, x))
    }

    @Test fun permissionsFollowTheAndroidVersion() {
        assertEquals(listOf("android.permission.ACCESS_FINE_LOCATION"), GroupNearby.permissions(30))
        assertTrue(GroupNearby.permissions(31).containsAll(listOf("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_ADVERTISE", "android.permission.BLUETOOTH_CONNECT", "android.permission.ACCESS_FINE_LOCATION")))
        assertTrue(GroupNearby.permissions(33).contains("android.permission.NEARBY_WIFI_DEVICES")); assertFalse(GroupNearby.permissions(33).contains("android.permission.ACCESS_FINE_LOCATION"))
        assertTrue(GroupNearby.permissions(26).isNotEmpty())
    }

    @Test fun everyErrorHasAPlainSentence() { for (c in listOf(8007, 8013, 8034, 8038, 13, 0, -1, 99999)) assertTrue(GroupNearby.explain(c).length > 20) }
}
