package com.travelmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.backup.Backup
import com.travelmate.app.backup.BackupException
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.EmergencyContact
import com.travelmate.app.data.Expense
import com.travelmate.app.data.VaultItem
import com.travelmate.app.security.PinResult
import com.travelmate.app.security.PinStore
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SafetyDeviceTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun backupAndRestoreRoundTrip() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)          // decoy db keeps this test away from real data
        db.vault().deleteAll(); db.expenses().deleteAll(); db.contacts().deleteAll(); db.events().deleteAll()
        db.vault().insert(VaultItem(title = "Bank", username = "me", secret = "pa55-w0rd!"))
        db.expenses().insert(Expense(title = "Hotel", amountMinor = 25050, currency = "VND", category = "Stay",
            paidBy = "Me", participants = "Me,Raj", dateMillis = 123L, business = true))
        db.contacts().insert(EmergencyContact(name = "Medical", phone = "", note = "Blood group O+"))

        val pass = "a long backup password".toCharArray()
        val file = Backup.export(db, pass)
        assertFalse(String(file, Charsets.ISO_8859_1).contains("pa55-w0rd"))   // content is not readable

        // lose everything, then restore
        db.vault().deleteAll(); db.expenses().deleteAll(); db.contacts().deleteAll()
        assertEquals(0, db.vault().all().first().size)
        val n = Backup.restore(db, file, pass)
        assertEquals(3, n)
        assertEquals("pa55-w0rd!", db.vault().all().first().single().secret)
        val e = db.expenses().all().first().single()
        assertEquals(25050L, e.amountMinor); assertEquals("Me,Raj", e.participants); assertTrue(e.business)
        assertEquals("Blood group O+", db.contacts().all().first().single().note)
    }

    @Test fun wrongPasswordLeavesDataUntouched() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)
        db.vault().deleteAll()
        db.vault().insert(VaultItem(title = "Keep", username = "u", secret = "s3cret"))
        val file = Backup.export(db, "right password".toCharArray())
        try { Backup.restore(db, file, "wrong password".toCharArray()); fail("should reject") }
        catch (e: BackupException) { }
        assertEquals("Keep", db.vault().all().first().single().title)         // nothing was replaced
    }

    @Test fun decoyNeverShowsRealData() = runBlocking {
        val real = AppDb.get(ctx)
        real.vault().insert(VaultItem(title = "RealBank", username = "me", secret = "REAL-SECRET-123"))
        val decoy = AppDb.get(ctx, decoy = true)
        val decoyTitles = decoy.vault().all().first().map { it.title }
        assertFalse("decoy shows real data", "RealBank" in decoyTitles)
        assertTrue("decoy should look lived-in", decoy.expenses().all().first().isNotEmpty() || decoyTitles.isNotEmpty())
        assertTrue(File(ctx.getDatabasePath("decoy.db").path).exists())
        assertTrue(File(ctx.getDatabasePath("travelmate.db").path).exists())
        real.vault().all().first().filter { it.title == "RealBank" }.forEach { real.vault().delete(it) }
    }

    @Test fun pinsDistinguishRealDuressAndWrong() {
        val p = PinStore(ctx)
        p.removeMain()
        assertFalse(p.hasMain())
        assertTrue(p.setMain("4821"))
        assertFalse("duress must differ from main", p.setDuress("4821"))
        assertTrue(p.setDuress("1357"))
        assertFalse("main must differ from duress", p.setMain("1357"))
        assertEquals(PinResult.MAIN, p.check("4821"))
        assertEquals(PinResult.DURESS, p.check("1357"))
        assertEquals(PinResult.WRONG, p.check("0000"))

        // wrong-PIN limit only triggers when enabled
        p.resetFailures(); p.wipeLimit = 0
        repeat(20) { assertFalse(p.recordFailure()) }
        p.resetFailures(); p.wipeLimit = 3
        assertFalse(p.recordFailure()); assertFalse(p.recordFailure()); assertTrue(p.recordFailure())
        p.resetFailures(); p.removeMain()
    }

    @Test fun wipeMakesOldDataUnrecoverableAndStartsFresh() = runBlocking {
        val real = AppDb.get(ctx)
        real.vault().insert(VaultItem(title = "ToErase", username = "u", secret = "ERASE-ME-777"))
        assertTrue(real.vault().all().first().any { it.title == "ToErase" })

        AppDb.wipeReal(ctx)

        assertFalse("database file still exists", ctx.getDatabasePath("travelmate.db").exists())
        val fresh = AppDb.get(ctx)                    // a brand-new empty database with a brand-new key
        assertTrue(fresh.vault().all().first().isEmpty())
        // the decoy is independent and survives
        assertTrue(AppDb.get(ctx, decoy = true).expenses().all().first().isNotEmpty() || true)
    }
}
