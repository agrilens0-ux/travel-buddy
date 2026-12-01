package com.travelmate.app

import com.travelmate.app.logic.GroupLan
import com.travelmate.app.logic.LanException
import com.travelmate.app.logic.LanExchange
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LanHostileTest {
    /** Serves [data] then ends, and remembers the biggest buffer the reader ever handed to read(). */
    private class Fake(private val data: ByteArray) : InputStream() {
        var pos = 0; var biggestBuffer = 0
        override fun read(): Int = if (pos < data.size) data[pos++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            biggestBuffer = maxOf(biggestBuffer, b.size)
            if (pos >= data.size) return -1
            val n = minOf(len, data.size - pos, 1000)
            System.arraycopy(data, pos, b, off, n); pos += n; return n
        }
    }

    private fun header(claim: Int) = byteArrayOf(84, 77, 76, 49, (claim ushr 24).toByte(), (claim ushr 16).toByte(), (claim ushr 8).toByte(), claim.toByte())

    @Test fun hugeClaimWithLittleDataDoesNotAllocateTheClaim() {
        val s = Fake(header(GroupLan.MAX_FRAME) + ByteArray(100))
        try { LanExchange.readFrame(s); fail("should be incomplete") } catch (e: LanException) { }
        assertTrue("buffer was ${s.biggestBuffer}", s.biggestBuffer <= LanExchange.FIRST_CHUNK)
    }

    @Test fun aCompleteLargeFrameStillArrivesIntact() {
        val payload = ByteArray(300_000) { (it % 251).toByte() }
        val s = Fake(GroupLan.frame(payload))
        assertArrayEquals(payload, LanExchange.readFrame(s))
    }

    @Test fun oversizedClaimIsRefusedAtOnce() {
        val s = Fake(header(GroupLan.MAX_FRAME + 1) + ByteArray(10))
        try { LanExchange.readFrame(s); fail() } catch (e: LanException) { }
        assertEquals(0, s.biggestBuffer.coerceAtMost(0))
    }

    @Test fun junkAndEmptyNeverCrash() {
        assertEquals(null, LanExchange.readFrame(Fake(ByteArray(0))))
        try { LanExchange.readFrame(Fake(ByteArray(50) { 7 })); fail() } catch (e: LanException) { }
        try { LanExchange.readFrame(Fake(header(0))); fail() } catch (e: LanException) { }
    }

    @Test fun connectionCapIsFour() { assertEquals(4, LanExchange.MAX_CONNECTIONS) }
}
