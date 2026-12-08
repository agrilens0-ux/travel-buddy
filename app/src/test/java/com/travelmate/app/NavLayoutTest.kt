package com.travelmate.app

import com.travelmate.app.logic.Shortcuts
import com.travelmate.app.logic.TravelMode
import com.travelmate.app.ui.Dest
import com.travelmate.app.ui.MoreMenuData
import com.travelmate.app.ui.NavData
import com.travelmate.app.ui.TripHubData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app's structure (docs/NAVIGATION.md): five bottom tabs, short second level, and every old link still lands somewhere. */
class NavLayoutTest {
    @Test fun fiveBottomTabsInOrder() {
        assertEquals(listOf("Home", "Translate", "Explore", "Trip", "Money"), NavData.tabNames)
    }

    @Test fun secondLevelIsShortAndNeverScrolls() {
        NavData.tabNames.forEach { assertTrue("$it has at most 5 pages", NavData.subsOf(it).size <= 5) }
        assertEquals(listOf("Speak", "Talk", "Type", "Camera"), NavData.translateSubs)
        assertEquals(listOf("Maps", "Nearby", "Places", "Guide", "Planner"), NavData.exploreSubs)
        assertEquals(listOf("Expenses", "Group", "Currency", "Insights"), NavData.moneySubs)
        assertEquals(listOf("TripHub"), NavData.tripSubs)
        NavData.tabNames.flatMap { NavData.subsOf(it) }.forEach { assertTrue("short label: $it", NavData.tabLabel(it).length <= 10) }
    }

    @Test fun menuHasTheFivePlainHeadings() {
        assertEquals(listOf("Me", "Safety and backup", "Offline Center", "Settings", "Help and support"), MoreMenuData.sections.map { it.first })
        // every page the old Menu had is still reachable, and so are the new ones and the Help pages
        listOf("Notes", "Languages", "Essentials", "Time", "Intel", "Travels", "SOS", "Safety", "Vault", "Privacy", "Settings", "MyDetails",
            "Offline", "AllSettings", "Help", "HelpHowTo", "HelpPrivacy", "HelpTerms", "HelpAbout", "HelpCredits", "HelpReport")
            .forEach { assertTrue("$it is in the Menu", it in MoreMenuData.subs); assertEquals(Dest.Page(it, null), NavData.resolve("More", it)) }
        assertTrue("sub pages are not also listed in the Menu", MoreMenuData.subPages.none { sp -> MoreMenuData.sections.any { s -> s.second.any { it.sub == sp.first } } })
        MoreMenuData.subPages.forEach { assertTrue(NavData.pageTitle(it.first).isNotBlank() && NavData.pageTitle(it.first) != it.first) }
        MoreMenuData.sections.forEach { (title, items) -> assertTrue(title.isNotBlank() && items.isNotEmpty()) }
        val subs = MoreMenuData.sections.flatMap { it.second }.map { it.sub }
        assertEquals("no page listed twice", subs.size, subs.toSet().size)
        assertTrue("nothing from the Trip list is repeated in the Menu", subs.none { s -> (TripHubData.items + TripHubData.business).any { it.sub == s } })
        MoreMenuData.sections.flatMap { it.second }.forEach { assertTrue("one-line hint for ${it.sub}", it.hint.isNotBlank()) }
    }

    @Test fun everyTripPageIsListedOnTheTripPage() {
        val listed = (TripHubData.items + TripHubData.business).map { it.sub }.toSet()
        assertEquals(NavData.tripPages.filter { it !in setOf("Back", "GetReady", "WayBack") }.toSet(), listed)      // Back, Way back and Get ready are buttons and a card on top, not list rows
    }

    private fun resolves(group: String, sub: String): Dest = NavData.resolve(group, sub)

    @Test fun everyOldLinkStillLands() {
        // (old group, page) pairs used by buttons, widgets, notifications, search, Assistant and Home tiles before the redesign
        val old = listOf(
            "Money" to "Expenses", "Money" to "Group", "More" to "Expenses", "More" to "Currency", "Money" to "Insights",
            "Translate" to "Speak", "Translate" to "Talk", "Translate" to "Type", "Translate" to "Chat", "Translate" to "Camera", "Translate" to "Phrases", "Translate" to "Languages",
            "AI" to "Assistant", "AI" to "Guide", "AI" to "Planner", "AI" to "Destinations", "AI" to "Seasons", "AI" to "Trips",
            "Trip" to "Maps", "Trip" to "Nearby", "Trip" to "Back", "Trip" to "Taxi", "Trip" to "Plan", "Trip" to "Meetings", "Trip" to "Clients",
            "Trip" to "Docs", "Trip" to "Ready", "Trip" to "Packing", "Trip" to "Essentials", "Trip" to "Time", "Trip" to "Intel",
            "More" to "Notes", "More" to "Languages", "More" to "Essentials", "More" to "Time", "More" to "Intel", "More" to "Travels",
            "More" to "PickupCard", "More" to "SOS", "More" to "Safety", "More" to "Vault", "More" to "Privacy", "More" to "Settings",
            "More" to "MyDetails", "More" to "Menu", "More" to "Docs", "More" to "Ready", "More" to "Packing",
        )
        old.forEach { (g, s) -> assertNotEquals("$g/$s must not fall back to Home", Dest.Tab("Home", "Home"), resolves(g, s)) }
        assertEquals(Dest.Search, resolves("Home", "Search"))
        assertEquals(Dest.Tab("Home", "Home"), resolves("Home", "Home"))
    }

    @Test fun movedPagesLandInTheirNewHome() {
        assertEquals(Dest.Tab("Translate", "Type"), resolves("Translate", "Phrases"))
        assertEquals(Dest.Page("Back", "Trip"), resolves("Trip", "Taxi"))
        assertEquals(Dest.Tab("Explore", "Places"), resolves("AI", "Destinations"))
        assertEquals(Dest.Tab("Explore", "Places"), resolves("AI", "Seasons"))
        assertEquals(Dest.Tab("Explore", "Maps"), resolves("Trip", "Maps"))
        assertEquals(Dest.Tab("Explore", "Guide"), resolves("AI", "Guide"))
        assertEquals(Dest.Page("Assistant", null), resolves("AI", "Assistant"))
        assertEquals(Dest.Page("Trips", "Trip"), resolves("AI", "Trips"))
        assertEquals(Dest.Page("Docs", "Trip"), resolves("More", "Docs"))
        assertEquals(Dest.Page("PickupCard", "Trip"), resolves("More", "PickupCard"))
        assertEquals(Dest.Page("SOS", null), resolves("More", "SOS"))
        assertEquals(Dest.Page("Meetings", "Trip"), resolves("Trip", "Meetings"))
        assertEquals(Dest.Tab("Money", "Expenses"), resolves("More", "Expenses"))
    }

    @Test fun unknownPagesFallBackToTheGroupAskedFor() {
        assertEquals(Dest.Tab("Money", "Expenses"), resolves("Money", "Nonsense"))
        assertEquals(Dest.Page("Menu", null), resolves("More", "Nonsense"))
        assertEquals(Dest.Page("Assistant", null), resolves("AI", "Nonsense"))
        assertEquals(Dest.Tab("Home", "Home"), resolves("Elsewhere", "Nonsense"))
    }

    @Test fun everyShortcutAndSuggestedTileOpensARealPage() {
        Shortcuts.all.forEach { assertNotEquals("shortcut ${it.key}", Dest.Tab("Home", "Home"), resolves(it.group, it.sub)) }
        assertEquals(Dest.Page("Compare", "Trip"), resolves("Trip", "Compare"))
        assertEquals(Dest.Page("Ready", "Trip"), resolves(Shortcuts.find("weather")!!.group, Shortcuts.find("weather")!!.sub))
    }

    @Test fun everyHomeTileOpensSomethingReal() {
        TravelMode.values().flatMap { it.tiles }.forEach { t ->
            val d = resolves(t.group, t.sub)
            assertNotEquals("tile ${t.label} must not fall back to Home", Dest.Tab("Home", "Home"), d)
        }
    }
}
