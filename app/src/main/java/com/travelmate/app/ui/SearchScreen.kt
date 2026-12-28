package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.logic.SearchItem
import com.travelmate.app.logic.Target
import com.travelmate.app.logic.UniversalSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/** Where a search result lives: tab and sub-tab. */
private fun route(t: Target): Pair<String, String> = when (t) {
    Target.EXPENSES -> "More" to "Expenses"
    Target.PLAN -> "Trip" to "Plan"
    Target.DOCS -> "Trip" to "Docs"
    Target.CLIENTS -> "Trip" to "Clients"
    Target.MEETINGS -> "Trip" to "Meetings"
    Target.CHAT -> "Translate" to "Type"
    Target.PACKING -> "Trip" to "Packing"
    Target.TRAVELS -> "More" to "Travels"
    Target.SAFETY -> "More" to "Safety"
    Target.MAPS -> "Trip" to "Maps"
    else -> "Home" to "Home"
}

/** Search everything stored on this phone. Nothing is sent anywhere. */
@Composable
fun SearchScreen(db: AppDb, onOpen: (String, String) -> Unit, includeTrips: Boolean = true) {
    var all by remember { mutableStateOf<List<SearchItem>?>(null) }
    var q by remember { mutableStateOf("") }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }   // the keyboard is ready as the page opens

    val wantData = q.trim().length >= 2   // load the tables only once something is typed
    LaunchedEffect(wantData) {
        if (!wantData || all != null) return@LaunchedEffect
        all = withContext(Dispatchers.IO) {
            buildList {
                db.expenses().all().first().forEach { add(SearchItem("Expense", it.title, "${com.travelmate.app.logic.Splitter.format(it.amountMinor)} ${it.currency}, paid by ${it.paidBy}", Target.EXPENSES)) }
                db.events().all().first().forEach { add(SearchItem("Plan", it.title, fmt.format(Date(it.timeMillis)) + if (it.notes.isNotBlank()) " · " + it.notes.take(80) else "", Target.PLAN)) }
                db.documents().all().first().forEach { add(SearchItem("Document", it.title, it.type + if (it.holder.isNotBlank()) " · " + it.holder else "", Target.DOCS)) }
                db.clients().all().first().forEach { add(SearchItem("Client", it.name, listOf(it.company, it.role, it.tags).filter(String::isNotBlank).joinToString(" · "), Target.CLIENTS)) }
                db.transcripts().all().first().forEach { add(SearchItem("Type", it.english.take(80), it.original.take(80), Target.CHAT)) }
                db.packing().all().first().forEach { add(SearchItem("Checklist", it.text, it.category, Target.PACKING)) }
                db.pins().all().first().forEach { add(SearchItem("Place", it.name, "Saved place", Target.MAPS)) }
                if (includeTrips) runCatching { com.travelmate.app.data.TripStore(ctx).list() }.getOrDefault(emptyList()).forEach { add(SearchItem("Trip", it.name, it.cities.joinToString(", "), Target.TRAVELS)) }
            }
        }
    }

    val results = remember(q, all) { UniversalSearch.search(q, all.orEmpty(), 40) }
    val pages = remember(q) { com.travelmate.app.logic.PageSearch.find(q) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Search", "Everything on this phone. The vault is never searched", com.travelmate.app.ui.theme.PageIcons.Search)
            OutlinedTextField(q, { q = it.take(60) }, label = { Text("Search") }, modifier = Modifier.fillMaxWidth().focusRequester(focus), singleLine = true)
            if (q.trim().length < 2) Text("Type a word: a place, a document, an expense, or what you want to do, like passport, weather, taxi or split.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (all == null && pages.isEmpty()) Text("Loading…") else if (results.isEmpty() && pages.isEmpty()) Text("Nothing found.")
        }
        // pages that do what you typed (the same pages as the Home tiles)
        items(pages) { p ->
            Column(Modifier.fillMaxWidth().defaultMinSize(minHeight = com.travelmate.app.ui.theme.Space.MinTouch).clickable {
                if (p.sub == "Nearby" && p.arg != null) NearbyBus.category = p.arg
                if (p.key == "expense") ExpenseBus.focusAdd = true
                if (p.key == "newtrip") TripUi.startForm = true
                onOpen(p.group, p.sub)
            }.padding(vertical = 4.dp)) {
                Text(p.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text("Open this page", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(results) { r ->
            Column(Modifier.fillMaxWidth().clickable { (if (r.kind == "Trip") "Trip" to "Trips" else route(r.target)).let { onOpen(it.first, it.second) } }.padding(vertical = 4.dp)) {
                Text(r.title, style = MaterialTheme.typography.titleSmall)
                Text("${r.kind}${if (r.subtitle.isNotBlank()) " · " + r.subtitle else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
