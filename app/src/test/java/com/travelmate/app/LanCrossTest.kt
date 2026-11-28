package com.travelmate.app

import com.travelmate.app.logic.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.ServerSocket
import java.util.Base64

/**
 * Android and iPhone code talking to each other over a real TCP connection. Only runs in the cloud-Mac job (.github/workflows/lan-cross.yml),
 * which starts the Swift side at the same time and shares a folder named by TM_LAN_DIR. Anywhere else these tests are skipped.
 */
class LanCrossTest {
    private val dir = System.getenv("TM_LAN_DIR")?.let { File(it) }
    private val vec = JSONObject(File("../docs/ios/swift-vectors.json").readText())
    private val meta = GroupMeta(vec.getString("groupId"), vec.getString("name"), vec.getString("leaderId"), GroupMeta.SMALL)
    private val key = Base64.getUrlDecoder().decode(vec.getString("keyBase64Url"))
    private val t0 = 1_800_000_000_000L
    private fun uid(n: Int) = "TM-0000-0000-" + n.toString(16).uppercase().padStart(4, '0')

    /** The Android phone: Bao, with one expense. */
    private var state = GroupState(
        mapOf(uid(7) to GMember(uid(7), "Bao", "", null, t0, t0)),
        mapOf(GroupIds.itemId(uid(7), 1) to GExpense(GroupIds.itemId(uid(7), 1), uid(7), "Android coffee", 1_234, "USD", "Food", uid(7), listOf(uid(1), uid(7)), t0, t0)),
    )
    private fun file() = GroupCrypto.encrypt(GroupPacket.encode(meta, uid(7), state, t0), meta.groupId, key)
    private fun open(blob: ByteArray) { state = GroupMerge.merge(state, GroupPacket.decode(GroupCrypto.decrypt(blob, key)).state, meta).state }

    private fun waitFor(f: File, seconds: Int = 300): String {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (System.currentTimeMillis() < end) { if (f.exists() && f.readText().isNotBlank()) return f.readText().trim(); Thread.sleep(250) }
        throw AssertionError("timed out waiting for ${f.name}")
    }

    @Test fun androidAsksTheSwiftServer() {
        assumeTrue(dir != null)
        val port = waitFor(File(dir, "swift-port.txt")).toInt()
        val reply = LanExchange.ask("127.0.0.1", port, file(), readMs = 30_000)
        assertNotNull("the Swift phone must answer a member", reply)
        open(reply!!)
        assertTrue("Android now knows the iPhone's leader", state.members.containsKey(uid(1)))
        assertTrue("and the iPhone's expense", state.expenses.values.any { it.title == "Swift lunch" && it.amountMinor == 4_500L })
        assertTrue("and still its own", state.expenses.values.any { it.title == "Android coffee" })
        File(dir, "android-client-ok.txt").writeText("ok")
    }

    @Test fun androidServesTheSwiftClient() {
        assumeTrue(dir != null)
        ServerSocket(0).use { server ->
            server.soTimeout = 300_000
            File(dir, "kt-port.txt").writeText(server.localPort.toString())
            LanExchange.answer(server.accept(), 30_000) { blob ->
                if (GroupCrypto.peekGroup(blob) != meta.groupId) null else { open(blob); file() }
            }
        }
        assertTrue("Android now knows the iPhone's leader", state.members.containsKey(uid(1)))
        assertTrue("and the iPhone's expense", state.expenses.values.any { it.title == "Swift lunch" && it.amountMinor == 4_500L })
        assertEquals(2, state.members.size)
        File(dir, "android-server-ok.txt").writeText("ok")
    }
}
