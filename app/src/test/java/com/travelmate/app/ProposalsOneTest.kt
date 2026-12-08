package com.travelmate.app

import com.travelmate.app.data.ConvKind
import com.travelmate.app.logic.CountryAt
import com.travelmate.app.logic.ConvSummary
import com.travelmate.app.logic.FirstPair
import com.travelmate.app.logic.LangPackLayout
import com.travelmate.app.logic.ListenPermissions
import com.travelmate.app.logic.MapsLayout
import com.travelmate.app.logic.Shortcuts
import com.travelmate.app.ui.Dest
import com.travelmate.app.ui.NavData
import com.travelmate.app.ui.TranslateQuick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Owner-approved proposals, round 1 (Translate 1 to 4, Explore 2 to 5). */
class ProposalsOneTest {
    // ---- Translate 1: Speak | Talk | Type | Camera and one fixed row ----
    @Test fun tabsAreSpeakTalkTypeCamera() {
        assertEquals(listOf("Speak", "Talk", "Type", "Camera"), NavData.translateSubs)
        assertFalse("Chat" in NavData.translateSubs)
    }
    @Test fun oldChatAndPhrasesLinksLandOnType() {
        assertEquals(Dest.Tab("Translate", "Type"), NavData.resolve("Translate", "Chat"))
        assertEquals(Dest.Tab("Translate", "Type"), NavData.resolve("Translate", "Phrases"))
        assertEquals(Dest.Tab("Translate", "Type"), NavData.resolve("Translate", "Type"))
    }
    @Test fun theRowIsOnEveryTranslateTabAndNowhereElse() {
        NavData.translateSubs.forEach { assertTrue(it, TranslateQuick.shownOn(it)) }
        listOf("Maps", "Home", "Languages", "Expenses").forEach { assertFalse(it, TranslateQuick.shownOn(it)) }
    }
    @Test fun historyShowsThePageYouAreOnFirstAndKeepsAllThree() {
        assertEquals(ConvKind.TALK, TranslateQuick.historyOrder("Talk").first())
        assertEquals(ConvKind.CHAT, TranslateQuick.historyOrder("Type").first())
        assertEquals(ConvKind.SPEAK, TranslateQuick.historyOrder("Camera").first())
        ConvKind.entries.forEach { assertEquals(3, TranslateQuick.historyOrder(it.name.lowercase().replaceFirstChar { c -> c.uppercase() }).distinct().size) }
    }
    @Test fun typeIsNamedTypeEverywhere() {
        assertEquals("Type", ConvSummary.kindName(ConvKind.CHAT))
        assertEquals("Type", Shortcuts.find("chat")!!.sub)          // the saved id "chat" is kept, so no one loses a Home shortcut
        assertEquals("Type", Shortcuts.find("chat")!!.label)
    }

    // ---- Translate 2: first-run pair ----
    @Test fun firstRunAsksOnceForNewUsers() {
        assertEquals(FirstPair.Action.ASK, FirstPair.decide(false, false, false, null))
        assertEquals(FirstPair.Action.NOTHING, FirstPair.decide(true, false, false, null))
    }
    @Test fun existingUsersKeepTheirPair() {
        assertEquals(FirstPair.Action.NOTHING, FirstPair.decide(false, true, false, "vn"))              // a pair is already saved
        assertEquals(FirstPair.Action.NOTHING, FirstPair.decide(false, false, true, "vn"))              // an updated install
        assertTrue(FirstPair.isExistingInstall(1_000L, 1_000L + 86_400_000L))
        assertFalse(FirstPair.isExistingInstall(1_000L, 5_000L))
    }
    @Test fun aTripCountryChoosesTheLanguageWithoutAsking() {
        assertEquals(FirstPair.Action.USE_TRIP_LANGUAGE, FirstPair.decide(false, false, false, "vn"))
        assertEquals("vi", FirstPair.tripLanguage("VN"))
        assertEquals(FirstPair.Action.ASK, FirstPair.decide(false, false, false, "gb"))                 // English-speaking trip: nothing to choose
        assertEquals("vi", FirstPair.suggestion("vn", "jp"))
        assertEquals("ja", FirstPair.suggestion(null, "jp"))
        assertEquals("hi", FirstPair.suggestion(null, null))
    }

    // ---- Translate 3: one permission moment ----
    @Test fun firstMicTapNeverAsksForNotifications() {
        assertEquals(listOf("microphone"), ListenPermissions.atFirstMicTap(34))
    }
    @Test fun notificationsAreAskedOnlyAfterBackgroundListeningAndOnce() {
        assertTrue(ListenPermissions.askNotificationsNow(34, granted = false, leftWhileListening = true, alreadyAsked = false))
        assertFalse(ListenPermissions.askNotificationsNow(34, false, false, false))     // never left the app
        assertFalse(ListenPermissions.askNotificationsNow(34, true, true, false))       // already allowed
        assertFalse(ListenPermissions.askNotificationsNow(34, false, true, true))       // asked before
        assertFalse(ListenPermissions.askNotificationsNow(31, false, true, false))      // older Android has no such permission
    }

    // ---- Translate 4: Language packs order ----
    @Test fun installedFirstThenNeededThenPrepareAndListeningFolds() {
        assertEquals(listOf("installed", "downloads", "needed", "suggested", "prepare", "listening", "translate"),
            LangPackLayout.sections(listOf("fr"), listOf("hi"), listOf("vi")))
        assertEquals(listOf("downloads", "prepare", "listening", "translate"), LangPackLayout.sections(emptyList(), emptyList(), emptyList()))
    }
    @Test fun installedRowsAreInNameOrderAndNoteTheUnusedOnes() {
        val names = mapOf("vi" to "Vietnamese", "fr" to "French", "de" to "German")
        val rows = LangPackLayout.installedRows(setOf("vi", "fr", "de"), listOf("de")) { names.getValue(it) }
        assertEquals(listOf("fr", "de", "vi"), rows.map { it.code })
        assertTrue(rows.first { it.code == "de" }.note.isNotEmpty())
        assertEquals("", rows.first { it.code == "fr" }.note)
    }

    // ---- Explore 2 and 3: Maps tiles and the hotel row ----
    @Test fun twoMainTilesAndMoreKeepsEverythingElse() {
        assertEquals(listOf("Save Place", "Offline Map", "More"), MapsLayout.tiles)
        assertTrue("My Places" in MapsLayout.moreItems)
        assertEquals(8, MapsLayout.moreItems.size)          // My Places plus the seven old Map Tools
    }
    @Test fun takeMeBackRowOnlyWithAHotel() {
        assertTrue(MapsLayout.showTakeMeBack(true)); assertFalse(MapsLayout.showTakeMeBack(false))
        assertEquals("Take me back to Hanoi Inn", MapsLayout.takeMeBackLabel("Hanoi Inn"))
        assertEquals("Take me back to your hotel", MapsLayout.takeMeBackLabel("  "))
    }

    // ---- Explore 5: country of a saved map is the country of its centre ----
    @Test fun aHanoiMapIsVietnamWhateverTheNetworkSays() {
        assertEquals("vn", CountryAt.of(21.03, 105.85))
        assertEquals("vn", CountryAt.forSavedMap(doubleArrayOf(20.99, 105.80, 21.07, 105.90), "in"))     // saved while the phone was in India
        assertEquals("jp", CountryAt.of(35.01, 135.77))
        assertEquals("fr", CountryAt.of(48.86, 2.35))
        assertEquals("us", CountryAt.of(40.7, -74.0))
        assertEquals("au", CountryAt.of(-33.9, 151.2))
    }
    @Test fun farFromEveryCityKeepsTheOldCountry() {
        assertNull(CountryAt.of(-45.0, -130.0))                                                         // open ocean
        assertEquals("in", CountryAt.forSavedMap(doubleArrayOf(-46.0, -131.0, -44.0, -129.0), "in"))
        assertEquals("in", CountryAt.forSavedMap(null, "in"))
        assertNull(CountryAt.of(Double.NaN, 0.0))
        assertNotNull(CountryAt.ofBox(20.0, 105.0, 22.0, 106.0))
    }
}
