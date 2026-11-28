package com.travelmate.app

import com.travelmate.app.logic.*
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Two phones on one computer: real TCP connections on the loopback address, with the real group files, key and merge. */
class LanExchangeTest {
    private val t0 = 1_800_000_000_000L
    private fun uid(n: Int) = "TM-0000-0000-" + n.toString(16).uppercase().padStart(4, '0')
    private val meta = GroupMeta("G-0000000000C3", "Trip", uid(1), GroupMeta.SMALL)
    private val key = ByteArray(32) { (it * 3 + 7).toByte() }

    /** One phone: what it knows, and how it opens and makes update files. */
    private inner class Phone(val id: Int, var state: GroupState) {
        fun file() = GroupCrypto.encrypt(GroupPacket.encode(meta, uid(id), state, t0), meta.groupId, key)
        fun open(blob: ByteArray, k: ByteArray = key): MergeResult {
            val r = GroupMerge.merge(state, GroupPacket.decode(GroupCrypto.decrypt(blob, k)).state, meta); state = r.state; return r
        }
        /** What this phone does when a friend connects: open the file, and answer with its own (after merging). Strangers get no answer. */
        fun handler(): (ByteArray) -> ByteArray? = { blob ->
            if (GroupCrypto.peekGroup(blob) != meta.groupId) null else { open(blob); file() }
        }
    }

    private fun m(n: Int, name: String) = GMember(uid(n), name, "", null, t0, t0)
    private fun e(owner: Int, seq: Long, amount: Long) = GExpense(GroupIds.itemId(uid(owner), seq), uid(owner), "Dinner $seq", amount, "USD", "Food", uid(owner), listOf(uid(1), uid(2)), t0, t0)
    private fun st(ms: List<GMember>, es: List<GExpense> = emptyList()) = GroupState(ms.associateBy { it.userId }, es.associateBy { it.id })

    /** Runs the accepting side on a thread and returns its port, plus the thread. */
    private fun serve(readMs: Int = 2000, handler: (ByteArray) -> ByteArray?): Pair<ServerSocket, Thread> {
        val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        val th = thread { try { LanExchange.answer(server.accept(), readMs, handler) } catch (e: Exception) { } }
        return server to th
    }

    @Test fun twoPhonesEndUpKnowingTheSameThings() {
        val a = Phone(1, st(listOf(m(1, "Asha")), listOf(e(1, 1, 5_000)))); val b = Phone(2, st(listOf(m(2, "Ben")), listOf(e(2, 1, 700))))
        val (server, th) = serve(handler = b.handler())
        val reply = LanExchange.ask("127.0.0.1", server.localPort, a.file(), readMs = 2000)
        th.join(3000); server.close()
        assertTrue(reply != null); val r = a.open(reply!!)
        assertEquals(1, r.newMembers); assertEquals(1, r.newExpenses)
        assertEquals(setOf(uid(1), uid(2)), a.state.members.keys); assertEquals(a.state.expenses.keys, b.state.expenses.keys); assertEquals(2, b.state.expenses.size)     // the answer was made after merging
        assertEquals(GroupSplit.settle(a.state), GroupSplit.settle(b.state))
    }

    @Test fun aStrangerWithoutTheKeyGetsNoAnswerAtAll() {
        val b = Phone(2, st(listOf(m(2, "Ben")), listOf(e(2, 1, 700))))
        val (server, th) = serve(handler = b.handler())
        val stranger = GroupCrypto.encrypt(GroupPacket.encode(meta, uid(9), st(listOf(m(9, "Eve"))), t0), meta.groupId, ByteArray(32) { 1 })     // right group, wrong key
        val reply = LanExchange.ask("127.0.0.1", server.localPort, stranger, readMs = 2000)
        th.join(3000); server.close()
        assertNull(reply); assertEquals(setOf(uid(2)), b.state.members.keys)                    // nothing was learned and nothing was added
    }

    @Test fun aFileForAnotherGroupAndPlainGarbageGetNoAnswer() {
        val b = Phone(2, st(listOf(m(2, "Ben"))))
        val other = GroupCrypto.encrypt(GroupPacket.encode(GroupMeta("G-0000000000D4", "Other", uid(9), 12), uid(9), st(listOf(m(9, "Eve"))), t0), "G-0000000000D4", key)
        run { val (s, th) = serve(handler = b.handler()); assertNull(LanExchange.ask("127.0.0.1", s.localPort, other)); th.join(3000); s.close() }
        run { val (s, th) = serve(handler = b.handler()); Socket("127.0.0.1", s.localPort).use { it.getOutputStream().apply { write("GET / HTTP/1.1\r\n\r\n".toByteArray()); flush() }; assertEquals(-1, it.getInputStream().read()) }; th.join(3000); s.close() }
    }

    @Test fun anOversizedOrEmptyLengthIsRefusedBeforeAnythingIsRead() {
        for (header in listOf(byteArrayOf(0x54, 0x4d, 0x4c, 0x31, 0x00, 0x80.toByte(), 0x00, 0x01), byteArrayOf(0x54, 0x4d, 0x4c, 0x31, 0, 0, 0, 0))) {
            var called = false
            val (s, th) = serve { called = true; null }
            Socket("127.0.0.1", s.localPort).use { it.getOutputStream().apply { write(header); flush() }; assertEquals(-1, it.getInputStream().read()) }
            th.join(3000); s.close(); assertTrue("the handler must never see a refused message", !called)
        }
    }

    @Test fun aPhoneThatStopsHalfWayOrGoesQuietDoesNotHangTheOtherOne() {
        val (s, th) = serve(readMs = 300) { fail("must not be called"); null }
        Socket("127.0.0.1", s.localPort).use { it.getOutputStream().apply { write(GroupLan.frame(ByteArray(100)).copyOf(40)); flush() }; Thread.sleep(600) }
        th.join(3000); s.close(); assertTrue(!th.isAlive)
        val (s2, th2) = serve(readMs = 300) { null }
        Socket("127.0.0.1", s2.localPort).use { /* connects and says nothing */ Thread.sleep(600) }
        th2.join(3000); s2.close(); assertTrue(!th2.isAlive)
    }

    @Test fun theConnectingSideGivesUpPlainlyWhenNobodyIsListeningOrTheAnswerIsBroken() {
        val s = ServerSocket(0, 1, InetAddress.getLoopbackAddress()); val port = s.localPort; s.close()
        try { LanExchange.ask("127.0.0.1", port, ByteArray(10)); fail("should not connect") } catch (e: LanException) { assertTrue(e.message!!.contains("could not be reached")) }
        val bad = ServerSocket(0, 1, InetAddress.getLoopbackAddress()); val t = thread { bad.accept().use { c -> c.getInputStream().read(ByteArray(64)); c.getOutputStream().write("junk junk junk".toByteArray()); c.getOutputStream().flush(); Thread.sleep(200) } }
        try { LanExchange.ask("127.0.0.1", bad.localPort, ByteArray(10), readMs = 1000); fail("should refuse junk") } catch (e: LanException) { assertTrue(e.message!!.contains("not a Travel Buddy")) }
        t.join(3000); bad.close()
    }

    @Test fun aBigGroupFileTravelsInOnePiece() {
        val big = Phone(1, st(listOf(m(1, "Asha")), (1..300L).map { e(1, it, 1_000 + it) })); val b = Phone(2, st(listOf(m(2, "Ben"))))
        val (server, th) = serve(readMs = 5000, handler = b.handler())
        val reply = LanExchange.ask("127.0.0.1", server.localPort, big.file(), readMs = 5000)
        th.join(5000); server.close()
        assertEquals(300, b.state.expenses.size); assertTrue(reply != null && reply.size > 100)
        assertArrayEquals(GroupCrypto.encrypt(ByteArray(0), meta.groupId, key).copyOf(18), reply!!.copyOf(18))       // the answer starts with the same visible group header
    }
}
