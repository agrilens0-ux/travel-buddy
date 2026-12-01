package com.travelmate.app

import com.travelmate.app.logic.Diagnostics
import com.travelmate.app.logic.HelpDoc
import com.travelmate.app.logic.OfflineLogic
import com.travelmate.app.logic.OfflineLogic.Action
import com.travelmate.app.logic.OfflineLogic.Kind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreLogicTest {
    @Test fun sizeFormatting() {
        assertEquals("0 KB", OfflineLogic.size(0)); assertEquals("0 KB", OfflineLogic.size(-5))
        assertEquals("1 KB", OfflineLogic.size(1500)); assertEquals("1.0 MB", OfflineLogic.size(1_048_576))
        assertEquals("3.5 MB", OfflineLogic.size(3_670_016)); assertEquals("1.50 GB", OfflineLogic.size(1_610_612_736))
    }

    @Test fun totalsAndFractions() {
        val items = listOf(OfflineLogic.Item(Kind.MAP, "a", "A", "", 100), OfflineLogic.Item(Kind.LANGUAGE, "hi", "Hindi", "", 50), OfflineLogic.Item(Kind.LOGOS, "l", "L", "", -9))
        assertEquals(150, OfflineLogic.total(items))
        assertEquals(25, OfflineLogic.share(100, 4)); assertEquals(0, OfflineLogic.share(100, 0))
        assertEquals(0f, OfflineLogic.usedFraction(0, 0), 0.0001f); assertEquals(0.25f, OfflineLogic.usedFraction(1, 3), 0.0001f)
        assertEquals("1.0 MB used for offline use. 2.0 MB free on this phone.", OfflineLogic.summary(1_048_576, 2_097_152))
    }

    @Test fun wifiOnlyBlocksMobileData() {
        assertNull(OfflineLogic.blockedReason(true, true, true))
        assertNotNull(OfflineLogic.blockedReason(true, true, false))
        assertNull(OfflineLogic.blockedReason(false, true, false))
        assertNotNull(OfflineLogic.blockedReason(false, false, false))
    }

    @Test fun suggestionsForATrip() {
        // Vietnam: Vietnamese pack, a map, clearer listening
        val s = OfflineLogic.suggestions("VN", emptySet(), emptyList(), false, 183)
        assertEquals(listOf(Action.DOWNLOAD_LANGUAGE, Action.OPEN_MAPS, Action.DOWNLOAD_WHISPER), s.map { it.action })
        assertEquals("vi", s[0].code)
        // everything already there: nothing to suggest
        assertTrue(OfflineLogic.suggestions("vn", setOf("vi"), listOf("Vietnam"), true, 183).isEmpty())
        // a saved area is matched by country code or by name, any case
        assertTrue(OfflineLogic.suggestions("vn", setOf("vi"), listOf("VN"), true, 0).isEmpty())
        // English-speaking country needs no pack; no whisper when the phone cannot run it
        assertEquals(listOf(Action.OPEN_MAPS), OfflineLogic.suggestions("gb", emptySet(), emptyList(), false, 0).map { it.action })
        assertTrue(OfflineLogic.suggestions("", emptySet(), emptyList(), false, 100).isEmpty())
    }

    @Test fun everyDeleteWarningSaysWhatStops() {
        Kind.entries.forEach { assertTrue(OfflineLogic.deleteWarning(it, "X").length > 40) }
        assertTrue(OfflineLogic.deleteWarning(Kind.LANGUAGE, "Hindi").contains("Hindi"))
    }

    @Test fun diagnosticsHaveNoPersonalData() {
        val t = Diagnostics.build("0.18.0", 28, "Google Pixel 8", "14", 34, 5_000_000, 9_000_000_000, listOf("Language packs" to 4_000_000, "Your data" to 1_000_000, "Other" to 0), "", null)
        assertTrue(t.contains("0.18.0") && t.contains("code 28") && t.contains("Google Pixel 8") && t.contains("Android: 14 (API 34)"))
        assertTrue(t.contains("Language packs: 3.8 MB")); assertFalse(t.contains("Other:"))
        assertTrue(t.contains("nothing unusual recorded")); assertTrue(t.contains("No personal data"))
        val withCrash = Diagnostics.build("1", 1, "m", "14", 34, 0, 0, emptyList(), "Android's record of why Travel Buddy stopped:\n• Tue: the app crashed", "java.lang.IllegalStateException: boom")
        assertTrue(withCrash.contains("boom") && withCrash.contains("the app crashed"))
    }

    @Test fun helpTextParsing() {
        val b = HelpDoc.parse("# Title\nintro line\nmore **bold** text\n\n## Part\n- one\n1. two\n| a | b |\n|---|---|\n| c | d |\n> a note\n")
        assertEquals(HelpDoc.Block.H1("Title"), b[0])
        assertEquals(HelpDoc.Block.Para("intro line more bold text"), b[1])
        assertEquals(HelpDoc.Block.H2("Part"), b[2])
        assertEquals(HelpDoc.Block.Bullet("one"), b[3]); assertEquals(HelpDoc.Block.Bullet("1. two"), b[4])
        assertEquals(HelpDoc.Block.Bullet("a  ·  b"), b[5]); assertEquals(HelpDoc.Block.Bullet("c  ·  d"), b[6])
        assertEquals(HelpDoc.Block.Para("a note"), b[7])
    }

    @Test fun placeholdersAreShownHonestly() {
        val raw = "Made by **[OWNER NAME]**. Contact: [CONTACT EMAIL]. Fill in every [PLACEHOLDER]."
        assertTrue(HelpDoc.hasPlaceholders(raw))
        val shown = HelpDoc.fillPlaceholders(raw)
        assertFalse(shown.contains("[OWNER NAME]") || shown.contains("[CONTACT EMAIL]") || shown.contains("PLACEHOLDER")); assertTrue(shown.contains("to be added before public release"))
        assertFalse(HelpDoc.hasPlaceholders(shown))
    }

    @Test fun bundledLegalTextsMatchTheDocs() {
        // the app shows copies in assets/help; they must not drift from docs/
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs/PRIVACY-POLICY.md").isFile }
        mapOf("privacy.md" to "PRIVACY-POLICY.md", "terms.md" to "TERMS.md", "credits.md" to "CREDITS.md").forEach { (asset, doc) ->
            val a = File(root, "app/src/main/assets/help/$asset").readText().replace("\r\n", "\n")
            assertEquals("$asset equals docs/$doc", File(root, "docs/$doc").readText().replace("\r\n", "\n"), a)
        }
        assertTrue(File(root, "app/src/main/assets/help/howto.md").readText().contains("Offline Center"))
    }
}
