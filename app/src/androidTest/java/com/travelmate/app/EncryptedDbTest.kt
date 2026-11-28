package com.travelmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Expense
import com.travelmate.app.data.VaultItem
import com.travelmate.app.logic.Splitter
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedDbTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun savesAndReadsExpenseAndSplitsIt() = runBlocking {
        val db = AppDb.get(ctx)
        val e = Expense(title = "Dinner", amountMinor = 9000, currency = "USD", category = "Food",
            paidBy = "Me", participants = "Me,Raj,Anna", dateMillis = 1L, business = false)
        db.expenses().insert(e)
        val saved = db.expenses().all().first().filter { it.title == "Dinner" }
        assertEquals(1, saved.size)
        val transfers = Splitter.settle(saved)
        assertEquals(2, transfers.size)
        assertTrue(transfers.all { it.to == "Me" && it.amountMinor == 3000L })
        saved.forEach { db.expenses().delete(it) }
    }

    @Test fun vaultSecretIsNotReadableInDatabaseFile() = runBlocking {
        val db = AppDb.get(ctx)
        db.vault().insert(VaultItem(title = "TestSite", username = "u", secret = "SuperSecret-9f3k2"))
        assertEquals("SuperSecret-9f3k2", db.vault().all().first().first { it.title == "TestSite" }.secret)

        val dir = ctx.getDatabasePath("travelmate.db").parentFile!!
        val files = dir.listFiles { f: File -> f.name.startsWith("travelmate.db") }!!
        val header = File(dir, "travelmate.db").inputStream().use { s -> ByteArray(16).also { s.read(it) } }
        assertFalse("database file is plain SQLite, not encrypted", String(header, Charsets.ISO_8859_1).startsWith("SQLite format 3"))
        for (f in files) {
            assertFalse("secret found in plain text in ${f.name}",
                f.readBytes().toString(Charsets.ISO_8859_1).contains("SuperSecret-9f3k2"))
        }
    }
}
