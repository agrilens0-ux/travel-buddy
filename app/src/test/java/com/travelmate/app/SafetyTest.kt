package com.travelmate.app

import com.travelmate.app.backup.BackupCrypto
import com.travelmate.app.backup.BackupException
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.security.PinLogic
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SafetyTest {
    // ---- PIN ----
    @Test fun pinRules() {
        assertTrue(PinLogic.isValid("1234"))
        assertTrue(PinLogic.isValid("123456789012"))
        assertFalse(PinLogic.isValid("123"))
        assertFalse(PinLogic.isValid("1234567890123"))
        assertFalse(PinLogic.isValid("12a4"))
        assertFalse(PinLogic.isValid(""))
    }

    @Test fun pinHashMatchesOnlyTheRightPin() {
        val salt = PinLogic.newSalt()
        val h = PinLogic.hash("4821", salt)
        assertTrue(PinLogic.matches("4821", salt, h))
        assertFalse(PinLogic.matches("4822", salt, h))
        assertFalse(PinLogic.matches("4821", PinLogic.newSalt(), h))   // different salt, different hash
    }

    // ---- backup encryption ----
    private val secret = "vault password: SuperSecret-9f3k2".toByteArray()

    @Test fun backupRoundTrip() {
        val blob = BackupCrypto.encrypt(secret, "correct horse".toCharArray())
        assertArrayEquals(secret, BackupCrypto.decrypt(blob, "correct horse".toCharArray()))
    }

    @Test fun backupHidesContent() {
        val blob = BackupCrypto.encrypt(secret, "correct horse".toCharArray())
        assertFalse(String(blob, Charsets.ISO_8859_1).contains("SuperSecret"))
    }

    @Test fun wrongPasswordIsRejected() {
        val blob = BackupCrypto.encrypt(secret, "correct horse".toCharArray())
        try { BackupCrypto.decrypt(blob, "wrong horse!".toCharArray()); fail("should reject wrong password") }
        catch (e: BackupException) { assertTrue(e.message!!.contains("Wrong password")) }
    }

    @Test fun tamperedFileIsRejected() {
        val blob = BackupCrypto.encrypt(secret, "correct horse".toCharArray())
        blob[blob.size - 3] = (blob[blob.size - 3].toInt() xor 1).toByte()
        try { BackupCrypto.decrypt(blob, "correct horse".toCharArray()); fail("should detect tampering") }
        catch (e: BackupException) { /* expected */ }
    }

    @Test fun notABackupFileIsRejected() {
        try { BackupCrypto.decrypt("hello world, this is just text, not a backup at all".toByteArray(), "whatever1".toCharArray()); fail() }
        catch (e: BackupException) { assertTrue(e.message!!.contains("not a Travel Buddy backup")) }
    }

    @Test fun eachBackupIsDifferent() {   // fresh salt and IV every time
        val a = BackupCrypto.encrypt(secret, "correct horse".toCharArray())
        val b = BackupCrypto.encrypt(secret, "correct horse".toCharArray())
        assertFalse(a.contentEquals(b))
    }

    // ---- emergency numbers ----
    @Test fun knownCountries() {
        assertEquals(listOf("113", "114", "115"), EmergencyData.forCountry("VN").map { it.number })
        assertEquals("911", EmergencyData.forCountry("us").first().number)
        assertTrue(EmergencyData.forCountry("in").any { it.number == "112" })
    }

    @Test fun unknownOrMissingFallsBackTo112() {
        assertEquals(listOf("112"), EmergencyData.forCountry(null).map { it.number })
        assertEquals(listOf("112"), EmergencyData.forCountry("zz").map { it.number })
        assertFalse(EmergencyData.isKnown("zz"))
    }

    @Test fun everyNumberLooksLikeAPhoneNumber() {
        val iso = listOf("us","ca","mx","ph","gb","ie","au","nz","in","vn","th","id","my","sg","jp","kr","cn","hk","tw",
            "ae","sa","qa","kw","il","tr","ua","ru","fr","de","ch","no","br","cl","co","ar","za","ke","ng","tz","pk","bd","lk",
            "es","it","nl","be","at","pl","cz","hu","ro","gr","se","dk","fi","pt")
        for (c in iso) {
            val list = EmergencyData.forCountry(c)
            assertTrue("$c has no numbers", list.isNotEmpty() && EmergencyData.isKnown(c))
            list.forEach { assertTrue("$c: ${it.number}", Regex("""\d{2,5}""").matches(it.number)) }
        }
    }
}
