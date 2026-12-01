package com.travelmate.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.ExpenseDao
import com.travelmate.app.logic.Budgets
import com.travelmate.app.logic.Cat
import com.travelmate.app.logic.ChartData
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.ExpenseReport
import com.travelmate.app.logic.Insights
import com.travelmate.app.logic.Ledgers
import com.travelmate.app.logic.MoneyOverview
import com.travelmate.app.money.LedgerStore
import com.travelmate.app.money.RateStore
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.Space
import kotlinx.coroutines.launch
import java.io.File

fun catColor(c: Cat): Color = when (c) {
    Cat.FOOD -> Color(0xFF0B9A8F); Cat.TRANSPORT -> Color(0xFF2F6FDE); Cat.STAY -> Color(0xFF7E57C2)
    Cat.SHOPPING -> Color(0xFFE0A030); Cat.FUN -> Color(0xFFD6477F); Cat.OTHER -> Color(0xFF8A9A98); Cat.FEES -> Color(0xFFE5533D)
}

@Composable
fun InsightsScreen(dao: ExpenseDao, rates: RateStore) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val allExpenses by dao.all().collectAsState(initial = emptyList())
    // the trip's own heading (what the Trip dashboard shows) is the first view; Personal and every other heading are one tap away.
    // The decoy has no Insights page, so reading the real trip store here is safe.
    val tripStore = remember { com.travelmate.app.data.TripStore(ctx) }
    val activeTrip = remember { tripStore.active() }
    val tripHeading = activeTrip?.ledger?.takeIf { it.isNotBlank() }
    var heading by remember { mutableStateOf<String?>(tripHeading) }
    val expenses = remember(allExpenses, heading) { Ledgers.filter(allExpenses, heading) }
    val home = rates.homeCurrency
    val rateMap = remember(expenses) { rates.rates() }
    val s = remember(expenses, rateMap) { Insights.summarize(expenses, home, rateMap) }
    val tripState = remember { TripState(ctx) }
    val ledgerStore = remember { LedgerStore(ctx) }
    var budgetTick by remember { mutableStateOf(0) }
    var budgetDialog by remember { mutableStateOf(false) }
    var days by remember { mutableStateOf(7) }
    var businessOnly by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    val budgetHome = remember(heading, budgetTick, rateMap, home) {
        if (heading == null) tripState.budget.takeIf { it > 0 } else ledgerStore.budgetFor(heading)?.let { Budgets.inHome(it, home, rateMap) }
    }
    val ov = remember(allExpenses, heading, home, rateMap, budgetHome) { MoneyOverview.build(allExpenses, heading, home, rateMap, budgetHome) }
    // derived once per change of data, not on every recomposition
    val byPerson = remember(expenses, home, rateMap) { Insights.perPerson(expenses, home, rateMap) }
    val headingNames = remember(allExpenses, tripHeading) {
        Ledgers.names(allExpenses).let { n -> if (tripHeading != null && n.none { it.equals(tripHeading, true) }) n + tripHeading else n }
    }

    fun shareCsv() {
        runCatching {
            val msg = ShareFile.text(ctx, if (businessOnly) "business-expenses.csv" else "trip-expenses.csv", "text/csv", Insights.toCsv(expenses, businessOnly), "Travel Buddy expenses")
            status = msg ?: ""
        }.onFailure { status = "Could not create the report: ${it.message}" }
    }
    fun sharePdf() {
        scope.launch {
            status = runCatching {
                val now = System.currentTimeMillis()
                val rep = ExpenseReport.build(allExpenses, Long.MIN_VALUE, now + 86_400_000L, businessOnly, home, heading)
                val f = File(File(ctx.cacheDir, "reports").apply { mkdirs() }, "travelmate-insights.pdf")
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { TripPdf.write(f, "Spending report", ExpenseReport.sections(rep, "Everything", businessOnly)) }
                ShareFile.file(ctx, f, "application/pdf", "Travel Buddy spending report") ?: ""
            }.getOrElse { "Could not make the PDF: ${it.message ?: it.javaClass.simpleName}" }
        }
    }

    if (budgetDialog) {
        val h = heading
        BudgetDialog(h ?: "all headings", home, budgetHome, onSave = { v ->
            if (h == null) tripState.budget = v ?: 0.0 else ledgerStore.setBudget(h, home, v)
            budgetTick++
        }, onClose = { budgetDialog = false })
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Spending insights", "Where the money goes, per day, category and person", com.travelmate.app.ui.theme.PageIcons.Insights) }

        if (headingNames.size > 1) item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "ih-all") { FilterChip(selected = heading == null, onClick = { heading = null }, label = { Text("All headings") }) }
                items(headingNames, key = { "ih-$it" }) { h ->
                    FilterChip(selected = heading.equals(h, true), onClick = { heading = h },
                        label = { Text(if (h.equals(tripHeading, true)) "$h (this trip)" else h) })
                }
            }
        }

        if (expenses.isEmpty()) item {
            AppCard { Text("Add a few expenses and this page turns them into charts: where the money goes, how much per day and per person, and how you are doing against your budget.", style = MaterialTheme.typography.bodyMedium) }
        }

        if (expenses.isNotEmpty()) {
            item {
                AppCard(title = "Total spent") {
                    Text("${CurrencyLogic.format(s.total, home)} $home", style = MaterialTheme.typography.headlineMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif))
                    Text("About ${CurrencyLogic.format(s.dailyAverage, home)} $home per day" +
                        (if (s.businessTotal > 0) " · ${CurrencyLogic.format(s.businessTotal, home)} business" else ""), style = MaterialTheme.typography.bodyMedium)
                    val daily = com.travelmate.app.logic.Allowance.decode(tripState.allowance).dailyHome
                    if (daily > 0) Text(
                        if (s.dailyAverage > daily) "Over your daily allowance of ${CurrencyLogic.format(daily, home)} $home on average" else "Within your daily allowance of ${CurrencyLogic.format(daily, home)} $home on average",
                        style = MaterialTheme.typography.bodySmall, color = if (s.dailyAverage > daily) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    Text("Cash ${CurrencyLogic.format(ov.cash, home)} · Card ${CurrencyLogic.format(ov.card, home)} · Other ${CurrencyLogic.format(ov.other, home)} $home", style = MaterialTheme.typography.bodySmall)
                    if (ov.fees > 0) Text("Includes ${CurrencyLogic.format(ov.fees, home)} $home of ATM and exchange fees", style = MaterialTheme.typography.bodySmall)
                    if (ov.unconverted.isNotEmpty()) Text("Not added in (no $home rate known): " + ov.unconverted.entries.joinToString(", ") { "${com.travelmate.app.logic.Splitter.format(it.value)} ${it.key}" } + ". Update rates in Money > Currency.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            item {
                AppCard(title = "By day") {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = days == 7, onClick = { days = 7 }, label = { Text("7 days") })
                        FilterChip(selected = days == 30, onClick = { days = 30 }, label = { Text("30 days") })
                    }
                    val today = rememberToday()
                    val perDay = remember(expenses, rateMap, days, today) { ChartData.perDay(expenses, home, rateMap, days, today) }
                    DayBars(perDay, home)
                    val busiest = perDay.maxByOrNull { it.second }
                    if (busiest != null && busiest.second > 0) HintText("Busiest day: ${busiest.first.dayOfMonth} ${busiest.first.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())}, ${CurrencyLogic.format(busiest.second, home)} $home")
                }
            }

            item {
                AppCard(title = "By category") {
                    val shares = remember(expenses, rateMap) { ChartData.byCategory(expenses, home, rateMap) }
                    if (shares.isEmpty()) Text("Nothing to show yet.", style = MaterialTheme.typography.bodyMedium)
                    else {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(150.dp)) {
                                    val stroke = 26.dp.toPx(); val inset = stroke / 2
                                    var start = -90f
                                    val total = shares.sumOf { it.amount }.takeIf { it > 0 } ?: 1.0
                                    shares.forEach { sl ->
                                        val sweep = (sl.amount / total * 360.0).toFloat()
                                        drawArc(catColor(Cat.fromLabel(sl.label) ?: Cat.OTHER), start, (sweep - 1.5f).coerceAtLeast(0.5f), false,
                                            topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Butt))
                                        start += sweep
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(shares.first().label, style = MaterialTheme.typography.labelMedium)
                                    Text("${shares.first().percent}%", style = MaterialTheme.typography.titleLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif))
                                }
                            }
                        }
                        ShareBars(shares, home, { l -> catColor(Cat.fromLabel(l) ?: Cat.OTHER) })
                        s.biggestTitle?.let { HintText("Biggest: ${it.ifBlank { "an expense with no name" }} (${CurrencyLogic.format(s.biggestAmount, home)} $home)") }
                    }
                }
            }

            if (byPerson.size > 1) item {
                AppCard(title = "By person") {
                    val shares = remember(byPerson) { ChartData.shares(byPerson) }
                    val gold = MaterialTheme.colorScheme.primary
                    ShareBars(shares, home, { gold })
                    HintText("Each person's share of what was split, in $home. Paying a friend back is not counted.")
                }
            }

            item {
                AppCard(title = "Budget ($home)") {
                    val b = ov.budget
                    if (b == null) Text("No budget for ${heading ?: "all headings"} yet. Set one to get a message at 80% and 100%.", style = MaterialTheme.typography.bodyMedium)
                    else {
                        val bad = ov.level != Budgets.Level.OK
                        LinearProgressIndicator(progress = { ov.used.coerceIn(0.0, 1.0).toFloat() }, modifier = Modifier.fillMaxWidth().height(10.dp),
                            color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                        Text("Budget ${CurrencyLogic.format(b, home)} $home · ${Budgets.percent(ov.spent, b)}% used", style = MaterialTheme.typography.bodyMedium)
                        Budgets.message(ov.level, ov.spent, b, home)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { budgetDialog = true }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text(if (b == null) "Set a budget" else "Change budget") }
                }
            }

            item {
                AppCard(title = "Reports") {
                    Text("Share a spreadsheet (CSV) or a PDF with your accountant or travel companions. Only you decide who gets it. It covers ${heading ?: "all headings"}.", style = MaterialTheme.typography.bodySmall)
                    LabeledCheck(businessOnly, { businessOnly = it }, "Business expenses only")
                    FilledTonalButton(onClick = { shareCsv() }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) { Icon(Icons.Filled.Share, null); Text("  Share spreadsheet (CSV)") }
                    FilledTonalButton(onClick = { sharePdf() }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) { Icon(Icons.Filled.Share, null); Text("  Share PDF report") }
                    if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
