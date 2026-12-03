package com.travelmate.app

import com.travelmate.app.compare.CookieJarAccess
import com.travelmate.app.compare.UnlockSites
import com.travelmate.app.compare.UnlockStore
import com.travelmate.app.data.MemoryKeyValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A cookie jar in memory: cookies are stored per host exactly as the site would send them to that host. */
private class FakeJar : CookieJarAccess {
    val byHost = HashMap<String, MutableMap<String, String>>()
    val setCalls = ArrayList<Pair<String, String>>()
    override fun header(url: String): String? {
        val host = url.removePrefix("https://").substringBefore('/')
        // like the real jar: a request to a host gets the cookies of that host and of its parent domains
        val out = LinkedHashMap<String, String>()
        byHost.forEach { (h, m) -> if (host == h || host.endsWith(".$h")) out.putAll(m) }
        return if (out.isEmpty()) null else out.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
    override fun set(url: String, cookie: String) { setCalls += url to cookie }
    override fun removeAll() { byHost.clear() }
    override fun flush() {}
}

class UnlockStoreTest {
    private fun store(jar: FakeJar = FakeJar(), kv: MemoryKeyValue = MemoryKeyValue(), now: () -> Long = { 1_000L }) = UnlockStore(kv, jar, now)

    @Test fun siteOwnsOnlyItsOwnDomains() {
        val k = UnlockSites.byId("kayak")!!
        assertTrue(k.owns("www.kayak.com")); assertTrue(k.owns("kayak.co.in")); assertTrue(k.owns("KAYAK.com."))
        assertFalse(k.owns("evilkayak.com")); assertFalse(k.owns("kayak.com.evil.io")); assertFalse(k.owns("challenges.cloudflare.com")); assertFalse(k.owns(null))
    }

    @Test fun captureKeepsOnlyTheSitesOwnDomain() {
        val jar = FakeJar()
        jar.byHost["kayak.com"] = mutableMapOf("cf_clearance" to "abc", "p1.token" to "t")
        jar.byHost["yatra.com"] = mutableMapOf("other" to "no")                      // another site in the same jar
        jar.byHost["cloudflare.com"] = mutableMapOf("third" to "no")                 // a third party
        val s = store(jar)
        assertEquals(2 * 2, s.capture("kayak"))                                       // seen from kayak.com and www.kayak.com
        assertTrue(s.isUnlocked("kayak"))
        assertFalse(s.hasPass("yatra")); assertFalse(s.isUnlocked("ixigo"))
        s.restore("kayak")
        assertTrue(jar.setCalls.isNotEmpty())
        assertTrue(jar.setCalls.all { (url, c) -> url.contains("kayak.com") && !c.contains("other") && !c.contains("third") && c.contains("Domain=kayak.com") })
    }

    @Test fun nothingIsKeptWhenTheJarHasNoCookiesOfTheSite() {
        val jar = FakeJar()
        jar.byHost["yatra.com"] = mutableMapOf("a" to "b")
        val s = store(jar)
        assertEquals(0, s.capture("kayak"))
        assertFalse(s.isUnlocked("kayak")); assertFalse(s.restore("kayak"))
    }

    @Test fun anUnknownSiteIsIgnored() {
        val s = store()
        assertEquals(0, s.capture("nope")); assertFalse(s.restore("nope"))
    }

    @Test fun aStoredCookieOfAForeignHostIsNeverGivenBack() {
        val kv = MemoryKeyValue()
        kv.put("ck_kayak", """{"www.kayak.com":{"a":"1"},"tracker.example.com":{"evil":"2"}}""")
        val jar = FakeJar()
        val s = store(jar, kv)
        assertTrue(s.restore("kayak"))
        assertEquals(1, jar.setCalls.size)
        assertTrue(jar.setCalls.single().second.startsWith("a=1"))
    }

    @Test fun valuesWithEqualsSignsSurvive() {
        val jar = FakeJar()
        jar.byHost["ixigo.com"] = mutableMapOf("tok" to "a=b==")
        val kv = MemoryKeyValue()
        val s = store(jar, kv)
        s.capture("ixigo"); s.restore("ixigo")
        assertTrue(jar.setCalls.any { it.second.startsWith("tok=a=b==;") })
    }

    @Test fun refusalMakesTheRowSayUnlockAgainAndDropsTheCookies() {
        val jar = FakeJar(); jar.byHost["kayak.com"] = mutableMapOf("c" to "1")
        val kv = MemoryKeyValue(); val s = store(jar, kv)
        s.capture("kayak")
        s.markRefused("kayak")
        assertFalse(s.isUnlocked("kayak")); assertTrue(s.needsUnlockAgain("kayak")); assertNull(kv.get("ck_kayak"))
        assertEquals("Unlock expired: unlock again", s.label("kayak"))
        s.capture("kayak")                                                            // a new human unlock clears the "again" flag
        assertTrue(s.isUnlocked("kayak")); assertFalse(s.needsUnlockAgain("kayak"))
    }

    @Test fun refusalOfASiteThatWasNeverUnlockedChangesNothing() {
        val s = store()
        s.markRefused("kayak")
        assertFalse(s.needsUnlockAgain("kayak")); assertEquals("Needs a one-time unlock", s.label("kayak"))
    }

    @Test fun forgetRemovesOnlyThatSite() {
        val jar = FakeJar(); jar.byHost["kayak.com"] = mutableMapOf("c" to "1"); jar.byHost["yatra.com"] = mutableMapOf("c" to "2")
        val s = store(jar)
        s.capture("kayak"); s.capture("yatra")
        s.forget("kayak")
        assertFalse(s.hasPass("kayak")); assertTrue(s.isUnlocked("yatra"))
        s.forgetAll()
        assertFalse(s.hasPass("yatra"))
    }

    @Test fun labelShowsTheAgeAndOldPassesAreMarked() {
        val jar = FakeJar(); jar.byHost["kayak.com"] = mutableMapOf("c" to "1")
        var t = 0L
        val s = store(jar, now = { t })
        s.capture("kayak")
        assertEquals("Unlocked today", s.label("kayak"))
        t = 3 * 86_400_000L
        assertEquals("Unlocked 3 days ago", s.label("kayak")); assertFalse(s.isOld("kayak"))
        t = 31 * 86_400_000L
        assertTrue(s.isOld("kayak"))
    }

    @Test fun refreshKeepsTheOriginalUnlockTime() {
        val jar = FakeJar(); jar.byHost["kayak.com"] = mutableMapOf("c" to "1")
        var t = 100L
        val s = store(jar, now = { t })
        s.capture("kayak")
        t = 999L; jar.byHost["kayak.com"]!!["c"] = "2"
        s.refresh("kayak")
        assertEquals(100L, s.unlockedAt("kayak"))
        s.restore("kayak")
    }

    @Test fun refreshDoesNothingWithoutAPass() {
        val jar = FakeJar(); jar.byHost["kayak.com"] = mutableMapOf("c" to "1")
        val s = store(jar)
        s.refresh("kayak")
        assertFalse(s.hasPass("kayak"))
    }

    @Test fun liftingTheBlockAfterAnUnlockKeepsTheThreePerHourLimit() {
        var t = 0L
        val p = com.travelmate.app.compare.Politeness(MemoryKeyValue()) { t }
        p.noteRequest("Kayak"); p.noteRequest("Kayak"); p.noteRequest("Kayak")
        p.noteBlocked("Kayak")
        assertTrue(p.gate("Kayak") is com.travelmate.app.compare.Politeness.Gate.Blocked)
        p.liftBlock("Kayak")                                                           // a person passed the check: only the pause is lifted
        assertTrue(p.gate("Kayak") is com.travelmate.app.compare.Politeness.Gate.RateLimited)
        t = 3_600_001L
        assertTrue(p.gate("Kayak") is com.travelmate.app.compare.Politeness.Gate.Open)
        p.noteBlocked("Kayak")                                                         // a new block starts a new pause
        assertTrue(p.gate("Kayak") is com.travelmate.app.compare.Politeness.Gate.Blocked)
    }

    @Test fun everyUnlockSourceBelongsToAnUnlockSiteAndReadsByDefault() {
        for (s in com.travelmate.app.compare.UnlockSources.ALL) assertTrue(s.id, UnlockSites.byId(s.id) != null && (s.defaultOn || s.id == "momondo"))
        assertEquals(UnlockSites.ALL.size, UnlockSites.ALL.map { it.id }.toSet().size)
    }

    @Test fun decoyIsRefusedBeforeAnythingElse() {
        // the live card is not even shown in the decoy; the manager refuses too (source check: the first rule of refusal)
        val src = java.io.File("src/main/java/com/travelmate/app/compare/SearchManager.kt").readText()
        assertTrue(src.indexOf("if (decoy) return \"Not available here.\"") in 0 until src.indexOf("UnlockStore.sessionOpen"))
    }

    @Test fun theUnlockFileIsWipedAndNotInTheBackup() {
        assertTrue(UnlockStore.PREFS in com.travelmate.app.data.AppDb.WIPED_PREFS)
        assertFalse(UnlockStore.PREFS in com.travelmate.app.data.WipeList.keptPrefs)
        val acc = com.travelmate.app.backup.BackupSettings.accepted(org.json.JSONObject("""{"tm_compare_unlock":{"ck_kayak":"{}"}}"""))
        assertFalse(acc.containsKey("tm_compare_unlock"))
    }
}
