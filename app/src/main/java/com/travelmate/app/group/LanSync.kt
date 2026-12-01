package com.travelmate.app.group

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.travelmate.app.data.TravelGroup
import com.travelmate.app.logic.GroupException
import com.travelmate.app.logic.GroupLan
import com.travelmate.app.logic.LanException
import com.travelmate.app.logic.LanExchange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.net.ServerSocket
import java.util.concurrent.Executors

/**
 * Sync on Wi-Fi (docs/LAN_SYNC.md): friends of this group on the same Wi-Fi, or on one phone's hotspot, find each other through Bonjour and swap
 * the group's encrypted update file directly. An iPhone speaks the same thing. A stranger who connects gets no answer, and everything is
 * protected by the group's secret key. It stops by itself after five minutes.
 */
class LanSync(context: Context, private val repo: GroupRepo, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val nsd = app.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val _state = MutableStateFlow(NearbyState())
    val state: StateFlow<NearbyState> = _state

    private var group: TravelGroup? = null
    private var me = ""
    private var server: ServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private var lock: WifiManager.MulticastLock? = null
    private var timer: Job? = null
    private var hint: Job? = null
    private val pool = Executors.newCachedThreadPool()
    private val results: MutableList<String> = java.util.Collections.synchronizedList(ArrayList<String>())
    private val recent = java.util.concurrent.ConcurrentHashMap<String, Long>()                 // friend's ID -> when we last synced
    private val resolving = java.util.ArrayDeque<NsdServiceInfo>()
    private var resolveBusy = false
    private var ourName = ""
    private val active = java.util.concurrent.atomic.AtomicInteger(0)                          // accepted connections being served now
    @Volatile private var seenAny = false

    private fun push(status: String, running: Boolean = _state.value.running) { _state.value = NearbyState(running, status, results.toList()) }

    /** Starts announcing this phone and looking for friends of [g]. */
    suspend fun start(g: TravelGroup, myUserId: String) {
        stop(null)
        group = g; me = myUserId; results.clear(); recent.clear(); seenAny = false; resolving.clear(); resolveBusy = false
        try {
            lock = (app.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("travelmate-lan").apply { setReferenceCounted(false); acquire() }
            val ss = ServerSocket(0).also { server = it }
            pool.execute { acceptLoop(ss) }
            ourName = "tm-" + java.util.UUID.randomUUID().toString().take(8)
            val info = NsdServiceInfo().apply {
                serviceName = ourName; serviceType = GroupLan.SERVICE_TYPE + "."; port = ss.localPort
                GroupLan.txt(listOf(g.groupId), me).forEach { (k, v) -> setAttribute(k, v) }
            }
            registration = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(i: NsdServiceInfo) { ourName = i.serviceName }
                override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) { push(GroupLan.explain("other"), running = false); stop(null) }
                override fun onServiceUnregistered(i: NsdServiceInfo) {}
                override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
            }
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration)
            discovery = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(t: String) {}
                override fun onStartDiscoveryFailed(t: String, code: Int) { push(GroupLan.explain("permission"), running = false); stop(null) }
                override fun onStopDiscoveryFailed(t: String, code: Int) {}
                override fun onDiscoveryStopped(t: String) {}
                override fun onServiceFound(i: NsdServiceInfo) { if (i.serviceName != ourName) enqueue(i) }
                override fun onServiceLost(i: NsdServiceInfo) {}
            }
            nsd.discoverServices(GroupLan.SERVICE_TYPE + ".", NsdManager.PROTOCOL_DNS_SD, discovery)
        } catch (e: Exception) {
            stop(null); push(GroupLan.explain("other") + " (${e.message ?: e.javaClass.simpleName})", running = false); return
        }
        push("Looking for friends of this group on the same Wi-Fi. Ask them to open \"Sync on Wi-Fi\" in the same group, and keep this screen open.", running = true)
        timer = scope.launch { delay(GroupLan.SESSION_MS); stop("Stopped after 5 minutes to save battery. Tap Sync on Wi-Fi to search again.") }
        hint = scope.launch { delay(25_000); if (!seenAny && _state.value.running) push(GroupLan.explain("isolated")) }
    }

    /** Stops announcing and searching. [message] is shown afterwards (null to just clear). */
    fun stop(message: String?) {
        timer?.cancel(); timer = null; hint?.cancel(); hint = null
        registration?.let { runCatching { nsd.unregisterService(it) } }; registration = null
        discovery?.let { runCatching { nsd.stopServiceDiscovery(it) } }; discovery = null
        runCatching { server?.close() }; server = null
        runCatching { lock?.release() }; lock = null
        synchronized(resolving) { resolving.clear(); resolveBusy = false }
        if (message != null) push(message, running = false) else if (_state.value.running) _state.value = NearbyState(false, "", results.toList())
    }

    // ---------------- finding friends ----------------
    private fun enqueue(i: NsdServiceInfo) { synchronized(resolving) { resolving.add(i) }; next() }

    private fun next() {
        val i = synchronized(resolving) { if (resolveBusy) return; resolving.poll()?.also { resolveBusy = true } } ?: return
        @Suppress("DEPRECATION")
        nsd.resolveService(i, object : NsdManager.ResolveListener {
            override fun onResolveFailed(s: NsdServiceInfo, code: Int) { done() }
            override fun onServiceResolved(s: NsdServiceInfo) { done(); resolved(s) }
            private fun done() { synchronized(resolving) { resolveBusy = false }; next() }
        })
    }

    private fun resolved(s: NsdServiceInfo) {
        val g = group ?: return
        val txt = s.attributes.mapValues { (_, v) -> String(v ?: ByteArray(0)) }
        val peer = GroupLan.parseTxt(txt) ?: return
        if (peer.userId == me || g.groupId !in GroupLan.shared(listOf(g.groupId), peer)) return           // other groups, and ourselves, are ignored
        seenAny = true
        if (!GroupLan.shouldInitiate(me, peer.userId) || recentlySynced(peer.userId)) return
        val host = s.host?.hostAddress ?: return
        pool.execute { connect(host, s.port, peer.userId) }
    }

    private fun recentlySynced(userId: String) = (recent[userId] ?: 0L) > System.currentTimeMillis() - GroupLan.AGAIN_AFTER_MS

    // ---------------- talking ----------------
    private fun connect(host: String, port: Int, friend: String) {
        val g = group ?: return
        try {
            push("Found a friend's phone. Exchanging updates…")
            val reply = runBlocking { val mine = repo.export(g.groupId); LanExchange.ask(host, port, mine) } ?: run { push("That phone did not answer. It may not be in this group."); return }
            val r = runBlocking { repo.import(reply) }
            recent[friend] = System.currentTimeMillis()
            report(friend, r)
        } catch (e: LanException) { push(e.message ?: "The exchange failed. Stay on the same Wi-Fi and it will try again.") }
        catch (e: GroupException) { push(e.message ?: "The update could not be opened.") }
        catch (e: Exception) { push("The exchange failed: ${e.message ?: e.javaClass.simpleName}") }
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (!ss.isClosed) {
            val c = try { ss.accept() } catch (e: Exception) { return }
            if (active.incrementAndGet() > LanExchange.MAX_CONNECTIONS) { active.decrementAndGet(); runCatching { c.close() }; continue }   // too many at once: drop the extra
            try { pool.execute {
              try {
                LanExchange.answer(c, LanExchange.ACCEPT_READ_MS) { blob ->
                    val g = group
                    if (g == null || com.travelmate.app.logic.GroupCrypto.peekGroup(blob) != g.groupId) null       // a stranger, or another group, learns nothing
                    else runBlocking {
                        val r = repo.import(blob)                                                                    // a file that does not open throws, and the connection is closed silently
                        val who = com.travelmate.app.logic.GroupPacket.decode(com.travelmate.app.logic.GroupCrypto.decrypt(blob, com.travelmate.app.logic.GroupIds.keyBytes(g.keyB64)!!)).senderId
                        report(who, r)
                        repo.export(g.groupId)
                    }
                }
              } catch (e: Throwable) { /* a hostile or broken peer must never crash the app */ }
              finally { active.decrementAndGet() }
            } } catch (e: Throwable) { active.decrementAndGet(); runCatching { c.close() } }
        }
    }

    private fun report(friendId: String, r: ImportOutcome) {
        val g = group ?: return
        val name = runBlocking { repo.state(g.groupId).members[friendId]?.name } ?: "a friend"
        results += "Synced with $name: ${r.newPeople} new people, ${r.newExpenses} new expenses, ${r.changedExpenses} changed, ${r.newNotices} new notices."
        push("Synced with $name. Still looking for others.")
    }
}
