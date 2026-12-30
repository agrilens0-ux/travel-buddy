package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.travelmate.app.logic.Budgets
import com.travelmate.app.logic.Cat
import com.travelmate.app.logic.ChartData
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.Keypad
import com.travelmate.app.logic.MoneyOverview
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.Space
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Shares plain text (a message, not a file). Returns a message when no app can take it, else null. */
fun shareMessage(ctx: Context, text: String, subject: String): String? =
    Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, subject), subject), "No app can send this. Copy it instead.")

/** A number pad: 3 by 4 big buttons (each at least 52 dp tall). [onChange] gets the new text after each press. */
@Composable
fun AmountKeypad(text: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, maxDecimals: Int = 2) {
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(".", "0", "<"))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                row.forEach { k ->
                    OutlinedButton(onClick = { onChange(Keypad.press(text, k, maxDecimals)) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        if (k == "<") androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.Backspace, "Delete the last digit")
                        else Text(k, style = MaterialTheme.typography.titleLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif), maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Horizontal bars with a name, an amount and a percentage. Used for categories and people. */
@Composable
fun ShareBars(shares: List<ChartData.Share>, home: String, colorOf: (String) -> Color, modifier: Modifier = Modifier) {
    val top = shares.maxOfOrNull { it.amount }?.takeIf { it > 0 } ?: 1.0
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        shares.forEach { s ->
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(s.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${CurrencyLogic.format(s.amount, home)} · ${s.percent}%", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxWidth((s.amount / top).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(colorOf(s.label)))
                }
            }
        }
    }
}

/** Spending per day as bars with faint guide lines and a stated scale, so the heights can be read. */
@Composable
fun DayBars(data: List<Pair<LocalDate, Double>>, home: String, modifier: Modifier = Modifier) {
    val top = ChartData.niceMax(data.maxOfOrNull { it.second } ?: 0.0)
    val bar = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val many = data.size > 10
    Column(modifier.fillMaxWidth()) {
        Text("Scale: up to ${CurrencyLogic.format(top, home)} $home a day", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val words = remember(data, home) { ChartData.describeDays(data, home) }
        Box(Modifier.fillMaxWidth().height(120.dp).semantics(mergeDescendants = true) { contentDescription = words }) {
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                listOf(0f, 0.5f, 1f).forEach { f -> val y = size.height * (1 - f); drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f) }
            }
            Row(Modifier.fillMaxWidth().fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(if (many) 2.dp else 6.dp), verticalAlignment = Alignment.Bottom) {
                data.forEach { (_, v) ->
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                        if (v > 0) Box(Modifier.fillMaxWidth().fillMaxHeight((v / top).toFloat().coerceIn(0.02f, 1f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(bar))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.Xs), horizontalArrangement = Arrangement.spacedBy(if (many) 2.dp else 6.dp)) {
            data.forEachIndexed { i, (d, _) ->
                val show = !many || i % 5 == 0 || i == data.lastIndex
                Text(if (!show) "" else if (many) "${d.dayOfMonth}" else d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** The card at the top of Money: spend, today, budget with alerts at 80 and 100 percent, cash and card, fees, and anything not converted. */
@Composable
fun MoneyOverviewCard(o: MoneyOverview.Overview, home: String, scopeLabel: String, ratesNote: String, onBudget: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier, title = "Money overview") {
        Text(scopeLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${CurrencyLogic.format(o.spent, home)} $home", style = MaterialTheme.typography.headlineMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif))
        Text(if (o.count == 0) "Nothing spent yet" else "spent so far in ${o.count} expense${if (o.count == 1) "" else "s"}, ${CurrencyLogic.format(o.today, home)} $home today", style = MaterialTheme.typography.bodyMedium)
        val over = o.level == Budgets.Level.OVER
        if (o.budget != null) {
            LinearProgressIndicator(progress = { o.used.coerceIn(0.0, 1.0).toFloat() }, modifier = Modifier.fillMaxWidth().height(10.dp),
                color = if (o.level == Budgets.Level.OK) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            Text("Budget ${CurrencyLogic.format(o.budget, home)} $home · ${Budgets.percent(o.spent, o.budget)}% used", style = MaterialTheme.typography.bodySmall)
            Budgets.message(o.level, o.spent, o.budget, home)?.let {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (over) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer).padding(Space.M)) {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = if (over) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
        if (o.spent > 0) {
            Text("Cash ${CurrencyLogic.format(o.cash, home)} · Card ${CurrencyLogic.format(o.card, home)} · Other ${CurrencyLogic.format(o.other, home)} $home", style = MaterialTheme.typography.bodySmall)
            if (o.fees > 0) Text("Includes ${CurrencyLogic.format(o.fees, home)} $home of ATM and exchange fees", style = MaterialTheme.typography.bodySmall)
            val shares = ChartData.shares(o.byCategory.take(4))
            if (shares.isNotEmpty()) ShareBars(shares, home, { l -> catColor(Cat.fromLabel(l) ?: Cat.OTHER) })
        }
        if (o.unconverted.isNotEmpty()) Text("Not added in (no $home rate known): " + o.unconverted.entries.joinToString(", ") { "${com.travelmate.app.logic.Splitter.format(it.value)} ${it.key}" },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        HintText(ratesNote)
        TextButton(onClick = onBudget, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (o.budget == null) "Set a budget" else "Change budget") }
    }
}

/** Asks for the budget of one heading, in the home currency. Saving an empty box removes the budget. */
@Composable
fun BudgetDialog(heading: String, home: String, current: Double?, onSave: (Double?) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current?.let { Budgets.editText(it) } ?: "") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("Budget for $heading") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                OutlinedTextField(text, { text = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(15); error = "" }, label = { Text("Budget in $home") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    isError = error.isNotEmpty(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                if (error.isNotEmpty()) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                HintText("You get a message at 80% and again when you reach it. Leave it empty to have no budget.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (val t = Budgets.parseTyped(text)) {
                    is Budgets.Typed.Empty -> { onSave(null); onClose() }
                    is Budgets.Typed.Amount -> { onSave(t.value); onClose() }
                    is Budgets.Typed.Invalid -> error = "Type a number like 1500 or 1500.50, or leave it empty for no budget."
                }
            }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } },
    )
}

/** Today and the trip (or folder) total in the home currency: the two numbers a traveller wants while adding an expense. Tap for the full overview. */
@Composable
fun MoneyTotalsStrip(o: MoneyOverview.Overview, home: String, scopeLabel: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val big = MaterialTheme.typography.headlineSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif)
    AppCard(modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column {
                Text("Today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${CurrencyLogic.format(o.today, home)} $home", style = big)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(scopeLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${CurrencyLogic.format(o.spent, home)} $home", style = big)
            }
        }
        if (o.budget != null) Text("Budget ${Budgets.percent(o.spent, o.budget)}% used", style = MaterialTheme.typography.bodySmall,
            color = if (o.level == Budgets.Level.OK) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
        if (o.unconverted.isNotEmpty()) Text("Not added in (no $home rate saved): " + o.unconverted.entries.joinToString(", ") { "${com.travelmate.app.logic.Splitter.format(it.value)} ${it.key}" },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}
