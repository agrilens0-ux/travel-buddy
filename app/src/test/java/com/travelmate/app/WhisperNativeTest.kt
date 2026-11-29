package com.travelmate.app

import com.travelmate.app.speech.WhisperNative
import java.io.File
import java.security.MessageDigest
import java.util.zip.Deflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The unpack-and-verify step of the downloaded listening engine: only a file with the exact size and SHA-256 is accepted. */
class WhisperNativeTest {
    @get:Rule val tmp = TemporaryFolder()

    private val payload = ByteArray(300_000) { ((it * 31) xor (it shr 5)).toByte() }
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun rawDeflate(b: ByteArray): File {
        val d = Deflater(6, true)
        d.setInput(b); d.finish()
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return tmp.newFile().also { it.writeBytes(out.toByteArray()) }
    }

    @Test fun acceptsTheRightFile() {
        val src = rawDeflate(payload); val dst = tmp.newFile()
        assertTrue(WhisperNative.inflateVerified(src, dst, payload.size.toLong(), sha(payload)))
        assertTrue(dst.readBytes().contentEquals(payload))
    }

    @Test fun rejectsWrongChecksumSizeOrCorruptData() {
        val src = rawDeflate(payload); val dst = tmp.newFile()
        assertFalse(WhisperNative.inflateVerified(src, dst, payload.size.toLong(), sha(payload.copyOf().also { it[5] = 1 })))
        assertFalse(WhisperNative.inflateVerified(src, dst, payload.size.toLong() - 1, sha(payload)))
        assertFalse(WhisperNative.inflateVerified(src, dst, payload.size.toLong() + 1, sha(payload)))
        val cut = tmp.newFile().also { it.writeBytes(src.readBytes().copyOf(1000)) }          // an interrupted download
        assertFalse(WhisperNative.inflateVerified(cut, dst, payload.size.toLong(), sha(payload)))
        val junk = tmp.newFile().also { it.writeBytes(ByteArray(2000) { 0x7f }) }
        assertFalse(WhisperNative.inflateVerified(junk, dst, payload.size.toLong(), sha(payload)))
    }

    @Test fun pinnedSizesAreConsistent() {
        for (l in WhisperNative.libs) {
            assertTrue(l.abi, l.compressedBytes in 1 until l.bytes)
            assertEquals(64, l.sha256.length)
        }
        assertEquals(25, WhisperNative.installedMb(WhisperNative.libs[0]))       // the "about 25 MB" shown to the user
        assertEquals(9, WhisperNative.downloadMb(WhisperNative.libs[0]))
    }
}
