package com.travelmate.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.travelmate.app.data.AppDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Upgrading a phone that already has data: builds a version 10 database (today's tables minus everything added in versions 11 and 12,
 * with some rows in it), opens it through the app's real migrations, and checks Room accepts the result and no data is lost.
 * Uses plain (unencrypted) test files; encryption does not change the table layout.
 */
@RunWith(AndroidJUnit4::class)
class UpgradeDeviceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val src = "upg_src.db"
    private val old = "upg_old.db"

    @After fun cleanup() { listOf(src, old).forEach { ctx.deleteDatabase(it) } }

    /** Removes `column` definitions from a Room-generated CREATE TABLE statement. */
    private fun without(sql: String, vararg columns: String): String {
        var s = sql
        columns.forEach { c -> s = s.replace(Regex(""",\s*`$c` [A-Z]+( NOT NULL)?( DEFAULT [^,)]+)?"""), "") }
        return s
    }

    @Test fun version10DatabaseUpgradesToCurrentAndKeepsItsData() = runBlocking {
        // 1) today's tables, created by Room itself
        val fresh = Room.databaseBuilder(ctx, AppDb::class.java, src).build()
        val creates = ArrayList<Pair<String, String>>()
        fresh.openHelper.writableDatabase.query("SELECT name, sql FROM sqlite_master WHERE type='table' AND sql IS NOT NULL").use { c ->
            while (c.moveToNext()) { val n = c.getString(0); if (n != "room_master_table" && n != "android_metadata" && !n.startsWith("sqlite_")) creates += n to c.getString(1) }
        }
        fresh.close()

        // 2) the same tables as they were at version 10, with a little data
        ctx.deleteDatabase(old)
        val raw = ctx.openOrCreateDatabase(old, Context.MODE_PRIVATE, null)
        creates.filterNot { it.first in setOf("packing_item", "stay") }.forEach { (name, sql) ->
            raw.execSQL(when (name) {
                "expense" -> without(sql, "payment", "homeMinor", "homeCurrency", "ledger")
                "event" -> without(sql, "clientId", "placeName", "lat", "lon")
                "document_item" -> without(sql, "deletedAt")
                "client" -> without(sql, "tags")
                else -> sql
            })
        }
        raw.execSQL("INSERT INTO expense (title,amountMinor,currency,category,paidBy,participants,dateMillis,business) VALUES ('Old lunch',1850,'USD','Food','Me','Me',1000,0)")
        raw.execSQL("INSERT INTO expense (title,amountMinor,currency,category,paidBy,participants,dateMillis,business) VALUES ('Old client dinner',9000,'USD','Food','Me','Me',1100,1)")
        raw.execSQL("INSERT INTO event (title,timeMillis,notes) VALUES ('Old meeting',2000,'keep me')")
        raw.execSQL("INSERT INTO document_item (type,title,number,holder,expiryDay,notes,photoFile) VALUES ('Passport','Old passport','X1','Me',20000,'','')")
        raw.execSQL("INSERT INTO client (name,company,role,phone,email,notes,metMillis) VALUES ('Old client','Co','','','','n',3000)")
        raw.version = 10
        raw.close()

        // 3) open it the way the app does
        val db = Room.databaseBuilder(ctx, AppDb::class.java, old).addMigrations(*AppDb.allMigrations).build()
        try {
            val all = db.expenses().all().first()
            val e = all.single { it.title == "Old lunch" }
            assertEquals("Old lunch", e.title); assertEquals("", e.payment); assertNull(e.homeMinor); assertEquals("", e.homeCurrency)
            // headings: a personal expense stays under the default (empty) heading, a business one moves to "Business"
            assertEquals("", e.ledger)
            assertEquals("Business", all.single { it.title == "Old client dinner" }.ledger)
            val ev = db.events().all().first().single()
            assertEquals("keep me", ev.notes); assertNull(ev.clientId); assertNull(ev.placeName); assertNull(ev.lat)
            val d = db.documents().all().first().single()
            assertEquals("Old passport", d.title); assertNull(d.deletedAt)
            assertEquals("", db.clients().all().first().single().tags)
            // the new tables work, and new columns accept values
            db.packing().insert(com.travelmate.app.data.PackingItem(kind = "pack", category = "x", text = "Passport"))
            db.stays().insert(com.travelmate.app.data.Stay(country = "vn", startDay = 1, endDay = 2))
            db.events().insert(ev.copy(id = 0, title = "New", placeName = "Hotel", lat = 1.0, lon = 2.0))
            assertTrue(db.events().all().first().any { it.placeName == "Hotel" && it.lat == 1.0 })
            assertEquals(1, db.packing().count("pack"))
        } finally { db.close() }
    }
}
