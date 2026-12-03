package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.Cat
import com.travelmate.app.logic.Insights
import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.logic.PrivacyScore
import com.travelmate.app.logic.Reminders
import com.travelmate.app.logic.StorageLogic
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsLogicTest {
    private val utc = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 24)
    private fun ms(d: LocalDate) = d.atTime(12, 0).atZone(utc).toInstant().toEpochMilli()
    private fun e(title: String, minor: Long, cur: String = "USD", day: LocalDate = today, biz: Boolean = false, cat: String = "General") =
        Expense(title = title, amountMinor = minor, currency = cur, category = cat, paidBy = "Me", participants = "Me", dateMillis = ms(day), business = biz)
    private val rates = mapOf("USD" to 1.0, "VND" to 25000.0)

    @Test fun categoriesFromTitles() {
        assertEquals(Cat.FOOD, Insights.categorize("Lunch with Raj"))
        assertEquals(Cat.FOOD, Insights.categorize("pho bo"))
        assertEquals(Cat.FOOD, Insights.categorize("Ramen"))
        assertEquals(Cat.FOOD, Insights.categorize("Sushi set"))
        assertEquals(Cat.TRANSPORT, Insights.categorize("Shinkansen to Kyoto"))
        assertEquals(Cat.TRANSPORT, Insights.categorize("Airport taxi"))
        assertEquals(Cat.STAY, Insights.categorize("Hotel for 2 nights"))
        assertEquals(Cat.FUN, Insights.categorize("Museum tickets"))
        assertEquals(Cat.SHOPPING, Insights.categorize("Souvenirs"))
        assertEquals(Cat.OTHER, Insights.categorize("Haircut"))
        assertEquals("whole words only", Cat.OTHER, Insights.categorize("Cartridge"))   // contains "car" but is not a car
    }

    @Test fun savedCategoryWinsOverTheGuess() {
        assertEquals(Cat.FUN, Insights.categoryOf(e("Lunch", 100, cat = "Activities")))
        assertEquals(Cat.FOOD, Insights.categoryOf(e("Lunch", 100)))
    }

    @Test fun summaryConvertsAndGroups() {
        val list = listOf(e("Lunch", 1000), e("Taxi", 2500_00, "VND", biz = true), e("Hotel", 8000, day = today.minusDays(2)), e("Mystery", 100, "XXX"))
        val s = Insights.summarize(list, "USD", rates, today, utc)
        assertEquals(10.0 + 2500.0 / 25000.0 * 1 + 80.0, s.total, 1e-9)     // 25,000 VND = 1 USD; 2,500.00 VND = 0.10 USD
        assertEquals(1, s.unconverted)
        assertEquals(Cat.STAY, s.slices.first().cat)
        assertEquals("Hotel", s.biggestTitle)
        assertEquals(0.10, s.businessTotal, 1e-9)
        assertEquals(7, s.perDay.size); assertEquals(today, s.perDay.last().first)
        assertEquals(80.0, s.perDay[4].second, 1e-9)                          // 2 days ago
        assertEquals(s.total / 3.0, s.dailyAverage, 1e-9)                      // spread over 3 days
    }

    @Test fun emptyListIsSafe() {
        val s = Insights.summarize(emptyList(), "USD", rates, today, utc)
        assertEquals(0.0, s.total, 0.0); assertEquals(0.0, s.dailyAverage, 0.0); assertNull(s.biggestTitle)
    }

    @Test fun budget() {
        assertEquals(0.5, Insights.budgetUsed(50.0, 100.0), 1e-9)
        assertEquals(1.2, Insights.budgetUsed(120.0, 100.0), 1e-9)
        assertEquals(0.0, Insights.budgetUsed(50.0, 0.0), 0.0)
    }

    @Test fun csvIsSafeForSpreadsheets() {
        val csv = Insights.toCsv(listOf(e("Lunch, big", 1250, biz = true), e("=HYPERLINK(\"x\")", 100), e("Say \"hi\"", 100)), businessOnly = false, zone = utc)
        val lines = csv.trimEnd().split("\r\n")
        assertEquals("date,title,category,amount,currency,paid_by,shared_by,business,payment,amount_home,home_currency", lines[0])
        assertTrue(lines[1].contains("\"Lunch, big\"") && lines[1].contains(",yes,"))
        assertTrue("formula must be neutralised: ${lines[2]}", lines[2].contains("'=HYPERLINK"))
        assertTrue(lines[3].contains("\"Say \"\"hi\"\"\""))
        assertEquals(1 + 3, lines.size)
        assertEquals(2, Insights.toCsv(listOf(e("A", 1, biz = true), e("B", 1)), businessOnly = true, zone = utc).trimEnd().split("\r\n").size)
    }

    // ---- reminders ----
    @Test fun reminderTiming() {
        val now = 1_000_000_000L
        assertEquals(45 * 60_000L, Reminders.delayMillis(now + 60 * 60_000L, now))
        assertEquals("starts in 5 min -> fire in a few seconds", 5_000L, Reminders.delayMillis(now + 5 * 60_000L, now))
        assertNull("already started", Reminders.delayMillis(now - 1, now))
        assertEquals("in 40 min", Reminders.describeLead(now + 40 * 60_000L, now))
        assertEquals("in 2 h 5 min", Reminders.describeLead(now + 125 * 60_000L, now))
    }

    // ---- phrasebook ----
    @Test fun phrasebookIsComplete() {
        assertEquals("seven everyday sets plus Health", 8, PhrasebookData.categories.size)
        assertEquals(80, PhrasebookData.all().size)
        assertEquals("no duplicate phrases", PhrasebookData.all().size, PhrasebookData.all().toSet().size)
        assertTrue(PhrasebookData.categories.getValue("Emergency").contains("I need help"))
    }

    // ---- storage + privacy ----
    @Test fun storageBuckets() {
        assertEquals(StorageLogic.Bucket.MAPS, StorageLogic.classify("/data/user/0/app/files/mbgl-offline.db"))
        assertEquals(StorageLogic.Bucket.TRANSLATION, StorageLogic.classify("/data/user/0/app/no_backup/com.google.mlkit.translate.models/es/model.tflite"))
        assertEquals(StorageLogic.Bucket.DOCUMENTS, StorageLogic.classify("/data/user/0/app/files/docs/abc.enc"))
        assertEquals(StorageLogic.Bucket.SPEECH, StorageLogic.classify("/data/user/0/app/files/vosk/vi/am/final.mdl"))
        assertEquals(StorageLogic.Bucket.DATA, StorageLogic.classify("/data/user/0/app/databases/travelmate.db-wal"))
        assertEquals(StorageLogic.Bucket.OTHER, StorageLogic.classify("/data/user/0/app/cache/x.tmp"))
        assertEquals("512 KB", StorageLogic.mb(512 * 1024)); assertEquals("2.5 MB", StorageLogic.mb((2.5 * 1048576).toLong()))
    }

    @Test fun privacyScore() {
        val none = PrivacyScore.score(PrivacyScore.items(false, false, null, false))
        val all = PrivacyScore.score(PrivacyScore.items(true, true, 3, false))
        assertEquals(100, all)
        assertTrue("no pin and no backup should score lower: $none", none in 40..70)
        assertEquals("AI on does not reduce the score", all, PrivacyScore.score(PrivacyScore.items(true, true, 3, true)))
        assertFalse(PrivacyScore.items(true, true, 45, false)[3].ok)     // 45-day-old backup is stale
    }
}
