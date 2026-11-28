package com.travelmate.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.DocumentItem
import com.travelmate.app.data.Event
import com.travelmate.app.data.Expense
import com.travelmate.app.data.Pin
import com.travelmate.app.data.Transcript
import com.travelmate.app.lang.LangManager
import com.travelmate.app.ocr.Ocr
import com.travelmate.app.talk.SessionChat
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NewFeaturesDeviceTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun textBitmap(lines: List<String>): Bitmap {
        val bmp = Bitmap.createBitmap(1200, 200 + lines.size * 140, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(Color.WHITE)
        val p = Paint().apply { color = Color.BLACK; textSize = 80f; isAntiAlias = true }
        lines.forEachIndexed { i, l -> c.drawText(l, 60f, 140f + i * 140f, p) }
        return bmp
    }

    @Test fun readsPrintedTextFromAnImage() = runBlocking {
        val blocks = Ocr.read(textBitmap(listOf("MENU", "Pho bo 45000 dong", "Banh mi 25000 dong")), Ocr.Script.LATIN)
        val all = blocks.joinToString(" ").lowercase()
        println("OCR READ: $all")
        assertTrue("OCR found nothing", blocks.isNotEmpty())
        assertTrue("did not read the dish: $all", all.contains("pho") && all.contains("banh"))
        assertTrue("did not read the price: $all", all.contains("45000"))
    }

    @Test fun everyLanguageCanBePreparedInAdvance() {
        val all = LangManager(ctx).allLanguages()
        println("LANGUAGES available: ${all.size}")
        assertTrue("expected dozens of languages, got ${all.size}", all.size >= 40)
        assertTrue("vi" in all && "th" in all && "ja" in all && "hi" in all)
        assertTrue("English is the built-in base and must not be offered", "en" !in all)
    }

    @Test fun scriptsAreChosenPerLanguage() {
        assertEquals(Ocr.Script.LATIN, Ocr.scriptFor("vi"))
        assertEquals(Ocr.Script.LATIN, Ocr.scriptFor("es"))
        assertEquals(Ocr.Script.CHINESE, Ocr.scriptFor("zh"))
        assertEquals(Ocr.Script.JAPANESE, Ocr.scriptFor("ja"))
        assertEquals(Ocr.Script.KOREAN, Ocr.scriptFor("ko"))
        assertEquals(Ocr.Script.DEVANAGARI, Ocr.scriptFor("hi"))
        assertNull("Thai cannot be read yet", Ocr.scriptFor("th"))
        assertNull(Ocr.scriptFor("ar"))
    }

    @Test fun transcriptsKeepTheOriginalWordsAndOldRowsStillWork() = runBlocking {
        val dao = AppDb.get(ctx).transcripts()
        dao.deleteAll()
        dao.insert(Transcript(english = "How much is this?", lang = "es", timeMillis = 1L, original = "¿Cuánto cuesta esto?"))
        dao.insert(Transcript(english = "old row", lang = "es", timeMillis = 2L))          // saved by an older version: no original
        val rows = dao.all().first()
        assertEquals("¿Cuánto cuesta esto?", rows.single { it.english == "How much is this?" }.original)
        assertEquals("", rows.single { it.english == "old row" }.original)
        dao.deleteAll()
    }

    @Test fun whatYouSayIsKeptInMemoryOnlyAndCleared() {
        SessionChat.clear()
        SessionChat.add("Thank you", "Gracias", "es")
        SessionChat.add("Water, please", "Agua, por favor", "es")
        assertEquals(2, SessionChat.mine.value.size)
        assertEquals("Gracias", SessionChat.mine.value.first().local)
        assertTrue("ids must be unique", SessionChat.mine.value.map { it.id }.toSet().size == 2)
        SessionChat.clear()
        assertTrue(SessionChat.mine.value.isEmpty())
    }

    /** Leaves a Spanish pack and sample entries on the phone so the screens can be looked at with real content. */
    @Test fun zzSeedSampleContentForScreenshots() = runBlocking {
        // Only when asked for (-e seed 1): it downloads a language pack, which can be slow.
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("seed") == "1")
        val lang = LangManager(ctx)
        if ("es" !in lang.downloaded()) withTimeout(300_000) { lang.download("es", allowMobileData = false) }
        assertTrue("es" in lang.downloaded())

        val db = AppDb.get(ctx)
        val now = System.currentTimeMillis()
        db.transcripts().deleteAll()
        db.transcripts().insert(Transcript(english = "Welcome! Table for two?", lang = "es", timeMillis = now - 300_000, original = "¡Bienvenidos! ¿Mesa para dos?"))
        db.transcripts().insert(Transcript(english = "Today's special is grilled fish with rice.", lang = "es", timeMillis = now - 120_000, original = "El plato del día es pescado a la parrilla con arroz."))
        SessionChat.clear()
        SessionChat.add("Yes please, near the window", lang.translate("Yes please, near the window", "en", "es"), "es", now - 200_000)

        db.expenses().deleteAll(); db.events().deleteAll(); db.documents().deleteAll(); db.pins().deleteAll()
        db.expenses().insert(Expense(title = "Lunch", amountMinor = 45_000_00, currency = "VND", category = "Food", paidBy = "Me", participants = "Me,Raj", dateMillis = now, business = false))
        db.expenses().insert(Expense(title = "Taxi", amountMinor = 1200, currency = "USD", category = "Transport", paidBy = "Raj", participants = "Me,Raj", dateMillis = now, business = true))
        db.events().insert(Event(title = "Meeting with Nguyen Co.", timeMillis = now + 3 * 3_600_000L, notes = "Bring brochures"))
        db.documents().insert(DocumentItem(type = "Passport", title = "India passport", number = "J1234567", holder = "Me", expiryDay = LocalDate.now().plusDays(120).toEpochDay(), notes = "", photoFile = ""))
        db.pins().insert(Pin(name = "My hotel", lat = 21.0285, lon = 105.8542, home = true))
        assertNotNull(db.expenses().all().first().firstOrNull())
    }
}
