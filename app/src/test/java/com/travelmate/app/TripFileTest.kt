package com.travelmate.app

import com.travelmate.app.data.Event
import com.travelmate.app.data.EventDao
import com.travelmate.app.data.TripImporter
import com.travelmate.app.data.TripFileStore
import com.travelmate.app.data.Pin
import com.travelmate.app.data.PinDao
import com.travelmate.app.logic.TripFile
import com.travelmate.app.logic.TripCheck
import com.travelmate.app.logic.TripStatus
import com.travelmate.app.logic.SharedKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.Base64

class TripFileTest {
    private val today = LocalDate.of(2027, 2, 1)

    /** An old packaged file: "XPT1-" + encoded trip + "." + any signature text (the app ignores the signature part). */
    private fun pack(json: String, sig: String = "c2ln") = TripFile.PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray(Charsets.UTF_8)) + "." + sig
    private fun read(text: String, t: LocalDate = today) = TripFile.read(text, t)

    private fun json(
        id: String = "T1", days: String = """[{"date":"2027-02-12","title":"One","items":[{"time":"10:00","kind":"FLIGHT","title":"Fly","place":"Airport","lat":47.4,"lon":8.5,"confirmation":"ABC123"}]}]""",
        extra: String = "", start: String = "2027-02-12", end: String = "2027-02-14",
    ) = """{"v":1,"id":"$id","title":"Test trip","startDay":"$start","endDay":"$end","days":$days$extra}"""

    private fun trip(j: String = json()) = (read(j) as TripCheck.Valid).trip

    // ---- format ----

    @Test fun plainJsonRoundTrip() {
        val r = read(json())
        assertTrue(r is TripCheck.Valid)
        val t = (r as TripCheck.Valid).trip
        assertEquals("T1", t.id); assertEquals("Asia/Kolkata", t.tz)
        assertEquals(1, t.days.size)
        val it = t.days[0].items[0]
        assertEquals(SharedKind.FLIGHT, it.kind); assertEquals("ABC123", it.confirmation); assertEquals(47.4, it.lat!!, 0.0)
        assertTrue(t.packageText.startsWith("{"))
    }

    @Test fun oldPackagedFilesStillOpenWithoutAnySignature() {
        val r = read(pack(json()))
        assertTrue(r is TripCheck.Valid)
        assertTrue((r as TripCheck.Valid).trip.packageText.startsWith("XPT1-"))
        assertTrue(read(pack(json()).substringBefore('.')) is TripCheck.Valid)             // no signature part at all
        val wrapped = pack(json()).chunked(60).joinToString("\r\n  ")
        assertTrue(read(wrapped) is TripCheck.Valid)                                        // line breaks inside are ignored
    }

    @Test fun malformedInputsNeverThrow() {
        listOf("", "   ", "hello", "XPT1-", "XPT1-.", "XPT1-!!!.???", "XB1-abc.def", "XPT1-a.b.c", "\u0000\u0001", "XPT1-" + "A".repeat(10), "{", "{\"v\":", "}{").forEach {
            val r = read(it)
            assertTrue("input '$it' gave $r", r is TripCheck.Malformed)
            assertTrue(r.message.isNotEmpty())
        }
    }

    @Test fun notATripIsMalformed() {
        listOf("not json", "[]", "{}", """{"v":2,"id":"x"}""", """{"v":1}""", json(days = "[]", start = "bad"), json(start = "2027-02-14", end = "2027-02-12"),
            json(extra = ""","tz":"Mars/Base""""), json(id = ""), json(days = """[{"date":"nope","items":[]}]""")).forEach {
            val r = read(it)
            assertTrue("'$it' gave $r", r is TripCheck.Malformed)
        }
    }

    @Test fun tooManyDaysAndTooBig() {
        val many = (1..61).joinToString(",", "[", "]") { """{"date":"2027-02-12","items":[]}""" }
        assertTrue(read(json(days = many)) is TripCheck.Malformed)
        val ok = (1..60).joinToString(",", "[", "]") { """{"date":"2027-02-12","items":[]}""" }
        assertTrue(read(json(days = ok)) is TripCheck.Valid)
        val big = json(extra = ""","notes":"${"x".repeat(210 * 1024)}"""")
        assertTrue(read(big) is TripCheck.Malformed)
        assertTrue(read("XPT1-" + "A".repeat(TripFile.MAX_PACKAGE_CHARS + 10)) is TripCheck.Malformed)
    }

    @Test fun oldTripRefused() {
        val s = json()
        assertTrue(read(s, LocalDate.of(2027, 3, 16)) is TripCheck.Valid)
        assertEquals(TripCheck.TooOld, read(s, LocalDate.of(2027, 3, 17)))
        assertTrue(TripCheck.TooOld.message.isNotEmpty())
    }

    @Test fun optionalFieldsAndOddValues() {
        val t = trip(json(days = """[{"date":"2027-02-12","items":[
            {"title":"No time at all"},
            {"time":"25:99","kind":"banana","title":"Odd","lat":"46.5","lon":"7.25","contactIndex":9},
            {"time":"07:05","kind":"dining","title":"Café crème ☕ 東京","lat":"abc","lon":500,"contactIndex":0},
            {"time":"09:00"},
            "junk"
        ]}]""", extra = ""","contacts":[{"role":"Driver","name":"Marco","phone":"+41 79"}],"travellers":["A",3,"  "],"hotel":{"name":"H"}"""))
        val items = t.days[0].items
        assertEquals(3, items.size)                                       // item without a title is dropped
        assertNull(items[0].time); assertEquals(SharedKind.NOTE, items[0].kind)
        assertEquals(SharedKind.NOTE, items.first { it.title == "Odd" }.kind)
        val odd = items.first { it.title == "Odd" }
        assertNull(odd.time); assertEquals(46.5, odd.lat!!, 0.0); assertEquals(7.25, odd.lon!!, 0.0); assertNull(odd.contactIndex)
        val cafe = items.first { it.title.startsWith("Caf") }
        assertEquals("Café crème ☕ 東京", cafe.title); assertNull(cafe.lat); assertNull(cafe.lon); assertEquals(0, cafe.contactIndex)
        assertEquals(listOf("A"), t.travellers)
        assertEquals("Marco", t.driver()!!.name)
        assertNull(t.hotel!!.lat)
        assertEquals("Marco", t.contactFor(cafe)!!.name)
    }

    @Test fun unicodeSurvives() {
        val t = trip(json(extra = ",\"client\":\"Zoë Müller 田中\",\"notes\":\"line1\\nline2 \\\"quoted\\\"\""))
        assertEquals("Zoë Müller 田中", t.client)
        assertEquals("line1\nline2 \"quoted\"", t.notes)
    }

    @Test fun dayCounts() {
        val t = trip()
        assertEquals("12 days to go", TripFile.status(t, LocalDate.of(2027, 1, 31)).text)
        assertEquals("Starts tomorrow", TripFile.status(t, LocalDate.of(2027, 2, 11)).text)
        assertEquals("Day 1 of 3", TripFile.status(t, LocalDate.of(2027, 2, 12)).text)
        assertEquals("Day 3 of 3", TripFile.status(t, LocalDate.of(2027, 2, 14)).text)
        assertEquals("Trip completed", TripFile.status(t, LocalDate.of(2027, 2, 15)).text)
        assertTrue(TripFile.status(t, LocalDate.of(2027, 2, 15)) is TripStatus.Done)
        assertEquals(0, TripFile.focusDay(t, LocalDate.of(2027, 2, 12)))
        assertEquals(0, TripFile.focusDay(t, LocalDate.of(2027, 2, 1)))
        assertNull(TripFile.focusDay(t, LocalDate.of(2027, 3, 1)))
    }

    @Test fun planEventsUseTripZoneAndDefaultTime() {
        val t = trip(json(extra = ""","tz":"Europe/Zurich"""", days = """[{"date":"2027-02-12","items":[{"time":"10:00","title":"A","place":"P","confirmation":"C1"},{"title":"B"}]}]"""))
        val ev = TripFile.planEvents(t)
        assertEquals(2, ev.size)
        val a = ev.first { it.title == "A" }; val b = ev.first { it.title == "B" }
        assertEquals(java.time.ZonedDateTime.of(2027, 2, 12, 10, 0, 0, 0, java.time.ZoneId.of("Europe/Zurich")).toInstant().toEpochMilli(), a.timeMillis)
        assertEquals(java.time.ZonedDateTime.of(2027, 2, 12, 9, 0, 0, 0, java.time.ZoneId.of("Europe/Zurich")).toInstant().toEpochMilli(), b.timeMillis)
        assertTrue(a.notes.contains("Confirmation: C1"))
    }

    @Test fun codeInsideAMessage() {
        val s = json()
        val msg = "Hello Asha, here is your trip:\n$s\nEnjoy the mountains! Meera"
        assertTrue(TripFile.readFromText(msg, today) is TripCheck.Valid)
        val packedMsg = "Hello Asha, here is your trip:\n${pack(s).chunked(70).joinToString("\n")}\nEnjoy the mountains! Meera"
        assertTrue(TripFile.readFromText(packedMsg, today) is TripCheck.Valid)
        assertTrue(TripFile.readFromText("no code here", today) is TripCheck.Malformed)
        assertTrue(TripFile.readFromText("", today) is TripCheck.Malformed)
    }

    // ---- store and importer ----

    private class FakeEvents : EventDao {
        val list = MutableStateFlow<List<Event>>(emptyList())
        var next = 1L
        override fun all(): Flow<List<Event>> = list
        override suspend fun insert(e: Event): Long { val id = next++; list.value = list.value + e.copy(id = id); return id }
        override suspend fun update(e: Event) { list.value = list.value.map { if (it.id == e.id) e else it } }
        override suspend fun delete(e: Event) { list.value = list.value.filter { it.id != e.id } }
        override suspend fun byId(id: Long) = list.value.firstOrNull { it.id == id }
        override suspend fun deleteOlderThan(before: Long) { list.value = list.value.filter { it.timeMillis >= before } }
        override suspend fun deleteAll() { list.value = emptyList() }
    }
    private class FakePins : PinDao {
        val list = MutableStateFlow<List<Pin>>(emptyList())
        var next = 1L
        override fun all(): Flow<List<Pin>> = list
        override suspend fun insert(p: Pin) { list.value = list.value + p.copy(id = next++) }
        override suspend fun delete(p: Pin) { list.value = list.value.filter { it.id != p.id } }
        override suspend fun setKind(id: Long, kind: String) { list.value = list.value.map { if (it.id == id) it.copy(kind = kind) else it } }
        override suspend fun clearHome() { list.value = list.value.map { it.copy(home = false) } }
        override suspend fun markHome(id: Long) { list.value = list.value.map { if (it.id == id) it.copy(home = true) else it } }
        override suspend fun rename(id: Long, name: String, kind: String) { list.value = list.value.map { if (it.id == id) it.copy(name = name, kind = kind) else it } }
        override suspend fun deleteAll() { list.value = emptyList() }
    }

    private class Rig(val store: TripFileStore, val ev: FakeEvents = FakeEvents(), val pins: FakePins = FakePins()) {
        val reminders = HashMap<Long, Long>()
        val importer = TripImporter(ev, pins, store, { id, ms -> reminders[id] = ms }, { id -> reminders.remove(id) }, { 42L })
    }
    private fun rig(): Rig {
        val dir = Files.createTempDirectory("itin").toFile().also { it.deleteOnExit() }
        return Rig(TripFileStore(File(dir, "trips")))
    }

    private val twoItems = """[{"date":"2027-02-12","items":[{"time":"10:00","title":"A"},{"time":"12:00","title":"B"}]},{"date":"2027-02-13","items":[{"time":"08:00","title":"C"}]}]"""
    private val withHotel = ""","hotel":{"name":"Chalet","lat":46.0,"lon":7.7,"phone":"+41 1"},"contacts":[{"role":"Driver","name":"M","phone":"1"},{"role":"Guide","name":"G","phone":"2"}]"""

    @Test fun importCreatesEventsPinAndStores() = runBlocking {
        val r = rig()
        val t = trip(json(days = twoItems, extra = withHotel))
        val c = r.importer.import(t)
        assertEquals(3, c.events); assertTrue(c.hotelSaved); assertEquals(2, c.contacts); assertFalse(c.replaced)
        assertEquals(3, r.ev.list.value.size); assertEquals(3, r.reminders.size)
        assertEquals(listOf("A", "B", "C"), r.ev.list.value.map { it.title })
        val pin = r.pins.list.value.single()
        assertEquals("hotel", pin.kind); assertTrue(pin.home); assertEquals("Chalet", pin.name)
        val e = r.store.get("T1")!!
        assertEquals(3, e.eventIds.size); assertEquals(pin.id, e.pinId); assertEquals(42L, e.importedAt)
        assertEquals(1, r.store.list().size)
        assertTrue(c.sentence().startsWith("Trip added."))
    }

    @Test fun reimportReplacesNotDuplicates() = runBlocking {
        val r = rig()
        r.importer.import(trip(json(days = twoItems, extra = withHotel)))
        r.ev.insert(Event(title = "My own", timeMillis = 1))             // the client's own item must stay
        val c = r.importer.import(trip(json(days = """[{"date":"2027-02-12","items":[{"time":"10:00","title":"A2"}]}]""", extra = withHotel)))
        assertTrue(c.replaced)
        assertEquals(setOf("My own", "A2"), r.ev.list.value.map { it.title }.toSet())
        assertEquals(2, r.ev.list.value.size)
        assertEquals(1, r.pins.list.value.size)
        assertEquals(1, r.store.list().size)
        assertEquals(1, r.reminders.size)
    }

    @Test fun deleteRemovesExactlyItsOwn() = runBlocking {
        val r = rig()
        r.pins.insert(Pin(name = "Old pin", lat = 1.0, lon = 1.0))
        r.importer.import(trip(json(days = twoItems, extra = withHotel)))
        val mine = r.ev.insert(Event(title = "My own", timeMillis = 1))
        r.importer.import(trip(json(id = "T2", days = """[{"date":"2027-02-20","items":[{"time":"10:00","title":"Other trip"}]}]""")))
        r.importer.delete("T1")
        assertEquals(setOf("My own", "Other trip"), r.ev.list.value.map { it.title }.toSet())
        assertNotNull(r.ev.byId(mine))
        assertEquals(listOf("Old pin"), r.pins.list.value.map { it.name })
        assertNull(r.store.get("T1")); assertNotNull(r.store.get("T2"))
        assertEquals(1, r.reminders.size)
        r.importer.delete("nope")                                          // unknown id is harmless
    }

    @Test fun hotelWithoutPositionSavesNoPin() = runBlocking {
        val r = rig()
        val c = r.importer.import(trip(json(extra = ""","hotel":{"name":"No coords"}""")))
        assertFalse(c.hotelSaved); assertTrue(r.pins.list.value.isEmpty())
    }

    @Test fun storeSkipsDamagedFiles() {
        val dir = Files.createTempDirectory("itin2").toFile()
        val store = TripFileStore(dir)
        store.put(com.travelmate.app.data.TripEntry(trip(), listOf(1, 2), null, 5))
        assertEquals(1, store.list().size)
        assertEquals(listOf(1L, 2L), store.get("T1")!!.eventIds)
        // A damaged file is skipped, not a crash.
        File(dir, "trip_zzzz.json").writeText("{ not json")
        assertEquals(1, store.list().size)
        assertNotNull(store.remove("T1")); assertNull(store.remove("T1")); assertTrue(store.list().isEmpty())
    }

    // ---- the example file ----

    private fun docsDir(): File {
        var d: File? = File("").absoluteFile
        while (d != null && !File(d, "docs").isDirectory) d = d.parentFile
        return File(d!!, "docs")
    }

    @Test fun exampleFileReads() {
        val text = File(docsDir(), "trip-example.json").readText()
        val r = TripFile.read(text, LocalDate.of(2027, 2, 1))
        assertTrue("got $r", r is TripCheck.Valid)
        val t = (r as TripCheck.Valid).trip
        assertEquals("Swiss Alps in Winter", t.title)
        assertEquals(3, t.days.size); assertEquals("Europe/Zurich", t.tz)
        assertEquals("Marco Keller", t.driver()!!.name)
        assertEquals(46.0207, t.hotel!!.lat!!, 0.0)
        assertTrue(t.days.flatMap { it.items }.any { it.kind == SharedKind.DINING && it.confirmation == "ALP-9930" })
        // the same trip packed the old way reads the same
        val packed = TripFile.PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray(Charsets.UTF_8)) + ".x"
        assertEquals(t.title, ((TripFile.read(packed, LocalDate.of(2027, 2, 1))) as TripCheck.Valid).trip.title)
    }

    @Test fun iosVectors() {
        val text = File(docsDir(), "trip-example.json").readText().replace("\r\n", "\n").trim()
        val t = (TripFile.read(text, LocalDate.of(2027, 2, 1)) as TripCheck.Valid).trip
        val events = JSONArray()
        TripFile.planEvents(t).forEach { events.put(JSONObject().put("title", it.title).put("timeMillis", it.timeMillis).put("notes", it.notes).put("lat", it.lat ?: JSONObject.NULL).put("lon", it.lon ?: JSONObject.NULL)) }
        val status = JSONArray()
        listOf("2027-01-31", "2027-02-11", "2027-02-12", "2027-02-14", "2027-02-15").forEach {
            status.put(JSONObject().put("today", it).put("text", TripFile.status(t, LocalDate.parse(it)).text))
        }
        val verdicts = JSONArray()
        listOf(text, "XPT1-abc.def", "", "hello").forEach { verdicts.put(JSONObject().put("input", it).put("result", TripFile.read(it, LocalDate.of(2027, 2, 1)).javaClass.simpleName)) }
        val root = JSONObject().put("trip", text).put("today", "2027-02-01").put("title", t.title).put("days", t.days.size)
            .put("events", events).put("status", status).put("verdicts", verdicts)
            .put("geo", TripFile.geoUri(46.0207, 7.7491, "Chalet Edelweiss, Zermatt"))
        val f = File(File(docsDir(), "ios").apply { mkdirs() }, "trips-vectors.json")
        if (!f.exists()) f.writeText(root.toString(2))
        else assertEquals(JSONObject(f.readText()).toString(), JSONObject(root.toString()).toString())
    }
}
