package com.travelmate.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.backup.Backup
import com.travelmate.app.backup.BackupException
import com.travelmate.app.backup.BackupSettings
import com.travelmate.app.data.*
import com.travelmate.app.logic.GroupBridge
import com.travelmate.app.logic.PickupSettings
import com.travelmate.app.logic.PickupText
import com.travelmate.app.logic.PlanExtra
import com.travelmate.app.logic.PlanStatus
import com.travelmate.app.logic.Trip
import com.travelmate.app.money.LedgerStore
import com.travelmate.app.money.PeopleStore
import com.travelmate.app.ui.OfflinePrefs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** Whole round trip on the real (encrypted) database: create data, back up to a file, wipe, check nothing is left, restore, compare. */
@RunWith(AndroidJUnit4::class)
class RoundTripDeviceTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val pass = "round trip pw 1".toCharArray()

    private fun prefsDir() = File(ctx.applicationInfo.dataDir, "shared_prefs")

    @Test fun backupWipeRestoreRoundTrip() = runBlocking {
        AppDb.wipeReal(ctx)   // start clean
        val db1 = AppDb.get(ctx)
        val photos = DocStore(ctx, decoy = false)
        val now = System.currentTimeMillis()

        // ---- create ----
        val store = TripStore(PrefsKeyValue(ctx))
        val trip = TripActions.save(ctx, db1, store, Trip(id = store.newId(), name = "Vietnam RT", country = "vn", cities = listOf("Hanoi"),
            startDay = LocalDate.now().plusDays(3), endDay = LocalDate.now().plusDays(9), travellers = listOf("Asha", "Raj"), adults = 2),
            newEvents = listOf(Event(title = "Flight HAN", timeMillis = now + 3 * 86_400_000L, notes = "gate 4"), Event(title = "Dinner", timeMillis = now + 4 * 86_400_000L)),
            makeActive = true)
        val evs = db1.events().all().first()
        val extras = PlanExtraStore(PrefsKeyValue(ctx, PlanExtraStore.PREFS))
        extras.put(evs.first().id, PlanExtra(confirmation = "ABC123", status = PlanStatus.CANCELLED))
        val photoName = photos.save(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 5, 0xFF.toByte(), 0xD9.toByte()))
        db1.documents().insert(DocumentItem(type = "passport", title = "Passport", number = "P1234567", holder = "ASHA TEST", expiryDay = LocalDate.now().plusYears(2).toEpochDay(), notes = "fake", photoFile = photoName))
        val ledgers = LedgerStore(ctx)
        ledgers.create("Vietnam RT", emptyList()); ledgers.create("Work", emptyList())
        ledgers.setBudget("Vietnam RT", "USD", 1500.0)
        db1.expenses().insert(Expense(title = "Pho", amountMinor = 450, currency = "USD", category = "Food", paidBy = "Asha", participants = "Asha,Raj", dateMillis = now, business = false, ledger = "Vietnam RT"))
        db1.expenses().insert(Expense(title = "Hotel", amountMinor = 12000, currency = "USD", category = "Stay", paidBy = "Raj", participants = "Asha,Raj", dateMillis = now - 1000, business = true, ledger = "Work"))
        val exp = db1.expenses().all().first()
        val people = PeopleStore(ctx); people.add("Asha"); people.add("Raj")
        val gd = db1.groups()
        gd.putProfile(Profile(1, "uid-asha", "Asha", "", ""))
        gd.putGroup(TravelGroup("g1", "Vietnam group", "a2V5", "uid-asha", 12, now, 3, false, 0, 0))
        gd.putMembers(listOf(GroupMemberRow("g1", "uid-asha", "Asha", "", null, now, now, false, null, now)))
        gd.putExpenses(listOf(GroupExpenseRow("g1", "e1", "uid-asha", "Dinner", 12000, "USD", "Food", "uid-asha", "uid-asha", now, now, false)))
        people.links = listOf(GroupBridge.Link(exp.first().id, "g1", "e1"))
        NotesStore(ctx).add("Note A", "body text", NoteKind.MANUAL, now)
        db1.pins().insert(Pin(name = "Hotel Hanoi", lat = 21.03, lon = 105.85, home = true, kind = "hotel"))
        db1.pins().insert(Pin(name = "Cafe", lat = 21.04, lon = 105.86, kind = "other"))
        db1.packing().insert(PackingItem(kind = "pack", category = "Clothes", text = "Jacket", done = true))
        db1.stays().insert(Stay(country = "vn", startDay = 100, endDay = 110, note = "n", auto = false))
        val ready = TripReadyStore(ctx)
        ready.setPickup(trip.id, PickupSettings(text = PickupText(name = "MR ASHA", welcome = "Welcome"), white = false))
        ctx.getSharedPreferences("tm_trip", Context.MODE_PRIVATE).edit().putString("home_cards", "a,b,c").putString("shortcuts", "x,y").putFloat("budget", 99f).apply()
        OfflinePrefs.setWifiOnly(ctx, false)

        fun state(): Map<String, Any?> {
            val d = AppDb.get(ctx)
            return runBlocking {
                linkedMapOf(
                    "events" to d.events().all().first().map { it.title to it.notes }.sortedBy { it.first },
                    "docs" to d.documents().all().first().map { listOf(it.type, it.number, it.holder, it.expiryDay) },
                    "docPhoto" to d.documents().all().first().map { photos.load(it.photoFile)?.size },
                    "expenses" to d.expenses().all().first().map { listOf(it.title, it.amountMinor, it.ledger, it.business, it.participants) }.sortedBy { it[0].toString() },
                    "groups" to d.groups().groupsNow().map { it.name },
                    "gexp" to d.groups().allExpensesNow().map { it.title },
                    "pins" to d.pins().all().first().map { it.name to it.home }.sortedBy { it.first },
                    "packing" to d.packing().list().map { it.text to it.done },
                    "stays" to d.stays().list().size,
                    "notes" to NotesStore(ctx).list().map { it.title },
                    "settings" to BackupSettings.snapshot(ctx).toString(),
                    "pickup" to ready.pickup(trip.id)?.let { PickupSettings.toJson(it) },
                    "active" to TripStore(PrefsKeyValue(ctx)).activeId,
                    "trips" to TripStore(PrefsKeyValue(ctx)).list().map { it.name to it.ownedEvents.size },
                    "extras" to PlanExtraStore(PrefsKeyValue(ctx, PlanExtraStore.PREFS)).all().values.map { it.confirmation to it.status },
                    "budget" to LedgerStore(ctx).budgetFor("Vietnam RT")?.amount,
                    "links" to PeopleStore(ctx).links,
                    "wifi" to OfflinePrefs.wifiOnly(ctx),
                )
            }
        }
        val before = state()
        println("RT before: $before")

        // ---- backup file ----
        val blob = Backup.export(db1, pass, photos, ctx)
        val out = File(ctx.getExternalFilesDir(null), "roundtrip.tmb"); out.writeBytes(blob)
        println("RT backup bytes=${blob.size} at ${out.absolutePath}")

        // ---- wrong password / corrupted ----
        try { Backup.restore(db1, blob, "wrong password".toCharArray(), photos, ctx); fail("wrong password accepted") } catch (e: BackupException) { println("RT wrong pw msg: ${e.message}"); assertTrue(e.message!!.isNotBlank()) }
        val bad = blob.copyOf(); bad[bad.size / 2] = (bad[bad.size / 2].toInt() xor 0x55).toByte()
        try { Backup.restore(db1, bad, pass, photos, ctx); fail("corrupted accepted") } catch (e: BackupException) { println("RT corrupt msg: ${e.message}") }
        try { Backup.restore(db1, "hello not a backup".toByteArray(), pass, photos, ctx); fail("junk accepted") } catch (e: BackupException) { println("RT junk msg: ${e.message}") }
        try { Backup.restore(db1, blob.copyOf(20), pass, photos, ctx); fail("truncated accepted") } catch (e: BackupException) { println("RT trunc msg: ${e.message}") }
        assertEquals("failed restores must not change anything", before, state())

        // ---- wipe ----
        AppDb.wipeReal(ctx)
        val leftovers = mutableListOf<String>()
        prefsDir().listFiles()?.filter { it.extension == "xml" }?.forEach { f ->
            val name = f.nameWithoutExtension
            val p = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
            val kept = name in WipeList.keptPrefs || name.startsWith("com.google.") || name.startsWith("Mapbox") || name.startsWith("androidx.")   // library files (ML Kit instance id, map SDK) hold no personal data
            println("RT prefs after wipe: $name keys=${p.all.keys} kept=$kept inWipe=${name in WipeList.prefs}")
            if (!kept && p.all.isNotEmpty()) leftovers += "$name:${p.all.keys}"
        }
        println("RT files after wipe: ${ctx.filesDir.list()?.toList()}  cache=${ctx.cacheDir.list()?.toList()}")
        assertTrue("personal prefs left after wipe: $leftovers", leftovers.isEmpty())
        val db2 = AppDb.get(ctx)
        assertEquals(0, db2.expenses().all().first().size); assertEquals(0, db2.documents().all().first().size)
        assertTrue(NotesStore(ctx).list().isEmpty())
        assertTrue(photos.files().isEmpty())

        // ---- restore ----
        val n = Backup.restore(db2, blob, pass, photos, ctx)
        println("RT restored count=$n")
        val after = state()
        println("RT after: $after")
        assertEquals(before, after)
        println("RT counts: ${Backup.check(blob, pass)}")
    }
}
