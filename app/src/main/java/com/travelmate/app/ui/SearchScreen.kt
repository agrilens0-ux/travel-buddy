package com.travelmate.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
fun SearchScreen(db: AppDb, onOpen: (String, String) -> Unit) {
    var all by remember { mutableStateOf<List<SearchItem>?>(null) }
    var q by remember { mutableStateOf("") }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    LaunchedEffect(Unit) {
        all = withContext(Dispatchers.IO) {
            buildList {
                db.expenses().all().first().forEach { add(SearchItem("Expense", it.title, "${it.amountMinor / 100.0} ${it.currency}, paid by ${it.paidBy}", Target.EXPENSES)) }
                db.events().all().first().forEach { add(SearchItem("Plan", it.title, fmt.format(Date(it.timeMillis)) + if (it.notes.isNotBlank()) " · " + it.notes.take(80) else "", Target.PLAN)) }
                db.documents().all().first().forEach { add(SearchItem("Document", it.title, it.type + if (it.holder.isNotBlank()) " · " + it.holder else "", Target.DOCS)) }
                db.clients().all().first().forEach { add(SearchItem("Client", it.name, listOf(it.company, it.role, it.tags).filter(String::isNotBlank).joinToString(" · "), Target.CLIENTS)) }
                db.transcripts().all().first().forEach { add(SearchItem("Type", it.english.take(80), it.original.take(80), Target.CHAT)) }
                db.packing().all().first().forEach { add(SearchItem("Checklist", it.text, it.category, Target.PACKING)) }
                db.pins().all().first().forEach { add(SearchItem("Place", it.name, "Saved place", Target.MAPS)) }
            }
        }
    }

    val results = remember(q, all) { UniversalSearch.search(q, all.orEmpty(), 40) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Search", "Everything on this phone. The vault is never searched", com.travelmate.app.ui.theme.PageIcons.Search)
            OutlinedTextField(q, { q = it.take(60) }, label = { Text("Search") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (all == null) Text("Loading…") else if (q.trim().length >= 2 && results.isEmpty()) Text("Nothing found.")
        }
        items(results) { r ->
            Column(Modifier.fillMaxWidth().clickable { route(r.target).let { onOpen(it.first, it.second) } }.padding(vertical = 4.dp)) {
                Text(r.title, style = MaterialTheme.typography.titleSmall)
                Text("${r.kind}${if (r.subtitle.isNotBlank()) " · " + r.subtitle else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
