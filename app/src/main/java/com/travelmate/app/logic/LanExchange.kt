package com.travelmate.app.logic

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket

class LanException(message: String) : Exception(message)

/**
 * One exchange over a TCP connection, as described in docs/LAN_SYNC.md. Plain sockets and no Android, so it can be tested with two threads
 * on one computer. The one who connects calls [ask]; the one who accepts calls [answer].
 */
object LanExchange {
    const val FIRST_CHUNK = 64 * 1024
    const val TOTAL_READ_MS = 60_000L
    /** At most this many accepted connections are served at once; extra ones are dropped at once. */
    const val MAX_CONNECTIONS = 4
    /** A short wait for the first bytes of an accepted connection, so idle ones free their place quickly. */
    const val ACCEPT_READ_MS = 8_000

    /** Reads exactly one frame. Returns null if the other side closed before sending anything. Throws [LanException] for anything wrong. */
    fun readFrame(input: InputStream): ByteArray? {
        val head = ByteArray(GroupLan.HEADER)
        var got = 0
        try {
            while (got < 4) { val n = input.read(head, got, 4 - got); if (n < 0) { if (got == 0) return null; throw EOFException() }; got += n }
            if (GroupLan.parse(head, 4) is GroupLan.Parsed.Bad) throw LanException("That was not a Travel Buddy Wi-Fi message.")
            while (got < GroupLan.HEADER) { val n = input.read(head, got, GroupLan.HEADER - got); if (n < 0) throw EOFException(); got += n }
            val p = GroupLan.parse(head, GroupLan.HEADER)
            if (p is GroupLan.Parsed.Bad) throw LanException("That message had a bad size.")
            val missing = (p as GroupLan.Parsed.NeedMore).missing ?: throw LanException("That message was incomplete.")
            // Never allocate the claimed size up front: a hostile phone can claim 8 MB and send nothing. The buffer grows only as data arrives.
            var payload = ByteArray(minOf(missing, FIRST_CHUNK))
            var off = 0
            val deadline = System.currentTimeMillis() + TOTAL_READ_MS            // a phone that drips one byte at a time cannot hold the connection forever
            while (off < missing) {
                if (off == payload.size) payload = payload.copyOf(minOf(missing, maxOf(payload.size * 2, payload.size + FIRST_CHUNK)))
                val n = input.read(payload, off, payload.size - off)
                if (n < 0) throw EOFException()
                off += n
                if (System.currentTimeMillis() > deadline) throw java.net.SocketTimeoutException()
            }
            return payload
        } catch (e: EOFException) { throw LanException("The other phone stopped in the middle of sending.") }
        catch (e: java.net.SocketTimeoutException) { throw LanException("The other phone took too long.") }
        catch (e: IOException) { throw LanException("The connection to the other phone failed.") }
    }

    /** The side that connects: sends [mine] and returns the other phone's answer, or null if it answered nothing (it is not in this group). */
    fun ask(host: String, port: Int, mine: ByteArray, connectMs: Int = GroupLan.CONNECT_MS, readMs: Int = GroupLan.READ_MS): ByteArray? {
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), connectMs); s.soTimeout = readMs; s.tcpNoDelay = true
                s.getOutputStream().apply { write(GroupLan.frame(mine)); flush() }
                return readFrame(s.getInputStream())
            }
        } catch (e: LanException) { throw e }
        catch (e: java.net.SocketTimeoutException) { throw LanException("The other phone could not be reached in time.") }
        catch (e: IOException) { throw LanException("The other phone could not be reached.") }
    }

    /**
     * The side that accepts: reads one frame and gives it to [handler]. The handler returns the answer, or null to say nothing at all (a stranger
     * or a file that does not open learns nothing, not even a refusal). A handler that throws also closes silently.
     */
    fun answer(socket: Socket, readMs: Int = GroupLan.READ_MS, handler: (ByteArray) -> ByteArray?) {
        socket.use { s ->
            s.soTimeout = readMs
            val frame = try { readFrame(s.getInputStream()) } catch (e: LanException) { return } ?: return
            val reply = try { handler(frame) } catch (e: Exception) { null } ?: return
            try { s.getOutputStream().apply { write(GroupLan.frame(reply)); flush() } } catch (e: IOException) { /* the other phone left: nothing more to do */ }
        }
    }
}
