package com.travelmate.app

import com.travelmate.app.ui.Dest
import com.travelmate.app.ui.MoreMenuData
import com.travelmate.app.ui.NavData
import com.travelmate.app.ui.TripLink
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every place the code asks to open lands on a page MainActivity actually draws, and outside links stay narrow. */
class NavTargetsTest {
    private val src = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
    private val all get() = src.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    /** The page names MainActivity.Shell draws: the lines `"Name" -> ...` of its `when (page)`. */
    private fun drawnPages(): Set<String> {
        val text = File(src, "com/travelmate/app/MainActivity.kt").readText()
        val body = text.substringAfter("when (page) {")
        return Regex("(?m)^\\s*\"([A-Za-z]+)\" ->").findAll(body).map { it.groupValues[1] }.toSet()
    }

    private fun drawnOrTab(d: Dest, drawn: Set<String>): Boolean = when (d) {
        is Dest.Search -> true
        is Dest.Page -> d.page in drawn
        is Dest.Tab -> d.group in NavData.tabNames && d.sub in NavData.subsOf(d.group) && d.sub in drawn
    }

    @Test fun everyOpenCallInTheCodeResolvesToADrawnPage() {
        val drawn = drawnPages()
        val rx = Regex("\\b(?:open|onOpen|onPick|go|onGo)\\(\"([A-Za-z]+)\", ?\"([A-Za-z]+)\"\\)")
        val calls = all.flatMap { f -> rx.findAll(f.readText()).map { Triple(it.groupValues[1], it.groupValues[2], f.name) }.toList() }
        assertTrue("found no open(...) calls: the scan is broken", calls.size > 40)
        val bad = calls.filter { (g, s, _) -> !drawnOrTab(NavData.resolve(g, s), drawn) }
        assertTrue("open(...) calls that land nowhere: $bad", bad.isEmpty())
    }

    @Test fun everyMenuTripAndTabPageIsDrawn() {
        val drawn = drawnPages()
        val missing = (MoreMenuData.subs + NavData.tripPages + NavData.tripSubs + NavData.translateSubs + NavData.exploreSubs + NavData.moneySubs + listOf("Home", "Menu", "Assistant"))
            .filter { it !in drawn }
        assertTrue("pages listed in the navigation but not drawn by MainActivity: $missing", missing.isEmpty())
    }

    @Test fun tripFilesAreReadOnlyFromContentAddressesOpenedWithView() {
        assertTrue(TripLink.acceptsFileSource("content", "android.intent.action.VIEW"))
        assertFalse("file:// could point into the app's private folder", TripLink.acceptsFileSource("file", "android.intent.action.VIEW"))
        assertFalse(TripLink.acceptsFileSource("content", "android.intent.action.SEND"))
        assertFalse(TripLink.acceptsFileSource(null, null))
    }
}
