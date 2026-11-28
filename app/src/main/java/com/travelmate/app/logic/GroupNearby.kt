package com.travelmate.app.logic

import java.security.MessageDigest

/**
 * The rules for "Sync nearby": how two phones of the same group recognise each other over Bluetooth and Wi-Fi without any internet, and who
 * starts the connection. What is exchanged is the same encrypted update file as when sharing by WhatsApp, so a stranger who connects can read nothing.
 */
object GroupNearby {
    /** The name phones advertise under. All TravelMate groups use it; the group tag below keeps groups apart. */
    const val SERVICE_ID = "com.travelmate.app.group"
    const val SESSION_MS = 5 * 60_000L          // stop by itself after five minutes, to save battery
    const val AGAIN_AFTER_MS = 60_000L          // do not sync with the same friend again for a minute

    /** A short code made from the group ID: phones advertise it so friends in the same group find each other, and other groups are ignored. */
    fun tag(groupId: String): String = MessageDigest.getInstance("SHA-256").digest(groupId.toByteArray()).take(4).joinToString("") { "%02x".format(it) }

    /** What a phone calls itself while searching: the group tag and its owner's unique ID. */
    fun endpointName(groupId: String, userId: String) = "${tag(groupId)}|$userId"

    data class Peer(val tag: String, val userId: String)

    fun parse(name: String): Peer? {
        val parts = name.split('|'); if (parts.size != 2) return null
        return Peer(parts[0], parts[1]).takeIf { Regex("[0-9a-f]{8}").matches(it.tag) && GroupIds.validUser(it.userId) }
    }

    fun sameGroup(groupId: String, peer: Peer) = peer.tag == tag(groupId)

    /** Of any two phones, exactly one starts the connection (the one with the smaller ID), so they never both try at once. */
    fun shouldInitiate(myUserId: String, otherUserId: String) = myUserId < otherUserId

    /** The permissions Android asks for to find and talk to nearby phones, which differ by Android version. */
    fun permissions(sdk: Int): List<String> = when {
        sdk >= 33 -> listOf("android.permission.BLUETOOTH_ADVERTISE", "android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN", "android.permission.NEARBY_WIFI_DEVICES")
        sdk >= 31 -> listOf("android.permission.BLUETOOTH_ADVERTISE", "android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN", "android.permission.ACCESS_FINE_LOCATION")
        else -> listOf("android.permission.ACCESS_FINE_LOCATION")
    }

    /** A plain sentence for a Nearby error code. */
    fun explain(statusCode: Int): String = when (statusCode) {
        8007 -> "Bluetooth is off or not working. Turn on Bluetooth and Wi-Fi and try again."
        8013 -> "Wi-Fi is off or not working. Turn on Wi-Fi and Bluetooth and try again."
        8034, 8035, 8036, 8037, 8038 -> "A permission is missing. Allow Nearby devices for Travel Buddy and try again."
        else -> "Nearby sync could not start (code $statusCode). Check that Bluetooth, Wi-Fi and location are on, then try again."
    }
}
