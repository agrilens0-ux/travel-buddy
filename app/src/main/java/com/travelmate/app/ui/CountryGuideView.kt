package com.travelmate.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.CountryGuide
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.ui.theme.AppCard

/**
 * The free, offline Country guide, as rows of a list. All data ships in the app, so there is nothing to download.
 * [open] holds which rows are expanded; [iso] is the chosen country and [onPick] changes it.
 */
fun LazyListScope.countryGuideItems(iso: String, onPick: (String) -> Unit, open: SnapshotStateMap<String, Boolean>, onOpenPhrases: (() -> Unit)?) {
    item(key = "cg-picker") {
        var menu by remember { mutableStateOf(false) }
        AppCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(LangData.countryName(iso.uppercase()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { menu = true }) { Text("Change") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    CountryGuide.countries().sortedBy { LangData.countryName(it.uppercase()) }.forEach { c ->
                        DropdownMenuItem(text = { Text(LangData.countryName(c.uppercase())) }, onClick = { onPick(c); menu = false })
                    }
                }
            }
            Text("Works offline, already on your phone. No download and no key needed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val sections = CountryGuide.sections(iso, CurrencyLogic.currencyOf(iso))
    if (sections.isEmpty()) {
        item(key = "cg-none") { AppCard { Text("No guide for this country yet. Pick another one.") } }
        return
    }
    items(sections.size, key = { "cg-$iso-${sections[it].id}" }) { i ->
        val s = sections[i]
        val key = "$iso-${s.id}"
        val isOpen = open[key] ?: (s.id == CountryGuide.Id.GLANCE)
        AppCard(Modifier.clickable { open[key] = !isOpen }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(s.id.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(if (isOpen) "Hide" else "Open", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (isOpen) GuideSectionBody(s, onOpenPhrases)
        }
    }
}

@Composable
private fun GuideSectionBody(s: CountryGuide.Section, onOpenPhrases: (() -> Unit)?) {
    val ctx = LocalContext.current
    s.lines.forEach { l -> Text(if (s.lines.size > 1) "• $l" else l, style = MaterialTheme.typography.bodyMedium) }
    s.links.forEach { (label, url) ->
        TextButton(onClick = { runCatching { com.travelmate.app.security.LockGrace.expectExternal(); ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { Text(label) }
    }
    if (s.id == CountryGuide.Id.PHRASES) {
        if (onOpenPhrases != null) OutlinedButton(onClick = onOpenPhrases) { Text("Open the Phrasebook") }
        else Text("Find it under Translate > Phrases.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
    s.source?.let { Text("Source: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
}
