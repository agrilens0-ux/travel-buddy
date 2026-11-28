package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader

data class MoreItem(val sub: String, val title: String, val hint: String, val icon: ImageVector)

/** Which pages are tabs in the AI group (Destinations, Seasons and Trips moved here from More) and the short label each tab shows. */
object NavData {
    val aiSubs = listOf("Assistant", "Guide", "Planner", "Destinations", "Seasons", "Trips")
    val tripSubs = listOf("Maps", "Nearby", "Back", "Plan", "Meetings", "Clients")
    fun tabLabel(sub: String): String = when (sub) {
        "Destinations" -> "Places"
        "Seasons" -> "This month"
        "Trips" -> "My trips"
        else -> sub
    }
}

/** What is under the More tab, grouped by what you want to do, so nothing has to be hunted for in a long row of tabs. */
object MoreMenuData {
    val sections: List<Pair<String, List<MoreItem>>> get() = listOf(
        "Before you go" to listOf(
            MoreItem("Ready", "Ready to go?", "A check of language packs, maps, money and documents", Icons.Filled.CheckCircle),
            MoreItem("Packing", "Packing and to-do", "What to take, and things to do before you go", PageIcons.Packing),
        ),
        "Papers and travel info" to listOf(
            MoreItem("Docs", "Documents", "Passport, visa, tickets, insurance and cards", PageIcons.Docs),
            MoreItem("Notes", "Notes", "Saved conversations, camera translations and your own notes", PageIcons.Chat),
            MoreItem("Languages", "Language packs", "Download languages so translation works offline", PageIcons.Languages),
            MoreItem("Essentials", "Country essentials", "Plugs, driving side, tipping, dialling", PageIcons.Essentials),
            MoreItem("Time", "Time and calls", "Home time, other cities, jet lag", PageIcons.Time),
            MoreItem("Intel", "Destination facts", "Holidays and local facts, with their source", PageIcons.Intel),
            MoreItem("Travels", "My travels", "Days abroad and Schengen days", PageIcons.Travels),
            MoreItem("PickupCard", "Pickup name card", "A big card to hold up at the airport", Icons.Filled.Badge),
        ),
        "Safety" to listOf(
            MoreItem("SOS", "SOS", "Emergency numbers, medical card, tell someone", PageIcons.Sos),
            MoreItem("Safety", "Backup and security", "Backup, safety copies, PIN, emergency contacts", PageIcons.Safety),
            MoreItem("Vault", "Passwords", "Saved passwords, encrypted", PageIcons.Vault),
            MoreItem("Privacy", "Privacy and storage", "What is protected and what takes space", PageIcons.Privacy),
        ),
        "App" to listOf(
            MoreItem("Settings", "AI settings", "Your own AI key, if you want the AI guide", PageIcons.Settings),
        ),
    )

    /** Every page that lives under More. */
    /** Pages reached from somewhere else (your name on Home, the Group page), not listed in the menu. */
    private val unlisted = mapOf("MyDetails" to "My details")
    val subs: Set<String> get() = sections.flatMap { it.second }.map { it.sub }.toSet() + unlisted.keys

    fun title(sub: String): String = sections.flatMap { it.second }.firstOrNull { it.sub == sub }?.title ?: unlisted[sub] ?: sub
}

@Composable
fun MoreMenuScreen(onOpen: (String, String) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("More", "Papers, safety and settings", Icons.Filled.Apps) }
        MoreMenuData.sections.forEach { (title, items) ->
            item(key = "more-$title") {
                AppCard(title = title) {
                    items.forEach { it ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen("More", it.sub) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(it.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                            Column(Modifier.weight(1f)) {
                                Text(it.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(it.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}
