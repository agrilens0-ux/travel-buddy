package com.travelmate.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.travelmate.app.backup.Backup
import com.travelmate.app.backup.BackupCrypto
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.DocStore
import com.travelmate.app.data.DocumentItem
import com.travelmate.app.docs.ExpiryNotifier
import com.travelmate.app.money.RateStore
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocsMoneyDeviceTest {
    @get:Rule val perms: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun fakePhoto(w: Int, h: Int): File {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); val p = Paint()
        val rnd = java.util.Random(7)
        repeat(400) { p.color = Color.rgb(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256)); c.drawRect(rnd.nextInt(w).toFloat(), rnd.nextInt(h).toFloat(), rnd.nextInt(w).toFloat(), rnd.nextInt(h).toFloat(), p) }
        val f = File(ctx.cacheDir, "fake_${w}x$h.jpg")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        return f
    }

    @Test fun photosAreShrunkAndEncrypted() {
        val src = fakePhoto(3000, 2000)
        val jpeg = DocStore.compress(ctx, Uri.fromFile(src))
        assertNotNull(jpeg)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg!!.size, bounds)
        println("PHOTO original=${src.length() / 1024}KB shrunk=${jpeg.size / 1024}KB size=${bounds.outWidth}x${bounds.outHeight}")
        assertTrue("not shrunk: ${bounds.outWidth}x${bounds.outHeight}", maxOf(bounds.outWidth, bounds.outHeight) <= 1600)
        assertTrue("file got bigger", jpeg.size < src.length())

        val real = DocStore(ctx, decoy = false)
        val name = real.save(jpeg)
        val onDisk = File(ctx.filesDir, "docs/$name").readBytes()
        assertFalse("photo stored unencrypted", String(onDisk, Charsets.ISO_8859_1).contains("JFIF"))
        assertArrayEquals(jpeg, real.load(name))
        assertNull("decoy must not read real photos", DocStore(ctx, decoy = true).load(name))
        assertNull("path tricks must be refused", real.load("../databases/travelmate.db"))
        real.delete(name)
        assertNull(real.load(name))
    }

    @Test fun reminderIsSentOnceAndHidesDetailsOnLockScreen() = runBlocking {
        val db = AppDb.get(ctx)
        ctx.getSharedPreferences("tm_expiry", Context.MODE_PRIVATE).edit().clear().commit()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.cancelAll()
        val today = LocalDate.now()
        db.documents().insert(DocumentItem(type = "Passport", title = "TestPassport", number = "X1234567", holder = "",
            expiryDay = today.plusDays(20).toEpochDay(), notes = "", photoFile = ""))
        try {
            val first = ExpiryNotifier.run(ctx, today)
            val ours = nm.activeNotifications.filter { it.notification.extras.getString("android.text")?.contains("TestPassport") == true }
            println("REMINDER first run sent=$first, matching notifications=${ours.size}, text='${ours.firstOrNull()?.notification?.extras?.getString("android.text")}'")
            assertTrue("no reminder for a passport expiring in 20 days", ours.isNotEmpty())
            assertFalse("number leaked into notification", ours.first().notification.extras.getString("android.text")!!.contains("X1234567"))
            assertNotNull("lock-screen version missing", ours.first().notification.publicVersion)
            assertEquals(com.travelmate.app.docs.PrivateNotif.PUBLIC_TITLE, ours.first().notification.publicVersion.extras.getString("android.title")); assertEquals(com.travelmate.app.docs.PrivateNotif.TEXT_DOCUMENT, ours.first().notification.publicVersion.extras.getString("android.text"))

            val second = ExpiryNotifier.run(ctx, today)
            assertEquals("same stage must not be repeated", 0, second)

            // 5 days later the next stage (7 days) is reached -> one more reminder
            assertEquals(1, ExpiryNotifier.run(ctx, today.plusDays(15)))
        } finally {
            db.documents().all().first().filter { it.title == "TestPassport" }.forEach { db.documents().delete(it) }
            nm.cancelAll()
            ctx.getSharedPreferences("tm_expiry", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test fun backupCarriesDocumentsAndPhotos() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)
        val store = DocStore(ctx, decoy = true)
        db.documents().all().first().forEach { store.delete(it.photoFile) }
        db.documents().deleteAll(); db.expenses().deleteAll(); db.events().deleteAll(); db.vault().deleteAll(); db.contacts().deleteAll()
        val jpeg = DocStore.compress(ctx, Uri.fromFile(fakePhoto(1200, 800)))!!
        db.documents().insert(DocumentItem(type = "Visa", title = "Vietnam visa", number = "V999", holder = "Me",
            expiryDay = LocalDate.of(2027, 3, 15).toEpochDay(), notes = "single entry", photoFile = store.save(jpeg)))
        db.documents().insert(DocumentItem(type = "Ticket", title = "Flight", number = "", holder = "", expiryDay = null, notes = "", photoFile = ""))

        val pass = "backup password 1".toCharArray()
        val file = Backup.export(db, pass, store)

        db.documents().all().first().forEach { store.delete(it.photoFile) }
        db.documents().deleteAll()
        assertEquals(0, store.files().size)

        assertEquals(2, Backup.restore(db, file, pass, store))
        val docs = db.documents().all().first()
        val visa = docs.single { it.type == "Visa" }
        assertEquals(LocalDate.of(2027, 3, 15).toEpochDay(), visa.expiryDay)
        assertArrayEquals("photo changed through backup", jpeg, store.load(visa.photoFile))
        assertNull(docs.single { it.type == "Ticket" }.expiryDay)
        assertEquals("exactly one photo file should exist", 1, store.files().size)

        // restoring again must not leave orphaned photo files behind
        Backup.restore(db, file, pass, store)
        assertEquals(1, store.files().size)
        db.documents().all().first().forEach { store.delete(it.photoFile) }; db.documents().deleteAll()
    }

    @Test fun oldVersion1BackupStillRestores() = runBlocking {
        val db = AppDb.get(ctx, decoy = true)
        val v1 = JSONObject().put("version", 1)
            .put("expenses", JSONArray()).put("events", JSONArray()).put("contacts", JSONArray())
            .put("vault", JSONArray().put(JSONObject().put("id", 1).put("title", "Old").put("username", "u").put("secret", "s").put("notes", "")))
        val file = BackupCrypto.encrypt(v1.toString().toByteArray(), "backup password 1".toCharArray())
        assertEquals(1, Backup.restore(db, file, "backup password 1".toCharArray(), DocStore(ctx, decoy = true)))
        assertEquals("Old", db.vault().all().first().single().title)
    }

    @Test fun exchangeRatesDownloadParseAndStayCurrent() = runBlocking {
        ctx.getSharedPreferences("tm_rates", Context.MODE_PRIVATE).edit().clear().commit()
        val s = RateStore(ctx)
        val msg = s.refresh()
        println("RATES message='$msg'")
        val r = s.rates()
        assertTrue("download failed: $msg", r.size > 100)
        assertEquals(1.0, r["USD"]!!, 0.0)
        assertTrue("VND missing", (r["VND"] ?: 0.0) > 1000)
        assertTrue(s.nextUpdateMillis() > System.currentTimeMillis())
        val again = s.refresh()
        assertTrue("should not download again before the daily update: $again", again.contains("already up to date"))
        assertEquals(0L, s.ageDays())
    }
}
