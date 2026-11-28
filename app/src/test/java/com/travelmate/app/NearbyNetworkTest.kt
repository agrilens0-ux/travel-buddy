package com.travelmate.app

import com.travelmate.app.nearby.Nearby
import com.travelmate.app.nearby.NearbyException
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Nearby against misbehaving servers: errors, slow replies, damaged data, cut connections. All on this computer, no internet. */
class NearbyNetworkTest {
    /** One request, as the fake server hands it to a scenario: answer with [reply], or touch the raw [socket] to misbehave. */
    private class Ex(val socket: Socket) {
        fun reply(code: Int, body: String) {
            val b = body.toByteArray()
            socket.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
        }
    }
    private val servers = mutableListOf<ServerSocket>()
    private val original = Nearby.servers
    private val okJson = """{"elements":[{"type":"node","id":1,"lat":10.777,"lon":106.701,"tags":{"amenity":"pharmacy","name":"Nha Thuoc An"}},{"type":"node","id":2,"lat":10.778,"lon":106.702,"tags":{"amenity":"restaurant","name":"Pho 24","diet:vegetarian":"yes"}}]}"""

    private fun server(handler: (Ex) -> Unit): String {
        val s = ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1")); servers += s
        Thread {
            while (!s.isClosed) {
                val sock = try { s.accept() } catch (e: Exception) { break }
                Thread {
                    try {
                        // read the request headers and body so the client can finish sending
                        val inp = sock.getInputStream(); val head = StringBuilder()
                        while (!head.endsWith("\r\n\r\n")) { val c = inp.read(); if (c < 0) break; head.append(c.toChar()) }
                        val len = Regex("(?i)content-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                        repeat(len) { inp.read() }
                        handler(Ex(sock))
                    } catch (e: Exception) { } finally { runCatching { sock.close() } }
                }.start()
            }
        }.also { it.isDaemon = true }.start()
        return "http://127.0.0.1:${s.localPort}/api/interpreter"
    }

    @Before fun setUp() { Nearby.resetThrottle(); Nearby.readTimeoutMs = 600 }
    @After fun tearDown() { servers.forEach { runCatching { it.close() } }; servers.clear(); Nearby.servers = original; Nearby.readTimeoutMs = 25_000; Nearby.resetThrottle() }

    private fun fetch() = runBlocking { Nearby.fetch(10.7769, 106.7009, 1000) }
    private fun failure(): String = try { fetch(); "no failure" } catch (e: NearbyException) { e.message.orEmpty() }

    @Test fun goodServerWorks() {
        Nearby.servers = listOf(server { it.reply(200, okJson) })
        val p = fetch()
        assertEquals(2, p.size)
        assertEquals(listOf("PHARMACY", "FOOD"), p.map { it.category })
        assertEquals(Nearby.Veg.OPTIONS, Nearby.info(p[1].extra).veg)
    }

    @Test fun busyServerFallsBackToTheNext() {
        Nearby.servers = listOf(server { it.reply(502, "Bad gateway") }, server { it.reply(200, okJson) })
        assertEquals(2, fetch().size)
    }

    @Test fun damagedReplyFallsBackToTheNext() {
        Nearby.servers = listOf(server { it.reply(200, "<html>proxy login page</html>") }, server { it.reply(200, okJson) })
        assertEquals(2, fetch().size)
    }

    @Test fun slowServerTimesOutThenFallsBack() {
        Nearby.servers = listOf(server { Thread.sleep(2_000); it.reply(200, okJson) }, server { it.reply(200, okJson) })
        val t = System.currentTimeMillis()
        assertEquals(2, fetch().size)
        assertTrue("must not wait for the slow server's full reply", System.currentTimeMillis() - t < 1_900)
    }

    @Test fun cutConnectionIsReportedAsUnreachable() {
        Nearby.servers = listOf(server { ex -> ex.socket.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: 5000\r\n\r\n{\"elem".toByteArray()); flush() }; ex.socket.close() })
        val msg = failure()
        assertTrue(msg, msg.contains("did not answer") || msg.contains("could not read"))
    }

    @Test fun everyServerBusyGivesAFriendlyMessage() {
        Nearby.servers = listOf(server { it.reply(429, "rate") }, server { it.reply(504, "timeout") })
        assertEquals("The places service is busy. Try again in a minute.", failure())
    }

    @Test fun nothingListeningGivesAFriendlyMessage() {
        Nearby.servers = listOf("http://127.0.0.1:9/api/interpreter")        // nothing there
        assertTrue(failure().contains("did not answer"))
    }

    @Test fun emptyReplyIsNotAnErrorButIsEmpty() {
        Nearby.servers = listOf(server { it.reply(200, """{"elements":[]}""") })
        assertTrue(fetch().isEmpty())
    }

    @Test fun repeatedUpdatesAreThrottledAfterSuccessOnly() {
        Nearby.servers = listOf(server { it.reply(200, okJson) })
        fetch()
        assertTrue(failure().startsWith("Please wait"))
        Nearby.resetThrottle()
        assertEquals(2, fetch().size)
    }

    @Test fun aFailedAttemptDoesNotBlockTheRetry() {
        Nearby.servers = listOf(server { it.reply(503, "down") })
        failure()
        Nearby.servers = listOf(server { it.reply(200, okJson) })
        assertEquals(2, fetch().size)                                                // no one-minute wait after a failure
    }

    @Test fun freshnessRules() {
        val now = 10_000_000_000L
        assertTrue(Nearby.isFresh(10.0, 106.0, now - 3_600_000, 1000, 10.0005, 106.0, 1000, now))            // 55 m away, 1 h old
        assertFalse(Nearby.isFresh(10.0, 106.0, now - 7 * 3_600_000, 1000, 10.0, 106.0, 1000, now))          // too old
        assertFalse(Nearby.isFresh(10.0, 106.0, now - 3_600_000, 1000, 10.01, 106.0, 1000, now))             // moved 1.1 km
        assertFalse(Nearby.isFresh(10.0, 106.0, now - 3_600_000, 500, 10.0, 106.0, 1000, now))               // saved radius too small
        assertTrue(Nearby.isFresh(10.0, 106.0, now - 3_600_000, 2000, 10.0, 106.0, 500, now))               // saved radius bigger is fine
        assertFalse(Nearby.isFresh(0.0, 0.0, 0L, 0, 10.0, 106.0, 1000, now))                                  // nothing saved yet
    }
}
