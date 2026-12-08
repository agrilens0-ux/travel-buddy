package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.Splitter
import com.travelmate.app.logic.SplitBill
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText

/**
 * Split a bill with friends who do not have the app: type the names and what each person paid, read who pays whom,
 * and send it as a plain message. Nothing is saved and no group or account is needed.
 */
@Composable
fun SplitBillCard(defaultCurrency: String, otherCurrencies: List<String>) {
    val ctx = LocalContext.current
    var title by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf(defaultCurrency) }
    // names and paid amounts as plain text lines, so they survive turning the phone
    var namesText by rememberSaveable { mutableStateOf(SplitBill.defaultNames(3).joinToString("\n")) }
    var paidText by rememberSaveable { mutableStateOf("\n\n") }
    var note by remember { mutableStateOf("") }
    val names = namesText.split('\n')
    val paid = paidText.split('\n').let { p -> List(names.size) { p.getOrElse(it) { "" } } }
    fun store(n: List<String>, p: List<String>) { namesText = n.joinToString("\n"); paidText = p.joinToString("\n") }

    val people = names.mapIndexed { i, n -> SplitBill.Person(n, Splitter.parseMinor(paid[i]) ?: 0L) }
    val usable = people.filter { SplitBill.cleanName(it.name).isNotEmpty() }
    val ready = usable.size >= 2 && SplitBill.total(usable) > 0 && CurrencyLogic.isCode(currency)
    val transfers = remember(namesText, paidText, currency) { if (ready) SplitBill.transfers(usable, currency) else emptyList() }

    AppCard(title = "Split a bill with friends") {
        HintText("Your friends do not need the app. Type what each person paid, then send the result as a message.")
        OutlinedTextField(title, { title = it.take(40) }, label = { Text("What for, e.g. Dinner (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // one chip alone would only repeat the box beside it, so chips show only when there is a choice
            (listOf(currency, defaultCurrency) + otherCurrencies).distinct().filter { CurrencyLogic.isCode(it) }.take(4).let { if (it.size > 1) it else emptyList() }.forEach { c ->
                FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c) })
            }
            OutlinedTextField(currency, { currency = it.uppercase().filter { ch -> ch.isLetter() }.take(3) }, label = { Text("Currency", maxLines = 1, softWrap = false) }, singleLine = true, modifier = Modifier.width(140.dp))
        }
        Text("People and what each one paid", style = MaterialTheme.typography.labelMedium)
        names.forEachIndexed { i, n ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(n, { v -> store(names.toMutableList().also { it[i] = v.take(24) }, paid) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(paid[i], { v -> store(names, paid.toMutableList().also { it[i] = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(12) }) }, label = { Text("Paid") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(112.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(enabled = names.size < 12, modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = { store(names + "Friend ${names.size + 1}", paid + "") }) { Text("Add a person") }
            if (names.size > 2) TextButton(modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = { store(names.dropLast(1), paid.dropLast(1)) }) { Text("Remove last") }
        }
        if (!ready) HintText("Type who paid what. For example, if Me paid 120 for dinner, type 120 next to Me and leave the others empty.")
        else {
            val total = SplitBill.total(usable)
            Text("Total ${Splitter.format(total)} $currency, ${Splitter.format(SplitBill.share(usable))} $currency each", style = MaterialTheme.typography.titleMedium)
            if (transfers.isEmpty()) Text("Everyone is even. Nothing to pay.")
            transfers.forEach { Text("${it.from} pays ${it.to} ${Splitter.format(it.amountMinor)} ${it.currency}", style = MaterialTheme.typography.titleSmall) }
        }
        Button(enabled = ready, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp), onClick = {
            note = shareMessage(ctx, SplitBill.message(title, usable, currency), "Splitting the bill") ?: ""
        }) { Text("Send this as a message") }
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        TextButton(modifier = Modifier.defaultMinSize(minHeight = 48.dp), onClick = { title = ""; store(SplitBill.defaultNames(3), listOf("", "", "")); note = "" }) { Text("Start over") }
    }
}
