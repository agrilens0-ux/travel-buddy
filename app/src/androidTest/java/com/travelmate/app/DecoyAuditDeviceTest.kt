package com.travelmate.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.data.*
import com.travelmate.app.logic.Trip
import com.travelmate.app.money.LedgerStore
import com.travelmate.app.security.PinStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/**
 * Helper for the manual decoy audit (docs/screens-android-final/testpass-b-*): `seed` puts recognisable REALSECRET data and two PINs
 * (real 135790, duress 246810) on the phone; `fingerprint` writes a text fingerprint of everything real so it can be compared after a decoy session.
 * Run with: am instrument -w -e class com.travelmate.app.DecoyAuditDeviceTest#seed ...
 */
@RunWith(AndroidJUnit4::class)
class DecoyAuditDeviceTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun seed() = runBlocking {
        AppDb.wipeReal(ctx)
        val db = AppDb.get(ctx)
        val now = System.currentTimeMillis()
        val store = TripStore(PrefsKeyValue(ctx))
        TripActions.save(ctx, db, store, Trip(id = store.newId(), name = "REALSECRET Trip", country = "vn", startDay = LocalDate.now().minusDays(1), endDay = LocalDate.now().plusDays(5), adults = 1),
            newEvents = listOf(Event(title = "REALSECRET Flight", timeMillis = now + 7_200_000L, notes = "REALSECRET gate")), makeActive = true)
        val photos = DocStore(ctx, decoy = false)
        db.documents().insert(DocumentItem(type = "passport", title = "REALSECRET Passport", number = "REALSECRET123", holder = "REAL HOLDER", expiryDay = LocalDate.now().plusYears(1).toEpochDay(), notes = "", photoFile = photos.save(byteArrayOf(1, 2, 3))))
        val l = LedgerStore(ctx); l.create("REALSECRET Ledger", emptyList()); l.setBudget("REALSECRET Ledger", "USD", 777.0)
        db.expenses().insert(Expense(title = "REALSECRET Lunch", amountMinor = 1234, currency = "USD", category = "Food", paidBy = "Me", participants = "Me", dateMillis = now, business = false, ledger = "REALSECRET Ledger"))
        db.vault().insert(VaultItem(title = "REALSECRET bank", username = "u", secret = "REALSECRET-pw", notes = ""))
        db.contacts().insert(EmergencyContact(name = "REALSECRET Mum", phone = "+911234", note = ""))
        db.pins().insert(Pin(name = "REALSECRET Hotel", lat = 1.0, lon = 2.0, home = true, kind = "hotel"))
        NotesStore(ctx).add("REALSECRET note", "body", NoteKind.MANUAL, now)
        ctx.getSharedPreferences("tm_trip", Context.MODE_PRIVATE).edit().putString("home_country", "in").putFloat("budget", 4242f).apply()
        val pins = PinStore(ctx); pins.removeMain(); assertTrue(pins.setMain("135790")); assertTrue(pins.setDuress("246810"))
        pins.wipeLimit = 0
    }

    @Test fun fingerprint() = runBlocking {
        val db = AppDb.get(ctx)
        val sb = StringBuilder()
        sb.appendLine("expenses=" + db.expenses().all().first().map { listOf(it.title, it.amountMinor, it.ledger) })
        sb.appendLine("events=" + db.events().all().first().map { it.title })
        sb.appendLine("docs=" + db.documents().all().first().map { listOf(it.title, it.number, it.photoFile) })
        sb.appendLine("vault=" + db.vault().all().first().map { it.title })
        sb.appendLine("contacts=" + db.contacts().all().first().map { it.name })
        sb.appendLine("pins=" + db.pins().all().first().map { it.name })
        sb.appendLine("notes=" + NotesStore(ctx).list().map { it.title })
        sb.appendLine("docFiles=" + DocStore(ctx, false).files().size)
        File(ctx.applicationInfo.dataDir, "shared_prefs").listFiles()?.sortedBy { it.name }?.forEach { f ->
            if (f.extension != "xml") return@forEach
            val p = ctx.getSharedPreferences(f.nameWithoutExtension, Context.MODE_PRIVATE)
            sb.appendLine("prefs ${f.nameWithoutExtension}=" + p.all.toSortedMap().toString())
        }
        File(ctx.getExternalFilesDir(null), "fingerprint.txt").writeText(sb.toString())
    }
}
