package com.travelmate.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.travelmate.app.backup.Backup
import com.travelmate.app.backup.BackupException
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Client
import com.travelmate.app.data.Event
import com.travelmate.app.data.MedicalCard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BusinessDeviceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun clientsMedicalAndEventNotesRoundTripThroughBackup() = runBlocking {
        val db = AppDb.get(ctx)
        db.clients().deleteAll(); db.medical().deleteAll(); db.events().deleteAll()
        db.clients().insert(Client(name = "Nguyen Van An", company = "Tran Minh Co.", email = "an@tm.vn", notes = "wants 5% off"))
        db.medical().put(MedicalCard(fullName = "Test Traveller", bloodGroup = "O+", allergies = "penicillin"))
        val id = db.events().insert(Event(title = "Meeting: price review", timeMillis = System.currentTimeMillis() + 86_400_000L))
        db.events().update(db.events().byId(id)!!.copy(notes = "agreed 30 days"))
        assertEquals("agreed 30 days", db.events().byId(id)!!.notes)       // same id, notes saved (reminder keeps working)

        val blob = Backup.export(db, "correct horse".toCharArray())
        val counts = Backup.check(blob, "correct horse".toCharArray())
        assertEquals(1, counts["Business contacts"]); assertEquals(1, counts["Plans"])
        try { Backup.check(blob, "wrong password".toCharArray()); fail("wrong password must not open it") } catch (e: BackupException) { }

        db.clients().deleteAll(); db.medical().deleteAll()
        Backup.restore(db, blob, "correct horse".toCharArray())
        assertEquals("wants 5% off", db.clients().all().first().single().notes)
        assertEquals("penicillin", db.medical().get()!!.allergies)
        db.clients().deleteAll(); db.medical().deleteAll(); db.events().deleteAll()
        assertTrue(true)
    }
}
