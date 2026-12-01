package com.travelmate.app.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.travelmate.app.data.ExpenseDao
import com.travelmate.app.logic.Cat
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.Insights
import com.travelmate.app.money.RateStore
import com.travelmate.app.ui.theme.AppCard
import java.io.File
import java.time.format.TextStyle
import java.util.Locale

fun catColor(c: Cat): Color = when (c) {
    Cat.FOOD -> Color(0xFF0B9A8F); Cat.TRANSPORT -> Color(0xFF2F6FDE); Cat.STAY -> Color(0xFF7E57C2)
    Cat.SHOPPING -> Color(0xFFE0A030); Cat.FUN -> Color(0xFFD6477F); Cat.OTHER -> Color(0xFF8A9A98); Cat.FEES -> Color(0xFFE5533D)
}

@Composable
fun InsightsScreen(dao: ExpenseDao, rates: RateStore) {
    val ctx = LocalContext.current
    val allExpenses by dao.all().collectAsState(initial = emptyList())
    // one heading at a time (or all): group expenses live in Groups and are never in these numbers
    var heading by remember { mutableStateOf<String?>(null) }
    val expenses = remember(allExpenses, heading) { com.travelmate.app.logic.Ledgers.filter(allExpenses, heading) }
    val home = rates.homeCurrency
    val rateMap = remember(expenses) { rates.rates() }
    val s = remember(expenses, rateMap) { Insights.summarize(expenses, home, rateMap) }
    val trip = remember { TripState(ctx) }
    var budgetText by remember { mutableStateOf(trip.budget.takeIf { it > 0 }?.let { "%.0f".format(it) } ?: "") }
    var budget by remember { mutableStateOf(trip.budget) }
    var status by remember { mutableStateOf("") }

    fun share(businessOnly: Boolean) {
        runCatching {
            val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
            val f = File(dir, if (businessOnly) "business-expenses.csv" else "trip-expenses.csv")
            f.writeText(Insights.toCsv(expenses, businessOnly))
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            runCatching { com.travelmate.app.security.LockGrace.expectExternal(); ctx.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
                        .putExtra(Intent.EXTRA_SUBJECT, "Travel Buddy expenses").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    "Share report",
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ) }
        }.onFailure { status = "Could not create the report: ${it.message}" }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Spending insights", "Where the money goes, per day and against budget", com.travelmate.app.ui.theme.PageIcons.Insights) }

        val headingNames = com.travelmate.app.logic.Ledgers.names(allExpenses)
        if (headingNames.size > 1) item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "ih-all") { androidx.compose.material3.FilterChip(selected = heading == null, onClick = { heading = null }, label = { Text("All headings") }) }
                items(headingNames, key = { "ih-$it" }) { h -> androidx.compose.material3.FilterChip(selected = heading.equals(h, true), onClick = { heading = h }, label = { Text(h) }) }
            }
        }

        if (expenses.isEmpty()) item {
            AppCard { Text("Add a few expenses and this page turns them into charts: where the money goes, how much per day, and how you are doing against your budget.", style = MaterialTheme.typography.bodyMedium) }
        }

        if (expenses.isNotEmpty()) {
        item {
            AppCard(title = "Total spent") {
                Text("${CurrencyLogic.format(s.total, home)} $home", style = MaterialTheme.typography.headlineMedium)
                Text("About ${CurrencyLogic.format(s.dailyAverage, home)} $home per day" +
                    (if (s.businessTotal > 0) " · ${CurrencyLogic.format(s.businessTotal, home)} business" else ""), style = MaterialTheme.typography.bodyMedium)
                val daily = com.travelmate.app.logic.Allowance.decode(trip.allowance).dailyHome
                if (daily > 0) Text(
                    if (s.dailyAverage > daily) "Over your daily allowance of ${CurrencyLogic.format(daily, home)} $home on average" else "Within your daily allowance of ${CurrencyLogic.format(daily, home)} $home on average",
                    style = MaterialTheme.typography.bodySmall, color = if (s.dailyAverage > daily) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                val cash = expenses.filter { it.payment == "Cash" && it.category != Insights.SETTLEMENT }.sumOf { Insights.homeValue(it, home, rateMap) ?: 0.0 }
                val card = expenses.filter { it.payment == "Card" && it.category != Insights.SETTLEMENT }.sumOf { Insights.homeValue(it, home, rateMap) ?: 0.0 }
                if (cash > 0 || card > 0) Text("Cash ${CurrencyLogic.format(cash, home)} · Card ${CurrencyLogic.format(card, home)} $home", style = MaterialTheme.typography.bodySmall)
                if (s.unconverted > 0) Text("${s.unconverted} expense(s) in other currencies are not counted yet. Update rates in Money > Currency.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        item {
            AppCard(title = "Where it went") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(150.dp)) {
                            val stroke = 26.dp.toPx(); val inset = stroke / 2
                            var start = -90f
                            val total = s.slices.sumOf { it.amount }.takeIf { it > 0 } ?: 1.0
                            s.slices.forEach { sl ->
                                val sweep = (sl.amount / total * 360.0).toFloat()
                                drawArc(catColor(sl.cat), start, (sweep - 1.5f).coerceAtLeast(0.5f), false,
                                    topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Butt))
                                start += sweep
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s.slices.firstOrNull()?.cat?.label ?: "", style = MaterialTheme.typography.labelMedium)
                            Text("${s.slices.firstOrNull()?.let { (it.amount / (s.total.takeIf { t -> t > 0 } ?: 1.0) * 100).toInt() } ?: 0}%", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        s.slices.forEach { sl ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(12.dp).padding(0.dp)) { Canvas(Modifier.size(12.dp)) { drawCircle(catColor(sl.cat)) } }
                                Text("${sl.cat.label}  ${CurrencyLogic.format(sl.amount, home)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                s.biggestTitle?.let { Text("Biggest: ${it.ifBlank { "an expense with no name" }} (${CurrencyLogic.format(s.biggestAmount, home)} $home)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }

        item {
            AppCard(title = "Last 7 days") {
                val max = (s.perDay.maxOfOrNull { it.second } ?: 0.0).takeIf { it > 0 } ?: 1.0
                val bar = MaterialTheme.colorScheme.primary; val faint = MaterialTheme.colorScheme.surfaceVariant
                Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                    s.perDay.forEach { (d, v) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Canvas(Modifier.size(width = 28.dp, height = 96.dp)) {
                                drawRoundRect(faint, size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
                                val h = (v / max * size.height).toFloat()
                                if (h > 0) drawRoundRect(bar, topLeft = Offset(0f, size.height - h), size = Size(size.width, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
                            }
                            Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }

        item {
            AppCard(title = "Trip budget ($home)") {
                OutlinedTextField(budgetText, { budgetText = it.filter { c -> c.isDigit() || c == '.' }; budget = budgetText.toDoubleOrNull() ?: 0.0; trip.budget = budget },
                    label = { Text("Total budget") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (budget > 0) {
                    val used = Insights.budgetUsed(s.total, budget)
                    LinearProgressIndicator(progress = { used.coerceIn(0.0, 1.0).toFloat() }, modifier = Modifier.fillMaxWidth().height(10.dp),
                        color = if (used > 1.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    Text(
                        if (used > 1.0) "Over budget by ${CurrencyLogic.format(s.total - budget, home)} $home"
                        else "${(used * 100).toInt()}% used · ${CurrencyLogic.format(budget - s.total, home)} $home left",
                        style = MaterialTheme.typography.bodyMedium, color = if (used > 1.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        item {
            AppCard(title = "Reports") {
                Text("Share a spreadsheet (CSV) with your accountant or travel companions. Only you decide who gets it.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { share(false) }) { Icon(Icons.Filled.Share, null); Text("  All expenses") }
                    FilledTonalButton(enabled = expenses.any { it.business }, onClick = { share(true) }) { Icon(Icons.Filled.Share, null); Text("  Business only") }
                }
                if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
            }
        }
        }
    }
}
