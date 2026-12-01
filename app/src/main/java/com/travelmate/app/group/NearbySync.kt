package com.travelmate.app.group

import android.content.Context
import android.os.ParcelFileDescriptor
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.travelmate.app.data.TravelGroup
import com.travelmate.app.logic.GroupCrypto
import com.travelmate.app.logic.GroupException
import com.travelmate.app.logic.GroupNearby
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File

/** What the screen shows while syncing with phones nearby. */
data class NearbyState(val running: Boolean = false, val status: String = "", val results: List<String> = emptyList())

/**
 * Sync with friends' phones that are close by, over Bluetooth and Wi-Fi, with no internet (Google Nearby Connections).
 * Both phones open "Sync nearby" in the same group. They find each other by a short group tag, one of them starts the connection, and each sends
 * the other its encrypted update file, which the other opens exactly as if it had come by WhatsApp: same key, same safe merge. A stranger who
 * connects can read nothing, because everything is encrypted with the group's secret key. It stops by itself after five minutes.
 */
class NearbySync(context: Context, private val repo: GroupRepo, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val client: ConnectionsClient = Nearby.getConnectionsClient(app)
    private val _state = MutableStateFlow(NearbyState())
    val state: StateFlow<NearbyState> = _state

    private var group: TravelGroup? = null
    private var me = ""
    private var timer: Job? = null
    private val peers = java.util.concurrent.ConcurrentHashMap<String, GroupNearby.Peer>()                // connection id -> who is on the other end
    private val sent: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet(); private val got: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val outgoing = java.util.concurrent.ConcurrentHashMap<Long, String>()                          // payload id -> connection id
    private val incoming = java.util.concurrent.ConcurrentHashMap<Long, Payload>()
    private val recent = java.util.concurrent.ConcurrentHashMap<String, Long>()                            // friend's ID -> when we last synced
    private val results: MutableList<String> = java.util.Collections.synchronizedList(ArrayList<String>())

    private fun push(status: String, running: Boolean = _state.value.running) { _state.value = NearbyState(running, status, results.toList()) }

    /** Starts searching and advertising. Needs the permissions in [GroupNearby.permissions] to be granted first. */
    suspend fun start(g: TravelGroup, myUserId: String) {
        stop(null)
        group = g; me = myUserId; results.clear(); sent.clear(); got.clear(); peers.clear(); recent.clear()
        try {
            val strategy = Strategy.P2P_CLUSTER
            client.startAdvertising(GroupNearby.endpointName(g.groupId, me), GroupNearby.SERVICE_ID, lifecycle, AdvertisingOptions.Builder().setStrategy(strategy).build()).await()
            client.startDiscovery(GroupNearby.SERVICE_ID, discovery, DiscoveryOptions.Builder().setStrategy(strategy).build()).await()
        } catch (e: ApiException) {
            client.stopAllEndpoints(); push(GroupNearby.explain(e.statusCode), running = false); return
        } catch (e: Exception) {
            client.stopAllEndpoints(); push("Nearby sync could not start: ${e.message ?: e.javaClass.simpleName}", running = false); return
        }
        push("Searching for friends of this group nearby. Ask them to open \"Sync nearby\" in the same group, and keep this screen open.", running = true)
        timer = scope.launch { delay(GroupNearby.SESSION_MS); stop("Stopped after 5 minutes to save battery. Tap Sync nearby to search again.") }
    }

    /** Stops searching. [message] is shown afterwards (null to just clear). */
    fun stop(message: String?) {
        timer?.cancel(); timer = null
        runCatching { client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints() }
        runCatching { File(app.cacheDir, "nearby").deleteRecursively() }          // the copies made for sending are not kept
        if (message != null) push(message, running = false) else if (_state.value.running) _state.value = NearbyState(false, "", results.toList())
    }

    private fun recentlySynced(userId: String) = (recent[userId] ?: 0L) > System.currentTimeMillis() - GroupNearby.AGAIN_AFTER_MS

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            val g = group ?: return
            val peer = GroupNearby.parse(info.endpointName) ?: return
            if (!GroupNearby.sameGroup(g.groupId, peer) || peer.userId == me) return        // other groups, and ourselves, are ignored
            peers[id] = peer
            if (GroupNearby.shouldInitiate(me, peer.userId) && !recentlySynced(peer.userId)) {
                client.requestConnection(GroupNearby.endpointName(g.groupId, me), id, lifecycle).addOnFailureListener { push("Could not reach a friend's phone yet; still searching.") }
            }
        }
        override fun onEndpointLost(id: String) { peers.remove(id) }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            val g = group; val peer = GroupNearby.parse(info.endpointName)
            if (g == null || peer == null || !GroupNearby.sameGroup(g.groupId, peer) || peer.userId == me) { client.rejectConnection(id); return }
            peers[id] = peer
            client.acceptConnection(id, payloads)
        }
        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (result.status.isSuccess) { push("Connected to a friend's phone. Exchanging updates…"); sendMine(id) } else peers.remove(id)
        }
        override fun onDisconnected(id: String) { sent.remove(id); got.remove(id) }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) { if (payload.type == Payload.Type.FILE) incoming[payload.id] = payload }
        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) {
            when (update.status) {
                PayloadTransferUpdate.Status.SUCCESS -> {
                    if (outgoing.remove(update.payloadId) != null) { sent += id; finishIfDone(id) }
                    else incoming.remove(update.payloadId)?.let { p -> scope.launch(Dispatchers.IO) { received(id, p) } }
                }
                PayloadTransferUpdate.Status.FAILURE, PayloadTransferUpdate.Status.CANCELED -> push("The exchange with a friend's phone was interrupted. Stay close and it will try again.")
                else -> {}
            }
        }
    }

    private fun sendMine(id: String) {
        val g = group ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val dir = File(app.cacheDir, "nearby").apply { mkdirs() }
                val f = File(dir, "out-${System.nanoTime()}.bin").apply { writeBytes(repo.export(g.groupId)) }
                val p = Payload.fromFile(f)
                outgoing[p.id] = id
                client.sendPayload(id, p)
            } catch (e: Exception) { push("Could not send the update: ${e.message ?: e.javaClass.simpleName}") }
        }
    }

    private suspend fun received(id: String, p: Payload) {
        val g = group ?: return
        val who = peers[id]
        try {
            val pfd: ParcelFileDescriptor = p.asFile()?.asParcelFileDescriptor() ?: throw GroupException("Nothing was received.")
            val bytes = ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16 * 1024); var total = 0
                while (true) { val n = input.read(buf); if (n < 0) break; total += n; if (total > GroupCrypto.MAX_FILE_BYTES) throw GroupException("The update was too big."); out.write(buf, 0, n) }
                out.toByteArray()
            }
            val r = repo.import(bytes)
            who?.let { recent[it.userId] = System.currentTimeMillis() }
            val name = who?.let { repo.state(g.groupId).members[it.userId]?.name } ?: "a friend"
            results += "Synced with $name: ${r.newPeople} new people, ${r.newExpenses} new expenses, ${r.changedExpenses} changed, ${r.newNotices} new notices."
            got += id
            push("Synced with $name. Still searching for others.")
            finishIfDone(id)
        } catch (e: GroupException) { push(e.message ?: "The update could not be opened.") }
        catch (e: Exception) { push("The update could not be read: ${e.message ?: e.javaClass.simpleName}") }
    }

    private fun finishIfDone(id: String) { if (id in sent && id in got) client.disconnectFromEndpoint(id) }
}
